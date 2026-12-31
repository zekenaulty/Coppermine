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
    public static final int FIT_PAIR = 24;
    private static final int CANCEL = 20, FINISH = 21, ALTERNATE = 22, TEST = 23;
    private record Offer(UUID token, UUID building, UUID attempt, BlockPos stone, String dimension, long expires, WorkshopPlan target, int stage) {}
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
        registrar.playToClient(Review.TYPE, Review.CODEC, (message, context) -> context.enqueueWork(
                () -> dev.zythis.coppermine.client.MillUpgradeScreen.open(message.data())))
            .playToServer(Choice.TYPE, Choice.CODEC, (message, context) -> context.enqueueWork(
                () -> { if (context.player() instanceof ServerPlayer player) choose(player, message); }));
    }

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

    private static Site resolve(ServerPlayer player, BlockPos stone, String selected) {
        var level = player.serverLevel();
        var held = player.getMainHandItem();
        if (!VillageCommissions.mayBuild(player) || !(held.is(Items.BOOK) || tool(held))
                || !player.canInteractWithBlock(stone, 1) || !level.hasChunkAt(stone)
                || !Copperline.canUse(player, stone, InteractionHand.MAIN_HAND) || !machine(level.getBlockState(stone))
                || level.getBlockEntity(stone) == null)
            return reject(player, "In Survival, stand beside your original machine with a working Omni-Tool in Smart mode or a plain book.");
        var registry = VillageCommissions.Villages.in(level);
        var record = registered(level, stone);
        if (record.isEmpty()) return reject(player, "Use the original machine of a finished job or personal workshop.");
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
        var box = lot.bounds();
        if (!stone.equals(WorkshopPlan.anchor(lot, family)) || record.getLong("Entrance") != lot.local(WorkshopLot.ENTRY, 0, 0).asLong()
                || record.getLong("Min") != BlockPos.asLong(box.minX(), box.minY(), box.minZ())
                || record.getLong("Max") != BlockPos.asLong(box.maxX(), box.maxY(), box.maxZ()))
            return reject(player, "The workshop no longer matches its registered lot.");
        var id = record.getUUID("BuildingId");
        var ledger = VillageCommissions.ledger(player);
        var ticket = ledger.getCompound(KEY);
        String path = switch (current) {
            case 1 -> "water";
            case 2 -> "automatic";
            case 3 -> family == VillageBlueprint.MILL_HOUSE && selected.equals("crusher") ? "crusher" : WorkshopPlan.specialty(family);
            default -> branch;
        };
        WorkshopPlan target = WorkshopPlan.of(family, Math.min(current + 1, 5), path, lot.floorMill());
        if (ticket.isEmpty()) {
            if (Blueprints.occupied(ledger) || ledger.contains(VillageBoard.PENDING))
                return reject(player, "Finish or set aside the other blueprint first.");
        } else {
            target = WorkshopPlan.read(ticket);
            if (!ticket.hasUUID("BuildingId") || !id.equals(ticket.getUUID("BuildingId")) || !ticket.hasUUID("Copy")
                    || !dimension(player).equals(ticket.getString("Dimension")) || !lot.ground().equals(Blueprints.ground(ticket))
                    || !lot.forward().getName().equals(ticket.getString("Facing")) || ticket.getInt("LayoutVersion") != lot.version()
                    || target == null || target.family() != family || target.stage() != current + 1
                    || current == 4 && !target.branch().equals(branch))
                return reject(player, "Return to the selected workshop or use /coppermine village board recover.");
        }
        var area = lot.accessible(player, false);
        if (area == null) return null;
        if (registry.overlapsOther(area, id, lot)) return reject(player, "Another site overlaps this workshop's lot.");
        return new Site(lot, record, level.getBlockEntity(stone), id, ticket.isEmpty() ? null : ticket.getUUID("Copy"), target, ticket);
    }

    static CompoundTag open(ServerPlayer player, BlockPos stone) { return open(player, stone, ""); }

    static CompoundTag open(ServerPlayer player, BlockPos stone, String branch) {
        OFFERS.remove(player);
        var site = resolve(player, stone, branch);
        if (site == null) return new CompoundTag();
        var level = player.serverLevel();
        var data = new CompoundTag();
        var target = site.target;
        var offer = new Offer(UUID.randomUUID(), site.id, site.attempt, stone.immutable(), dimension(player),
            level.getGameTime() + 6000, target, site.record.getInt("Stage"));
        boolean complete = offer.stage == 5;
        if (complete) data.putBoolean("ReadOnly", true);
        else data.putUUID("Token", offer.token);
        OFFERS.put(player, offer);
        if (offer.stage >= 3) {
            data.putUUID("Fitting", offer.token);
            data.putString("Parts", WorkshopFitting.BILL);
        }
        data.putString("Mill", site.id.toString().substring(0, 8));
        data.putString("Title", target.plan().title());
        data.putInt("Height", site.lot.height());
        data.putInt("Stage", target.stage());
        data.putBoolean("OriginalMill", target.originalMill());
        if (site.alternate()) data.putString("Alternative", WorkshopPlan.name(target.family(), 4, site.other()));
        data.put("Steps", complete ? WorkshopInstructions.maintenance(target) : WorkshopInstructions.steps(target));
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
            bench.putString("Status", WorkshopClockmaker.ready(level, site.lot)
                ? "Bench powered. See How to for the five assembly rounds."
                : "Optional side bench. Follow this plan by hand. Your tier and current guide stay put.");
            data.put("Bench", bench);
        }
        boolean active = site.attempt != null;
        data.putBoolean("Active", active);
        String status;
        if (complete) {
            String problem = WorkshopTrial.check(level, site.lot, target, false);
            status = problem.isEmpty() ? "Specialist active. Open How to for output, power and upkeep."
                : "Specialist paused. " + problem;
            data.putBoolean("Working", problem.isEmpty());
        } else if (target.originalMill()) {
            boolean proven = active && MillTrial.proven(site.mill(), site.lot, site.attempt);
            data.putBoolean("Proven", proven);
            data.putBoolean("Armed", active);
            status = proven ? "Fresh flour witnessed. Finish to record tier II."
                : active && !MillTrial.armed(site.mill(), site.lot, site.attempt) ? "Mill changed. Cancel and start a fresh trial."
                : !active ? "Start a guide to count a new batch of wheat."
                : !WaterMillPlan.ready(level, site.lot) ? "Build by hand. Check the marked spaces."
                : !MillTrial.powered(site.mill(), site.lot) ? "Check flow, load and wheel-only power."
                : "Mill fresh wheat, then reopen upgrades on the Millstone.";
        } else {
            boolean armed = active && site.ticket.hasUUID(WorkshopTrial.KEY);
            String problem = active ? WorkshopTrial.check(level, site.lot, target, !armed) : "";
            data.putBoolean("Armed", armed);
            data.putBoolean("CanTest", active && problem.isEmpty() && (!armed || WorkshopTrial.check(level, site.lot, target, true).isEmpty()));
            status = !active ? "Choose a guide. Build by hand, then return to test."
                : !problem.isEmpty() ? problem : WorkshopTrial.remaining(level, site.lot, target, site.ticket);
            if (status.isEmpty()) {
                data.putBoolean("Proven", true);
                status = "Production verified. Choose Finish to advance this workshop.";
            }
        }
        if (!active && !complete)
            status = WorkshopGuidance.benefit(target.family(), target.stage(), target.branch()) + " " + status;
        data.putString("Status", status);
        if (player.connection != null && player.connection.getConnection().channel() != null)
            PacketDistributor.sendToPlayer(player, new Review(data));
        return data;
    }

    static boolean choose(ServerPlayer player, Choice choice) {
        var offer = OFFERS.remove(player);
        if (offer == null || !offer.token.equals(choice.token) || choice.action < -1 || choice.action > FIT_PAIR
                || !offer.dimension.equals(dimension(player)) || player.serverLevel().getGameTime() > offer.expires) return false;
        var site = resolve(player, offer.stone, offer.target.branch());
        if (site == null || site.record.getInt("Stage") != offer.stage || !site.id.equals(offer.building) || !Objects.equals(site.attempt, offer.attempt)
                || site.target != offer.target) return false;
        var ledger = VillageCommissions.ledger(player);
        var level = player.serverLevel();
        var target = site.target;
        if (choice.action == FIT_PAIR) {
            if (offer.stage < 3 || player.containerMenu != player.inventoryMenu) return false;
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
        if (offer.stage == 5) return false;
        if (choice.action == ALTERNATE)
            return site.alternate() && !open(player, offer.stone, site.other()).isEmpty();
        if (choice.action == CANCEL) return site.attempt != null && cancel(player);
        if (choice.action == TEST) {
            if (site.attempt == null || target.originalMill()) return false;
            String issue = WorkshopTrial.check(level, site.lot, target, true);
            if (!issue.isEmpty()) { Copperline.say(player, issue); return false; }
            WorkshopTrial.arm(level, site.lot, target, site.ticket);
            Copperline.say(player, "Test started. Run a fresh batch, then reopen upgrades on the original machine.");
            return true;
        }
        if (choice.action == FINISH) {
            if (site.attempt == null) return false;
            boolean complete = target.originalMill() ? MillTrial.proven(site.mill(), site.lot, site.attempt)
                : WorkshopTrial.check(level, site.lot, target, false).isEmpty()
                    && WorkshopTrial.remaining(level, site.lot, target, site.ticket).isEmpty();
            if (!complete) {
                Copperline.say(player, "Check the installation and fresh production in the upgrade guide.");
                return false;
            }
            site.record.putString("Branch", target.branch());
            site.record.putInt("Stage", target.stage());
            VillageCommissions.Villages.in(level).setDirty();
            if (target.originalMill()) MillTrial.disarm(site.mill(), site.attempt);
            else WorkshopTrial.clear(level, site.lot, target, site.ticket);
            ledger.remove(KEY);
            Copperline.say(player, WorkshopGuidance.completion(target.family(), site.record));
            return true;
        }
        if (choice.action >= site.lot.height()) return false;
        var plan = Copperline.child(ledger, KEY);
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
            if (target.originalMill()) MillTrial.arm(site.mill(), site.lot, plan.getUUID("Copy"));
        }
        plan.putInt("Layer", choice.action);
        Copperline.say(player, target.plan().title() + " · Shift + right-click the original "
            + WorkshopGuidance.machine(target.family()) + " with your Omni-Tool to check progress or change layers.");
        return true;
    }

    /** Missing blocks, denied access and other dimensions must never strand the owner's other projects. */
    static boolean cancel(ServerPlayer player) {
        var ledger = VillageCommissions.ledger(player);
        if (!ledger.contains(KEY)) return false;
        var plan = ledger.getCompound(KEY);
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
        ledger.remove(KEY);
        Copperline.say(player, "Workshop guide canceled. Your lot, blocks and goods stay put. Shift + right-click the original machine with your Omni-Tool to reopen.");
        return true;
    }
}
