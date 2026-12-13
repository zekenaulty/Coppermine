package dev.mycraft.copperline.worldedit.common.selection;

import net.minecraft.core.BlockPos;

public interface SelectionVolume {
    boolean isComplete();

    BlockPos getMin();

    BlockPos getMax();

    boolean contains(BlockPos pos);
}
