package dev.zythis.coppermine;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;

/**
 * One private room threshold, one server thread, no registration. The authority, never the
 * visitor, supplies the current exterior. Save the right and any unfinished crossing in the
 * same player image as dimension and position. No item, original door or room tick is needed.
 */
final class FoldRoomExit {
    private static final String KEY = "CopperminePilotExit";
    enum Result { DENIED, BLOCKED, RETRY, ARRIVED, ALREADY_ARRIVED, HOLD }

    interface Directory {
        // Resolve for this traveler on this request. Never use a cached team or old door.
        Optional<BlockPos> home(ServerPlayer player);
        boolean allowed(ServerPlayer player, BlockPos destination, boolean publicSpawn);

        // getSharedSpawnPos may synchronously query distant terrain for an out-of-border spawn.
        default BlockPos spawn(ServerPlayer player) {
            return player.server.overworld().getLevelData().getSpawnPos();
        }

        default boolean connected(ServerPlayer player) {
            return player.server.getPlayerList().getPlayer(player.getUUID()) == player
                    && player.connection != null && player.connection.isAcceptingMessages();
        }
    }

    private final UUID room; // Unique for this save and room, unchanged by exterior relocation.
    private final GlobalPos threshold;
    private final Directory directory;
    private boolean busy;

    FoldRoomExit(UUID room, GlobalPos threshold, Directory directory) {
        this.room = room;
        this.threshold = GlobalPos.of(threshold.dimension(), threshold.pos().immutable());
        this.directory = directory;
    }

    private boolean present(ServerPlayer p) {
        return p.server.isSameThread() && directory.connected(p) && p.isAlive() && !p.isRemoved()
                && p.serverLevel().getEntity(p.getUUID()) == p;
    }

    private boolean inside(ServerPlayer p) {
        return p.level().dimension() == threshold.dimension() && p.blockPosition().equals(threshold.pos());
    }

    private CompoundTag receipt(ServerPlayer p, UUID visit) {
        var tag = new CompoundTag();
        tag.putInt("Version", 1);
        tag.putUUID("Traveler", p.getUUID());
        tag.putUUID("Room", room);
        tag.putString("Dimension", threshold.dimension().location().toString());
        tag.putLong("Threshold", threshold.pos().asLong());
        tag.putUUID("Visit", visit);
        return tag;
    }

    /** Only trusted admission code may call this, before sending the traveler inside. */
    Optional<UUID> prepare(ServerPlayer p) {
        if (!present(p) || busy || inside(p) || p.getPersistentData().contains(KEY)) return Optional.empty();
        UUID visit = UUID.randomUUID();
        p.getPersistentData().put(KEY, receipt(p, visit));
        return Optional.of(visit);
    }

    // Deliberately narrow: only a dry, level 3x3 pad with clear headroom for an ordinary
    // standing traveler. Read resident chunks directly, including across a seam. No heightmap,
    // block callbacks, ticket, terrain search, repair or destination generation.
    static boolean safe(ServerPlayer p, BlockPos feet) {
        var world = p.server.overworld();
        if (!world.isInWorldBounds(feet) || world.isOutsideBuildHeight(feet.below())
                || world.isOutsideBuildHeight(feet.above(2))) return false;
        var box = p.getDimensions(Pose.STANDING).makeBoundingBox(Vec3.atBottomCenterOf(feet));
        if (box.getXsize() > 1 || box.getZsize() > 1 || box.getYsize() > 2) return false;
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            var at = feet.offset(x, 0, z);
            if (!world.isInWorldBounds(at) || !world.getWorldBorder().isWithinBounds(at)) return false;
            var chunk = world.getChunkSource().getChunkNow(at.getX() >> 4, at.getZ() >> 4);
            if (chunk == null || !world.areEntitiesLoaded(ChunkPos.asLong(at))
                    || !world.isPositionEntityTicking(at)) return false;
            var floor = chunk.getBlockState(at.below());
            if (!(floor.is(Blocks.STONE) || floor.is(Blocks.STONE_BRICKS) || floor.is(Blocks.POLISHED_ANDESITE)))
                return false;
            for (int y = 0; y <= 2; y++) if (!chunk.getBlockState(at.above(y)).isAir()) return false;
        }
        return world.getEntities(p, box, e -> e.isAlive() && !e.isSpectator()).isEmpty();
    }

    private boolean usable(ServerPlayer p, BlockPos at, boolean spawn) {
        return !(threshold.dimension() == p.server.overworld().dimension() && at.equals(threshold.pos()))
                && safe(p, at) && directory.allowed(p, at, spawn);
    }

    private BlockPos destination(ServerPlayer p) {
        var home = directory.home(p).map(BlockPos::immutable);
        if (home.isPresent() && usable(p, home.get(), false)) return home.get();
        var spawn = directory.spawn(p).immutable();
        return usable(p, spawn, true) ? spawn : null;
    }

    private boolean ready(ServerPlayer p) {
        return present(p) && inside(p) && !p.isSpectator() && !p.isPassenger() && !p.isVehicle()
                && !p.isSleeping() && p.containerMenu == p.inventoryMenu && p.inventoryMenu.getCarried().isEmpty();
    }

    Result leave(ServerPlayer p, UUID visit) {
        if (busy || !present(p)) return Result.DENIED;
        busy = true;
        try {
            var data = p.getPersistentData();
            var tag = data.getCompound(KEY);
            if (!tag.hasUUID("Visit") || !tag.getUUID("Visit").equals(visit)) return Result.DENIED;
            var expected = receipt(p, visit);
            if (tag.contains("Target", Tag.TAG_LONG)) {
                expected.putLong("Target", tag.getLong("Target"));
                if (!expected.equals(tag)) return Result.HOLD;
                return reconcile(p, tag, BlockPos.of(tag.getLong("Target")), false);
            }
            if (!expected.equals(tag) || !ready(p)) return Result.DENIED;
            var target = destination(p);
            if (target == null || !target.equals(destination(p))) return Result.BLOCKED;
            ServerLevel outside = p.server.overworld();
            if (!ready(p) || !expected.equals(data.get(KEY))) return Result.DENIED;
            if (!safe(p, target)) return Result.BLOCKED;
            if (outside != p.serverLevel() && outside.getEntity(p.getUUID()) != null) return Result.HOLD;

            // Record intent before any travel callback. Never turn an ambiguous transfer
            // into a second movement, even on a nested request or a lost acknowledgement.
            expected.putLong("Target", target.asLong());
            data.put(KEY, expected.copy());
            p.changeDimension(new DimensionTransition(outside, Vec3.atBottomCenterOf(target), Vec3.ZERO,
                    p.getYRot(), p.getXRot(), entity -> entity.setOnGround(false)));
            return reconcile(p, expected, target, true);
        } finally {
            busy = false;
        }
    }

    private Result reconcile(ServerPlayer p, CompoundTag tag, BlockPos target, boolean attempted) {
        var data = p.getPersistentData();
        var outside = p.server.overworld();
        var source = p.server.getLevel(threshold.dimension());
        if (!present(p) || source == null || !tag.equals(data.get(KEY))) return Result.HOLD;
        if (p.serverLevel() == outside && p.position().equals(Vec3.atBottomCenterOf(target))
                && (source == outside || source.getEntity(p.getUUID()) == null)) {
            p.setDeltaMovement(Vec3.ZERO);
            p.fallDistance = 0;
            data.remove(KEY);
            return attempted ? Result.ARRIVED : Result.ALREADY_ARRIVED;
        }
        if (inside(p) && (source == outside || outside.getEntity(p.getUUID()) == null)) {
            data.getCompound(KEY).remove("Target");
            return Result.RETRY;
        }
        return Result.HOLD;
    }
}
