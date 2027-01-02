package dev.zythis.coppermine;

import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.HashMap;
import java.util.PriorityQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Transient route, never a permit. Replan from the physical body after a load or a blocked step. */
final class BuilderMotion {
    enum Result { MOVING, BLOCKED, ARRIVED }
    private static final double REACH = 1.8;
    private static final double FLIGHT_TOLERANCE = .006;
    private static final int STRIKE = 8;
    private final ArrayDeque<BlockPos> steps = new ArrayDeque<>();
    private BlockPos destination;
    private boolean building, flying;
    private int windup, stalled, retries;
    private double closest;

    static boolean walkable(Level level, BlockPos p) {
        return free(level, p) && level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP);
    }

    private static boolean free(Level level, BlockPos p) {
        return level.hasChunkAt(p) && (!(level instanceof net.minecraft.server.level.ServerLevel server)
                || GolemOperator.ticking(server, p)) && level.getWorldBorder().isWithinBounds(p) && !level.isOutsideBuildHeight(p)
                && level.getBlockState(p).getCollisionShape(level, p).isEmpty() && level.getFluidState(p).isEmpty()
                // A fence or wall reaches half a block into the cell above it.
                && level.getBlockState(p.below()).getCollisionShape(level, p.below()).max(Direction.Axis.Y) <= 1;
    }

    private static boolean visible(MobileGolem body, Vec3 eyes, BlockPos goal) {
        var end = Vec3.atCenterOf(goal);
        if (!eyes.closerThan(end, REACH)) return false;
        var hit = body.level().clip(new ClipContext(eyes, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, body));
        return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(goal);
    }

    private boolean atGoal(MobileGolem body, BlockPos goal) {
        if (!building) return body.position().closerThan(Vec3.atBottomCenterOf(goal), .4);
        return !body.getBoundingBox().intersects(new AABB(goal))
                && (!high(body, goal) || body.getY() >= goal.getY() - .1)
                && visible(body, body.getEyePosition(), goal);
    }

    private static boolean high(MobileGolem body, BlockPos goal) {
        return (body.powerBits() & 8) != 0 && goal.getY() > body.home().getY() + 1;
    }

    boolean nextStepTicking(net.minecraft.server.level.ServerLevel level, BlockPos goal) {
        return !goal.equals(destination) || steps.isEmpty() || GolemOperator.ticking(level, steps.getFirst());
    }

    boolean ready(MobileGolem body, BlockPos goal) {
        return building && goal.equals(destination) && windup >= STRIKE && body.isAlive() && !body.isNoAi()
                && (body.onGround() || body.builderFlying()) && atGoal(body, goal);
    }

    Result travelTo(MobileGolem body, BlockPos goal, boolean working, boolean rotor) {
        if (body.isNoAi()) {
            windup = 0;
            hold(body);
            return Result.MOVING;
        }
        if (!goal.equals(destination) || building != working) {
            destination = goal;
            building = working;
            steps.clear();
            retries = windup = stalled = 0;
        }
        if (steps.isEmpty() && atGoal(body, goal) && (body.onGround() || body.builderFlying())) {
            hold(body);
            if (!building) return Result.ARRIVED;
            if (!turn(body, Vec3.atCenterOf(goal))) {
                windup = 0;
                return Result.MOVING;
            }
            if (++windup == STRIKE - 3) body.swing(InteractionHand.MAIN_HAND, true);
            return ready(body, goal) ? Result.ARRIVED : Result.MOVING;
        }
        windup = 0;
        if (steps.isEmpty() || stalled > 24) {
            if (stalled > 24) steps.clear();
            if (retries >= 3 && body.tripTicks() % 40 != 0) return Result.BLOCKED;
            retries++;
            if (!route(body, goal, rotor)) {
                hold(body);
                retries = 3;
                return Result.BLOCKED;
            }
            body.flightForBuild(flying);
            closest = Double.MAX_VALUE;
            stalled = 0;
        }
        var to = Vec3.atBottomCenterOf(steps.getFirst());
        var delta = to.subtract(body.position());
        double distance = delta.length();
        if (distance < (flying ? FLIGHT_TOLERANCE : .145)) {
            steps.removeFirst();
            closest = Double.MAX_VALUE;
            stalled = 0;
            if (steps.isEmpty()) hold(body);
        } else {
            if (distance + .025 < closest) {
                closest = distance;
                stalled = 0;
            } else stalled++;
            if (flying) {
                turn(body, to);
                body.setDeltaMovement(delta.normalize().scale(Math.min(.20, distance)));
            } else body.getMoveControl().setWantedPosition(to.x, to.y, to.z, 1.1);
        }
        return Result.MOVING;
    }

    private static void hold(MobileGolem body) {
        // Vanilla re-establishes ground contact on the downward part of the step.
        body.setDeltaMovement(0, body.builderFlying() ? 0 : body.getDeltaMovement().y, 0);
    }

    private static boolean turn(MobileGolem body, Vec3 point) {
        var delta = point.subtract(body.position());
        if (delta.horizontalDistanceSqr() < .01) return true;
        float yaw = (float)Math.toDegrees(Math.atan2(-delta.x, delta.z));
        float angle = Mth.approachDegrees(body.getYRot(), yaw, 32);
        body.setYRot(angle);
        body.setYBodyRot(angle);
        body.setYHeadRot(angle);
        body.getLookControl().setLookAt(point.x, point.y, point.z, 40, 40);
        return Math.abs(Mth.wrapDegrees(yaw - angle)) < 8;
    }

    private record Node(BlockPos pos, Node previous, int cost, int estimate) {}

    // A bounded search through loaded cells only. Walk along floors first. A rotor can also
    // climb vertically and cross unsupported space, with ordinary entity collision throughout.
    private boolean route(MobileGolem body, BlockPos goal, boolean rotor) {
        var level = body.level();
        // Flight can end a fraction below a waypoint. Tiny velocities are clipped by
        // living-entity travel. Finish that rise, if it is clear, before choosing a course.
        if (body.builderFlying()) {
            double rise = Math.ceil(body.getY()) - body.getY();
            // Entity.move ignores a step this small, which would leave the feet caught on the next block's rim.
            if (rise > 0 && rise < FLIGHT_TOLERANCE && level.noCollision(body, body.getBoundingBox().move(0, rise, 0)))
                body.setPos(body.getX(), Math.ceil(body.getY()), body.getZ());
        }
        var start = body.blockPosition();
        var queue = new PriorityQueue<>(Comparator.comparingInt(Node::estimate).thenComparingInt(Node::cost));
        var costs = new HashMap<BlockPos, Integer>();
        var first = new Node(start, null, 0, 0);
        // Resting on a pipe or slab, the feet share its cell. Lift clear before going anywhere else.
        if (rotor && !free(level, start) && free(level, start.above())) first = new Node(start.above(), first, 0, 0);
        queue.add(first);
        costs.put(first.pos(), 0);
        while (!queue.isEmpty() && costs.size() < 4096) {
            var node = queue.remove();
            var p = node.pos();
            if (node.cost() > costs.get(p)) continue;
            var eyes = Vec3.atBottomCenterOf(p).add(0, body.getEyeHeight(), 0);
            // A diagonal line through the exact edge of the preceding block can be clear
            // from the cell centre but occluded from the real approach. Choose a face instead.
            boolean adjacent = p.getX() == goal.getX() || p.getZ() == goal.getZ();
            boolean approach = adjacent && !p.equals(goal) && p.getY() >= goal.getY() - (high(body, goal) ? 0 : 1)
                    && visible(body, eyes, goal);
            if (building ? approach : p.equals(goal)) {
                flying = rotor && body.builderFlying();
                for (var n = node; n.previous() != null; n = n.previous()) {
                    steps.addFirst(n.pos());
                    if (rotor && !walkable(level, n.pos())) flying = true;
                }
                if (steps.isEmpty()) steps.add(p);
                return true;
            }
            for (var dir : Direction.values()) {
                if (!rotor && dir.getAxis().isVertical()) continue;
                var next = p.relative(dir);
                if (!rotor && !walkable(level, next)) {
                    if (free(level, p.above()) && walkable(level, next.above())) next = next.above();
                    else if (free(level, next) && walkable(level, next.below())) next = next.below();
                    else continue;
                }
                if (!next.closerThan(body.home(), CopperlineConfig.mobileRange() + 3) || !free(level, next)) continue;
                int cost = node.cost() + (rotor && !walkable(level, next) ? 12 : 10);
                if (cost >= costs.getOrDefault(next, Integer.MAX_VALUE)) continue;
                costs.put(next, cost);
                queue.add(new Node(next, node, cost, cost + (rotor ? 12 : 10) * next.distManhattan(goal)));
            }
        }
        return false;
    }
}
