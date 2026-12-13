package dev.mycraft.copperline.worldedit.server.clipboard;

import java.util.Objects;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

/** A clipboard cell; {@code data} is block-entity data without coordinates (chests, signs, jigsaws). */
public record ClipboardBlock(BlockPos offset, BlockState state, @Nullable CompoundTag data) {
    public ClipboardBlock {
        Objects.requireNonNull(offset, "offset");
        Objects.requireNonNull(state, "state");
    }

    public ClipboardBlock(BlockPos offset, BlockState state) {
        this(offset, state, null);
    }

    public ClipboardBlock moved(BlockPos newOffset, BlockState newState) {
        return new ClipboardBlock(newOffset, newState, data);
    }
}
