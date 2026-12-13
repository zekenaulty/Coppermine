package dev.mycraft.copperline.worldedit.server.clipboard;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

public final class WorldEditClipboardTransforms {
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
