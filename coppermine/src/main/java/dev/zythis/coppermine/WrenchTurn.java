package dev.zythis.coppermine;

import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.Vec3;

/**
 * Nine-region wrench turns (#400). The clicked face is split into a 3x3 grid as the player sees it, and the region picks
 * one quarter turn. An edge pushes that side of the block away, so the opposite face comes toward the player. The centre
 * turns the block clockwise about the face. A corner tips the block up or down first, then left or right, both about the
 * axes the player started with. The result is one legal state, worked out without touching the world, so the client's
 * preview and the server's result agree.
 */
public final class WrenchTurn {
    private WrenchTurn() {}

    /** A third of a block either side of the centre line; a hit exactly on a boundary belongs to the middle. */
    static final double THIRD = 1 / 6d;

    public enum Region {
        UPPER_LEFT(0, 0), TOP(1, 0), UPPER_RIGHT(2, 0),
        LEFT(0, 1), CENTER(1, 1), RIGHT(2, 1),
        LOWER_LEFT(0, 2), BOTTOM(1, 2), LOWER_RIGHT(2, 2);

        public final int column, row;

        Region(int column, int row) {
            this.column = column;
            this.row = row;
        }

        static Region at(int column, int row) { return values()[row * 3 + column]; }
    }

    public enum Outcome {
        /** The block takes a new state. */
        TURNED,
        /** The block has a direction, but this turn leaves it as it is (an upright log turned about the vertical). */
        UNCHANGED,
        /** The turn would need a state the block can't take, such as a stair on its side, or one that can't stay put. */
        UNSUPPORTED,
        /** Nothing about the block points anywhere, so there is nothing to turn. */
        NOT_DIRECTIONAL
    }

    /**
     * The clicked face as the player sees it. {@code up} is the top of the player's view laid onto the face: straight up on
     * a side, away from the player on a top face and toward the player on a bottom face. {@code right} = up x normal.
     */
    public record Basis(Direction normal, Direction up, Direction right) {
        public static Basis of(Direction face, Direction playerFacing) {
            Direction facing = playerFacing.getAxis().isHorizontal() ? playerFacing : Direction.NORTH;
            Direction up = face.getAxis().isHorizontal() ? Direction.UP
                : face == Direction.UP ? facing : facing.getOpposite();
            return new Basis(face, up, cross(up, face));
        }

        /** The world point at the middle of {@code region} on this face of the block at {@code pos}; tests and previews aim with it. */
        public Vec3 aim(BlockPos pos, Region region) {
            double across = (region.column - 1) / 3d, upward = (1 - region.row) / 3d;
            Vec3 centre = Vec3.atCenterOf(pos);
            return centre.add(unit(normal).scale(.5)).add(unit(right).scale(across)).add(unit(up).scale(upward));
        }
    }

    /** What a click would do, and to what. {@code result} is the new state only when {@code outcome} is TURNED. */
    public record Plan(Region region, Basis basis, Turn turn, Outcome outcome, BlockState result) {}

    /** A quarter-turn rotation (or a composition of them) as the image of each of the six directions. */
    public static final class Turn {
        private final Direction[] image;

        private Turn(Direction[] image) { this.image = image; }

        /** A right-handed quarter turn about {@code axis}: looking back along it, counter-clockwise. */
        static Turn about(Direction axis) {
            var image = new Direction[6];
            for (var d : Direction.values()) image[d.ordinal()] = d.getAxis() == axis.getAxis() ? d : cross(axis, d);
            return new Turn(image);
        }

        public Direction apply(Direction d) { return image[d.ordinal()]; }

        Turn then(Turn next) {
            var image = new Direction[6];
            for (var d : Direction.values()) image[d.ordinal()] = next.apply(apply(d));
            return new Turn(image);
        }

        /** A turn that keeps up as up is a turn about the vertical, which every block already knows how to take. */
        boolean level() { return apply(Direction.UP) == Direction.UP; }

        Rotation rotation() {
            return switch (apply(Direction.NORTH)) {
                case EAST -> Rotation.CLOCKWISE_90;
                case SOUTH -> Rotation.CLOCKWISE_180;
                case WEST -> Rotation.COUNTERCLOCKWISE_90;
                default -> Rotation.NONE;
            };
        }
    }

    /** The region of the face under {@code hit}, as seen through {@code basis}. */
    public static Region region(Basis basis, BlockPos pos, Vec3 hit) {
        Vec3 offset = hit.subtract(Vec3.atCenterOf(pos));
        double across = offset.dot(unit(basis.right())), upward = offset.dot(unit(basis.up()));
        int column = across < -THIRD ? 0 : across > THIRD ? 2 : 1;
        int row = upward > THIRD ? 0 : upward < -THIRD ? 2 : 1;
        return Region.at(column, row);
    }

    /** The turn a region asks for. Corners tip first, then swing, both about the player's original axes. */
    public static Turn turn(Region region, Basis basis) {
        Turn vertical = switch (region.row) {
            case 0 -> Turn.about(basis.right().getOpposite()); // the top goes away: the bottom face comes toward the player
            case 2 -> Turn.about(basis.right());                // the bottom goes away: the top face comes toward the player
            default -> null;
        };
        Turn horizontal = switch (region.column) {
            case 0 -> Turn.about(basis.up().getOpposite());    // the left goes away: the right face comes toward the player
            case 2 -> Turn.about(basis.up());                   // the right goes away: the left face comes toward the player
            default -> null;
        };
        if (vertical == null && horizontal == null) return Turn.about(basis.normal().getOpposite()); // clockwise as seen
        if (vertical == null) return horizontal;
        return horizontal == null ? vertical : vertical.then(horizontal);
    }

    /** Plans a click on {@code face} at {@code hit} by a player facing {@code playerFacing}. Reads the world, never changes it. */
    public static Plan plan(BlockState state, LevelAccessor level, BlockPos pos, Direction face, Vec3 hit, Direction playerFacing) {
        var basis = Basis.of(face, playerFacing);
        var region = region(basis, pos, hit);
        var turn = turn(region, basis);
        if (!directional(state)) return new Plan(region, basis, turn, Outcome.NOT_DIRECTIONAL, null);
        BlockState next = OmniWrench.halved(state) ? null
            : turn.level() ? state.rotate(level, pos, turn.rotation()) : tilt(state, turn);
        if (next == null) return new Plan(region, basis, turn, Outcome.UNSUPPORTED, null);
        if (next.equals(state)) return new Plan(region, basis, turn, Outcome.UNCHANGED, null);
        if (!next.canSurvive(level, pos)) return new Plan(region, basis, turn, Outcome.UNSUPPORTED, null);
        return new Plan(region, basis, turn, Outcome.TURNED, next);
    }

    /** Orientation that a tip can't carry over: what a wall or floor attachment, a rail curve or a sign's angle means changes. */
    private static final Set<Property<?>> UNMODELED = Set.of(BlockStateProperties.ATTACH_FACE, BlockStateProperties.ROTATION_16,
        BlockStateProperties.RAIL_SHAPE, BlockStateProperties.RAIL_SHAPE_STRAIGHT, BlockStateProperties.ORIENTATION,
        BlockStateProperties.BELL_ATTACHMENT);

    static boolean directional(BlockState state) {
        for (var p : state.getProperties()) {
            if (p instanceof DirectionProperty || axis(p) || UNMODELED.contains(p) || p == BlockStateProperties.HALF) return true;
            if (p == BlockStateProperties.SLAB_TYPE && state.getValue(BlockStateProperties.SLAB_TYPE) != SlabType.DOUBLE) return true;
        }
        return !state.rotate(Rotation.CLOCKWISE_90).equals(state);
    }

    /** The block tipped over by {@code turn}, or null when it has no state for the result. */
    static BlockState tilt(BlockState state, Turn turn) {
        for (var p : state.getProperties()) if (UNMODELED.contains(p)) return null;
        var facing = BlockStateProperties.HORIZONTAL_FACING;
        var half = BlockStateProperties.HALF;
        BlockState next = state;
        Set<Property<?>> done = new java.util.HashSet<>();
        if (state.hasProperty(facing) && state.hasProperty(half)) {
            Direction back = turn.apply(state.getValue(facing));
            Direction base = turn.apply(state.getValue(half) == Half.BOTTOM ? Direction.DOWN : Direction.UP);
            if (state.hasProperty(BlockStateProperties.STAIRS_SHAPE)) {
                // A stair's step is an L of two solid faces, its back and its base, and either can become the other.
                Direction vertical = back.getAxis() == Direction.Axis.Y ? back : base.getAxis() == Direction.Axis.Y ? base : null;
                Direction horizontal = back.getAxis().isHorizontal() ? back : base.getAxis().isHorizontal() ? base : null;
                if (vertical == null || horizontal == null) return null;
                back = horizontal;
                base = vertical;
            } else if (back.getAxis() == Direction.Axis.Y || base.getAxis().isHorizontal()) return null;
            next = next.setValue(facing, back).setValue(half, base == Direction.DOWN ? Half.BOTTOM : Half.TOP);
            done.add(facing);
            done.add(half);
        }
        if (state.hasProperty(BlockStateProperties.SLAB_TYPE)) {
            var type = state.getValue(BlockStateProperties.SLAB_TYPE);
            if (type != SlabType.DOUBLE) {
                Direction base = turn.apply(type == SlabType.BOTTOM ? Direction.DOWN : Direction.UP);
                if (base.getAxis().isHorizontal()) return null;
                next = next.setValue(BlockStateProperties.SLAB_TYPE, base == Direction.DOWN ? SlabType.BOTTOM : SlabType.TOP);
            }
        }
        for (var p : state.getProperties()) {
            if (done.contains(p)) continue;
            if (p instanceof DirectionProperty direction) {
                Direction turned = turn.apply(state.getValue(direction));
                if (!direction.getPossibleValues().contains(turned)) return null;
                next = next.setValue(direction, turned);
            } else if (axis(p)) {
                next = turnAxis(next, state, p, turn);
                if (next == null) return null;
            }
        }
        return next;
    }

    @SuppressWarnings("unchecked")
    private static BlockState turnAxis(BlockState next, BlockState state, Property<?> p, Turn turn) {
        var axis = (EnumProperty<Direction.Axis>) p;
        var turned = turn.apply(Direction.fromAxisAndDirection(state.getValue(axis), Direction.AxisDirection.POSITIVE)).getAxis();
        return axis.getPossibleValues().contains(turned) ? next.setValue(axis, turned) : null;
    }

    private static boolean axis(Property<?> p) { return p instanceof EnumProperty<?> e && e.getValueClass() == Direction.Axis.class; }

    static Direction cross(Direction a, Direction b) {
        Vec3i x = a.getNormal(), y = b.getNormal();
        return Direction.fromDelta(x.getY() * y.getZ() - x.getZ() * y.getY(), x.getZ() * y.getX() - x.getX() * y.getZ(),
            x.getX() * y.getY() - x.getY() * y.getX());
    }

    private static Vec3 unit(Direction d) { return Vec3.atLowerCornerOf(d.getNormal()); }
}
