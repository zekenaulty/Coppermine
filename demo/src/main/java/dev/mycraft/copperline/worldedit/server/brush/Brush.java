package dev.mycraft.copperline.worldedit.server.brush;

import dev.mycraft.copperline.worldedit.server.pattern.BlockMask;
import dev.mycraft.copperline.worldedit.server.pattern.BlockPattern;
import dev.mycraft.copperline.worldedit.server.undo.EditOperation;
import dev.mycraft.copperline.worldedit.server.undo.EditSession;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;

import java.util.ArrayList;
import java.util.List;

/** One stroke of a brush at a target block. Every stroke is a single undo step. */
public sealed interface Brush {
    EditOperation apply(ServerLevel level, BlockPos target, BlockMask mask, RandomSource random);

    /** Positions the stroke may touch, for the server's volume limit. */
    long reach();

    String describe();

    /** A solid ball, or its one-block shell. */
    record Sphere(BlockPattern pattern, String patternText, int radius, boolean hollow) implements Brush {
        public EditOperation apply(ServerLevel level, BlockPos target, BlockMask mask, RandomSource random) {
            var session = EditSession.fill(level);
            double outer = (radius + 0.5) * (radius + 0.5), inner = (radius - 0.5) * (radius - 0.5);
            for (var pos : BlockPos.betweenClosed(target.offset(-radius, -radius, -radius), target.offset(radius, radius, radius))) {
                double d = pos.distSqr(target);
                if (d > outer || (hollow && d < inner) || !inWorld(level, pos)) continue;
                if (mask.test(level.getBlockState(pos))) session.set(pos.immutable(), pattern.pick(random));
            }
            return session.commit();
        }

        public long reach() {
            long side = 2L * radius + 1;
            return side * side * side;
        }

        public String describe() {
            return (hollow ? "hollow " : "") + "sphere of " + patternText + ", radius " + radius;
        }
    }

    /** An upright disc stack rising from the target. */
    record Cylinder(BlockPattern pattern, String patternText, int radius, int height, boolean hollow) implements Brush {
        public EditOperation apply(ServerLevel level, BlockPos target, BlockMask mask, RandomSource random) {
            var session = EditSession.fill(level);
            double outer = (radius + 0.5) * (radius + 0.5), inner = (radius - 0.5) * (radius - 0.5);
            for (int dx = -radius; dx <= radius; dx++)
                for (int dz = -radius; dz <= radius; dz++) {
                    double d = dx * dx + dz * dz;
                    if (d > outer || (hollow && d < inner)) continue;
                    for (int dy = 0; dy < height; dy++) {
                        var pos = target.offset(dx, dy, dz);
                        if (inWorld(level, pos) && mask.test(level.getBlockState(pos))) session.set(pos, pattern.pick(random));
                    }
                }
            return session.commit();
        }

        public long reach() {
            long side = 2L * radius + 1;
            return side * side * height;
        }

        public String describe() {
            return (hollow ? "hollow " : "") + "cylinder of " + patternText + ", radius " + radius + ", height " + height;
        }
    }

    /** Repaints only the exposed skin of whatever lies within the radius: blocks with open air beside them. */
    record Paint(BlockPattern pattern, String patternText, int radius) implements Brush {
        public EditOperation apply(ServerLevel level, BlockPos target, BlockMask mask, RandomSource random) {
            var session = EditSession.fill(level);
            double outer = (radius + 0.5) * (radius + 0.5);
            var side = new BlockPos.MutableBlockPos();
            for (var pos : BlockPos.betweenClosed(target.offset(-radius, -radius, -radius), target.offset(radius, radius, radius))) {
                if (pos.distSqr(target) > outer || !inWorld(level, pos)) continue;
                var state = level.getBlockState(pos);
                if (state.isAir() || !state.getFluidState().isEmpty() || !mask.test(state)) continue;
                boolean exposed = false;
                for (var dir : Direction.values())
                    if (level.getBlockState(side.setWithOffset(pos, dir)).isAir()) { exposed = true; break; }
                if (exposed) session.set(pos.immutable(), pattern.pick(random));
            }
            return session.commit();
        }

        public long reach() {
            long side = 2L * radius + 1;
            return side * side * side;
        }

        public String describe() {
            return "paint " + patternText + ", radius " + radius;
        }
    }

    /** Softens terrain: blurs the ground height across a disc, keeping each column's surface block on top. */
    record Smooth(int radius, int iterations) implements Brush {
        public EditOperation apply(ServerLevel level, BlockPos target, BlockMask mask, RandomSource random) {
            int size = 2 * radius + 1, top = target.getY() + radius, bottom = target.getY() - radius;
            int[][] height = new int[size][size];
            boolean[][] disc = new boolean[size][size];
            double outer = (radius + 0.5) * (radius + 0.5);
            for (int i = 0; i < size; i++)
                for (int j = 0; j < size; j++) {
                    int dx = i - radius, dz = j - radius;
                    disc[i][j] = dx * dx + dz * dz <= outer;
                    height[i][j] = surface(level, target.getX() + dx, target.getZ() + dz, top, bottom);
                }
            int[][] smooth = height;
            for (int n = 0; n < iterations; n++) {
                int[][] next = new int[size][size];
                for (int i = 0; i < size; i++)
                    for (int j = 0; j < size; j++) {
                        if (smooth[i][j] == NONE) { next[i][j] = NONE; continue; }
                        int sum = 0, count = 0;
                        for (int a = -1; a <= 1; a++)
                            for (int b = -1; b <= 1; b++) {
                                int x = i + a, z = j + b;
                                if (x < 0 || z < 0 || x >= size || z >= size || smooth[x][z] == NONE) continue;
                                sum += smooth[x][z];
                                count++;
                            }
                        next[i][j] = Math.round((float) sum / count);
                    }
                smooth = next;
            }
            var session = EditSession.copy(level);
            for (int i = 0; i < size; i++)
                for (int j = 0; j < size; j++) {
                    int from = height[i][j], to = smooth[i][j];
                    if (!disc[i][j] || from == NONE || from == to) continue;
                    int x = target.getX() + i - radius, z = target.getZ() + j - radius;
                    var surfaceState = level.getBlockState(new BlockPos(x, from, z));
                    var fill = level.getBlockState(new BlockPos(x, from - 1, z));
                    if (fill.isAir()) fill = surfaceState;
                    if (!mask.test(surfaceState) || level.getBlockState(new BlockPos(x, from + 1, z)).is(BlockTags.LOGS)) continue;
                    if (to < from) {
                        for (int y = to + 1; y <= from + 1; y++) {
                            var at = new BlockPos(x, y, z);
                            if (y == from + 1 && !level.getBlockState(at).canBeReplaced()) continue;
                            session.set(at, Blocks.AIR.defaultBlockState());
                        }
                        session.set(new BlockPos(x, to, z), surfaceState);
                    } else {
                        session.set(new BlockPos(x, from, z), fill);
                        for (int y = from + 1; y <= to; y++) session.set(new BlockPos(x, y, z), y == to ? surfaceState : fill);
                    }
                }
            return session.commit();
        }

        public long reach() {
            long side = 2L * radius + 1;
            return side * side * side;
        }

        public String describe() {
            return "smooth, radius " + radius + ", " + iterations + (iterations == 1 ? " pass" : " passes");
        }
    }

    /** Scatters trees, or any other configured feature, over the ground within the radius. */
    record Trees(Holder<ConfiguredFeature<?, ?>> feature, String featureText, int radius, int count) implements Brush {
        public EditOperation apply(ServerLevel level, BlockPos target, BlockMask mask, RandomSource random) {
            List<BlockPos> bases = new ArrayList<>();
            for (int n = 0; n < count * 4 && bases.size() < count; n++) {
                double angle = random.nextDouble() * Math.PI * 2, distance = Math.sqrt(random.nextDouble()) * radius;
                int x = target.getX() + (int) Math.round(Math.cos(angle) * distance);
                int z = target.getZ() + (int) Math.round(Math.sin(angle) * distance);
                int y = surface(level, x, z, target.getY() + radius, target.getY() - radius);
                if (y == NONE || !mask.test(level.getBlockState(new BlockPos(x, y, z)))) continue;
                var base = new BlockPos(x, y + 1, z);
                if (bases.stream().noneMatch(b -> b.distSqr(base) < 9)) bases.add(base);
            }
            return WorldEditTrees.grow(level, feature, bases, random);
        }

        public long reach() {
            return WorldEditTrees.reach(radius);
        }

        public String describe() {
            return count + " " + featureText + " within " + radius;
        }
    }

    int NONE = Integer.MIN_VALUE;

    /** The highest ground block in the column between the bounds: solid, dry, and not foliage or a trunk. */
    static int surface(ServerLevel level, int x, int z, int top, int bottom) {
        var pos = new BlockPos.MutableBlockPos(x, Math.min(top, level.getMaxBuildHeight() - 1), z);
        for (; pos.getY() >= Math.max(bottom, level.getMinBuildHeight()); pos.move(Direction.DOWN))
            if (ground(level.getBlockState(pos))) return pos.getY();
        return NONE;
    }

    static boolean ground(BlockState state) {
        return !state.isAir() && state.getFluidState().isEmpty() && !state.canBeReplaced()
            && !state.is(BlockTags.LEAVES) && !state.is(BlockTags.LOGS);
    }

    static boolean inWorld(ServerLevel level, BlockPos pos) {
        return !level.isOutsideBuildHeight(pos) && level.getWorldBorder().isWithinBounds(pos);
    }
}
