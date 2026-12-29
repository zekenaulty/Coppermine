package dev.zythis.coppermine;

import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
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
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Owner-operated retrofit. No paper to lose, second reservation, block placement, stock movement or payout. */
public final class MillUpgrade {
    static final String KEY = "MillUpgrade";
    private static final int CANCEL = 5, FINISH = 6;
    private record Offer(UUID token, UUID building, UUID attempt, BlockPos stone, String dimension, long expires) {}
    private static final Map<ServerPlayer, Offer> OFFERS = new WeakHashMap<>();
    private record Site(WorkshopLot lot, CompoundTag record, MillstoneBlockEntity mill, UUID id, UUID attempt) {}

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

    private static Site resolve(ServerPlayer player, BlockPos stone) {
        var level = player.serverLevel();
        if (!VillageCommissions.mayBuild(player) || !player.getMainHandItem().is(Items.BOOK)
                || !player.canInteractWithBlock(stone, 1) || !level.hasChunkAt(stone)
                || !Copperline.canUse(player, stone, InteractionHand.MAIN_HAND)
                || !(level.getBlockEntity(stone) instanceof MillstoneBlockEntity mill))
            return reject(player, "Use a book beside your own millstone in Survival.");
        var registry = VillageCommissions.Villages.in(level);
        var record = registry.millAt(stone);
        if (record.isEmpty()) return reject(player, "Finish a milling house inspection or personal blueprint here first.");
        if (!record.hasUUID("Builder") || !record.getUUID("Builder").equals(player.getUUID()))
            return reject(player, "Only the builder can upgrade this mill.");
        if (record.getInt("Stage") == 2 && record.getString("Branch").equals("water"))
            return reject(player, "Water mill · Stage II. This mill has already passed its trial.");
        if (level.dimensionType().ultraWarm()) return reject(player, "This drive needs a world where water stays.");
        var facing = Direction.byName(record.getString("Facing"));
        if (facing == null || !facing.getAxis().isHorizontal() || !record.contains("Ground", Tag.TAG_LONG)
                || !dimension(player).equals(record.getString("Dimension"))
                || record.getInt("Stage") != 1 || !record.getString("Branch").equals("manual")
                || record.getInt("LayoutVersion") != 1)
            return reject(player, "This plan needs an established first-stage hand mill.");
        var lot = WorkshopLot.of(VillageBlueprint.MILL_HOUSE, BlockPos.of(record.getLong("Ground")), facing);
        var box = lot.bounds();
        if (!stone.equals(lot.local(1, 2, 2)) || record.getLong("Entrance") != lot.local(WorkshopLot.ENTRY, 0, 0).asLong()
                || record.getLong("Min") != BlockPos.asLong(box.minX(), box.minY(), box.minZ())
                || record.getLong("Max") != BlockPos.asLong(box.maxX(), box.maxY(), box.maxZ()))
            return reject(player, "The mill no longer matches its registered lot.");
        var id = record.getUUID("BuildingId");
        var ledger = VillageCommissions.ledger(player);
        var plan = ledger.getCompound(KEY);
        if (plan.isEmpty()) {
            if (Blueprints.occupied(ledger) || ledger.contains(VillageBoard.PENDING))
                return reject(player, "Finish or set aside the other blueprint first.");
        } else if (!plan.hasUUID("BuildingId") || !id.equals(plan.getUUID("BuildingId")) || !plan.hasUUID("Copy")
                || !dimension(player).equals(plan.getString("Dimension")) || !lot.ground().equals(Blueprints.ground(plan))
                || !lot.forward().getName().equals(plan.getString("Facing")) || plan.getInt("LayoutVersion") != 1) {
            return reject(player, "Check your selected mill or use /coppermine village board recover to set its guide aside.");
        }
        var area = lot.accessible(player, false);
        if (area == null) return null;
        if (registry.overlapsOther(area, id, lot)) return reject(player, "Another completed site overlaps this mill's lot.");
        return new Site(lot, record, mill, id, plan.isEmpty() ? null : plan.getUUID("Copy"));
    }

    static CompoundTag open(ServerPlayer player, BlockPos stone) {
        OFFERS.remove(player);
        var site = resolve(player, stone);
        if (site == null) return new CompoundTag();
        var data = new CompoundTag();
        var offer = new Offer(UUID.randomUUID(), site.id, site.attempt, stone.immutable(), dimension(player),
            player.serverLevel().getGameTime() + 6000);
        OFFERS.put(player, offer);
        data.putUUID("Token", offer.token);
        data.putString("Mill", site.id.toString().substring(0, 8));
        data.putInt("GroundY", site.lot.ground().getY());
        data.put("Cells", WaterMillPlan.survey(player.serverLevel(), site.lot));
        boolean active = site.attempt != null;
        boolean proven = active && MillTrial.proven(site.mill, site.lot, site.attempt);
        data.putBoolean("Active", active);
        data.putBoolean("Proven", proven);
        data.putString("Status", proven ? "Fresh flour witnessed. Finish to record stage II."
            : active && !MillTrial.armed(site.mill, site.lot, site.attempt) ? "Mill changed. Cancel and start a fresh trial."
            : !active ? "Start a guide to count a new batch of wheat."
            : !WaterMillPlan.ready(player.serverLevel(), site.lot) ? "Build by hand. Check the marked spaces."
            : !MillTrial.powered(site.mill, site.lot) ? "Check flow, load and wheel-only power."
            : "Mill fresh wheat, then use the book again.");
        if (player.connection != null && player.connection.getConnection().channel() != null)
            PacketDistributor.sendToPlayer(player, new Review(data));
        return data;
    }

    static boolean choose(ServerPlayer player, Choice choice) {
        var offer = OFFERS.remove(player);
        if (offer == null || !offer.token.equals(choice.token) || choice.action < -1 || choice.action > FINISH
                || !offer.dimension.equals(dimension(player)) || player.serverLevel().getGameTime() > offer.expires) return false;
        var site = resolve(player, offer.stone);
        if (site == null || !site.id.equals(offer.building) || !Objects.equals(site.attempt, offer.attempt)) return false;
        var ledger = VillageCommissions.ledger(player);
        if (choice.action == CANCEL) return site.attempt != null && cancel(player);
        if (choice.action == FINISH) {
            if (site.attempt == null || !MillTrial.proven(site.mill, site.lot, site.attempt)) {
                Copperline.say(player, "Check the live drive and mill fresh wheat under water power before signing.");
                return false;
            }
            site.record.putString("Branch", "water");
            site.record.putInt("Stage", 2);
            site.record.putInt("LayoutVersion", 1);
            VillageCommissions.Villages.in(player.serverLevel()).setDirty();
            MillTrial.disarm(site.mill, site.attempt);
            ledger.remove(KEY);
            Copperline.say(player, "Stage II · Water mill. Your original millstone and lot stay in service.");
            return true;
        }
        var plan = Copperline.child(ledger, KEY);
        if (site.attempt == null) {
            plan.putUUID("BuildingId", site.id);
            plan.putUUID("Copy", UUID.randomUUID());
            plan.putString("Dimension", dimension(player));
            plan.putLong("Ground", site.lot.ground().asLong());
            plan.putString("Facing", site.lot.forward().getName());
            plan.putInt("LayoutVersion", 1);
            plan.putBoolean(KEY, true);
            plan.putString("Design", VillageBlueprint.MILL_HOUSE.name());
            MillTrial.arm(site.mill, site.lot, plan.getUUID("Copy"));
        }
        plan.putInt("Layer", choice.action);
        Copperline.say(player, "Water mill guide · Crouch-use a book on the millstone to check, change layers or finish.");
        return true;
    }

    /** A missing stone or inaccessible site must never strand the owner's other construction. */
    static boolean cancel(ServerPlayer player) {
        var ledger = VillageCommissions.ledger(player);
        if (!ledger.contains(KEY)) return false;
        var plan = ledger.getCompound(KEY);
        var facing = Direction.byName(plan.getString("Facing"));
        if (plan.hasUUID("Copy") && facing != null && facing.getAxis().isHorizontal()
                && dimension(player).equals(plan.getString("Dimension"))) {
            var stone = WorkshopLot.of(VillageBlueprint.MILL_HOUSE, Blueprints.ground(plan), facing).local(1, 2, 2);
            if (Blueprints.access(player, stone, true)
                    && player.level().getBlockEntity(stone) instanceof MillstoneBlockEntity mill)
                MillTrial.disarm(mill, plan.getUUID("Copy"));
        }
        OFFERS.remove(player);
        ledger.remove(KEY);
        Copperline.say(player, "Water mill guide canceled. Your lot, blocks and goods stay put. Reopen with a book.");
        return true;
    }
}
