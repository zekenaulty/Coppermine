package dev.mycraft.copperline.worldedit.common.selection;

import java.util.Objects;

import net.minecraft.core.BlockPos;

public final class CuboidSelection implements SelectionVolume {
    private BlockPos pos1;
    private BlockPos pos2;

    public void setPos1(BlockPos pos) {
        this.pos1 = Objects.requireNonNull(pos, "pos1").immutable();
    }

    public void setPos2(BlockPos pos) {
        this.pos2 = Objects.requireNonNull(pos, "pos2").immutable();
    }

    public BlockPos getPos1() {
        return pos1;
    }

    public BlockPos getPos2() {
        return pos2;
    }

    @Override
    public boolean isComplete() {
        return pos1 != null && pos2 != null;
    }

    public void clear() {
        pos1 = null;
        pos2 = null;
    }

    @Override
    public BlockPos getMin() {
        ensureComplete();
        return new BlockPos(
                Math.min(pos1.getX(), pos2.getX()),
                Math.min(pos1.getY(), pos2.getY()),
                Math.min(pos1.getZ(), pos2.getZ()));
    }

    @Override
    public BlockPos getMax() {
        ensureComplete();
        return new BlockPos(
                Math.max(pos1.getX(), pos2.getX()),
                Math.max(pos1.getY(), pos2.getY()),
                Math.max(pos1.getZ(), pos2.getZ()));
    }

    @Override
    public boolean contains(BlockPos pos) {
        if (!isComplete() || pos == null) {
            return false;
        }
        BlockPos min = getMin();
        BlockPos max = getMax();
        return pos.getX() >= min.getX() && pos.getX() <= max.getX()
                && pos.getY() >= min.getY() && pos.getY() <= max.getY()
                && pos.getZ() >= min.getZ() && pos.getZ() <= max.getZ();
    }

    public long getVolume() {
        BlockPos min = getMin();
        BlockPos max = getMax();
        long dx = (long) max.getX() - min.getX() + 1;
        long dy = (long) max.getY() - min.getY() + 1;
        long dz = (long) max.getZ() - min.getZ() + 1;
        return dx * dy * dz;
    }

    private void ensureComplete() {
        if (!isComplete()) {
            throw new IllegalStateException("Selection is incomplete.");
        }
    }
}
