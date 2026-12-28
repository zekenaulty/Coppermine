package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** A receiver in a ticking chunk can shut down a reactor in the last accessible column. */
final class ReactorOutput {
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

    static int notify(ServerLevel level, BlockPos pos, Block block) {
        if (ready(level, pos, 3)) {
            level.updateNeighbourForOutputSignal(pos, block);
            return 0;
        }
        int missed = 0;
        for (Direction side : Direction.values()) {
            if (!notifySide(level, pos, block, side) && side.getAxis().isHorizontal()) {
                missed |= 1 << side.get2DDataValue();
            }
        }
        return missed;
    }

    // Recheck the current signal on just the missed sides. Never save a signal or replay a shape.
    static int refresh(ServerLevel level, BlockPos pos, Block block, int missed) {
        for (Direction side : Direction.Plane.HORIZONTAL) {
            int bit = 1 << side.get2DDataValue();
            if ((missed & bit) != 0 && ready(level, pos.relative(side, 2), 0)
                    && notifySide(level, pos, block, side)) missed &= ~bit;
        }
        return missed;
    }

    // NeoForge 21.1.268 checks only the near block in Level.updateNeighbourForOutputSignal.
    private static boolean notifySide(ServerLevel level, BlockPos pos, Block block, Direction side) {
        BlockPos near = pos.relative(side);
        if (!ready(level, near, 0)) return false;
        BlockState state = level.getBlockState(near);
        if (!deferComparator(level, near, state, side)) state.onNeighborChange(level, near, pos);
        if (!state.isRedstoneConductor(level, near)) return true;
        BlockPos far = near.relative(side);
        if (!ready(level, far, 0)) return false;
        BlockState listener = level.getBlockState(far);
        if (listener.getWeakChanges(level, far) && !deferComparator(level, far, listener, side)) {
            level.neighborChanged(listener, far, block, pos, false);
        }
        return true;
    }

    // A comparator samples power around its input even before checking the analog override.
    // In the border column let its own tick do this when its neighbors are accessible.
    private static boolean deferComparator(ServerLevel level, BlockPos at, BlockState state, Direction side) {
        if (!state.is(Blocks.COMPARATOR) || ready(level, at, 2)) return false;
        if (state.getValue(BlockStateProperties.HORIZONTAL_FACING) == side.getOpposite()) {
            level.scheduleTick(at, Blocks.COMPARATOR, 2);
        }
        return true;
    }
}
