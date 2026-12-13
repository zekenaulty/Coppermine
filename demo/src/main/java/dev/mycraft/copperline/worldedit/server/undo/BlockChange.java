package dev.mycraft.copperline.worldedit.server.undo;

import java.util.Objects;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

/** One written position. Block-entity data is kept without its world coordinates so undo restores contents. */
public record BlockChange(BlockPos pos, BlockState beforeState, BlockState afterState,
                          @Nullable CompoundTag beforeData, @Nullable CompoundTag afterData) {
    public BlockChange {
        Objects.requireNonNull(pos, "pos");
        Objects.requireNonNull(beforeState, "beforeState");
        Objects.requireNonNull(afterState, "afterState");
    }

    public BlockChange(BlockPos pos, BlockState beforeState, BlockState afterState) {
        this(pos, beforeState, afterState, null, null);
    }
}
