package dev.mycraft.copperline.worldedit.common.selection;

import java.util.List;

import net.minecraft.core.BlockPos;

public final class SelectionState implements SelectionVolume {
    private SelectionMode mode = SelectionMode.CUBOID;
    private final CuboidSelection cuboid = new CuboidSelection();
    private final PolySelection poly = new PolySelection();
    private final ConvexSelection convex = new ConvexSelection();

    public SelectionMode getMode() {
        return mode;
    }

    public void setMode(SelectionMode mode) {
        if (mode != null) {
            this.mode = mode;
        }
    }

    public CuboidSelection getCuboid() {
        return cuboid;
    }

    public PolySelection getPoly() {
        return poly;
    }

    public ConvexSelection getConvex() {
        return convex;
    }

    public void clear() {
        cuboid.clear();
        poly.clear();
        convex.clear();
    }

    public void offsetActive(BlockPos delta) {
        if (delta == null) {
            return;
        }
        if (delta.getX() == 0 && delta.getY() == 0 && delta.getZ() == 0) {
            return;
        }

        switch (mode) {
            case CUBOID -> offsetCuboid(delta);
            case POLY -> offsetPoly(delta);
            case CONVEX -> offsetConvex(delta);
        }
    }

    @Override
    public boolean isComplete() {
        return activeSelection().isComplete();
    }

    @Override
    public BlockPos getMin() {
        return activeSelection().getMin();
    }

    @Override
    public BlockPos getMax() {
        return activeSelection().getMax();
    }

    @Override
    public boolean contains(BlockPos pos) {
        return activeSelection().contains(pos);
    }

    private SelectionVolume activeSelection() {
        return switch (mode) {
            case POLY -> poly;
            case CONVEX -> convex;
            case CUBOID -> cuboid;
        };
    }

    private void offsetCuboid(BlockPos delta) {
        if (cuboid.getPos1() != null) {
            cuboid.setPos1(cuboid.getPos1().offset(delta));
        }
        if (cuboid.getPos2() != null) {
            cuboid.setPos2(cuboid.getPos2().offset(delta));
        }
    }

    private void offsetPoly(BlockPos delta) {
        if (poly.getPointCount() == 0) {
            return;
        }
        List<BlockPos> points = poly.getPoints();
        List<BlockPos> shifted = new java.util.ArrayList<>(points.size());
        for (BlockPos pos : points) {
            shifted.add(pos.offset(delta));
        }
        poly.setPoints(shifted, poly.isClosed());
        if (poly.hasYBoundsOverride()) {
            poly.setYBounds(poly.getYMinOverride() + delta.getY(), poly.getYMaxOverride() + delta.getY());
        }
    }

    private void offsetConvex(BlockPos delta) {
        if (convex.getPointCount() == 0) {
            return;
        }
        List<BlockPos> points = convex.getPoints();
        List<BlockPos> shifted = new java.util.ArrayList<>(points.size());
        for (BlockPos pos : points) {
            shifted.add(pos.offset(delta));
        }
        convex.setPoints(shifted, convex.isClosed());
        if (convex.hasYBoundsOverride()) {
            convex.setYBounds(convex.getYMinOverride() + delta.getY(), convex.getYMaxOverride() + delta.getY());
        }
    }
}
