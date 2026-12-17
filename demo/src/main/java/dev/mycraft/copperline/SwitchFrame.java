package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix3f;
import org.joml.Vector3f;

/**
 * Panel-local space for a channel switch, in pixels. X runs left to right and Z top to bottom as the player
 * faces the panel; Y rises from the support. Sockets form a 4 by 4 grid; socket 0 is top left.
 */
public final class SwitchFrame {
    public static final float EDGE = 1, CELL = 3.5f, PLATE = 1;
    private SwitchFrame() {}

    /** Columns are the world directions of panel X, Y and Z. */
    public static Matrix3f basis(BlockState state) {
        var facing = state.getValue(FaceAttachedHorizontalDirectionalBlock.FACING);
        var face = state.getValue(FaceAttachedHorizontalDirectionalBlock.FACE);
        Direction out = switch (face) { case FLOOR -> Direction.UP; case CEILING -> Direction.DOWN; default -> facing; };
        // Walls read upright; on floors the top points away from the player, on ceilings toward them.
        Direction up = switch (face) { case FLOOR -> facing; case CEILING -> facing.getOpposite(); default -> Direction.UP; };
        var n = new Vector3f(out.getStepX(), out.getStepY(), out.getStepZ());
        var u = new Vector3f(up.getStepX(), up.getStepY(), up.getStepZ());
        var r = new Vector3f(u).cross(n);
        return new Matrix3f(r, n, u.negate());
    }

    /** The hit position in panel pixels. */
    public static Vector3f local(BlockState state, BlockPos pos, Vec3 hit) {
        var v = new Vector3f((float) (hit.x - pos.getX() - .5), (float) (hit.y - pos.getY() - .5), (float) (hit.z - pos.getZ() - .5));
        basis(state).transformTranspose(v);
        return v.add(.5f, .5f, .5f).mul(16);
    }

    /** The socket under a panel position, or -1 off the grid. */
    public static int socket(Vector3f local) {
        int col = (int) Math.floor((local.x - EDGE) / CELL), row = (int) Math.floor((local.z - EDGE) / CELL);
        return col < 0 || col > 3 || row < 0 || row > 3 ? -1 : row * 4 + col;
    }

    /** Panel pixel coordinates of a socket's center. */
    public static float centerX(int socket) { return EDGE + CELL * (socket % 4) + CELL / 2; }
    public static float centerZ(int socket) { return EDGE + CELL * (socket / 4) + CELL / 2; }

    /** The world position of a panel pixel, for tests and particles. */
    public static Vec3 world(BlockState state, BlockPos pos, float x, float y, float z) {
        var v = new Vector3f(x / 16 - .5f, y / 16 - .5f, z / 16 - .5f);
        basis(state).transform(v);
        return new Vec3(pos.getX() + .5 + v.x, pos.getY() + .5 + v.y, pos.getZ() + .5 + v.z);
    }

    static VoxelShape shape(BlockState state) {
        var a = world(state, BlockPos.ZERO, 1, 0, 1);
        var b = world(state, BlockPos.ZERO, 15, 3, 15);
        return Shapes.box(Math.min(a.x, b.x), Math.min(a.y, b.y), Math.min(a.z, b.z),
                Math.max(a.x, b.x), Math.max(a.y, b.y), Math.max(a.z, b.z));
    }
}
