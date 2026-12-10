package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/** Implemented by blocks that participate in or attach to a Copperline Conduit domain. */
public interface ConduitConnectable {
    boolean canConnectConduit(BlockGetter level, BlockPos pos, BlockState state, Direction side, ConduitDomain domain);
}
