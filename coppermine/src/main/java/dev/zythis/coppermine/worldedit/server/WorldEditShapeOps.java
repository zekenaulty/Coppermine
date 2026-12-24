package dev.zythis.coppermine.worldedit.server;

import dev.zythis.coppermine.worldedit.server.pattern.BlockPattern;
import dev.zythis.coppermine.worldedit.server.undo.EditOperation;
import dev.zythis.coppermine.worldedit.server.undo.EditSession;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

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
        return roofShellCells(rx, rz, height, shellThickness, false, (x, y, z) -> inCone(x, y, z, rx, rz, height));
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
        return roofShellCells(rx, rz, height, shellThickness, false, (x, y, z) -> inPyramid(x, y, z, rx, rz, height));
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
     * leaving the base open and returning cells base-layer first. With {@code openTop} the space above the last layer
     * doesn't count as air, so the top is left open too.
     */
    private static List<BlockPos> roofShellCells(
            int rx,
            int rz,
            int height,
            int shellThickness,
            boolean openTop,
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
                        if ((openTop && y == height - 1 || inside.test(x, y + 1, z))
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
        if (openTop) {
            for (int[] row : above) {
                java.util.Arrays.fill(row, Integer.MAX_VALUE / 2);
            }
        }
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

    /** A round frustum standing on {@code baseCenter} (#397). See {@link #frustumCells}. */
    public static EditOperation frustum(
            ServerLevel level,
            BlockPos baseCenter,
            int radius,
            int topRadius,
            int height,
            BlockPattern pattern,
            RandomSource random,
            int shellThickness) {
        return applyCells(level, baseCenter, frustumCells(radius, topRadius, height, shellThickness), pattern, random);
    }

    /**
     * The cells of a round frustum as offsets from its base center, base layer first (#397). Each layer is the clean
     * circle of a cylinder ({@link #inRoundedEllipse}); its whole radius goes evenly from {@code radius} at the base to
     * {@code topRadius} at the top, which may be the wider one.
     *
     * <p>{@code shellThickness <= 0} is solid. A positive thickness keeps the wall and leaves both ends open, like a
     * hollow cylinder: every cell within that many steps of the air around the frustum, counting steps sideways and
     * toward the narrow end. So a shallow slope still has no gaps.
     */
    public static List<BlockPos> frustumCells(int radius, int topRadius, int height, int shellThickness) {
        if (radius < 0 || topRadius < 0 || height <= 0) {
            return new ArrayList<>();
        }
        if (topRadius > radius) {
            // The same frustum standing on its wide end, turned over, base layer first again.
            List<BlockPos> flipped = frustumCells(topRadius, radius, height, shellThickness);
            flipped.replaceAll(cell -> new BlockPos(cell.getX(), height - 1 - cell.getY(), cell.getZ()));
            flipped.sort(java.util.Comparator.comparingInt(BlockPos::getY));
            return flipped;
        }
        return roofShellCells(radius, radius, height, shellThickness, true, (x, y, z) -> {
            int layer = frustumLayerRadius(radius, topRadius, y, height);
            return y >= 0 && y < height && inRoundedEllipse(x, z, layer, layer);
        });
    }

    /** The whole radius of frustum layer {@code y}: an even taper, rounded to the nearest block, halves toward the narrow end. */
    public static int frustumLayerRadius(int radius, int topRadius, int y, int height) {
        if (topRadius > radius) {
            return radius + coneLayerRadius(topRadius - radius, height - 1 - y, height);
        }
        return topRadius + coneLayerRadius(radius - topRadius, y, height);
    }

    /** An arch standing on {@code baseCenter} and running {@code depth} blocks along {@code direction} (#397). See {@link #archCells}. */
    public static EditOperation arch(
            ServerLevel level,
            BlockPos baseCenter,
            int radius,
            int height,
            int depth,
            int thickness,
            Direction direction,
            BlockPattern pattern,
            RandomSource random) {
        return applyCells(level, baseCenter, archCells(radius, height, depth, thickness, direction), pattern, random);
    }

    /**
     * The cells of an arch as offsets from the middle of its opening at ground level (#397). Seen along
     * {@code direction} it is the upper half of an ellipse {@code 2·radius + 1} wide and {@code height} tall, as a band
     * {@code thickness} blocks thick measured inward; the opening below stays clear. It repeats for {@code depth}
     * layers from the origin along {@code direction}, which must be horizontal. A band at least as thick as the radius
     * or the height leaves no opening and is a filled half ellipse.
     */
    public static List<BlockPos> archCells(int radius, int height, int depth, int thickness, Direction direction) {
        List<BlockPos> cells = new ArrayList<>();
        if (radius <= 0 || height <= 0 || depth <= 0 || thickness <= 0 || direction.getAxis() == Direction.Axis.Y) {
            return cells;
        }
        // tops[x] is how many cells the half ellipse is tall x blocks from the middle, and 0 beyond the radius.
        int[] tops = new int[radius + 2];
        int top = height;
        for (int x = 0; x <= radius; x++) {
            while (top > 0 && !inRoundedEllipse(x, top - 1, radius, height - 1)) {
                top--;
            }
            tops[x] = top;
        }
        Direction across = direction.getClockWise();
        for (int x = -radius; x <= radius; x++) {
            for (int y = archBandFloor(tops, Math.abs(x), thickness); y < tops[Math.abs(x)]; y++) {
                for (int step = 0; step < depth; step++) {
                    cells.add(new BlockPos(
                            across.getStepX() * x + direction.getStepX() * step,
                            y,
                            across.getStepZ() * x + direction.getStepZ() * step));
                }
            }
        }
        return cells;
    }

    /**
     * The lowest height {@code x} blocks from the middle that is within {@code thickness} sideways or upward steps of
     * the air outside the arch. The half ellipse only falls away from the middle, so the nearest air is outward or up:
     * going {@code side} blocks outward leaves {@code thickness - side} to climb past the top there. Looking further out
     * than the arch is tall here can't beat climbing straight up.
     */
    private static int archBandFloor(int[] tops, int x, int thickness) {
        int nearest = tops[x];
        for (int side = 1; side <= thickness && side < nearest; side++) {
            nearest = Math.min(nearest, side + (x + side < tops.length ? tops[x + side] : 0));
        }
        return Math.max(0, nearest - Math.min(thickness, nearest));
    }

    /** A torus centered on {@code center}, its hole along {@code axis} (#397). See {@link #torusCells}. */
    public static EditOperation torus(
            ServerLevel level,
            BlockPos center,
            int radius,
            int tubeRadius,
            Direction.Axis axis,
            BlockPattern pattern,
            RandomSource random,
            int shellThickness) {
        return applyCells(level, center, torusCells(radius, tubeRadius, axis, shellThickness), pattern, random);
    }

    /**
     * The cells of a torus as offsets from its center (#397). {@code radius} runs from the center to the middle of the
     * tube, and the tube's cross-section is the rounded circle of {@code tubeRadius}, so the ring reaches
     * {@code radius + tubeRadius} blocks from the center. The hole runs along {@code axis}: Y lies flat.
     *
     * <p>{@code shellThickness <= 0} is solid. A positive thickness keeps a closed tube wall that thick and stays solid
     * once it reaches {@code tubeRadius}.
     */
    public static List<BlockPos> torusCells(int radius, int tubeRadius, Direction.Axis axis, int shellThickness) {
        List<BlockPos> cells = new ArrayList<>();
        if (radius <= 0 || tubeRadius < 0) {
            return cells;
        }
        int core = shellThickness > 0 && tubeRadius > shellThickness ? tubeRadius - shellThickness : -1;
        int reach = radius + tubeRadius;
        for (int w = -tubeRadius; w <= tubeRadius; w++) {
            for (int v = -reach; v <= reach; v++) {
                for (int u = -reach; u <= reach; u++) {
                    if (!inTorus(u, v, w, radius, tubeRadius) || core >= 0 && inTorus(u, v, w, radius, core)) {
                        continue;
                    }
                    cells.add(switch (axis) {
                        case X -> new BlockPos(w, v, u);
                        case Y -> new BlockPos(u, w, v);
                        case Z -> new BlockPos(u, v, w);
                    });
                }
            }
        }
        return cells;
    }

    /**
     * Whether an offset is within {@code tubeRadius + 1/2} of the circle of {@code radius}: (√(u²+v²) − R)² + w² <=
     * (r + 1/2)², squared once so it stays in exact integers. The commands cap the bounding volume, so R stays in the
     * low thousands and the squares fit a long.
     */
    static boolean inTorus(int u, int v, int w, int radius, int tubeRadius) {
        long flat = (long) u * u + (long) v * v;
        long tube = halfStep(tubeRadius);
        long left = 4L * flat + 4L * radius * radius + 4L * w * w - tube * tube;
        return left <= 0 || left * left <= 64L * radius * radius * flat;
    }

    /** A dome standing on its base, centered on {@code baseCenter} (#397). See {@link #domeCells}. */
    public static EditOperation dome(
            ServerLevel level,
            BlockPos baseCenter,
            int rx,
            int rz,
            int height,
            BlockPattern pattern,
            RandomSource random,
            int shellThickness) {
        return applyCells(level, baseCenter, domeCells(rx, rz, height, shellThickness), pattern, random);
    }

    /**
     * The cells of a dome as offsets from its base center, base layer first (#397): the upper half of the ellipsoid of
     * radii {@code rx}, {@code height - 1} and {@code rz} ({@link #inRoundedEllipsoid}), {@code height} layers with the
     * base. A height of {@code radius + 1} is a half sphere. Hollow is the roof surface of a cone
     * ({@link #coneCells(int, int, int, int)}): closed above and around whatever the slope, with the base open.
     */
    public static List<BlockPos> domeCells(int rx, int rz, int height, int shellThickness) {
        return roofShellCells(rx, rz, height, shellThickness, false,
                (x, y, z) -> y >= 0 && y < height && inRoundedEllipsoid(x, y, z, rx, height - 1, rz));
    }

    /** A spiral ramp standing on {@code baseCenter} (#397). See {@link #helixCells}. */
    public static EditOperation helix(
            ServerLevel level,
            BlockPos baseCenter,
            int radius,
            int pitch,
            int height,
            boolean counterclockwise,
            BlockPattern pattern,
            RandomSource random,
            int width) {
        return applyCells(level, baseCenter, helixCells(radius, pitch, height, counterclockwise, width), pattern, random);
    }

    /**
     * The cells of a spiral ramp as offsets from its base center, base layer first (#397). Within the circle of
     * {@code radius}, every column has one block per turn. The ramp starts at the bottom due east and climbs
     * {@code pitch} blocks in each full turn, clockwise as seen from above unless {@code counterclockwise}, up to
     * {@code height} layers.
     *
     * <p>{@code width <= 0} fills the steps in to the center, around a center post for the full height. A positive
     * width keeps only the outer {@code width} blocks, measured as a hollow cylinder's wall, and leaves a well.
     */
    public static List<BlockPos> helixCells(int radius, int pitch, int height, boolean counterclockwise, int width) {
        List<BlockPos> cells = new ArrayList<>();
        if (radius <= 0 || pitch <= 0 || height <= 0) {
            return cells;
        }
        int well = width > 0 && radius > width ? radius - width : -1;
        for (int z = -radius; z <= radius; z++) {
            for (int x = -radius; x <= radius; x++) {
                if (!inRoundedEllipse(x, z, radius, radius) || inRoundedEllipse(x, z, well, well)) {
                    continue;
                }
                if (x == 0 && z == 0) {
                    for (int y = 0; y < height; y++) {
                        cells.add(new BlockPos(0, y, 0));
                    }
                    continue;
                }
                for (long y = helixStep(x, z, pitch, counterclockwise); y < height; y += pitch) {
                    cells.add(new BlockPos(x, (int) y, z));
                }
            }
        }
        cells.sort(java.util.Comparator.comparingInt(BlockPos::getY));
        return cells;
    }

    /** How high the first turn has climbed at {@code (x, z)}: 0 due east, up to {@code pitch - 1}. South is +Z, so the angle from +X toward +Z is clockwise from above. */
    static int helixStep(int x, int z, int pitch, boolean counterclockwise) {
        double turn = Math.atan2(counterclockwise ? -z : z, x) / (2 * Math.PI);
        if (turn < 0) {
            turn += 1;
        }
        // The nudge keeps exact quarters, such as due south, from rounding down a step.
        return Math.min(pitch - 1, (int) (turn * pitch + 1.0e-6));
    }

    private static final long MIN_HORIZONTAL = -30_000_000L;
    private static final long MAX_HORIZONTAL = 29_999_999L;

    /**
     * Returns true when every chunk intersecting the box at a valid build height is already loaded and within
     * Minecraft horizontal world bounds, avoiding synchronous chunk loads (#397).
     */
    public static boolean areBoxChunksLoaded(
            ServerLevel level, long minX, long minY, long minZ, long maxX, long maxY, long maxZ) {
        if (minX < MIN_HORIZONTAL || maxX > MAX_HORIZONTAL || minZ < MIN_HORIZONTAL || maxZ > MAX_HORIZONTAL) {
            return false;
        }
        if (maxY < level.getMinBuildHeight() || minY >= level.getMaxBuildHeight()) {
            return true;
        }
        return level.hasChunksAt((int) minX, (int) minZ, (int) maxX, (int) maxZ);
    }

    /** Returns true when every in-build-height absolute cell sits in an already-loaded chunk (#397). */
    public static boolean areAbsoluteCellsLoaded(ServerLevel level, List<BlockPos> cells) {
        int minBuild = level.getMinBuildHeight();
        int maxBuild = level.getMaxBuildHeight();
        boolean hasLast = false;
        int lastCx = 0;
        int lastCz = 0;
        for (BlockPos pos : cells) {
            int x = pos.getX();
            int y = pos.getY();
            int z = pos.getZ();
            if (x < MIN_HORIZONTAL || x > MAX_HORIZONTAL || z < MIN_HORIZONTAL || z > MAX_HORIZONTAL) {
                return false;
            }
            if (y < minBuild || y >= maxBuild) {
                continue;
            }
            int cx = x >> 4;
            int cz = z >> 4;
            if (!hasLast || cx != lastCx || cz != lastCz) {
                if (!level.hasChunk(cx, cz)) {
                    return false;
                }
                lastCx = cx;
                lastCz = cz;
                hasLast = true;
            }
        }
        return true;
    }

    /** Pure relative disc offsets perpendicular to {@code axis} with exact diameter {@code thickness}, capped at {@code maxCells} (#397). */
    private static List<BlockPos> discOffsets(Direction.Axis axis, int thickness, int maxCells) {
        if (thickness <= 0 || maxCells <= 0) {
            return List.of();
        }
        if (thickness == 1) {
            return List.of(BlockPos.ZERO);
        }
        long minOff = -(((long) thickness - 1L) / 2L);
        long maxOff = (long) thickness / 2L;
        double center = (minOff + maxOff) / 2.0;
        double rSq = (thickness / 2.0) * (thickness / 2.0);
        List<BlockPos> offsets = new ArrayList<>();
        for (long u = minOff; u <= maxOff; u++) {
            double du = u - center;
            for (long v = minOff; v <= maxOff; v++) {
                double dv = v - center;
                if (du * du + dv * dv <= rSq) {
                    offsets.add(switch (axis) {
                        case X -> new BlockPos(0, (int) u, (int) v);
                        case Y -> new BlockPos((int) u, 0, (int) v);
                        case Z -> new BlockPos((int) u, (int) v, 0);
                    });
                    if (offsets.size() >= maxCells) {
                        return offsets;
                    }
                }
            }
        }
        return offsets;
    }

    /** Pure 3D ball brush offsets with exact diameter {@code thickness}, capped at {@code maxCells} (#397). */
    private static List<BlockPos> ballOffsets(int thickness, int maxCells) {
        if (thickness <= 0 || maxCells <= 0) {
            return List.of();
        }
        if (thickness == 1) {
            return List.of(BlockPos.ZERO);
        }
        long minOff = -(((long) thickness - 1L) / 2L);
        long maxOff = (long) thickness / 2L;
        double center = (minOff + maxOff) / 2.0;
        double rSq = (thickness / 2.0) * (thickness / 2.0);
        List<BlockPos> offsets = new ArrayList<>();
        for (long dy = minOff; dy <= maxOff; dy++) {
            double oy = dy - center;
            for (long dz = minOff; dz <= maxOff; dz++) {
                double oz = dz - center;
                for (long dx = minOff; dx <= maxOff; dx++) {
                    double ox = dx - center;
                    if (ox * ox + oy * oy + oz * oz <= rSq) {
                        offsets.add(new BlockPos((int) dx, (int) dy, (int) dz));
                        if (offsets.size() >= maxCells) {
                            return offsets;
                        }
                    }
                }
            }
        }
        return offsets;
    }

    /**
     * Pure relative cells for a directional line of exact {@code length} and perpendicular disc {@code thickness}
     * (#397). No end-cap protrusion extends before the start or past the end.
     */
    public static List<BlockPos> lineCells(Direction direction, int length, int thickness) {
        if (direction == null || length <= 0 || thickness <= 0) {
            return List.of();
        }
        List<BlockPos> disc = discOffsets(direction.getAxis(), thickness, Integer.MAX_VALUE);
        Set<BlockPos> cells = new LinkedHashSet<>();
        int sx = direction.getStepX();
        int sy = direction.getStepY();
        int sz = direction.getStepZ();
        for (int i = 0; i < length; i++) {
            long x = (long) sx * i;
            long y = (long) sy * i;
            long z = (long) sz * i;
            for (BlockPos off : disc) {
                long bx = x + off.getX();
                long by = y + off.getY();
                long bz = z + off.getZ();
                if (bx < MIN_HORIZONTAL || bx > MAX_HORIZONTAL
                        || bz < MIN_HORIZONTAL || bz > MAX_HORIZONTAL
                        || by < Integer.MIN_VALUE || by > Integer.MAX_VALUE) {
                    continue;
                }
                cells.add(new BlockPos((int) bx, (int) by, (int) bz));
            }
        }
        return new ArrayList<>(cells);
    }

    /** Pure absolute cells along a single 3D segment from {@code from} to {@code to} (#397). */
    public static List<BlockPos> segmentCells(BlockPos from, BlockPos to, int thickness) {
        return polylineCells(List.of(from, to), false, thickness, Integer.MAX_VALUE);
    }

    /** Pure absolute cells along a 3D polyline connecting {@code points} (#397). */
    public static List<BlockPos> polylineCells(List<BlockPos> points, boolean closed, int thickness) {
        return polylineCells(points, closed, thickness, Integer.MAX_VALUE);
    }

    /** Pure absolute cells along a 3D polyline connecting {@code points}, capped at {@code maxCells} (#397). */
    public static List<BlockPos> polylineCells(List<BlockPos> points, boolean closed, int thickness, int maxCells) {
        if (points == null || points.isEmpty() || thickness <= 0 || maxCells <= 0) {
            return List.of();
        }
        List<BlockPos> brush = ballOffsets(thickness, maxCells);
        Set<BlockPos> cells = new LinkedHashSet<>();
        if (points.size() == 1) {
            BlockPos only = points.get(0);
            stamp(cells, brush, only.getX(), only.getY(), only.getZ(), maxCells);
            return new ArrayList<>(cells);
        }
        int count = points.size();
        for (int i = 0; i < count - 1 && cells.size() < maxCells; i++) {
            BlockPos a = points.get(i);
            BlockPos b = points.get(i + 1);
            appendBresenham3D(a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ(), brush, cells, maxCells);
        }
        if (closed && count >= 2 && cells.size() < maxCells) {
            BlockPos last = points.get(count - 1);
            BlockPos first = points.get(0);
            appendBresenham3D(
                    last.getX(), last.getY(), last.getZ(),
                    first.getX(), first.getY(), first.getZ(),
                    brush, cells, maxCells);
        }
        return new ArrayList<>(cells);
    }

    /** Pure absolute cells along a centripetal Catmull-Rom 3D interpolating spline (#397). */
    public static List<BlockPos> splineCells(List<BlockPos> controlPoints, boolean closed, int thickness) {
        return splineCells(controlPoints, closed, thickness, Integer.MAX_VALUE);
    }

    /**
     * Pure absolute cells along a centripetal Catmull-Rom ($\alpha = 0.5$) 3D interpolating spline through
     * {@code controlPoints}, capped at {@code maxCells} (#397). Consecutive duplicate points are removed so knots
     * never collapse.
     */
    public static List<BlockPos> splineCells(
            List<BlockPos> controlPoints, boolean closed, int thickness, int maxCells) {
        if (controlPoints == null || controlPoints.isEmpty() || thickness <= 0 || maxCells <= 0) {
            return List.of();
        }
        List<BlockPos> dedup = deduplicatePoints(controlPoints, closed);
        if (dedup.isEmpty()) {
            return List.of();
        }
        if (dedup.size() <= 2) {
            return polylineCells(dedup, false, thickness, maxCells);
        }

        List<BlockPos> brush = ballOffsets(thickness, maxCells);
        Set<BlockPos> cells = new LinkedHashSet<>();
        int m = dedup.size();
        int segments = closed ? m : m - 1;

        for (int i = 0; i < segments && cells.size() < maxCells; i++) {
            BlockPos b1 = dedup.get(i);
            BlockPos b2 = dedup.get((i + 1) % m);
            double[] p1 = toDouble(b1);
            double[] p2 = toDouble(b2);
            double[] p0;
            double[] p3;
            if (closed) {
                p0 = toDouble(dedup.get((i - 1 + m) % m));
                p3 = toDouble(dedup.get((i + 2) % m));
            } else {
                p0 = i == 0
                        ? new double[] { 2.0 * p1[0] - p2[0], 2.0 * p1[1] - p2[1], 2.0 * p1[2] - p2[2] }
                        : toDouble(dedup.get(i - 1));
                p3 = i + 2 >= m
                        ? new double[] { 2.0 * p2[0] - p1[0], 2.0 * p2[1] - p1[1], 2.0 * p2[2] - p1[2] }
                        : toDouble(dedup.get(i + 2));
            }

            double t0 = 0.0;
            double t1 = t0 + Math.sqrt(distance(p0, p1));
            double t2 = t1 + Math.sqrt(distance(p1, p2));
            double t3 = t2 + Math.sqrt(distance(p2, p3));
            double chord = distance(p1, p2);
            int steps = Math.max(1, (int) Math.min(Math.max(1, maxCells), Math.ceil(chord * 2.0)));

            int prevX = b1.getX();
            int prevY = b1.getY();
            int prevZ = b1.getZ();
            for (int s = 1; s <= steps && cells.size() < maxCells; s++) {
                int curX;
                int curY;
                int curZ;
                if (s == steps) {
                    curX = b2.getX();
                    curY = b2.getY();
                    curZ = b2.getZ();
                } else {
                    double t = t1 + (t2 - t1) * ((double) s / steps);
                    double[] pt = evalCatmullRom(p0, p1, p2, p3, t0, t1, t2, t3, t);
                    if (!Double.isFinite(pt[0]) || !Double.isFinite(pt[1]) || !Double.isFinite(pt[2])) {
                        continue;
                    }
                    curX = (int) Math.round(pt[0]);
                    curY = (int) Math.round(pt[1]);
                    curZ = (int) Math.round(pt[2]);
                }
                appendBresenham3D(prevX, prevY, prevZ, curX, curY, curZ, brush, cells, maxCells);
                prevX = curX;
                prevY = curY;
                prevZ = curZ;
            }
        }
        return new ArrayList<>(cells);
    }

    /** Removes consecutive identical control points (and trailing duplicate on closed curves) (#397). */
    public static List<BlockPos> deduplicatePoints(List<BlockPos> points, boolean closed) {
        List<BlockPos> result = new ArrayList<>();
        if (points == null) {
            return result;
        }
        for (BlockPos pt : points) {
            if (pt == null) {
                continue;
            }
            if (result.isEmpty() || !result.get(result.size() - 1).equals(pt)) {
                result.add(pt.immutable());
            }
        }
        if (closed && result.size() >= 2 && result.get(result.size() - 1).equals(result.get(0))) {
            result.remove(result.size() - 1);
        }
        return result;
    }

    private static double[] toDouble(BlockPos p) {
        return new double[] { p.getX(), p.getY(), p.getZ() };
    }

    private static double distance(double[] a, double[] b) {
        double dx = b[0] - a[0];
        double dy = b[1] - a[1];
        double dz = b[2] - a[2];
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static double[] lerpPoint(double[] a, double[] b, double ta, double tb, double t) {
        double denom = tb - ta;
        double w = Math.abs(denom) < 1e-9 ? 0.0 : (t - ta) / denom;
        return new double[] {
            a[0] + (b[0] - a[0]) * w,
            a[1] + (b[1] - a[1]) * w,
            a[2] + (b[2] - a[2]) * w
        };
    }

    private static double[] evalCatmullRom(
            double[] p0, double[] p1, double[] p2, double[] p3,
            double t0, double t1, double t2, double t3, double t) {
        double[] a1 = lerpPoint(p0, p1, t0, t1, t);
        double[] a2 = lerpPoint(p1, p2, t1, t2, t);
        double[] a3 = lerpPoint(p2, p3, t2, t3, t);
        double[] b1 = lerpPoint(a1, a2, t0, t2, t);
        double[] b2 = lerpPoint(a2, a3, t1, t3, t);
        return lerpPoint(b1, b2, t1, t2, t);
    }

    private static void appendBresenham3D(
            int x0, int y0, int z0,
            int x1, int y1, int z1,
            List<BlockPos> brush,
            Set<BlockPos> out,
            int maxCells) {
        long dx = Math.abs((long) x1 - x0);
        long dy = Math.abs((long) y1 - y0);
        long dz = Math.abs((long) z1 - z0);
        int sx = Integer.compare(x1, x0);
        int sy = Integer.compare(y1, y0);
        int sz = Integer.compare(z1, z0);
        long x = x0;
        long y = y0;
        long z = z0;
        stamp(out, brush, x, y, z, maxCells);
        if (dx >= dy && dx >= dz) {
            long p1 = 2L * dy - dx;
            long p2 = 2L * dz - dx;
            for (long step = 0; step < dx && out.size() < maxCells; step++) {
                x += sx;
                if (p1 >= 0) {
                    y += sy;
                    p1 -= 2L * dx;
                }
                if (p2 >= 0) {
                    z += sz;
                    p2 -= 2L * dx;
                }
                p1 += 2L * dy;
                p2 += 2L * dz;
                stamp(out, brush, x, y, z, maxCells);
            }
        } else if (dy >= dx && dy >= dz) {
            long p1 = 2L * dx - dy;
            long p2 = 2L * dz - dy;
            for (long step = 0; step < dy && out.size() < maxCells; step++) {
                y += sy;
                if (p1 >= 0) {
                    x += sx;
                    p1 -= 2L * dy;
                }
                if (p2 >= 0) {
                    z += sz;
                    p2 -= 2L * dy;
                }
                p1 += 2L * dx;
                p2 += 2L * dz;
                stamp(out, brush, x, y, z, maxCells);
            }
        } else {
            long p1 = 2L * dy - dz;
            long p2 = 2L * dx - dz;
            for (long step = 0; step < dz && out.size() < maxCells; step++) {
                z += sz;
                if (p1 >= 0) {
                    y += sy;
                    p1 -= 2L * dz;
                }
                if (p2 >= 0) {
                    x += sx;
                    p2 -= 2L * dz;
                }
                p1 += 2L * dy;
                p2 += 2L * dx;
                stamp(out, brush, x, y, z, maxCells);
            }
        }
    }

    private static void stamp(Set<BlockPos> out, List<BlockPos> brush, long x, long y, long z, int maxCells) {
        for (BlockPos off : brush) {
            if (out.size() >= maxCells) {
                return;
            }
            long bx = x + off.getX();
            long by = y + off.getY();
            long bz = z + off.getZ();
            if (bx < MIN_HORIZONTAL || bx > MAX_HORIZONTAL
                    || bz < MIN_HORIZONTAL || bz > MAX_HORIZONTAL
                    || by < Integer.MIN_VALUE || by > Integer.MAX_VALUE) {
                continue;
            }
            out.add(new BlockPos((int) bx, (int) by, (int) bz));
        }
    }

    public static EditOperation line(
            ServerLevel level,
            BlockPos start,
            Direction direction,
            int length,
            BlockPattern pattern,
            RandomSource random) {
        return line(level, start, direction, length, 1, pattern, random);
    }

    /** Places a directional line of exact {@code length} and perpendicular disc {@code thickness} (#397). */
    public static EditOperation line(
            ServerLevel level,
            BlockPos start,
            Direction direction,
            int length,
            int thickness,
            BlockPattern pattern,
            RandomSource random) {
        return applyCells(level, start, lineCells(direction, length, thickness), pattern, random);
    }

    /** Applies {@code pattern} to absolute cell coordinates after verifying every in-height chunk is loaded (#397). */
    public static EditOperation applyAbsoluteCells(
            ServerLevel level,
            List<BlockPos> cells,
            BlockPattern pattern,
            RandomSource random) {
        if (cells.isEmpty()) {
            return new EditOperation(level.dimension(), List.of());
        }
        if (!areAbsoluteCellsLoaded(level, cells)) {
            throw new IllegalStateException("Target spans unloaded chunks.");
        }
        EditSession changes = EditSession.fill(level);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (BlockPos cell : cells) {
            pos.set(cell);
            if (level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos)) {
                continue;
            }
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
        List<BlockPos> absolute = new ArrayList<>(cells.size());
        for (BlockPos cell : cells) {
            long ax = (long) origin.getX() + cell.getX();
            long ay = (long) origin.getY() + cell.getY();
            long az = (long) origin.getZ() + cell.getZ();
            if (ax < MIN_HORIZONTAL || ax > MAX_HORIZONTAL
                    || az < MIN_HORIZONTAL || az > MAX_HORIZONTAL
                    || ay < Integer.MIN_VALUE || ay > Integer.MAX_VALUE) {
                continue;
            }
            absolute.add(new BlockPos((int) ax, (int) ay, (int) az));
        }
        return applyAbsoluteCells(level, absolute, pattern, random);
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
