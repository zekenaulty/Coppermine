package dev.zythis.coppermine;

import com.simibubi.create.content.kinetics.RotationPropagator;
import com.simibubi.create.content.kinetics.base.IRotate;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.simpleRelays.ICogWheel;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The two-stage gear train lesson (#268). A Speedometer or Stressometer reading signs it when Create's own drive path,
 * followed from the gauge back to its source, runs through large cog A meshing small cog B, B on one axle with large
 * cog C, and C meshing small cog D. D then turns at four times A's speed, in A's direction. The lesson opens the
 * Compound Gearbox plans, so the packed gearing comes after the player has built the real thing.
 */
public final class GearTrain {
    static final String LESSON = "hydraulics/gear_train";
    /** Real drives are far shorter. This only stops a broken chain of sources from running on. */
    private static final int LONGEST_PATH = 1024;

    private GearTrain() {}

    /** The train found on a drive: its first large cog and its last small cog. */
    record Found(KineticBlockEntity input, KineticBlockEntity output) {
        String reading() {
            return "Two-stage gear train: the first large cog turns at " + rpm(input) + " RPM and the last small cog at "
                    + rpm(output) + " RPM, four times as fast and the same way round.";
        }
    }

    /**
     * Create's source path from {@code part} back to the generator driving it, {@code part} first. Each entry received
     * its rotation from the next one. Empty when the path leaves loaded chunks or never reaches a generator.
     */
    static List<KineticBlockEntity> path(KineticBlockEntity part) {
        var level = part.getLevel();
        if (level == null) return List.of();
        var path = new ArrayList<KineticBlockEntity>();
        var seen = new HashSet<BlockPos>();
        for (KineticBlockEntity at = part; path.size() < LONGEST_PATH && seen.add(at.getBlockPos()); ) {
            path.add(at);
            if (!at.hasSource()) return path;
            var from = at.source;
            if (!level.isLoaded(from) || !(level.getBlockEntity(from) instanceof KineticBlockEntity next)) return List.of();
            at = next;
        }
        return List.of();
    }

    /** The first two-stage speed-up train on {@code gauge}'s drive, nearest the gauge, or null. */
    static Found find(KineticBlockEntity gauge) {
        if (!HydraulicCommission.running(gauge)) return null;
        var path = path(gauge);
        for (int i = 0; i + 3 < path.size(); i++) {
            var d = path.get(i);
            var c = path.get(i + 1);
            var b = path.get(i + 2);
            var a = path.get(i + 3);
            if (mesh(c, d) && axle(b, c) && mesh(a, b) && d.getSpeed() == 4 * a.getSpeed()) return new Found(a, d);
        }
        return null;
    }

    /** {@code large} drives {@code small} tooth to tooth: diagonal neighbours on parallel axles, twice as fast, reversed. */
    static boolean mesh(KineticBlockEntity large, KineticBlockEntity small) {
        BlockState from = large.getBlockState(), to = small.getBlockState();
        if (!ICogWheel.isLargeCog(from) || !ICogWheel.isSmallCog(to)) return false;
        var axis = axis(from);
        if (axis == null || axis != axis(to)) return false;
        var step = small.getBlockPos().subtract(large.getBlockPos());
        for (var each : Direction.Axis.values())
            if (Math.abs(each.choose(step.getX(), step.getY(), step.getZ())) != (each == axis ? 0 : 1)) return false;
        return large.getSpeed() != 0 && small.getSpeed() == -2 * large.getSpeed() && RotationPropagator.isConnected(large, small);
    }

    /** {@code small} turns {@code large} through their shared axle: the next block along it, at the same speed. */
    static boolean axle(KineticBlockEntity small, KineticBlockEntity large) {
        BlockState from = small.getBlockState(), to = large.getBlockState();
        if (!ICogWheel.isSmallCog(from) || !ICogWheel.isLargeCog(to)) return false;
        var axis = axis(from);
        if (axis == null || axis != axis(to)) return false;
        var step = large.getBlockPos().subtract(small.getBlockPos());
        if (step.distManhattan(BlockPos.ZERO) != 1 || axis.choose(step.getX(), step.getY(), step.getZ()) == 0) return false;
        return small.getSpeed() != 0 && large.getSpeed() == small.getSpeed() && RotationPropagator.isConnected(small, large);
    }

    private static Direction.Axis axis(BlockState state) {
        return state.getBlock() instanceof IRotate rotate ? rotate.getRotationAxis(state) : null;
    }

    private static String rpm(KineticBlockEntity part) {
        return String.valueOf(Math.round(Math.abs(part.getSpeed())));
    }

    /**
     * Saves from before #268 keep the plan. Anyone who already crafted a Compound Gearbox has the lesson. Since then a
     * gearbox can only be made from a plan that needs it, so the crafting record cannot grant it any other way.
     */
    static void creditEarlierMakers(ServerPlayer player) {
        if (Copperline.has(player, LESSON)) return;
        for (var tier : CompoundGearboxContent.TIERS) {
            if (player.getStats().getValue(Stats.ITEM_CRAFTED.get(tier.get().asItem())) > 0) {
                Copperline.record(player, LESSON);
                return;
            }
        }
    }
}
