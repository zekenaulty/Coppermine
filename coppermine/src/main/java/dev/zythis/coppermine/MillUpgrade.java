package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Owner-operated retrofit. No paper to lose, second reservation, block placement or commission payout. */
public final class MillUpgrade {
    static final String KEY = "MillUpgrade";
    public static final int FIT_PAIR = 24, KEEP_DRIVE = 25;
    private static final int CANCEL = 20, FINISH = 21, ALTERNATE = 22;
    private record Offer(UUID token, UUID building, UUID attempt, BlockPos stone, String dimension, long expires,
                         WorkshopPlan target, int stage, BuildingSession.Door door, WorkshopDriveChoices.Keep keep) {
        // Only workshops built around an installed pair of funnels can use them as a jig.
        boolean offersFitting() {
            return stage >= 3 && target.family() != VillageBlueprint.PRESS_HOUSE && target.family() != VillageBlueprint.MIX_HOUSE
                && target.family() != VillageBlueprint.SAWMILL && target.family() != VillageBlueprint.WASH_HOUSE;
        }
    }
    private static final Map<ServerPlayer, Offer> OFFERS = new WeakHashMap<>();
    private record Site(WorkshopLot lot, CompoundTag record, BlockEntity machine, UUID id, UUID attempt,
                        WorkshopPlan target, CompoundTag ticket) {
        MillstoneBlockEntity mill() { return (MillstoneBlockEntity) machine; }
        boolean alternate() { return target.family() == VillageBlueprint.MILL_HOUSE && target.stage() == 4 && attempt == null; }
        String other() { return target.branch().equals("ore") ? "crusher" : "ore"; }
    }

    private MillUpgrade() {}

    public record Review(CompoundTag data) implements CustomPacketPayload {
        static final Type<Review> TYPE = new Type<>(Copperline.id("mill_review"));
        static final StreamCodec<RegistryFriendlyByteBuf, Review> CODEC = StreamCodec.of(
            (buf, view) -> buf.writeNbt(view.data), buf -> new Review(buf.readNbt()));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** The client can only choose a layer or action on the most recent server inspection. */
    public record Choice(UUID token, int action) implements CustomPacketPayload {
        static final Type<Choice> TYPE = new Type<>(Copperline.id("mill_choice"));
        static final StreamCodec<RegistryFriendlyByteBuf, Choice> CODEC = StreamCodec.of(
            (buf, choice) -> buf.writeUUID(choice.token).writeByte(choice.action),
            buf -> new Choice(buf.readUUID(), buf.readByte()));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    static void register(PayloadRegistrar registrar) {
        BuildingSession.register(registrar);
        registrar.playToClient(Review.TYPE, Review.CODEC, (message, context) -> context.enqueueWork(
                () -> dev.zythis.coppermine.client.MillUpgradeScreen.open(message.data())))
            .playToServer(Choice.TYPE, Choice.CODEC, (message, context) -> context.enqueueWork(
                () -> { if (context.player() instanceof ServerPlayer player) choose(player, message); }));
    }

    static void dismiss(ServerPlayer player) { OFFERS.remove(player); }

    private static String dimension(ServerPlayer player) { return player.level().dimension().location().toString(); }

    private static Site reject(ServerPlayer player, String message) {
        Copperline.say(player, message);
        return null;
    }

    static boolean machine(BlockState state) {
        return AllBlocks.MILLSTONE.has(state) || AllBlocks.MECHANICAL_PRESS.has(state)
            || AllBlocks.MECHANICAL_MIXER.has(state) || AllBlocks.MECHANICAL_SAW.has(state) || AllBlocks.ENCASED_FAN.has(state);
    }

    static boolean tool(ItemStack stack) {
        if (!OmniTool.usable(stack)) return false;
        return switch (OmniTool.mode(stack)) {
            case WRENCH, SURVEY_CORD, SURVEY_COMPASS -> false;
            default -> true;
        };
    }

    static CompoundTag registered(ServerLevel level, BlockPos stone) {
        if (!level.hasChunkAt(stone) || !machine(level.getBlockState(stone))) return new CompoundTag();
        var registry = VillageCommissions.Villages.in(level);
        var state = level.getBlockState(stone);
        var family = AllBlocks.MILLSTONE.has(state) ? VillageBlueprint.MILL_HOUSE
            : AllBlocks.MECHANICAL_PRESS.has(state) ? VillageBlueprint.PRESS_HOUSE
            : AllBlocks.MECHANICAL_MIXER.has(state) ? VillageBlueprint.MIX_HOUSE
            : AllBlocks.MECHANICAL_SAW.has(state) ? VillageBlueprint.SAWMILL : VillageBlueprint.WASH_HOUSE;
        var record = registry.workshopAt(stone, family);
        if (family == VillageBlueprint.WASH_HOUSE && record.isEmpty()) {
            family = VillageBlueprint.BLAST_HOUSE;
            record = registry.workshopAt(stone, family);
        }
        return record;
    }

    /** A floor drive in the former crank cell can explain a failed lookup, never authorize it. */
    static String raisedMillHint(ServerPlayer player, BlockPos lower, UUID expected) {
        var level = player.serverLevel();
        var raised = lower.above();
        if (!VillageCommissions.mayBuild(player) || !level.hasChunkAt(lower)
                || !player.canInteractWithBlock(lower, 1) || !level.isEmptyBlock(raised)
                || !AllBlocks.MILLSTONE.has(level.getBlockState(lower))
                || !(level.getBlockEntity(lower) instanceof MillstoneBlockEntity)) return "";

        var registry = VillageCommissions.Villages.in(level);
        // The saved anchor, drive and key must agree. A second match makes millAt fail closed.
        var record = registry.millAt(raised);
        var id = CompletedBuilding.idOf(record);
        if (id == null || expected != null && !expected.equals(id)
                || !dimension(player).equals(record.getString("Dimension"))) return "";
        var site = CompletedBuilding.find(level, id);
        if (site == null || !site.owns(player) || site.stage() != 1 || site.lot().floorMill()
                || !record.contains("Entrance", Tag.TAG_LONG) || !record.contains("Min", Tag.TAG_LONG)
                || !record.contains("Max", Tag.TAG_LONG) || !site.loaded(level) || !matchesLot(record, site.lot())
                || !record.contains("IndustrialOrigin", Tag.TAG_LONG)
                || record.getLong("IndustrialOrigin") != site.lot().industrialOrigin().asLong()
                || !Copperline.canUse(player, raised, InteractionHand.MAIN_HAND)
                || !Copperline.canUse(player, lower, InteractionHand.MAIN_HAND)) return "";

        // A missing raised stone or an extra machine alone does not establish a floor conversion.
        for (var cell : VillageBlueprint.MILL_HOUSE.cells(site.ground().above(), site.facing(), true)) {
            if ((cell.symbol() == 'G' || cell.symbol() == 'Y') && !VillageBlueprint.matches(level, cell)) return "";
        }
        var area = site.lot().accessible(player, true);
        if (area == null || registry.overlapsOther(area, id, site.lot())) return "";
        return "Raised layout. Restore the Millstone at " + raised.toShortString() + " with the Hand Crank below.";
    }

    static boolean matchesLot(CompoundTag record, WorkshopLot lot) {
        var box = lot.bounds();
        return record.getLong("Entrance") == lot.local(WorkshopLot.ENTRY, 0, 0).asLong()
            && record.getLong("Min") == BlockPos.asLong(box.minX(), box.minY(), box.minZ())
            && record.getLong("Max") == BlockPos.asLong(box.maxX(), box.maxY(), box.maxZ());
    }

    static boolean matchesGuide(WorkshopLot lot, VillageBlueprint family, CompoundTag record, CompoundTag ticket) {
        var target = WorkshopPlan.read(ticket);
        return ticket.hasUUID("BuildingId") && record.getUUID("BuildingId").equals(ticket.getUUID("BuildingId"))
            && ticket.hasUUID("Copy") && record.getString("Dimension").equals(ticket.getString("Dimension"))
            && ticket.contains("Ground", Tag.TAG_LONG) && lot.ground().equals(Blueprints.ground(ticket))
            && lot.forward().getName().equals(ticket.getString("Facing")) && ticket.getInt("LayoutVersion") == lot.version()
            && target != null && target.family() == family
            && (record.getInt("Stage") < 4 || target.branch().equals(record.getString("Branch")))
            && (ticket.getBoolean("Refit") ? record.getInt("Stage") == 5 && WorkshopDriveChoices.supported(target)
                && !target.drives().fits().isEmpty() : target.stage() == record.getInt("Stage") + 1);
    }

    private static Site resolve(ServerPlayer player, BlockPos stone, String selected, BuildingSession.Door door) {
        var level = player.serverLevel();
        var held = player.getMainHandItem();
        if (!VillageCommissions.mayBuild(player) || door == null && !(held.is(Items.BOOK) || tool(held))
                || !player.canInteractWithBlock(stone, 1) || !level.hasChunkAt(stone)
                || !Copperline.canUse(player, stone, InteractionHand.MAIN_HAND) || !machine(level.getBlockState(stone))
                || level.getBlockEntity(stone) == null)
            return reject(player, "In Survival, stand beside your original machine with a working Omni-Tool in Smart mode or a plain book.");
        var registry = VillageCommissions.Villages.in(level);
        var record = registered(level, stone);
        if (record.isEmpty()) {
            var hint = raisedMillHint(player, stone, null);
            return reject(player, hint.isEmpty() ? "Use the original machine of a finished job or personal workshop." : hint);
        }
        if (!record.hasUUID("Builder") || !record.getUUID("Builder").equals(player.getUUID()))
            return reject(player, "Only the builder can upgrade this workshop.");
        var family = VillageBlueprint.valueOf(record.getString("Family"));
        int current = record.getInt("Stage");
        String branch = record.getString("Branch");
        var facing = Direction.byName(record.getString("Facing"));
        if (facing == null || !facing.getAxis().isHorizontal() || !record.contains("Ground", Tag.TAG_LONG)
                || !dimension(player).equals(record.getString("Dimension")) || !WorkshopLot.knownLayout(family, record)
                || !WorkshopPlan.valid(family, current, branch))
            return reject(player, "The registered workshop layout or tier is unknown.");
        if (level.dimensionType().ultraWarm()) return reject(player, "These drives need a world where water stays.");
        var lot = WorkshopLot.of(family, BlockPos.of(record.getLong("Ground")), facing, WorkshopLot.floorMill(record));
        if (!stone.equals(WorkshopPlan.anchor(lot, family)) || !matchesLot(record, lot))
            return reject(player, "The workshop no longer matches its registered lot.");
        var id = record.getUUID("BuildingId");
        if (door != null && !door.valid(player, CompletedBuilding.find(level, id)))
            return reject(player, "Open the building again from the original entrance.");
        var ledger = VillageCommissions.ledger(player);
        var ticket = VillageProjects.upgrade(ledger, id);
        String path = switch (current) {
            case 1 -> "water";
            case 2 -> "automatic";
            case 3 -> family == VillageBlueprint.MILL_HOUSE && selected.equals("crusher") ? "crusher" : WorkshopPlan.specialty(family);
            default -> branch;
        };
        WorkshopPlan target = WorkshopPlan.of(family, Math.min(current + 1, 5), path, lot.floorMill());
        if (!ticket.isEmpty()) {
            if (!matchesGuide(lot, family, record, ticket))
                return reject(player, "Return to the selected workshop or use /coppermine village board recover.");
            target = WorkshopPlan.read(ticket);
        }
        var area = lot.accessible(player, false);
        if (area == null) return null;
        if (registry.overlapsOther(area, id, lot)) return reject(player, "Another site overlaps this workshop's lot.");
        return new Site(lot, record, level.getBlockEntity(stone), id, ticket.isEmpty() ? null : ticket.getUUID("Copy"), target, ticket);
    }

    static CompoundTag open(ServerPlayer player, BlockPos stone) { return open(player, stone, ""); }

    static CompoundTag open(ServerPlayer player, BlockPos stone, String branch) {
        if ((player.getMainHandItem().is(Items.BOOK) || tool(player.getMainHandItem())) && !MillRecovery.use(player, stone)) {
            dismiss(player);
            BuildingSession.dismiss(player);
            return new CompoundTag();
        }
        return visit(player, stone, branch, null, false);
    }

    /** Only BuildingSession can redeem a reviewed and rechecked estimate. No choices come from Start. */
    static CompoundTag startDrives(ServerPlayer player, CompletedBuilding building, BuildingSession.Door door,
                                   WorkshopPlan base, WorkshopDriveChoices drives) {
        BuildingSession.dismiss(player);
        dismiss(player);
        var site = resolve(player, building.machine(), base.branch(), door);
        if (site == null || site.attempt != null || !site.id.equals(building.id()) || site.target != base
                || !WorkshopDriveChoices.supported(base)) return new CompoundTag();
        guide(player, site, drives.apply(base), -1);
        return visit(player, building.machine(), base.branch(), door, false);
    }

    private static WorkshopDriveChoices.Keep keep(ServerLevel level, Site site) {
        var target = site.target;
        if (site.attempt == null || target.drives().fits().isEmpty()) return null;
        var base = WorkshopPlan.of(target.family(), target.stage(), target.branch(), target.floorMill());
        return target.drives().keep(level, site.lot, base);
    }

    static CompoundTag visit(ServerPlayer player, BlockPos stone, String branch, BuildingSession.Door door, boolean start) {
        BuildingSession.dismiss(player);
        dismiss(player);
        var site = resolve(player, stone, branch, door);
        if (site == null) return new CompoundTag();
        var level = player.serverLevel();
        var data = new CompoundTag();
        var target = site.target;
        var offer = new Offer(UUID.randomUUID(), site.id, site.attempt, stone.immutable(), dimension(player),
            level.getGameTime() + 6000, target, site.record.getInt("Stage"), door, keep(level, site));
        boolean complete = offer.stage == 5 && site.attempt == null;
        if (site.ticket.getBoolean("Refit")) data.putBoolean("Refit", true);
        if (offer.keep != null) {
            var fit = offer.keep.fit();
            data.putString("KeepDrive", fit.line().name());
            data.putString("KeepHint", "Keep the working drive at " + fit.at(site.lot).toShortString()
                + ". Remove only this change from your bill.");
        }
        if (complete) data.putBoolean("ReadOnly", true);
        else data.putUUID("Token", offer.token);
        OFFERS.put(player, offer);
        if (start) {
            if (site.attempt != null || !target.branch().equals(branch) || !choose(player, new Choice(offer.token, -1)))
                return new CompoundTag();
            return data;
        }
        if (offer.offersFitting()) {
            data.putUUID("Fitting", offer.token);
            data.putString("Parts", WorkshopFitting.BILL);
        }
        data.putString("Mill", site.id.toString().substring(0, 8));
        data.putString("Title", target.plan().title());
        data.putInt("Height", site.lot.height());
        data.putInt("Stage", target.stage());
        data.putBoolean("OriginalMill", target.originalMill());
        if (site.alternate()) data.putString("Alternative", WorkshopPlan.name(target.family(), 4, site.other()));
        var instructions = complete ? WorkshopInstructions.maintenance(target) : WorkshopInstructions.steps(target);
        instructions.add(1, net.minecraft.nbt.StringTag.valueOf(WorkshopDrive.direction(level, site.lot, target)));
        String heat = WorkshopInstructions.basinHeat(level, site.lot, target.family());
        if (!heat.isEmpty()) instructions.add(2, net.minecraft.nbt.StringTag.valueOf(heat));
        for (var fit : target.drives().fits())
            instructions.add(1, net.minecraft.nbt.StringTag.valueOf(fit.guide(site.lot)));
        data.put("Steps", instructions);
        data.putInt("GroundY", site.lot.ground().getY());
        data.put("Cells", WaterMillPlan.survey(level, site.lot, target));
        if (target.family() == VillageBlueprint.PRESS_HOUSE && site.record.getInt("Stage") >= 2) {
            var bench = new CompoundTag();
            bench.putString("Title", "Clockmaker bench");
            bench.putBoolean("ReadOnly", true);
            bench.putString("Mill", data.getString("Mill"));
            bench.putInt("Height", site.lot.height());
            bench.putInt("Stage", site.record.getInt("Stage"));
            bench.putInt("GroundY", site.lot.ground().getY());
            bench.put("Cells", WaterMillPlan.survey(level, site.lot, WorkshopClockmaker.plan(), null));
            var steps = new net.minecraft.nbt.ListTag();
            for (var step : WorkshopClockmaker.steps()) steps.add(net.minecraft.nbt.StringTag.valueOf(step));
            bench.put("Steps", steps);
            String issue = WorkshopClockmaker.issue(level, site.lot);
            bench.putString("Status", issue.isEmpty()
                ? "Bench powered. See How to for the five assembly rounds." : "Optional bench · " + issue);
            data.put("Bench", bench);
        }
        boolean active = site.attempt != null;
        if (active) VillageProjects.select(VillageCommissions.ledger(player), KEY, site.ticket);
        data.putBoolean("Active", active);
        String status;
        if (complete) {
            String problem = WorkshopTrial.check(level, site.lot, target, false);
            status = problem.isEmpty() ? "Specialist active. Open How to for output, power and upkeep."
                : "Specialist paused. " + problem;
            data.putBoolean("Working", problem.isEmpty());
        } else if (active) {
            String problem = WorkshopCommission.check(player, site.lot, target, site.ticket);
            data.putBoolean("Ready", problem.isEmpty());
            status = !problem.isEmpty() ? problem : offer.stage == 5
                ? "Ready. Finish the refit to file these settings. Your tier stays the same."
                : "Ready. Choose Finish to record this tier. No sample batch needed.";
        } else {
            status = WorkshopGuidance.benefit(target.family(), target.stage(), target.branch())
                + " Start upgrade, build it or assign an Artisan, then Finish.";
        }
        data.putString("Status", status);
        if (player.connection != null && player.connection.getConnection().channel() != null)
            PacketDistributor.sendToPlayer(player, new Review(data));
        return data;
    }

    static boolean choose(ServerPlayer player, Choice choice) {
        var offer = OFFERS.remove(player);
        if (offer == null || !offer.token.equals(choice.token) || choice.action < -1 || choice.action > KEEP_DRIVE
                || !offer.dimension.equals(dimension(player)) || player.serverLevel().getGameTime() > offer.expires) return false;
        var site = resolve(player, offer.stone, offer.target.branch(), offer.door);
        if (site == null || site.record.getInt("Stage") != offer.stage || !site.id.equals(offer.building) || !Objects.equals(site.attempt, offer.attempt)
                || !site.target.equals(offer.target)) return false;
        var ledger = VillageCommissions.ledger(player);
        var level = player.serverLevel();
        var target = site.target;
        if (choice.action == FIT_PAIR) {
            if (!offer.offersFitting() || player.containerMenu != player.inventoryMenu) return false;
            // Use the original line as the jig. Extra rear machinery can remain under construction.
            String issue = WorkshopTrial.fittingIssue(level, site.lot, target.family());
            if (!issue.isEmpty()) {
                Copperline.say(player, "Check your automatic line. " + issue);
                return false;
            }
            if (!WorkshopFitting.pay(player)) return false;
            player.inventoryMenu.broadcastChanges();
            Copperline.say(player, "Fitted two Precision Funnels. The installed pair stays in service.");
            return true;
        }
        if (offer.stage == 5 && site.attempt == null) return false;
        if (choice.action == KEEP_DRIVE) {
            if (offer.keep == null || !offer.keep.equals(keep(level, site)) || player.containerMenu != player.inventoryMenu)
                return false;
            var remaining = target.drives().retaining(offer.keep);
            if (offer.stage == 5 && remaining.fits().isEmpty()) return cancel(player, site.ticket);
            remaining.save(site.ticket);
            return !visit(player, offer.stone, target.branch(), offer.door, false).isEmpty();
        }
        if (choice.action == ALTERNATE)
            return site.alternate() && !visit(player, offer.stone, site.other(), offer.door, false).isEmpty();
        if (choice.action == CANCEL) return site.attempt != null && cancel(player, site.ticket);
        if (choice.action == FINISH) {
            if (site.attempt == null) return false;
            String problem = WorkshopCommission.check(player, site.lot, target, site.ticket);
            if (!problem.isEmpty()) {
                Copperline.say(player, problem);
                return false;
            }
            WorkshopCommission.file(site.ticket, site.record);
            if (offer.stage != 5) {
                site.record.putString("Branch", target.branch());
                site.record.putInt("Stage", target.stage());
            }
            VillageCommissions.Villages.in(level).setDirty();
            if (target.originalMill()) MillTrial.disarm(site.mill(), site.attempt);
            else WorkshopTrial.clear(level, site.lot, target, site.ticket);
            VillageProjects.remove(ledger, site.ticket);
            BuildingPlaque.update(level, CompletedBuilding.find(level, site.id));
            Copperline.say(player, offer.stage == 5 ? "Drive refit complete. Your hall and its orders stay in place."
                : WorkshopGuidance.completion(target.family(), site.record));
            return true;
        }
        // Also rejects obsolete action 23 (Test). The tallest lot has 16 layers.
        if (choice.action >= site.lot.height()) return false;
        // The new building screen can only begin via Start. Layer selection resumes an existing guide.
        if (offer.door != null && site.attempt == null && choice.action != -1) return false;
        guide(player, site, target, choice.action);
        return true;
    }

    private static void guide(ServerPlayer player, Site site, WorkshopPlan target, int layer) {
        var ledger = VillageCommissions.ledger(player);
        var plan = site.attempt == null ? VillageProjects.start(ledger, KEY) : site.ticket;
        if (site.attempt == null) {
            plan.putUUID("BuildingId", site.id);
            plan.putUUID("Copy", UUID.randomUUID());
            plan.putString("Dimension", dimension(player));
            plan.putLong("Ground", site.lot.ground().asLong());
            plan.putString("Facing", site.lot.forward().getName());
            plan.putInt("LayoutVersion", site.lot.version());
            plan.putBoolean(KEY, true);
            plan.putString("Design", target.family().name());
            plan.putInt("Target", target.stage());
            plan.putString("Branch", target.branch());
            target.drives().save(plan);
            if (site.record.getInt("Stage") == 5) plan.putBoolean("Refit", true);
        }
        VillageProjects.select(ledger, KEY, plan);
        plan.putInt("Layer", layer);
        Copperline.say(player, target.plan().title() + " · Open Active guide on the plaque or Shift + right-click the original "
            + WorkshopGuidance.machine(target.family()) + " with your Omni-Tool.");
    }

    /** Missing blocks, denied access and other dimensions must never strand the owner's other projects. */
    static boolean cancel(ServerPlayer player) {
        var ledger = VillageCommissions.ledger(player);
        return cancel(player, ledger.getCompound(KEY));
    }

    static boolean cancel(ServerPlayer player, CompoundTag plan) {
        var ledger = VillageCommissions.ledger(player);
        if (VillageProjects.all(ledger).noneMatch(e -> e.upgrade() && e.data() == plan)) return false;
        var facing = Direction.byName(plan.getString("Facing"));
        var target = WorkshopPlan.read(plan);
        if (target != null && plan.hasUUID("Copy") && facing != null && facing.getAxis().isHorizontal()
                && dimension(player).equals(plan.getString("Dimension"))) {
            var lot = WorkshopLot.of(target.family(), Blueprints.ground(plan), facing, target.floorMill());
            var stone = WorkshopPlan.anchor(lot, target.family());
            if (target.originalMill()) {
                if (Blueprints.access(player, stone, true) && player.level().getBlockEntity(stone) instanceof MillstoneBlockEntity mill)
                    MillTrial.disarm(mill, plan.getUUID("Copy"));
            } else if (lot.accessible(player, true) != null)
                WorkshopTrial.clear(player.serverLevel(), lot, target, plan);
        }
        OFFERS.remove(player);
        WorkshopCommission.cancel(player, plan);
        VillageProjects.remove(ledger, plan);
        Copperline.say(player, "Workshop guide canceled. Your lot, blocks and goods stay put. Shift + right-click the original machine with your Omni-Tool to reopen.");
        return true;
    }
}
