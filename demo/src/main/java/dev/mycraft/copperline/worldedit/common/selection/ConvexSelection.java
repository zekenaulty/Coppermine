package dev.mycraft.copperline.worldedit.common.selection;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.BlockPos;

public final class ConvexSelection implements SelectionVolume {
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
        if (computeHull(points).size() < 3) {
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

    public List<BlockPos> getHullPoints() {
        return computeHull(points);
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
        return closed && points.size() >= 3 && computeHull(points).size() >= 3;
    }

    @Override
    public BlockPos getMin() {
        ensureComplete();
        List<BlockPos> hull = computeHull(points);
        int minX = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int minY = resolveMinY();

        for (BlockPos pos : hull) {
            minX = Math.min(minX, pos.getX());
            minZ = Math.min(minZ, pos.getZ());
        }

        return new BlockPos(minX, minY, minZ);
    }

    @Override
    public BlockPos getMax() {
        ensureComplete();
        List<BlockPos> hull = computeHull(points);
        int maxX = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;
        int maxY = resolveMaxY();

        for (BlockPos pos : hull) {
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

        List<BlockPos> hull = computeHull(points);
        if (hull.size() < 3) {
            return false;
        }

        int x = pos.getX();
        int z = pos.getZ();
        if (x < minX(hull) || x > maxX(hull) || z < minZ(hull) || z > maxZ(hull)) {
            return false;
        }

        return pointInPolygon(hull, x, z);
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

    private static List<BlockPos> computeHull(List<BlockPos> points) {
        if (points.size() < 3) {
            return List.copyOf(points);
        }

        Map<Long, BlockPos> unique = new LinkedHashMap<>();
        for (BlockPos pos : points) {
            long key = (((long) pos.getX()) << 32) ^ (pos.getZ() & 0xffffffffL);
            unique.putIfAbsent(key, pos);
        }

        List<BlockPos> sorted = new ArrayList<>(unique.values());
        if (sorted.size() < 3) {
            return List.copyOf(sorted);
        }

        sorted.sort((a, b) -> {
            int cmp = Integer.compare(a.getX(), b.getX());
            return cmp != 0 ? cmp : Integer.compare(a.getZ(), b.getZ());
        });

        List<BlockPos> lower = new ArrayList<>();
        for (BlockPos p : sorted) {
            while (lower.size() >= 2
                    && cross(lower.get(lower.size() - 2), lower.get(lower.size() - 1), p) <= 0) {
                lower.remove(lower.size() - 1);
            }
            lower.add(p);
        }

        List<BlockPos> upper = new ArrayList<>();
        for (int i = sorted.size() - 1; i >= 0; i--) {
            BlockPos p = sorted.get(i);
            while (upper.size() >= 2
                    && cross(upper.get(upper.size() - 2), upper.get(upper.size() - 1), p) <= 0) {
                upper.remove(upper.size() - 1);
            }
            upper.add(p);
        }

        lower.remove(lower.size() - 1);
        upper.remove(upper.size() - 1);
        List<BlockPos> hull = new ArrayList<>(lower);
        hull.addAll(upper);
        return hull;
    }

    private static long cross(BlockPos o, BlockPos a, BlockPos b) {
        long ax = a.getX() - o.getX();
        long az = a.getZ() - o.getZ();
        long bx = b.getX() - o.getX();
        long bz = b.getZ() - o.getZ();
        return ax * bz - az * bx;
    }

    private static int minX(List<BlockPos> points) {
        int minX = Integer.MAX_VALUE;
        for (BlockPos pos : points) {
            minX = Math.min(minX, pos.getX());
        }
        return minX == Integer.MAX_VALUE ? 0 : minX;
    }

    private static int maxX(List<BlockPos> points) {
        int maxX = Integer.MIN_VALUE;
        for (BlockPos pos : points) {
            maxX = Math.max(maxX, pos.getX());
        }
        return maxX == Integer.MIN_VALUE ? 0 : maxX;
    }

    private static int minZ(List<BlockPos> points) {
        int minZ = Integer.MAX_VALUE;
        for (BlockPos pos : points) {
            minZ = Math.min(minZ, pos.getZ());
        }
        return minZ == Integer.MAX_VALUE ? 0 : minZ;
    }

    private static int maxZ(List<BlockPos> points) {
        int maxZ = Integer.MIN_VALUE;
        for (BlockPos pos : points) {
            maxZ = Math.max(maxZ, pos.getZ());
        }
        return maxZ == Integer.MIN_VALUE ? 0 : maxZ;
    }

    private static boolean pointInPolygon(List<BlockPos> polygon, int x, int z) {
        boolean inside = false;
        int size = polygon.size();
        for (int i = 0, j = size - 1; i < size; j = i++) {
            BlockPos a = polygon.get(j);
            BlockPos b = polygon.get(i);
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

    private static boolean pointOnSegment(int x, int z, int x1, int z1, int x2, int z2) {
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
