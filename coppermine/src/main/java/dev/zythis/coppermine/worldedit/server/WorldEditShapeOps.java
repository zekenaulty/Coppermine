package dev.zythis.coppermine.worldedit.server;

import dev.zythis.coppermine.worldedit.server.pattern.BlockPattern;
import dev.zythis.coppermine.worldedit.server.undo.EditSession;
import dev.zythis.coppermine.worldedit.server.undo.EditOperation;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

public final class WorldEditShapeOps {
    private WorldEditShapeOps() {
    }

    public static EditOperation sphere(
            ServerLevel level,
            BlockPos center,
            int radius,
            BlockPattern pattern,
            RandomSource random,
            boolean hollow) {
        if (radius <= 0) {
            return new EditOperation(level.dimension(), List.of());
        }

        int cx = center.getX();
        int cy = center.getY();
        int cz = center.getZ();
        int min = -radius;
        int max = radius;
        long r2 = (long) radius * (long) radius;
        long inner2 = (long) (radius - 1) * (long) (radius - 1);
        boolean useHollow = hollow && radius > 1;

        EditSession changes = EditSession.fill(level);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = min; y <= max; y++) {
            for (int z = min; z <= max; z++) {
                for (int x = min; x <= max; x++) {
                    long dist2 = (long) x * x + (long) y * y + (long) z * z;
                    if (dist2 > r2) {
                        continue;
                    }
                    if (useHollow && dist2 < inner2) {
                        continue;
                    }
                    pos.set(cx + x, cy + y, cz + z);
                    applyPattern(level, pos, pattern, random, changes);
                }
            }
        }

        return changes.commit();
    }

    public static EditOperation ellipsoid(
            ServerLevel level,
            BlockPos center,
            int rx,
            int ry,
            int rz,
            BlockPattern pattern,
            RandomSource random,
            boolean hollow) {
        if (rx <= 0 || ry <= 0 || rz <= 0) {
            return new EditOperation(level.dimension(), List.of());
        }

        int cx = center.getX();
        int cy = center.getY();
        int cz = center.getZ();
        int minX = -rx;
        int maxX = rx;
        int minY = -ry;
        int maxY = ry;
        int minZ = -rz;
        int maxZ = rz;

        double rx2 = (double) rx * rx;
        double ry2 = (double) ry * ry;
        double rz2 = (double) rz * rz;

        int innerRx = rx - 1;
        int innerRy = ry - 1;
        int innerRz = rz - 1;
        boolean useHollow = hollow && innerRx > 0 && innerRy > 0 && innerRz > 0;
        double innerRx2 = (double) innerRx * innerRx;
        double innerRy2 = (double) innerRy * innerRy;
        double innerRz2 = (double) innerRz * innerRz;

        EditSession changes = EditSession.fill(level);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = minY; y <= maxY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int x = minX; x <= maxX; x++) {
                    double dx = x;
                    double dy = y;
                    double dz = z;
                    double norm = (dx * dx) / rx2 + (dy * dy) / ry2 + (dz * dz) / rz2;
                    if (norm > 1.0) {
                        continue;
                    }
                    if (useHollow) {
                        double innerNorm = (dx * dx) / innerRx2 + (dy * dy) / innerRy2 + (dz * dz) / innerRz2;
                        if (innerNorm < 1.0) {
                            continue;
                        }
                    }
                    pos.set(cx + x, cy + y, cz + z);
                    applyPattern(level, pos, pattern, random, changes);
                }
            }
        }

        return changes.commit();
    }

    public static EditOperation cylinder(
            ServerLevel level,
            BlockPos baseCenter,
            int rx,
            int rz,
            int height,
            BlockPattern pattern,
            RandomSource random,
            boolean hollow) {
        if (rx <= 0 || rz <= 0 || height <= 0) {
            return new EditOperation(level.dimension(), List.of());
        }

        int cx = baseCenter.getX();
        int cy = baseCenter.getY();
        int cz = baseCenter.getZ();
        int minX = -rx;
        int maxX = rx;
        int minZ = -rz;
        int maxZ = rz;
        int maxY = height - 1;

        double rx2 = (double) rx * rx;
        double rz2 = (double) rz * rz;
        int innerRx = rx - 1;
        int innerRz = rz - 1;
        boolean useHollow = hollow && innerRx > 0 && innerRz > 0;
        double innerRx2 = (double) innerRx * innerRx;
        double innerRz2 = (double) innerRz * innerRz;

        EditSession changes = EditSession.fill(level);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = 0; y <= maxY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int x = minX; x <= maxX; x++) {
                    double dx = x;
                    double dz = z;
                    double norm = (dx * dx) / rx2 + (dz * dz) / rz2;
                    if (norm > 1.0) {
                        continue;
                    }
                    if (useHollow) {
                        double innerNorm = (dx * dx) / innerRx2 + (dz * dz) / innerRz2;
                        if (innerNorm < 1.0) {
                            continue;
                        }
                    }
                    pos.set(cx + x, cy + y, cz + z);
                    applyPattern(level, pos, pattern, random, changes);
                }
            }
        }

        return changes.commit();
    }

    /**
     * A cone standing on its base, centered on {@code baseCenter} and rising {@code height} layers to a one-block tip (#397).
     * See {@link #coneCells}.
     */
    public static EditOperation cone(
            ServerLevel level,
            BlockPos baseCenter,
            int rx,
            int rz,
            int height,
            BlockPattern pattern,
            RandomSource random,
            boolean hollow) {
        EditSession changes = EditSession.fill(level);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (BlockPos cell : coneCells(rx, rz, height, hollow)) {
            pos.setWithOffset(baseCenter, cell);
            applyPattern(level, pos, pattern, random, changes);
        }
        return changes.commit();
    }

    /**
     * The cells of a cone as offsets from its base center, base layer first (#397). Layer {@code y} (0 is the base) is
     * the ellipse of radii {@code rx·(height−y)/height} and {@code rz·(height−y)/height}, always including its center.
     * So the base has the full radii, each layer sits inside the one below, and the top layer is the tip.
     *
     * <p>Hollow keeps the roof surface, one block thick: every cell open to the side or to the top. The cone stays
     * closed from above and around, a shallow cone steps down without gaps, and the base is left open. It can sit on a
     * hollow cylinder as a tower roof with the inside open. Plain geometry: no level, pattern or editor privileges,
     * so survival building modes can share it.
     */
    public static List<BlockPos> coneCells(int rx, int rz, int height, boolean hollow) {
        List<BlockPos> cells = new ArrayList<>();
        if (rx <= 0 || rz <= 0 || height <= 0) {
            return cells;
        }
        for (int y = 0; y < height; y++) {
            for (int z = -rz; z <= rz; z++) {
                for (int x = -rx; x <= rx; x++) {
                    if (!inCone(x, y, z, rx, rz, height)) {
                        continue;
                    }
                    if (hollow && inCone(x, y + 1, z, rx, rz, height)
                            && inCone(x + 1, y, z, rx, rz, height) && inCone(x - 1, y, z, rx, rz, height)
                            && inCone(x, y, z + 1, rx, rz, height) && inCone(x, y, z - 1, rx, rz, height)) {
                        continue;
                    }
                    cells.add(new BlockPos(x, y, z));
                }
            }
        }
        return cells;
    }

    /** Whether an offset lies in the solid cone: exact integer arithmetic, so the shell never flickers at an edge. */
    static boolean inCone(int x, int y, int z, int rx, int rz, int height) {
        if (y < 0 || y >= height) {
            return false;
        }
        if (x == 0 && z == 0) {
            return true;
        }
        // x²/(rx·s)² + z²/(rz·s)² <= 1 with s = (height−y)/height, multiplied through by (rx·rz·height)².
        long left = ((long) x * x * rz * rz + (long) z * z * rx * rx) * height * height;
        long scale = (long) rx * rz * (height - y);
        return left <= scale * scale;
    }

    /**
     * A pyramid standing on its rectangular base, centered on {@code baseCenter} and rising {@code height} layers to a
     * one-block tip (#397). See {@link #pyramidCells}.
     */
    public static EditOperation pyramid(
            ServerLevel level,
            BlockPos baseCenter,
            int rx,
            int rz,
            int height,
            BlockPattern pattern,
            RandomSource random,
            boolean hollow) {
        EditSession changes = EditSession.fill(level);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (BlockPos cell : pyramidCells(rx, rz, height, hollow)) {
            pos.setWithOffset(baseCenter, cell);
            applyPattern(level, pos, pattern, random, changes);
        }
        return changes.commit();
    }

    /**
     * The cells of a pyramid as offsets from its base center, base layer first (#397). Layer {@code y} (0 is the base)
     * is the axis-aligned rectangle of half-extents scaled linearly from {@code (rx, rz)} at {@code y = 0} down to a
     * one-block tip at {@code y = height - 1} (for {@code height > 1}; a one-high pyramid is the full base rectangle).
     * Each layer sits inside the one below with no overhangs.
     *
     * <p>Hollow keeps the roof surface, one block thick: every cell open to the side or to the top. The pyramid stays
     * closed from above and around across steep, 45-degree and shallow slopes, and the base is left open. Plain
     * geometry: no level, pattern or editor privileges, so survival building modes can share it.
     */
    public static List<BlockPos> pyramidCells(int rx, int rz, int height, boolean hollow) {
        List<BlockPos> cells = new ArrayList<>();
        if (rx <= 0 || rz <= 0 || height <= 0) {
            return cells;
        }
        for (int y = 0; y < height; y++) {
            for (int z = -rz; z <= rz; z++) {
                for (int x = -rx; x <= rx; x++) {
                    if (!inPyramid(x, y, z, rx, rz, height)) {
                        continue;
                    }
                    if (hollow && inPyramid(x, y + 1, z, rx, rz, height)
                            && inPyramid(x + 1, y, z, rx, rz, height) && inPyramid(x - 1, y, z, rx, rz, height)
                            && inPyramid(x, y, z + 1, rx, rz, height) && inPyramid(x, y, z - 1, rx, rz, height)) {
                        continue;
                    }
                    cells.add(new BlockPos(x, y, z));
                }
            }
        }
        return cells;
    }

    /** Whether an offset lies in the solid pyramid: exact integer arithmetic, so the shell never flickers at an edge. */
    static boolean inPyramid(int x, int y, int z, int rx, int rz, int height) {
        if (rx <= 0 || rz <= 0 || height <= 0 || y < 0 || y >= height) {
            return false;
        }
        long ax = Math.abs((long) x);
        long az = Math.abs((long) z);
        if (height == 1) {
            return ax <= rx && az <= rz;
        }
        long span = height - 1L;
        long remain = span - y;
        return ax * span <= (long) rx * remain && az * span <= (long) rz * remain;
    }

    public static EditOperation line(
            ServerLevel level,
            BlockPos start,
            Direction direction,
            int length,
            BlockPattern pattern,
            RandomSource random) {
        if (length <= 0 || direction == null) {
            return new EditOperation(level.dimension(), List.of());
        }

        EditSession changes = EditSession.fill(level);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < length; i++) {
            pos.set(
                    start.getX() + direction.getStepX() * i,
                    start.getY() + direction.getStepY() * i,
                    start.getZ() + direction.getStepZ() * i);
            applyPattern(level, pos, pattern, random, changes);
        }

        return changes.commit();
    }

    private static void applyPattern(
            ServerLevel level,
            BlockPos.MutableBlockPos pos,
            BlockPattern pattern,
            RandomSource random,
            EditSession changes) {
        changes.set(pos, pattern.pick(random));
    }
}
