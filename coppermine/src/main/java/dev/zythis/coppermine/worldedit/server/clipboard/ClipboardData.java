package dev.zythis.coppermine.worldedit.server.clipboard;

import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;

import net.minecraft.core.BlockPos;

public final class ClipboardData {
    private final BlockPos origin;
    private final BlockPos maxOffset;
    private final List<ClipboardBlock> blocks;
    private BlockPos pivotOffset;

    public ClipboardData(BlockPos origin, BlockPos maxOffset, List<ClipboardBlock> blocks, BlockPos pivotOffset) {
        this.origin = Objects.requireNonNull(origin, "origin").immutable();
        this.maxOffset = Objects.requireNonNull(maxOffset, "maxOffset").immutable();
        this.blocks = List.copyOf(Objects.requireNonNull(blocks, "blocks"));
        this.pivotOffset = Objects.requireNonNull(pivotOffset, "pivotOffset").immutable();
    }

    public BlockPos getOrigin() {
        return origin;
    }

    public BlockPos getMaxOffset() {
        return maxOffset;
    }

    public List<ClipboardBlock> getBlocks() {
        return blocks;
    }

    public int getBlockCount() {
        return blocks.size();
    }

    public BlockPos getPivotOffset() {
        return pivotOffset;
    }

    /**
     * The same box and pivot with only the cells {@code keep} accepts. A paste leaves the world as it is where a
     * cell was dropped.
     */
    public ClipboardData keeping(Predicate<ClipboardBlock> keep) {
        return new ClipboardData(origin, maxOffset, blocks.stream().filter(keep).toList(), pivotOffset);
    }

    public void setPivotOffset(BlockPos pivotOffset) {
        this.pivotOffset = Objects.requireNonNull(pivotOffset, "pivotOffset").immutable();
    }
}
