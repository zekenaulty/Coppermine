package dev.zythis.coppermine.worldedit.server;

import dev.zythis.coppermine.worldedit.server.pattern.BlockPattern;
import dev.zythis.coppermine.worldedit.server.undo.EditOperation;
import dev.zythis.coppermine.worldedit.server.undo.EditSession;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;

public final class WorldEditShapeOps {
    @FunctionalInterface
    private interface ShapePredicate {
        boolean test(int x, int y, int z);
    }

    private WorldEditShapeOps() {
    }

    public static EditOperation sphere(
            ServerLevel level,
            BlockPos center,
            int radius,
            BlockPattern pattern,
            RandomSource random,
            boolean hollow) {
        return sphere(level, center, radius, pattern, random, hollow ? 1 : 0);
    }

    /** A sphere centered on {@code center}, solid when {@code shellThickness <= 0} (#397). See {@link #sphereCells}. */
    public static EditOperation sphere(
            ServerLevel level,
            BlockPos center,
            int radius,
            BlockPattern pattern,
            RandomSource random,
            int shellThickness) {
        return applyCells(level, center, sphereCells(radius, shellThickness), pattern, random);
    }

    /**
     * The cells of a sphere as offsets from its center (#397). {@code shellThickness <= 0} produces a solid sphere;
     * positive thickness keeps a closed shell of that radial thickness, staying solid when {@code shellThickness >= radius}.
     */
    public static List<BlockPos> sphereCells(int radius, int shellThickness) {
        List<BlockPos> cells = new ArrayList<>();
        if (radius <= 0) {
            return cells;
        }

        long r2 = (long) radius * (long) radius;
        boolean useHollow = shellThickness > 0 && radius > shellThickness;
        long inner = useHollow ? (long) (radius - shellThickness) : 0L;
        long inner2 = inner * inner;

        for (int y = -radius; y <= radius; y++) {
            for (int z = -radius; z <= radius; z++) {
                for (int x = -radius; x <= radius; x++) {
                    long dist2 = (long) x * x + (long) y * y + (long) z * z;
                    if (dist2 > r2) {
                        continue;
                    }
                    if (useHollow && dist2 < inner2) {
                        continue;
                    }
                    cells.add(new BlockPos(x, y, z));
                }
            }
        }
        return cells;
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
        return ellipsoid(level, center, rx, ry, rz, pattern, random, hollow ? 1 : 0);
    }

    /** An ellipsoid centered on {@code center}, solid when {@code shellThickness <= 0} (#397). See {@link #ellipsoidCells}. */
    public static EditOperation ellipsoid(
            ServerLevel level,
            BlockPos center,
            int rx,
            int ry,
            int rz,
            BlockPattern pattern,
            RandomSource random,
            int shellThickness) {
        return applyCells(level, center, ellipsoidCells(rx, ry, rz, shellThickness), pattern, random);
    }

    /**
     * The cells of an ellipsoid as offsets from its center (#397). {@code shellThickness <= 0} produces a solid
     * ellipsoid; positive thickness keeps a closed shell shrinking each axis by {@code shellThickness}, staying solid
     * when {@code shellThickness} reaches or exceeds any radius.
     */
    public static List<BlockPos> ellipsoidCells(int rx, int ry, int rz, int shellThickness) {
        List<BlockPos> cells = new ArrayList<>();
        if (rx <= 0 || ry <= 0 || rz <= 0) {
            return cells;
        }

        double rx2 = (double) rx * rx;
        double ry2 = (double) ry * ry;
        double rz2 = (double) rz * rz;

        boolean useHollow = shellThickness > 0 && rx > shellThickness && ry > shellThickness && rz > shellThickness;
        double innerRx2 = useHollow ? (double) (rx - shellThickness) * (rx - shellThickness) : 0.0;
        double innerRy2 = useHollow ? (double) (ry - shellThickness) * (ry - shellThickness) : 0.0;
        double innerRz2 = useHollow ? (double) (rz - shellThickness) * (rz - shellThickness) : 0.0;

        for (int y = -ry; y <= ry; y++) {
            for (int z = -rz; z <= rz; z++) {
                for (int x = -rx; x <= rx; x++) {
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
                    cells.add(new BlockPos(x, y, z));
                }
            }
        }
        return cells;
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
        return cylinder(level, baseCenter, rx, rz, height, pattern, random, hollow ? 1 : 0);
    }

    /**
     * A cylinder standing on {@code baseCenter} and rising {@code height} layers, solid when
     * {@code shellThickness <= 0} (#397). See {@link #cylinderCells}.
     */
    public static EditOperation cylinder(
            ServerLevel level,
            BlockPos baseCenter,
            int rx,
            int rz,
            int height,
            BlockPattern pattern,
            RandomSource random,
            int shellThickness) {
        return applyCells(level, baseCenter, cylinderCells(rx, rz, height, shellThickness), pattern, random);
    }

    /**
     * The cells of a cylinder as offsets from its base center, base layer first (#397). {@code shellThickness <= 0}
     * produces a solid cylinder; positive thickness keeps a wall open at both ends, staying solid when
     * {@code shellThickness} reaches or exceeds either horizontal radius.
     */
    public static List<BlockPos> cylinderCells(int rx, int rz, int height, int shellThickness) {
        List<BlockPos> cells = new ArrayList<>();
        if (rx <= 0 || rz <= 0 || height <= 0) {
            return cells;
        }

        double rx2 = (double) rx * rx;
        double rz2 = (double) rz * rz;
        boolean useHollow = shellThickness > 0 && rx > shellThickness && rz > shellThickness;
        double innerRx2 = useHollow ? (double) (rx - shellThickness) * (rx - shellThickness) : 0.0;
        double innerRz2 = useHollow ? (double) (rz - shellThickness) * (rz - shellThickness) : 0.0;

        for (int y = 0; y < height; y++) {
            for (int z = -rz; z <= rz; z++) {
                for (int x = -rx; x <= rx; x++) {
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
                    cells.add(new BlockPos(x, y, z));
                }
            }
        }
        return cells;
    }

    /**
     * A cone standing on its base, centered on {@code baseCenter} and rising {@code height} layers to a one-block tip (#397).
     * See {@link #coneCells(int, int, int, int)}.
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
        return cone(level, baseCenter, rx, rz, height, pattern, random, hollow ? 1 : 0);
    }

    /** A cone with configurable hollow roof thickness ({@code shellThickness <= 0} for solid) (#397). */
    public static EditOperation cone(
            ServerLevel level,
            BlockPos baseCenter,
            int rx,
            int rz,
            int height,
            BlockPattern pattern,
            RandomSource random,
            int shellThickness) {
        return applyCells(level, baseCenter, coneCells(rx, rz, height, shellThickness), pattern, random);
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
        return coneCells(rx, rz, height, hollow ? 1 : 0);
    }

    /**
     * The cells of a cone with configurable hollow roof thickness (#397). {@code shellThickness <= 0} is solid;
     * positive thickness keeps every cell within {@code shellThickness} horizontal or upward steps of outside air,
     * leaving the base open.
     */
    public static List<BlockPos> coneCells(int rx, int rz, int height, int shellThickness) {
        return roofShellCells(rx, rz, height, shellThickness, (x, y, z) -> inCone(x, y, z, rx, rz, height));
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
     * one-block tip (#397). See {@link #pyramidCells(int, int, int, int)}.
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
        return pyramid(level, baseCenter, rx, rz, height, pattern, random, hollow ? 1 : 0);
    }

    /** A pyramid with configurable hollow roof thickness ({@code shellThickness <= 0} for solid) (#397). */
    public static EditOperation pyramid(
            ServerLevel level,
            BlockPos baseCenter,
            int rx,
            int rz,
            int height,
            BlockPattern pattern,
            RandomSource random,
            int shellThickness) {
        return applyCells(level, baseCenter, pyramidCells(rx, rz, height, shellThickness), pattern, random);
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
        return pyramidCells(rx, rz, height, hollow ? 1 : 0);
    }

    /**
     * The cells of a pyramid with configurable hollow roof thickness (#397). {@code shellThickness <= 0} is solid;
     * positive thickness keeps every cell within {@code shellThickness} horizontal or upward steps of outside air,
     * leaving the base open.
     */
    public static List<BlockPos> pyramidCells(int rx, int rz, int height, int shellThickness) {
        return roofShellCells(rx, rz, height, shellThickness, (x, y, z) -> inPyramid(x, y, z, rx, rz, height));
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

    /**
     * Shared roof-shell builder for cones and pyramids (#397). For {@code shellThickness >= 2}, computes the exact
     * shortest distance in {@code (±X, ±Z, +Y)} to outside air via a top-down two-pass Manhattan dynamic program,
     * leaving the base open and returning cells base-layer first.
     */
    private static List<BlockPos> roofShellCells(
            int rx,
            int rz,
            int height,
            int shellThickness,
            ShapePredicate inside) {
        List<BlockPos> cells = new ArrayList<>();
        if (rx <= 0 || rz <= 0 || height <= 0) {
            return cells;
        }
        if (shellThickness <= 0) {
            for (int y = 0; y < height; y++) {
                for (int z = -rz; z <= rz; z++) {
                    for (int x = -rx; x <= rx; x++) {
                        if (inside.test(x, y, z)) {
                            cells.add(new BlockPos(x, y, z));
                        }
                    }
                }
            }
            return cells;
        }
        if (shellThickness == 1) {
            for (int y = 0; y < height; y++) {
                for (int z = -rz; z <= rz; z++) {
                    for (int x = -rx; x <= rx; x++) {
                        if (!inside.test(x, y, z)) {
                            continue;
                        }
                        if (inside.test(x, y + 1, z)
                                && inside.test(x + 1, y, z) && inside.test(x - 1, y, z)
                                && inside.test(x, y, z + 1) && inside.test(x, y, z - 1)) {
                            continue;
                        }
                        cells.add(new BlockPos(x, y, z));
                    }
                }
            }
            return cells;
        }

        int wx = 2 * rx + 1;
        int wz = 2 * rz + 1;
        int[][] above = new int[wz][wx];
        @SuppressWarnings("unchecked")
        List<BlockPos>[] layers = new List[height];

        for (int y = height - 1; y >= 0; y--) {
            int[][] cur = new int[wz][wx];
            for (int iz = 0; iz < wz; iz++) {
                int z = iz - rz;
                for (int ix = 0; ix < wx; ix++) {
                    int x = ix - rx;
                    if (inside.test(x, y, z)) {
                        cur[iz][ix] = 1 + above[iz][ix];
                    }
                }
            }
            for (int iz = 0; iz < wz; iz++) {
                for (int ix = 0; ix < wx; ix++) {
                    int v = cur[iz][ix];
                    if (v == 0) {
                        continue;
                    }
                    int left = ix > 0 ? cur[iz][ix - 1] : 0;
                    int up = iz > 0 ? cur[iz - 1][ix] : 0;
                    cur[iz][ix] = Math.min(v, 1 + Math.min(left, up));
                }
            }
            for (int iz = wz - 1; iz >= 0; iz--) {
                for (int ix = wx - 1; ix >= 0; ix--) {
                    int v = cur[iz][ix];
                    if (v == 0) {
                        continue;
                    }
                    int right = ix + 1 < wx ? cur[iz][ix + 1] : 0;
                    int down = iz + 1 < wz ? cur[iz + 1][ix] : 0;
                    cur[iz][ix] = Math.min(v, 1 + Math.min(right, down));
                }
            }
            List<BlockPos> layer = new ArrayList<>();
            for (int iz = 0; iz < wz; iz++) {
                for (int ix = 0; ix < wx; ix++) {
                    int depth = cur[iz][ix];
                    if (depth > 0 && depth <= shellThickness) {
                        layer.add(new BlockPos(ix - rx, y, iz - rz));
                    }
                }
            }
            layers[y] = layer;
            above = cur;
        }

        for (int y = 0; y < height; y++) {
            cells.addAll(layers[y]);
        }
        return cells;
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

    private static EditOperation applyCells(
            ServerLevel level,
            BlockPos origin,
            List<BlockPos> cells,
            BlockPattern pattern,
            RandomSource random) {
        if (cells.isEmpty()) {
            return new EditOperation(level.dimension(), List.of());
        }
        EditSession changes = EditSession.fill(level);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (BlockPos cell : cells) {
            pos.setWithOffset(origin, cell);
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
