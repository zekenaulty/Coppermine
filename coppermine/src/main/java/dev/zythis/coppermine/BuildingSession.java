package dev.zythis.coppermine;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Only the server selects the building, its layout and the authority of the entrance used. */
public final class BuildingSession {
    public enum Action { BOARD, PAGE, SELECT, DIRECTORY, RENAME, PLAQUE, PREVIEW, START, MANAGE, PROJECTS, FOCUS, DESIGN, SAVE_DESIGN,
        SERVICE, PASTE, REISSUE, JOB, RESTORE, CONFIRM, REPAIR, BACK, DRIVES, START_DRIVES }
    enum Kind { MACHINE, BOARD, PLAQUE }
    record Door(Kind kind, BlockPos pos, String dimension, String village) {
        boolean valid(ServerPlayer player, CompletedBuilding site) {
            var level = player.serverLevel();
            if (!dimension.equals(level.dimension().location().toString()) || !level.hasChunkAt(pos)
                    || !Copperline.canUse(player, pos, InteractionHand.MAIN_HAND)) return false;
            return switch (kind) {
                case BOARD -> VillageBoard.near(player, pos) && village.equals(VillageCommissions.settlementAt(level, pos))
                    && (site == null || site.listed(player, village));
                case MACHINE -> site != null && player.canInteractWithBlock(pos, 1) && MillUpgrade.tool(player.getMainHandItem())
                    && pos.equals(site.machine()) && site.id().equals(CompletedBuilding.idOf(MillUpgrade.registered(level, pos)));
                case PLAQUE -> player.canInteractWithBlock(pos, 1) && player.getMainHandItem().isEmpty()
                    && BuildingPlaque.bound(level, pos, site);
            };
        }
    }

    private record Session(Door door, long expires, UUID token, List<UUID> choices, int page, UUID building,
                           int stage, String name, UUID guide, boolean projects, int layout, WorkshopCapture capture) {}
    private static final Map<ServerPlayer, Session> SESSIONS = new WeakHashMap<>();
    private record Estimate(UUID session, UUID token, WorkshopPlan base, WorkshopDriveChoices.Quote quote) {}
    private static final Map<ServerPlayer, Estimate> ESTIMATES = new WeakHashMap<>();
    private static final int PAGE_SIZE = 5;
    public static final int NAME_LIMIT = 24;

    public record Request(Action action, UUID token, int index, String text) implements CustomPacketPayload {
        static final Type<Request> TYPE = new Type<>(Copperline.id("building_action"));
        static final StreamCodec<RegistryFriendlyByteBuf, Request> CODEC = StreamCodec.of((buf, value) -> {
            buf.writeEnum(value.action);
            buf.writeUUID(value.token);
            buf.writeVarInt(value.index);
            buf.writeUtf(value.text, NAME_LIMIT);
        }, buf -> new Request(buf.readEnum(Action.class), buf.readUUID(), buf.readVarInt(), buf.readUtf(NAME_LIMIT)));
        @Override public Type<Request> type() { return TYPE; }
    }

    static void register(PayloadRegistrar registrar) {
        registrar.playToServer(Request.TYPE, Request.CODEC, (message, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) act(player, message);
        }));
    }

    static void machine(ServerPlayer player, BlockPos pos) {
        var id = CompletedBuilding.idOf(MillUpgrade.registered(player.serverLevel(), pos));
        if (id != null) enter(player, pos, Kind.MACHINE, id);
    }

    static void plaque(ServerPlayer player, BlockPos pos) {
        if (player.serverLevel().hasChunkAt(pos) && player.serverLevel().getBlockEntity(pos) instanceof BuildingPlaque.Face face
                && face.id != null) enter(player, pos, Kind.PLAQUE, face.id);
    }

    private static void enter(ServerPlayer player, BlockPos pos, Kind kind, UUID id) {
        var level = player.serverLevel();
        var door = new Door(kind, pos.immutable(), level.dimension().location().toString(), "");
        var site = CompletedBuilding.find(level, id);
        if (site != null && door.valid(player, site)) selected(player, door, site, 0);
    }

    private static CompoundTag selected(ServerPlayer player, Door door, CompletedBuilding site, int page) {
        String issue = door.kind == Kind.MACHINE ? "" : MillRecovery.reconcile(player, site);
        if (site.lot() != null && site.lot().version() != site.data().getInt("LayoutVersion")) {
            site = CompletedBuilding.find(player.serverLevel(), site.id());
            issue = "Millstone and drive updated at " + site.machine().toShortString() + ".";
        }
        return overview(player, door, site, page, issue);
    }

    static void dismiss(ServerPlayer player) {
        ESTIMATES.remove(player);
        SESSIONS.remove(player);
        WorkshopService.dismiss(player);
    }

    private static UUID guide(ServerPlayer player, CompletedBuilding site) {
        if (site == null) return null;
        var plan = VillageProjects.upgrade(VillageCommissions.ledger(player), site.id());
        return plan.hasUUID("Copy") ? plan.getUUID("Copy") : null;
    }

    private static CompoundTag send(ServerPlayer player, Door door, int page, List<UUID> choices,
                                    CompletedBuilding site, CompoundTag data) {
        return send(player, door, page, choices, site, data, null);
    }

    private static CompoundTag send(ServerPlayer player, Door door, int page, List<UUID> choices,
                                    CompletedBuilding site, CompoundTag data, WorkshopCapture capture) {
        MillUpgrade.dismiss(player);
        WorkshopService.dismiss(player);
        var token = UUID.randomUUID();
        ESTIMATES.remove(player);
        SESSIONS.put(player, new Session(door, player.level().getGameTime() + 6000, token, choices, page,
            site == null ? null : site.id(), site == null ? 0 : site.stage(), site == null ? "" : site.name(), guide(player, site), data.getBoolean("Projects"),
            site == null ? 0 : site.data().getInt("LayoutVersion"), capture));
        data.putUUID("Session", token);
        data.putBoolean("Board", door.kind == Kind.BOARD);
        if (player.connection != null && player.connection.getConnection().channel() != null)
            PacketDistributor.sendToPlayer(player, new MillUpgrade.Review(data));
        return data;
    }

    private static CompoundTag summary(ServerPlayer player, CompletedBuilding site) {
        var tag = new CompoundTag();
        tag.putUUID("BuildingId", site.id());
        tag.putString("Name", site.name());
        tag.putInt("Stage", site.stage());
        tag.putString("Branch", site.branch());
        tag.putString("At", site.machine().toShortString());
        var status = site.status(player.serverLevel(), site.machine().closerThan(player.blockPosition(), 48));
        tag.putString("Type", status.typeFor(site));
        tag.putString("Status", status.label());
        tag.putString("Detail", status.detail());
        tag.putString("Next", site.next());
        tag.putString("Benefit", site.benefit());
        return tag;
    }

    static CompoundTag directory(ServerPlayer player, Door door, int requested) {
        var level = player.serverLevel();
        var list = VillageCommissions.Villages.in(level).buildingIds().map(id -> CompletedBuilding.find(level, id))
            .filter(Objects::nonNull).filter(site -> site.listed(player, door.village))
            .sorted(Comparator.comparing(CompletedBuilding::title).thenComparing(CompletedBuilding::id)).toList();
        int page = Math.clamp(requested, 0, Math.max(0, (list.size() - 1) / PAGE_SIZE));
        var visible = list.subList(page * PAGE_SIZE, Math.min(list.size(), (page + 1) * PAGE_SIZE));
        var tag = new CompoundTag();
        var rows = new ListTag();
        for (var site : visible) rows.add(summary(player, site));
        tag.put("Directory", rows);
        tag.putInt("Page", page);
        tag.putInt("Pages", Math.max(1, (list.size() + PAGE_SIZE - 1) / PAGE_SIZE));
        return send(player, door, page, visible.stream().map(CompletedBuilding::id).toList(), null, tag);
    }

    private static CompoundTag projects(ServerPlayer player, Door door, int requested) {
        var ledger = VillageCommissions.ledger(player);
        var list = VillageProjects.all(ledger).toList();
        int page = Math.clamp(requested, 0, Math.max(0, (list.size() - 1) / PAGE_SIZE));
        var visible = list.subList(page * PAGE_SIZE, Math.min(list.size(), (page + 1) * PAGE_SIZE));
        var tag = new CompoundTag();
        var rows = new ListTag();
        for (var entry : visible) {
            var row = new CompoundTag();
            String name = entry.title();
            if (entry.upgrade() && Blueprints.sameWorld(player, entry.data()) && entry.data().hasUUID("BuildingId")) {
                var site = CompletedBuilding.find(player.serverLevel(), entry.data().getUUID("BuildingId"));
                if (site != null && site.owns(player) && !site.name().isEmpty()) name = site.name();
            }
            row.putString("Name", name);
            row.putString("At", entry.location());
            row.putString("Next", entry.detail());
            row.putString("Status", ledger.get(entry.slot()) == entry.data() ? "Selected" : "");
            rows.add(row);
        }
        tag.putBoolean("Projects", true);
        tag.put("Directory", rows);
        tag.putInt("Page", page);
        tag.putInt("Pages", Math.max(1, (list.size() + PAGE_SIZE - 1) / PAGE_SIZE));
        return send(player, door, page, visible.stream().map(VillageProjects.Entry::id).toList(), null, tag);
    }

    private static String editIssue(ServerPlayer player, CompletedBuilding site) {
        if (!site.owns(player)) return "Only the original builder can change this site.";
        if (!VillageCommissions.mayBuild(player)) return "Return in Survival to make changes.";
        if (!player.canInteractWithBlock(site.machine(), 1)) return "Visit " + site.machine().toShortString() + ". Use a board beside the site to make changes.";
        if (!site.loaded(player.serverLevel()) || !Blueprints.access(player, site.machine(), true)) return "Check site access and loaded ground.";
        return "";
    }

    private static String upgradeIssue(ServerPlayer player, CompletedBuilding site) {
        if (site.lot() == null) return "This building has no upgrade path.";
        if (player.serverLevel().dimensionType().ultraWarm()) return "This upgrade needs a world where water stays.";
        String issue = editIssue(player, site);
        if (!issue.isEmpty()) return issue;
        if (!Copperline.canUse(player, site.machine(), InteractionHand.MAIN_HAND)) return "Check access to the original machine.";
        if (!site.id().equals(CompletedBuilding.idOf(MillUpgrade.registered(player.serverLevel(), site.machine())))) {
            if (site.family() == VillageBlueprint.MILL_HOUSE && !site.lot().floorMill()) {
                var hint = MillUpgrade.raisedMillHint(player, site.machine().below(), site.id());
                if (!hint.isEmpty()) return hint;
            }
            return "Restore the original " + WorkshopGuidance.machine(site.family()) + ".";
        }
        return "";
    }

    static CompoundTag overview(ServerPlayer player, Door door, CompletedBuilding site, int page, String note) {
        var data = summary(player, site);
        data.putString("EditIssue", editIssue(player, site));
        data.putString("Issue", upgradeIssue(player, site));
        data.putString("Note", note);
        data.putBoolean("CanDesign", site.lot() != null && site.owns(player));
        var level = player.serverLevel();
        if (site.data().contains(BuildingPlaque.KEY, Tag.TAG_LONG)) {
            var at = BlockPos.of(site.data().getLong(BuildingPlaque.KEY));
            data.putBoolean("Mounted", !level.hasChunkAt(at) || BuildingPlaque.bound(level, at, site));
        }
        if (site.lot() != null) {
            data.putBoolean("Active", guide(player, site) != null);
            WorkshopService.overview(player, door, site, data);
            var tiers = new ListTag();
            for (int stage = 1; stage <= 5; stage++) {
                tiers.add(option(site, stage, false));
                if (site.family() == VillageBlueprint.MILL_HOUSE && stage >= 4) tiers.add(option(site, stage, true));
            }
            data.put("Tiers", tiers);
        }
        return send(player, door, page, List.of(), site, data);
    }

    private static CompoundTag option(CompletedBuilding site, int stage, boolean crusher) {
        var out = new CompoundTag();
        String branch = switch (stage) {
            case 1 -> "manual";
            case 2 -> "water";
            case 3 -> "automatic";
            default -> crusher ? "crusher" : WorkshopPlan.specialty(site.family());
        };
        out.putInt("Tier", stage);
        out.putString("Branch", branch);
        out.putString("Title", WorkshopGuidance.title(site.family(), stage, branch));
        out.putString("Benefit", WorkshopGuidance.benefit(site.family(), stage, branch));
        return out;
    }

    // A preview has no Offer, payment or guide token. The normal upgrade code is entered only on Start or Manage.
    private static CompoundTag preview(ServerPlayer player, UUID token, CompletedBuilding site, int stage, String branch, String codes) {
        var level = player.serverLevel();
        var lot = site.lot();
        var plan = stage == 1 ? null : WorkshopPlan.of(site.family(), stage, branch, lot.floorMill());
        boolean fullBill = !site.machine().closerThan(player.blockPosition(), 48) || !site.loaded(level);
        var tag = new CompoundTag();
        tag.putBoolean("ReadOnly", true);
        tag.putBoolean("Preview", true);
        ESTIMATES.remove(player);
        String driveWarning = "";
        if (!fullBill && WorkshopDriveChoices.supported(plan) && site.stage() >= 4 && site.branch().equals(branch)
                && guide(player, site) == null && upgradeIssue(player, site).isEmpty()) {
            var quote = WorkshopDriveChoices.quote(level, lot, plan, codes);
            if (quote != null) {
                var estimate = new Estimate(token, UUID.randomUUID(), plan, quote);
                ESTIMATES.put(player, estimate);
                quote.describe(tag);
                tag.putUUID("Estimate", estimate.token);
                tag.putBoolean("Refit", site.stage() == stage);
                tag.putBoolean("CanOrder", quote.canOrder(level, lot, plan, site.stage() == stage));
                plan = quote.selection().apply(plan);
            } else {
                driveWarning = "Drive choice unavailable. Check loaded shafts, other motors and load, then reopen the plan.";
            }
        }
        var cells = plan == null ? ConstructionPlan.preset(site.family().name(), false, false, lot.floorMill()) : plan.plan();
        tag.putBoolean("FullBill", fullBill);
        tag.putUUID("PreviewSession", token);
        tag.putInt("Height", lot.height());
        tag.putInt("GroundY", lot.ground().getY());
        tag.putInt("Stage", stage);
        tag.putString("Mill", site.id().toString().substring(0, 8));
        tag.putString("Title", cells.title());
        tag.putString("Status", !driveWarning.isEmpty() ? driveWarning
            : fullBill ? "Full plan cost. Visit to compare installed parts." : "Preview only. The bill credits installed parts.");
        tag.put("Cells", WaterMillPlan.survey(level, lot, cells, plan, fullBill));
        var steps = plan == null ? new ListTag() : WorkshopInstructions.steps(plan);
        steps.add(0, StringTag.valueOf(WorkshopGuidance.benefit(site.family(), stage, branch)));
        if (tag.hasUUID("Estimate")) {
            String problem = tag.getBoolean("Refit") ? WorkshopPlan.of(site.family(), stage, branch, lot.floorMill()).issue(level, lot) : "";
            tag.putString("Status", !problem.isEmpty() ? "Restore the hall before refitting. " + problem
                : tag.getBoolean("Refit") ? "Choose Drives to refit the hall. Keep leaves each working line alone."
                : "Review Drives before starting. Keep costs nothing. The bill credits installed parts.");
            for (var fit : plan.drives().fits()) steps.add(StringTag.valueOf(fit.guide(lot)));
        }
        tag.put("Steps", steps);
        if (player.connection != null && player.connection.getConnection().channel() != null)
            PacketDistributor.sendToPlayer(player, new MillUpgrade.Review(tag));
        return tag;
    }

    static CompoundTag act(ServerPlayer player, Request request) {
        var level = player.serverLevel();
        var empty = new CompoundTag();
        if (request.action == Action.BOARD) {
            if (!(player.containerMenu instanceof VillageBoardMenu menu) || menu.containerId != request.index
                    || !menu.stillValid(player) || !Copperline.canUse(player, menu.board, InteractionHand.MAIN_HAND)) return empty;
            var door = new Door(Kind.BOARD, menu.board, level.dimension().location().toString(),
                VillageCommissions.settlementAt(level, menu.board));
            player.closeContainer();
            return directory(player, door, 0);
        }
        if (WorkshopService.owns(player, request.token)) return WorkshopService.act(player, request);
        var session = SESSIONS.get(player);
        var estimate = ESTIMATES.get(player);
        boolean drives = request.action == Action.DRIVES || request.action == Action.START_DRIVES;
        if (session == null || session.expires < level.getGameTime()
                || (drives ? estimate == null || !session.token.equals(estimate.session) || !estimate.token.equals(request.token)
                           : !session.token.equals(request.token))
                || player.containerMenu != player.inventoryMenu) return empty;
        var door = session.door;
        if (session.building == null) {
            if (door.kind != Kind.BOARD || !door.valid(player, null)) return empty;
            if (request.action == Action.PAGE) return directory(player, door, request.index);
            if (request.action == Action.PROJECTS) return projects(player, door, request.index);
            if (request.index < 0 || request.index >= session.choices.size()) return empty;
            if (session.projects) {
                if (request.action != Action.FOCUS) return empty;
                SESSIONS.remove(player);
                if (!VillageProjects.focus(player, session.choices.get(request.index))) return projects(player, door, session.page);
                return empty;
            }
            if (request.action != Action.SELECT) return empty;
            var site = CompletedBuilding.find(level, session.choices.get(request.index));
            return site != null && site.listed(player, door.village) ? selected(player, door, site, session.page) : empty;
        }
        var site = CompletedBuilding.find(level, session.building);
        if (site == null || !door.valid(player, site)) return empty;
        if (request.action == Action.SERVICE) {
            if (!WorkshopService.accessible(player, door, site)) return empty;
            var setup = WorkshopService.inspect(player, site.id());
            if (setup == null) return empty;
            return WorkshopService.open(player, setup, door, session.page, null);
        }
        if (request.action == Action.DIRECTORY && door.kind == Kind.BOARD) return directory(player, door, session.page);
        if (request.action == Action.PREVIEW && site.lot() != null
                && WorkshopPlan.valid(site.family(), request.index, request.text))
            return preview(player, session.token, site, request.index, request.text, "");
        if (drives) {
            ESTIMATES.remove(player);
            var plan = estimate.base;
            if (site.stage() != session.stage || !site.branch().equals(plan.branch()) || !site.name().equals(session.name)
                    || session.layout != site.data().getInt("LayoutVersion") || guide(player, site) != null
                    || !upgradeIssue(player, site).isEmpty())
                return overview(player, door, site, session.page, "Check access and open the site again.");
            var live = WorkshopDriveChoices.quote(level, site.lot(), plan, estimate.quote.codes());
            if (!estimate.quote.equals(live))
                return overview(player, door, site, session.page, "Drives changed. Review the new bill before starting.");
            if (request.action == Action.START_DRIVES) {
                if (request.index != 0 || !request.text.isEmpty()
                        || !live.canOrder(level, site.lot(), plan, site.stage() == plan.stage()))
                    return overview(player, door, site, session.page, "Choose a change on a standing workshop first.");
                return MillUpgrade.startDrives(player, site, door, plan, live.selection());
            }
            return preview(player, session.token, site, plan.stage(), plan.branch(), request.text);
        }
        SESSIONS.remove(player);
        if (session.stage != site.stage() || session.layout != site.data().getInt("LayoutVersion")
                || !session.name.equals(site.name()) || !Objects.equals(session.guide, guide(player, site)))
            return overview(player, door, site, session.page, "Site changed. Check it and try again.");
        if (request.action == Action.DESIGN || request.action == Action.SAVE_DESIGN) {
            if (site.lot() == null || !site.owns(player)) return empty;
            boolean save = request.action == Action.SAVE_DESIGN;
            if (save && session.capture == null) return empty;
            boolean markers = save ? session.capture.markers() : request.index == 1;
            var current = WorkshopCapture.inspect(player, site, markers);
            if (!current.issue().isEmpty()) return overview(player, door, site, session.page, current.issue());
            if (save) {
                String result = current.equals(session.capture) ? WorkshopDesign.save(player, request.text, current.drawing())
                    : "Workshop or shelf changed. Preview again before saving.";
                return overview(player, door, site, session.page, result);
            }
            var preview = current.preview(player);
            preview.putString("Draft", request.text);
            return send(player, door, session.page, List.of(), site, preview, current);
        }
        if (request.action == Action.RENAME || request.action == Action.PLAQUE) {
            String issue = editIssue(player, site);
            if (!issue.isEmpty() || !Blueprints.access(player, site.machine())) return empty;
            if (request.action == Action.PLAQUE) {
                var installed = BuildingPlaque.install(player, site);
                return overview(player, door, site, session.page, installed ? "Plaque fitted at the entrance."
                    : "Check building permission and space at the entrance.");
            }
            String name = request.text.strip();
            if (name.length() > NAME_LIMIT || name.codePoints().anyMatch(c -> c == 167 || Character.isISOControl(c)
                    || Character.getType(c) == Character.FORMAT)) return overview(player, door, site, session.page, "Use plain text.");
            if (name.isEmpty()) site.data().remove("DisplayName");
            else site.data().putString("DisplayName", name);
            VillageCommissions.Villages.in(level).setDirty();
            BuildingPlaque.update(level, site);
            return overview(player, door, site, session.page, "Building name saved.");
        }
        if (site.lot() == null || !upgradeIssue(player, site).isEmpty()) return empty;
        if (request.action == Action.MANAGE && (session.guide != null || site.stage() >= 2))
            return MillUpgrade.visit(player, site.machine(), "", door, false);
        if (request.action == Action.START && estimate != null && session.token.equals(estimate.session))
            return overview(player, door, site, session.page, "Open Plan and bill and start from the reviewed drive choices.");
        if (request.action == Action.START && session.guide == null && request.index == site.stage() + 1
                && WorkshopPlan.valid(site.family(), request.index, request.text)
                && (site.stage() != 4 || site.branch().equals(request.text)))
            return MillUpgrade.visit(player, site.machine(), request.text, door, true);
        return empty;
    }
}
