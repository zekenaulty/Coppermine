package dev.mycraft.copperline.worldedit.server;

import dev.mycraft.copperline.worldedit.server.pattern.BlockPattern;
import dev.mycraft.copperline.worldedit.server.undo.EditSession;
import dev.mycraft.copperline.worldedit.server.undo.EditOperation;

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
