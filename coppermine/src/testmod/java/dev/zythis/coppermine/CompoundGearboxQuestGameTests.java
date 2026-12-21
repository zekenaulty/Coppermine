package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.api.stress.BlockStressValues;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The existing hydraulic drawings still require four actual water-driven sources. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class CompoundGearboxQuestGameTests {
    private static void verifyBank(GameTestHelper helper, BlockPos first, BlockPos box, BlockPos gauge,
                                   boolean large, int wheels) {
        var level = helper.getLevel();
        var meter = HydraulicRigGameTests.meter(level, gauge);
        int rpm = large ? 4 : 8;
        helper.assertTrue(meter != null && Math.abs(meter.getSpeed()) == 256,
                "compound gearbox has not delivered the real gauge's 256 RPM reading");
        var network = meter.getOrCreateNetwork();
        helper.assertTrue(network.sources.size() == wheels, "the gearbox changed the number of hydraulic sources");
        for (int index = 0; index < wheels; index++) {
            var wheel = HydraulicRigGameTests.wheel(level, first.east(index));
            helper.assertTrue(wheel != null && Math.abs(wheel.getGeneratedSpeed()) == rpm
                            && HydraulicCommission.waterDriven(wheel),
                    "wheel " + index + " is not generating from its own current");
            helper.assertTrue(network.sources.containsKey(wheel) && meter.network.equals(wheel.network),
                    "wheel " + index + " is missing from the gauge's actual source census");
        }
        float expectedCapacity = wheels * rpm * (float) BlockStressValues.getCapacity(
                large ? AllBlocks.LARGE_WATER_WHEEL.get() : AllBlocks.WATER_WHEEL.get());
        helper.assertTrue(meter.getNetworkCapacity() == expectedCapacity,
                "compound gearbox multiplied wheel capacity: " + meter.getNetworkCapacity() + " / " + expectedCapacity);
        var transmission = (CompoundGearboxEntity) level.getBlockEntity(box);
        helper.assertTrue(transmission != null && meter.network.equals(transmission.network)
                        && !transmission.isSource() && !network.sources.containsKey(transmission),
                "compound gearbox must transmit within the original hydraulic network");
    }

    private static IntegrationPlan plan(GameTestHelper helper, boolean heavy) {
        return (IntegrationPlan) helper.getLevel().getRecipeManager().byKey(
                Copperline.id("integration/" + (heavy ? "heavy_water_mill" : "compact_water_mill")))
                .orElseThrow().value();
    }

    private static void inspect(ServerPlayer player, BlockPos pos) {
        player.setPos(pos.getX() + .5, pos.getY() + 1, pos.getZ() + 1.5);
        Copperline.inspect(player, pos, InteractionHand.MAIN_HAND);
    }

    private static void inspectCompactedTrain(GameTestHelper helper, boolean large) {
        var level = helper.getLevel();
        var first = helper.absolutePos(new BlockPos(1, 18, 4));
        var fourth = first.east(3);
        var box = first.east(4);
        var gauge = box.east();
        int stages = large ? 6 : 5;
        HydraulicRigGameTests.flume(level, first.below(large ? 2 : 1).north(3), Direction.SOUTH, 4, 7);
        for (int index = 0; index < 3; index++) HydraulicRigGameTests.putWheel(level, first.east(index), large, false);
        // A shaft connects the three-wheel negative control. It becomes the fourth real wheel later.
        level.setBlockAndUpdate(fourth, AllBlocks.SHAFT.getDefaultState()
                .setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        level.setBlockAndUpdate(box, CompoundGearboxContent.TIERS.get(stages - 1).get().defaultBlockState()
                .setValue(CompoundGearboxBlock.FACING, Direction.EAST));
        HydraulicRigGameTests.gauge(level, gauge);
        var player = CopperlineGameTests.actor(level, new GameProfile(UUID.randomUUID(), large ? "CompoundHeavy" : "CompoundSurvey"));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COPPER_INGOT));
        helper.startSequence().thenWaitUntil(() -> verifyBank(helper, first, box, gauge, large, 3))
                .thenExecute(() -> {
                    inspect(player, first);
                    helper.assertTrue(Copperline.has(player, HydraulicCommission.TURN), "the live water wheel did not sign first turn");
                    inspect(player, gauge);
                    int earned = IntegrationPlan.Mastery.earned(player);
                    helper.assertTrue(!Copperline.has(player, HydraulicCommission.GEARED)
                                    && !Copperline.has(player, HydraulicCommission.HEAVY)
                                    && plan(helper, false).missing(earned) != 0 && plan(helper, true).missing(earned) != 0,
                            "256 RPM from only three wheels bypassed the existing four-wheel drawing requirement");
                    HydraulicRigGameTests.putWheel(level, fourth, large, false);
                }).thenWaitUntil(() -> verifyBank(helper, first, box, gauge, large, 4))
                .thenExecute(() -> {
                    inspect(player, gauge);
                    int earned = IntegrationPlan.Mastery.earned(player);
                    helper.assertTrue(Copperline.has(player, HydraulicCommission.TURN)
                                    && Copperline.has(player, HydraulicCommission.GEARED)
                                    && Copperline.has(player, HydraulicCommission.HEAVY) == large,
                            "the compound gearbox prevented the normal gauge inspection from signing the hydraulic drawings");
                    helper.assertTrue(plan(helper, false).missing(earned) == 0
                                    && (plan(helper, true).missing(earned) == 0) == large,
                            "the witnessed wheel bank did not open the matching Project Table plans");
                }).thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 420)
    public static void compoundFiveStageGaugeEarnsCompactDrawingFromFourActualWheels(GameTestHelper helper) {
        inspectCompactedTrain(helper, false);
    }

    @GameTest(template = "test_room", timeoutTicks = 420)
    public static void compoundSixStageGaugeEarnsBothDrawingsFromFourActualLargeWheels(GameTestHelper helper) {
        inspectCompactedTrain(helper, true);
    }
}
