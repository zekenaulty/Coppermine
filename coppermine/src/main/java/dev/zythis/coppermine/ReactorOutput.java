package dev.zythis.coppermine;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.ticks.TickPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkTicketLevelUpdatedEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/** A ticking receiver can shut down a reactor in the last accessible column. */
@EventBusSubscriber(modid = "coppermine")
public final class ReactorOutput {
    private ReactorOutput() {}

    static boolean ready(ServerLevel level, BlockPos pos, int radius) {
        var source = level.getChunkSource();
        for (int x = (pos.getX() - radius) >> 4; x <= (pos.getX() + radius) >> 4; x++) {
            for (int z = (pos.getZ() - radius) >> 4; z <= (pos.getZ() + radius) >> 4; z++) {
                if (!source.hasChunk(x, z) || source.getChunkNow(x, z) == null) return false;
            }
        }
        return true;
    }

    static int notify(ServerLevel level, BlockPos pos, Block block, int delay) {
        // Even a comparator two blocks out and facing away can probe another two blocks.
        if (ready(level, pos, 4)) {
            level.updateNeighbourForOutputSignal(pos, block);
            return 0;
        }
        int missed = 0;
        for (Direction side : Direction.values()) {
            if (!notifySide(level, pos, block, side, delay, false) && side.getAxis().isHorizontal()) {
                missed |= 1 << side.get2DDataValue();
            }
        }
        return missed;
    }

    // NeoForge 21.1.268 checks only the near block in Level.updateNeighbourForOutputSignal.
    static boolean notifySide(ServerLevel level, BlockPos pos, Block block, Direction side, int delay, boolean retry) {
        BlockPos near = pos.relative(side);
        if (!ready(level, near, 0)) return false;
        BlockState state = level.getBlockState(near);
        // A conductor in the reactor's own chunk already got the direct callback.
        if ((!retry || ChunkPos.asLong(near) != ChunkPos.asLong(pos))
                && !comparator(level, near, state, side, delay, retry)) state.onNeighborChange(level, near, pos);
        if (!state.isRedstoneConductor(level, near)) return true;
        BlockPos far = near.relative(side);
        if (!ready(level, far, 0)) return false;
        BlockState listener = level.getBlockState(far);
        if (listener.getWeakChanges(level, far) && !comparator(level, far, listener, side, delay, retry)) {
            level.neighborChanged(listener, far, block, pos, false);
        }
        return true;
    }

    // Native checks sample power around the input even before the analog override. Where
    // that walk is unsafe, or an old change is due, leave calculation to the reader's tick.
    private static boolean comparator(ServerLevel level, BlockPos at, BlockState state, Direction side,
                                      int delay, boolean retry) {
        if (!state.is(Blocks.COMPARATOR) || (!retry && ready(level, at, 2))) return false;
        if (delay >= 0 && state.getValue(BlockStateProperties.HORIZONTAL_FACING) == side.getOpposite()) {
            var comparator = (ComparatorBlock) state.getBlock();
            boolean priority = ready(level, at.relative(side), 0) && comparator.shouldPrioritize(level, at, state);
            level.scheduleTick(at, comparator, delay, priority ? TickPriority.HIGH : TickPriority.NORMAL);
        }
        return true;
    }

    // Only the controller saves a reminder. Index its position by the reader's column so
    // cold sites cost no tick work and a reader can return before the controller ticks.
    private static final Map<ServerLevel, ReactorOutput> LEVELS = new IdentityHashMap<>();
    private final Map<Long, LinkedHashSet<BlockPos>> waiting = new HashMap<>();
    private final LinkedHashSet<Long> active = new LinkedHashSet<>();

    static void track(ServerLevel level, BlockPos pos, int before, int after) {
        if (before == after) return;
        var index = LEVELS.computeIfAbsent(level, ignored -> new ReactorOutput());
        for (Direction side : Direction.Plane.HORIZONTAL) {
            int bit = 1 << side.get2DDataValue();
            if (((before ^ after) & bit) == 0) continue;
            long target = ChunkPos.asLong(pos.relative(side, 2));
            if ((after & bit) != 0) {
                index.waiting.computeIfAbsent(target, ignored -> new LinkedHashSet<>()).add(pos.immutable());
                var holder = level.getChunkSource().chunkMap.getVisibleChunkIfPresent(target);
                if (holder != null && ChunkLevel.isBlockTicking(holder.getTicketLevel())) index.active.add(target);
            } else {
                var positions = index.waiting.get(target);
                if (positions != null && positions.remove(pos) && positions.isEmpty()) index.forget(target);
            }
        }
    }

    private void forget(long target) {
        active.remove(target);
        waiting.remove(target);
    }

    // Ticket updates precede readiness. Never inspect a block or request a chunk here.
    @SubscribeEvent static void changed(ChunkTicketLevelUpdatedEvent event) {
        var index = LEVELS.get(event.getLevel());
        long target = event.getChunkPos();
        if (index == null || !index.waiting.containsKey(target)) return;
        if (ChunkLevel.isBlockTicking(event.getNewTicketLevel())) index.active.add(target);
        else index.active.remove(target);
    }

    @SubscribeEvent static void before(LevelTickEvent.Pre event) {
        if (event.getLevel() instanceof ServerLevel level && level.tickRateManager().runsNormally()) {
            var index = LEVELS.get(level);
            if (index != null) index.process(level);
        }
    }

    private void process(ServerLevel level) {
        int budget = 256;
        for (int left = active.size(); left > 0 && !active.isEmpty() && budget > 0; left--) {
            long target = active.removeFirst();
            var positions = waiting.get(target);
            budget--;
            if (level.getChunkSource().isPositionTicking(target)) {
                while (!positions.isEmpty() && budget > 0) {
                    var pos = positions.removeFirst();
                    budget--;
                    if (!ready(level, pos, 0)) {
                        positions.add(pos);
                        break;
                    }
                    if (level.getBlockEntity(pos) instanceof CompactReactorEntity reactor) {
                        for (Direction side : Direction.Plane.HORIZONTAL) {
                            if (ChunkPos.asLong(pos.relative(side, 2)) == target) reactor.refreshOutput(level, side);
                        }
                    }
                }
            }
            if (positions.isEmpty()) forget(target);
            else active.add(target);
        }
    }

    @SubscribeEvent static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) LEVELS.remove(level);
    }

    @SubscribeEvent static void stopped(ServerStoppedEvent event) { LEVELS.clear(); }
}
