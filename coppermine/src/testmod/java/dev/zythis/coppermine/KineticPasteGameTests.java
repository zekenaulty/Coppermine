package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * #299: a pasted Create machine starts its own network. Kinetic data saved at the source carries the old
 * network id and absolute source positions; keeping them tied the copy to the original's network.
 */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class KineticPasteGameTests {
    private static KineticBlockEntity kinetic(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof KineticBlockEntity kinetic ? kinetic : null;
    }

    private static String describe(KineticBlockEntity kinetic) {
        return kinetic == null ? "missing" : kinetic.getSpeed() + " RPM, source " + kinetic.source
            + ", network " + kinetic.network;
    }

    @GameTest(template = "test_room", timeoutTicks = 200)
    public static void aPastedShaftTrainRunsOnItsOwnNetwork(GameTestHelper h) {
        var level = h.getLevel();
        var motor = h.absolutePos(new BlockPos(1, 2, 1));
        var copy = motor.above(3);
        RollCrusherGameTests.motor(level, motor, Direction.EAST, 16);
        for (int i = 1; i <= 3; i++)
            level.setBlockAndUpdate(motor.east(i),
                AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        Long[] original = new Long[1];
        int[] members = new int[1];
        h.startSequence().thenWaitUntil(() -> {
            h.assertTrue(kinetic(level, motor.east(3)) != null && kinetic(level, motor.east(3)).getSpeed() == 16,
                "the original train is not turning: " + describe(kinetic(level, motor.east(3))));
        }).thenExecute(() -> {
            original[0] = kinetic(level, motor).network;
            members[0] = kinetic(level, motor).getOrCreateNetwork().members.size();
            HomeClone.cloneBlocks(level, motor, motor.east(3), motor, copy);
        }).thenWaitUntil(() -> {
            var root = kinetic(level, copy);
            h.assertTrue(root != null && root.getSpeed() == 16 && root.network != null
                && !root.network.equals(original[0]), "the pasted motor did not start its own network: " + describe(root));
            for (int i = 1; i <= 3; i++) {
                var shaft = kinetic(level, copy.east(i));
                h.assertTrue(shaft != null && shaft.getSpeed() == 16 && root.network.equals(shaft.network)
                    && copy.east(i - 1).equals(shaft.source),
                    "pasted shaft " + i + " is not driven from inside the copy: " + describe(shaft));
            }
            var source = kinetic(level, motor);
            h.assertTrue(source.network.equals(original[0])
                && source.getOrCreateNetwork().members.size() == members[0],
                "the paste changed the original network: " + source.getOrCreateNetwork().members.size()
                    + " members, was " + members[0]);
        }).thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 600)
    public static void adjacentLargeWaterWheelsSurviveACloneAndDriveTheirOwnNetwork(GameTestHelper h) {
        var level = h.getLevel();
        var first = h.absolutePos(new BlockPos(1, 12, 4));
        var copy = first.above(10);
        var min = first.offset(-1, -3, -4);
        var max = first.offset(4, 1, 4);
        HydraulicRigGameTests.flume(level, first.below(2).north(3), Direction.SOUTH, 4, 7);
        for (int i = 0; i < 4; i++) HydraulicRigGameTests.putWheel(level, first.east(i), true, false);
        var area = new AABB(min.getX(), min.getY(), min.getZ(), max.getX() + 1, copy.getY() + 4, max.getZ() + 1)
            .inflate(3);
        Long[] original = new Long[1];
        int[] members = new int[1];
        h.startSequence().thenWaitUntil(() -> {
            for (int i = 0; i < 4; i++) {
                var wheel = HydraulicRigGameTests.wheel(level, first.east(i));
                h.assertTrue(wheel != null && Math.abs(wheel.getSpeed()) == 4, "original wheel " + i + " is not turning: "
                    + describe(wheel));
            }
        }).thenExecute(() -> {
            original[0] = kinetic(level, first).network;
            members[0] = kinetic(level, first).getOrCreateNetwork().members.size();
            HomeClone.cloneBlocks(level, min, max, first, copy);
        }).thenIdle(100).thenWaitUntil(() -> {
            h.assertTrue(level.getEntitiesOfClass(ItemEntity.class, area).isEmpty(),
                "a wheel or its water popped into items: " + level.getEntitiesOfClass(ItemEntity.class, area));
            var root = HydraulicRigGameTests.wheel(level, copy);
            h.assertTrue(root != null && root.network != null && !root.network.equals(original[0]),
                "the copied wheels did not start their own network: " + describe(root));
            for (int i = 0; i < 4; i++) {
                h.assertTrue(level.getBlockState(copy.east(i)).is(AllBlocks.LARGE_WATER_WHEEL.get()),
                    "copied wheel " + i + " is gone: " + level.getBlockState(copy.east(i)));
                var wheel = HydraulicRigGameTests.wheel(level, copy.east(i));
                h.assertTrue(wheel != null && Math.abs(wheel.getSpeed()) == 4 && root.network.equals(wheel.network),
                    "copied wheel " + i + " is not on the copy's network: " + describe(wheel));
            }
            h.assertTrue(root.getOrCreateNetwork().sources.size() == 4,
                "the copy's network has " + root.getOrCreateNetwork().sources.size() + " driving wheels, expected 4");
            var source = kinetic(level, first);
            h.assertTrue(source.network.equals(original[0])
                && source.getOrCreateNetwork().members.size() == members[0],
                "the clone changed the original network: " + source.getOrCreateNetwork().members.size()
                    + " members, was " + members[0]);
        }).thenSucceed();
    }
}
