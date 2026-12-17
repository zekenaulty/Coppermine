package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/** A block that drives the sixteen conduit colors directly, so one conduit face can carry several channels. */
public interface ChannelSource {
    /** The level this block gives {@code channel}, 0 to 15. */
    int channelSignal(BlockGetter level, BlockPos pos, BlockState state, int channel);
}
