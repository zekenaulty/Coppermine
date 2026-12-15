package dev.mycraft.copperline.worldedit.common.selection;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;

public final class PolySelection implements SelectionVolume {
    private final List<BlockPos> points = new ArrayList<>();
    private boolean closed;
    private Integer yMinOverride;
    private Integer yMaxOverride;

    public void addPoint(BlockPos pos) {
        if (pos == null) {
            return;
        }
        points.add(pos.immutable());
        closed = false;
    }

    public BlockPos removeLastPoint() {
        if (points.isEmpty()) {
            return null;
        }
        BlockPos removed = points.remove(points.size() - 1);
        if (points.size() < 3) {
            closed = false;
        }
        return removed;
    }

    public boolean close() {
        if (points.size() < 3) {
            return false;
        }
        closed = true;
        return true;
    }

    public void clear() {
        points.clear();
        closed = false;
        yMinOverride = null;
        yMaxOverride = null;
    }

    public List<BlockPos> getPoints() {
        return List.copyOf(points);
    }

    public int getPointCount() {
        return points.size();
    }

    public boolean isClosed() {
        return closed;
    }

    public void setClosed(boolean closed) {
        this.closed = closed;
        if (points.size() < 3) {
            this.closed = false;
        }
    }

    public void setPoints(List<BlockPos> points, boolean closed) {
        this.points.clear();
        if (points != null) {
            for (BlockPos pos : points) {
                if (pos != null) {
                    this.points.add(pos.immutable());
                }
            }
        }
        setClosed(closed);
    }

    public void setYBounds(int minY, int maxY) {
        yMinOverride = Math.min(minY, maxY);
        yMaxOverride = Math.max(minY, maxY);
    }

    public void clearYBounds() {
        yMinOverride = null;
        yMaxOverride = null;
    }

    public boolean hasYBoundsOverride() {
        return yMinOverride != null && yMaxOverride != null;
    }

    public int getYMinOverride() {
        return yMinOverride != null ? yMinOverride : 0;
    }

    public int getYMaxOverride() {
        return yMaxOverride != null ? yMaxOverride : 0;
    }

    @Override
    public boolean isComplete() {
        return closed && points.size() >= 3;
    }

    @Override
    public BlockPos getMin() {
        ensureComplete();
        int minX = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int minY = resolveMinY();

        for (BlockPos pos : points) {
            minX = Math.min(minX, pos.getX());
            minZ = Math.min(minZ, pos.getZ());
        }

        return new BlockPos(minX, minY, minZ);
    }

    @Override
    public BlockPos getMax() {
        ensureComplete();
        int maxX = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;
        int maxY = resolveMaxY();

        for (BlockPos pos : points) {
            maxX = Math.max(maxX, pos.getX());
            maxZ = Math.max(maxZ, pos.getZ());
        }

        return new BlockPos(maxX, maxY, maxZ);
    }

    @Override
    public boolean contains(BlockPos pos) {
        if (pos == null || !isComplete()) {
            return false;
        }

        int yMin = resolveMinY();
        int yMax = resolveMaxY();
        if (pos.getY() < yMin || pos.getY() > yMax) {
            return false;
        }

        int x = pos.getX();
        int z = pos.getZ();
        if (x < minX() || x > maxX() || z < minZ() || z > maxZ()) {
            return false;
        }

        return pointInPolygon(x, z);
    }

    private int resolveMinY() {
        if (yMinOverride != null) {
            return yMinOverride;
        }
        int minY = Integer.MAX_VALUE;
        for (BlockPos pos : points) {
            minY = Math.min(minY, pos.getY());
        }
        return minY == Integer.MAX_VALUE ? 0 : minY;
    }

    private int resolveMaxY() {
        if (yMaxOverride != null) {
            return yMaxOverride;
        }
        int maxY = Integer.MIN_VALUE;
        for (BlockPos pos : points) {
            maxY = Math.max(maxY, pos.getY());
        }
        return maxY == Integer.MIN_VALUE ? 0 : maxY;
    }

    private int minX() {
        int minX = Integer.MAX_VALUE;
        for (BlockPos pos : points) {
            minX = Math.min(minX, pos.getX());
        }
        return minX == Integer.MAX_VALUE ? 0 : minX;
    }

    private int maxX() {
        int maxX = Integer.MIN_VALUE;
        for (BlockPos pos : points) {
            maxX = Math.max(maxX, pos.getX());
        }
        return maxX == Integer.MIN_VALUE ? 0 : maxX;
    }

    private int minZ() {
        int minZ = Integer.MAX_VALUE;
        for (BlockPos pos : points) {
            minZ = Math.min(minZ, pos.getZ());
        }
        return minZ == Integer.MAX_VALUE ? 0 : minZ;
    }

    private int maxZ() {
        int maxZ = Integer.MIN_VALUE;
        for (BlockPos pos : points) {
            maxZ = Math.max(maxZ, pos.getZ());
        }
        return maxZ == Integer.MIN_VALUE ? 0 : maxZ;
    }

    private boolean pointInPolygon(int x, int z) {
        boolean inside = false;
        int size = points.size();
        for (int i = 0, j = size - 1; i < size; j = i++) {
            BlockPos a = points.get(j);
            BlockPos b = points.get(i);
            int ax = a.getX();
            int az = a.getZ();
            int bx = b.getX();
            int bz = b.getZ();

            if (pointOnSegment(x, z, ax, az, bx, bz)) {
                return true;
            }

            boolean intersects = ((az > z) != (bz > z))
                    && (x < (double) (bx - ax) * (z - az) / (double) (bz - az) + ax);
            if (intersects) {
                inside = !inside;
            }
        }
        return inside;
    }

    private boolean pointOnSegment(int x, int z, int x1, int z1, int x2, int z2) {
        long cross = (long) (x - x1) * (z2 - z1) - (long) (z - z1) * (x2 - x1);
        if (cross != 0) {
            return false;
        }
        int minX = Math.min(x1, x2);
        int maxX = Math.max(x1, x2);
        int minZ = Math.min(z1, z2);
        int maxZ = Math.max(z1, z2);
        return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
    }

    private void ensureComplete() {
        if (!isComplete()) {
            throw new IllegalStateException("Selection is incomplete.");
        }
    }
}
