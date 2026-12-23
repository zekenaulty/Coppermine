package dev.zythis.coppermine.worldedit.server.clipboard;

import dev.zythis.coppermine.worldedit.server.WorldEditLimits;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

public final class WorldEditClipboardTransforms {
    private static final long MIN_HORIZONTAL = -30_000_000L;
    private static final long MAX_HORIZONTAL = 29_999_999L;
    private static final long MIN_Y = -2048L;
    private static final long MAX_Y = 2047L;
    private static final int[] QUARTER_COS = { 1, 0, -1, 0 };
    private static final int[] QUARTER_SIN = { 0, 1, 0, -1 };

    private WorldEditClipboardTransforms() {
    }

    public enum MirrorPlane {
        XY,
        XZ,
        YZ
    }

    public static ClipboardData rotate(ClipboardData clipboard, Direction.Axis axis, int turns) {
        int normalized = Math.floorMod(turns, 4);
        if (normalized == 0) {
            return clipboard;
        }

        ClipboardData current = clipboard;
        for (int i = 0; i < normalized; i++) {
            current = rotate90(current, axis);
        }
        return current;
    }

    /**
     * Revolves {@code clipboard} into {@code count} copies spanning {@code totalDegrees} around {@code axis} through
     * its pivot (#397). Full-circle ({@code ±360°}) divides evenly by {@code count} without duplicating the seam;
     * partial arcs divide by {@code count - 1} to include both endpoints. Air never overwrites non-air blocks, and
     * block-entity NBT is cloned per placed cell so copies never alias.
     */
    public static ClipboardData revolve(
            ClipboardData clipboard,
            Direction.Axis axis,
            int count,
            double totalDegrees,
            boolean skipAir,
            int maxBlocks) {
        if (axis == null) {
            throw new IllegalArgumentException("Axis must not be null.");
        }
        if (count < 2) {
            throw new IllegalArgumentException("Count must be >= 2.");
        }
        if (!Double.isFinite(totalDegrees) || Math.abs(totalDegrees) < 1e-9 || Math.abs(totalDegrees) > 360.0) {
            throw new IllegalArgumentException("Angle must be between -360 and 360 degrees (non-zero).");
        }
        if (maxBlocks < 1) {
            throw new IllegalArgumentException("maxBlocks must be >= 1.");
        }

        List<ClipboardBlock> sourceBlocks = skipAir
                ? clipboard.getBlocks().stream().filter(b -> !b.state().isAir()).toList()
                : clipboard.getBlocks();
        if (sourceBlocks.isEmpty()) {
            return new ClipboardData(clipboard.getOrigin(), BlockPos.ZERO, List.of(), BlockPos.ZERO);
        }
        if (WorldEditLimits.boundingVolume(sourceBlocks.size(), count, 1L) > maxBlocks) {
            throw new IllegalStateException("Revolve exceeds worldEdit.maxBlocks.");
        }

        BlockPos pivot = clipboard.getPivotOffset();
        boolean fullCircle = Math.abs(Math.abs(totalDegrees) - 360.0) < 1e-9;
        double divisor = fullCircle ? count : (count - 1);
        Map<BlockPos, ClipboardBlock> merged = new LinkedHashMap<>();

        long minX = Long.MAX_VALUE;
        long minY = Long.MAX_VALUE;
        long minZ = Long.MAX_VALUE;
        long maxX = Long.MIN_VALUE;
        long maxY = Long.MIN_VALUE;
        long maxZ = Long.MIN_VALUE;

        for (int k = 0; k < count; k++) {
            double angleDeg = totalDegrees * k / divisor;
            double roundedQuarter = Math.round(angleDeg / 90.0);
            int quarter = Math.floorMod((int) roundedQuarter, 4);
            boolean exactQuarter = Math.abs(angleDeg - roundedQuarter * 90.0) < 1e-9;
            double cos = exactQuarter ? QUARTER_COS[quarter] : Math.cos(Math.toRadians(angleDeg));
            double sin = exactQuarter ? QUARTER_SIN[quarter] : Math.sin(Math.toRadians(angleDeg));
            Rotation rotation = switch (quarter) {
                case 1 -> Rotation.CLOCKWISE_90;
                case 2 -> Rotation.CLOCKWISE_180;
                case 3 -> Rotation.COUNTERCLOCKWISE_90;
                default -> Rotation.NONE;
            };

            for (ClipboardBlock block : sourceBlocks) {
                BlockPos offset = block.offset();
                double dx = (double) offset.getX() - pivot.getX();
                double dy = (double) offset.getY() - pivot.getY();
                double dz = (double) offset.getZ() - pivot.getZ();
                double rx = dx;
                double ry = dy;
                double rz = dz;
                switch (axis) {
                    case X -> {
                        ry = dy * cos - dz * sin;
                        rz = dy * sin + dz * cos;
                    }
                    case Y -> {
                        // Matches rotateOffset: clockwise when viewed from above (north -> east).
                        rx = dx * cos - dz * sin;
                        rz = dx * sin + dz * cos;
                    }
                    case Z -> {
                        rx = dx * cos - dy * sin;
                        ry = dx * sin + dy * cos;
                    }
                }
                long tx = (long) pivot.getX() + Math.round(rx);
                long ty = (long) pivot.getY() + Math.round(ry);
                long tz = (long) pivot.getZ() + Math.round(rz);
                if (tx < MIN_HORIZONTAL || tx > MAX_HORIZONTAL
                        || tz < MIN_HORIZONTAL || tz > MAX_HORIZONTAL
                        || ty < MIN_Y || ty > MAX_Y) {
                    throw new IllegalArgumentException("Revolved coordinates out of range.");
                }
                BlockPos target = new BlockPos((int) tx, (int) ty, (int) tz);
                BlockState rotatedState = axis == Direction.Axis.Y ? block.state().rotate(rotation) : block.state();
                ClipboardBlock existing = merged.get(target);
                if (existing == null || (existing.state().isAir() && !rotatedState.isAir())) {
                    merged.put(target, new ClipboardBlock(
                            target, rotatedState, block.data() == null ? null : block.data().copy()));
                    if (merged.size() > maxBlocks) {
                        throw new IllegalStateException("Revolve exceeds worldEdit.maxBlocks.");
                    }
                }
                minX = Math.min(minX, tx);
                minY = Math.min(minY, ty);
                minZ = Math.min(minZ, tz);
                maxX = Math.max(maxX, tx);
                maxY = Math.max(maxY, ty);
                maxZ = Math.max(maxZ, tz);
            }
        }

        if (merged.isEmpty()) {
            return new ClipboardData(clipboard.getOrigin(), BlockPos.ZERO, List.of(), BlockPos.ZERO);
        }
        long spanX = maxX - minX;
        long spanY = maxY - minY;
        long spanZ = maxZ - minZ;
        long newPivotX = (long) pivot.getX() - minX;
        long newPivotY = (long) pivot.getY() - minY;
        long newPivotZ = (long) pivot.getZ() - minZ;
        if (!fitsInInt(spanX, spanY, spanZ, newPivotX, newPivotY, newPivotZ)) {
            throw new IllegalArgumentException("Revolved clipboard bounds out of range.");
        }
        return recenter(clipboard, new ArrayList<>(merged.values()),
                (int) minX, (int) minY, (int) minZ, (int) maxX, (int) maxY, (int) maxZ);
    }

    private static boolean fitsInInt(long... values) {
        for (long v : values) {
            if (v < Integer.MIN_VALUE || v > Integer.MAX_VALUE) {
                return false;
            }
        }
        return true;
    }

    public static ClipboardData mirror(ClipboardData clipboard, MirrorPlane plane) {
        if (plane == null) {
            return clipboard;
        }

        BlockPos pivot = clipboard.getPivotOffset();
        List<ClipboardBlock> blocks = clipboard.getBlocks();
        List<ClipboardBlock> transformed = new ArrayList<>(blocks.size());

        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;

        for (ClipboardBlock block : blocks) {
            BlockPos offset = block.offset();
            BlockPos mirrored = mirrorOffset(offset, pivot, plane);
            transformed.add(block.moved(mirrored, mirrorState(block.state(), plane)));
            minX = Math.min(minX, mirrored.getX());
            minY = Math.min(minY, mirrored.getY());
            minZ = Math.min(minZ, mirrored.getZ());
            maxX = Math.max(maxX, mirrored.getX());
            maxY = Math.max(maxY, mirrored.getY());
            maxZ = Math.max(maxZ, mirrored.getZ());
        }

        return recenter(clipboard, transformed, minX, minY, minZ, maxX, maxY, maxZ);
    }

    private static ClipboardData rotate90(ClipboardData clipboard, Direction.Axis axis) {
        BlockPos pivot = clipboard.getPivotOffset();
        List<ClipboardBlock> blocks = clipboard.getBlocks();
        List<ClipboardBlock> rotated = new ArrayList<>(blocks.size());

        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;

        for (ClipboardBlock block : blocks) {
            BlockPos offset = block.offset();
            BlockPos rotatedOffset = rotateOffset(offset, pivot, axis);
            rotated.add(block.moved(rotatedOffset, rotateState(block.state(), axis, 1)));
            minX = Math.min(minX, rotatedOffset.getX());
            minY = Math.min(minY, rotatedOffset.getY());
            minZ = Math.min(minZ, rotatedOffset.getZ());
            maxX = Math.max(maxX, rotatedOffset.getX());
            maxY = Math.max(maxY, rotatedOffset.getY());
            maxZ = Math.max(maxZ, rotatedOffset.getZ());
        }

        return recenter(clipboard, rotated, minX, minY, minZ, maxX, maxY, maxZ);
    }

    private static ClipboardData recenter(
            ClipboardData clipboard,
            List<ClipboardBlock> blocks,
            int minX,
            int minY,
            int minZ,
            int maxX,
            int maxY,
            int maxZ) {
        if (blocks.isEmpty()) {
            return clipboard;
        }

        BlockPos shift = new BlockPos(-minX, -minY, -minZ);
        BlockPos newPivot = clipboard.getPivotOffset().offset(shift);
        BlockPos newMax = new BlockPos(maxX - minX, maxY - minY, maxZ - minZ);

        List<ClipboardBlock> shifted = new ArrayList<>(blocks.size());
        for (ClipboardBlock block : blocks) {
            shifted.add(block.moved(block.offset().offset(shift), block.state()));
        }

        return new ClipboardData(clipboard.getOrigin(), newMax, shifted, newPivot);
    }

    private static BlockPos rotateOffset(BlockPos offset, BlockPos pivot, Direction.Axis axis) {
        int dx = offset.getX() - pivot.getX();
        int dy = offset.getY() - pivot.getY();
        int dz = offset.getZ() - pivot.getZ();

        int rx = dx;
        int ry = dy;
        int rz = dz;

        switch (axis) {
            case X -> {
                ry = -dz;
                rz = dy;
            }
            case Y -> {
                // Clockwise seen from above, like Rotation.CLOCKWISE_90: north turns to east.
                rx = -dz;
                rz = dx;
            }
            case Z -> {
                rx = -dy;
                ry = dx;
            }
        }

        return new BlockPos(pivot.getX() + rx, pivot.getY() + ry, pivot.getZ() + rz);
    }

    /**
     * Turning about Y also turns stairs, doors, jigsaws and other facing states. Blocks have no
     * pitch or roll states, so X and Z turns move positions only.
     */
    public static BlockState rotateState(BlockState state, Direction.Axis axis, int turn) {
        if (axis != Direction.Axis.Y) {
            return state;
        }
        return state.rotate(turn > 0 ? Rotation.CLOCKWISE_90 : Rotation.COUNTERCLOCKWISE_90);
    }

    /** Vertical mirror planes mirror facing states; the horizontal XZ plane moves positions only. */
    public static BlockState mirrorState(BlockState state, MirrorPlane plane) {
        return switch (plane) {
            case XY -> state.mirror(Mirror.LEFT_RIGHT);
            case YZ -> state.mirror(Mirror.FRONT_BACK);
            case XZ -> state;
        };
    }

    private static BlockPos mirrorOffset(BlockPos offset, BlockPos pivot, MirrorPlane plane) {
        int x = offset.getX();
        int y = offset.getY();
        int z = offset.getZ();

        return switch (plane) {
            case XY -> new BlockPos(x, y, pivot.getZ() * 2 - z);
            case XZ -> new BlockPos(x, pivot.getY() * 2 - y, z);
            case YZ -> new BlockPos(pivot.getX() * 2 - x, y, z);
        };
    }
}
