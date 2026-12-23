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
     * A cell is in when its center lies within {@code radius + 1/2} of the center, as upstream WorldEdit and our brushes
     * measure it, so the outline is round with no one-block nubs at the poles.
     */
    public static List<BlockPos> sphereCells(int radius, int shellThickness) {
        List<BlockPos> cells = new ArrayList<>();
        if (radius <= 0) {
            return cells;
        }

        boolean useHollow = shellThickness > 0 && radius > shellThickness;
        long outer = halfStep(radius);
        long inner = useHollow ? halfStep(radius - shellThickness) : 0L;

        for (int y = -radius; y <= radius; y++) {
            for (int z = -radius; z <= radius; z++) {
                for (int x = -radius; x <= radius; x++) {
                    // Four times the squared distance against (2r + 1)²: the radius plus half a block, in integers.
                    long dist4 = 4L * ((long) x * x + (long) y * y + (long) z * z);
                    if (dist4 > outer * outer) {
                        continue;
                    }
                    if (useHollow && dist4 < inner * inner) {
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
     * when {@code shellThickness} reaches or exceeds any radius. Each radius gains half a block, as for {@link #sphereCells}.
     */
    public static List<BlockPos> ellipsoidCells(int rx, int ry, int rz, int shellThickness) {
        List<BlockPos> cells = new ArrayList<>();
        if (rx <= 0 || ry <= 0 || rz <= 0) {
            return cells;
        }

        boolean useHollow = shellThickness > 0 && rx > shellThickness && ry > shellThickness && rz > shellThickness;

        for (int y = -ry; y <= ry; y++) {
            for (int z = -rz; z <= rz; z++) {
                for (int x = -rx; x <= rx; x++) {
                    if (!inRoundedEllipsoid(x, y, z, rx, ry, rz)) {
                        continue;
                    }
                    if (useHollow && inRoundedEllipsoid(x, y, z,
                            rx - shellThickness, ry - shellThickness, rz - shellThickness)) {
                        continue;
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
     * {@code shellThickness} reaches or exceeds either horizontal radius. Every layer is the same rounded ellipse
     * ({@link #inRoundedEllipse}), as upstream WorldEdit's cylinder.
     */
    public static List<BlockPos> cylinderCells(int rx, int rz, int height, int shellThickness) {
        List<BlockPos> cells = new ArrayList<>();
        if (rx <= 0 || rz <= 0 || height <= 0) {
            return cells;
        }

        boolean useHollow = shellThickness > 0 && rx > shellThickness && rz > shellThickness;

        for (int y = 0; y < height; y++) {
            for (int z = -rz; z <= rz; z++) {
                for (int x = -rx; x <= rx; x++) {
                    if (!inRoundedEllipse(x, z, rx, rz)) {
                        continue;
                    }
                    if (useHollow && inRoundedEllipse(x, z, rx - shellThickness, rz - shellThickness)) {
                        continue;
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
     * The cells of a cone as offsets from its base center, base layer first (#397). It is a stack of cylinder layers:
     * layer {@code y} (0 is the base) is the rounded ellipse ({@link #inRoundedEllipse}) of whole radii shrinking evenly
     * from {@code rx} and {@code rz} at the base to 0 at the top ({@link #coneLayerRadius}). So the base matches a
     * cylinder of the same radii, every layer is a clean circle or ellipse with no one-block nubs, each sits inside the
     * one below, and the top layer is a one-block tip.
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
        return inRoundedEllipse(x, z, coneLayerRadius(rx, y, height), coneLayerRadius(rz, y, height));
    }

    /**
     * The whole radius of cone layer {@code y}: {@code radius} at the base, 0 at the top layer, and in between the even
     * taper {@code radius·(height−1−y)/(height−1)} rounded to the nearest whole block, halves down so small cones stay
     * pointed. Whole radii keep every layer a clean cylinder slice; a one-high cone is its full base.
     */
    public static int coneLayerRadius(int radius, int y, int height) {
        if (height <= 1) {
            return radius;
        }
        long steps = height - 1L;
        long twice = 2L * radius * (steps - y) - steps;
        return twice <= 0 ? 0 : (int) ((twice + 2 * steps - 1) / (2 * steps));
    }

    /**
     * Whether {@code (x, z)} lies in the ellipse of radii {@code rx + 1/2} and {@code rz + 1/2}: upstream WorldEdit's
     * cylinder test, so a radius-{@code r} circle is round, with flat sides at least three blocks long instead of a
     * single block at each axis. A negative radius holds nothing. Exact integers: 4x²(2rz+1)² + 4z²(2rx+1)² <= ((2rx+1)(2rz+1))².
     */
    static boolean inRoundedEllipse(int x, int z, int rx, int rz) {
        if (rx < 0 || rz < 0) {
            return false;
        }
        long a = halfStep(rx);
        long b = halfStep(rz);
        return 4L * x * x * b * b + 4L * z * z * a * a <= a * a * b * b;
    }

    /**
     * The three-axis {@link #inRoundedEllipse}. The products stay within a long: the shape commands cap the bounding
     * volume (2rx+1)(2ry+1)(2rz+1) at worldEdit.maxBlocks, at most 50 million.
     */
    static boolean inRoundedEllipsoid(int x, int y, int z, int rx, int ry, int rz) {
        if (rx < 0 || ry < 0 || rz < 0) {
            return false;
        }
        long a = halfStep(rx);
        long b = halfStep(ry);
        long c = halfStep(rz);
        return 4L * x * x * b * b * c * c + 4L * y * y * a * a * c * c + 4L * z * z * a * a * b * b <= a * a * b * b * c * c;
    }

    /** Twice the radius plus half a block: {@code 2r + 1}, so half-block radii stay whole numbers. */
    private static long halfStep(int radius) {
        return 2L * radius + 1;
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
