package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.DirectionalAxisKineticBlock;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import java.util.ArrayList;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The two-stage gear train lesson (#268). Rigs run along the X axis like the hydraulic reference drive: large cog A,
 * small cog B one block up and one across, large cog C on B's axle, small cog D one up and one back, then a gauge.
 */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class GearTrainGameTests {
    /** Where one rig's parts stand. The gauge always reads the far end. */
    private record Rig(BlockPos source, BlockPos a, BlockPos b, BlockPos c, BlockPos d, BlockPos gauge) {}

    private static void cog(ServerLevel level, BlockPos pos, boolean large) {
        level.setBlockAndUpdate(pos, (large ? AllBlocks.LARGE_COGWHEEL : AllBlocks.COGWHEEL).getDefaultState()
                .setValue(BlockStateProperties.AXIS, Direction.Axis.X));
    }

    private static void gauge(ServerLevel level, BlockPos pos) {
        level.setBlockAndUpdate(pos, AllBlocks.SPEEDOMETER.getDefaultState().setValue(BlockStateProperties.FACING, Direction.UP)
                .setValue(DirectionalAxisKineticBlock.AXIS_ALONG_FIRST_COORDINATE, true));
    }

    /** A two-stage train starting at {@code start}, driven from the west by a motor at {@code rpm}, or unpowered at 0. */
    private static Rig train(GameTestHelper h, BlockPos start, int rpm) {
        var level = h.getLevel();
        var source = h.absolutePos(start);
        var a = source.east();
        var b = a.above().south();
        var c = b.east();
        var d = c.above().north();
        var out = d.east();
        if (rpm != 0) RollCrusherGameTests.motor(level, source, Direction.EAST, rpm);
        cog(level, a, true);
        cog(level, b, false);
        cog(level, c, true);
        cog(level, d, false);
        gauge(level, out);
        return new Rig(source, a, b, c, d, out);
    }

    private static KineticBlockEntity kinetic(ServerLevel level, BlockPos pos) {
        return (KineticBlockEntity) level.getBlockEntity(pos);
    }

    private static float speed(GameTestHelper h, BlockPos pos) {
        var part = kinetic(h.getLevel(), pos);
        return part == null ? 0 : part.getSpeed();
    }

    private static ServerPlayer reader(GameTestHelper h, String name) {
        var p = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), name));
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COPPER_INGOT));
        return p;
    }

    /** Crouch-use copper on the gauge, as the quest card asks. */
    private static ServerPlayer read(GameTestHelper h, BlockPos gauge, String name) {
        var p = reader(h, name);
        p.setPos(gauge.getX() + .5, gauge.getY() + 1, gauge.getZ() + 1.5);
        HydraulicCommission.inspect(p, gauge);
        return p;
    }

    @GameTest(template = "test_room", timeoutTicks = 200)
    public static void twoStagesOnAnyDriveTeachTheLessonEitherWayRound(GameTestHelper h) {
        var forward = train(h, new BlockPos(1, 2, 1), 16);
        var backward = train(h, new BlockPos(1, 2, 5), -16);
        h.startSequence().thenWaitUntil(() -> {
            h.assertTrue(speed(h, forward.gauge()) == 64 && speed(h, backward.gauge()) == -64,
                    "gauges read " + speed(h, forward.gauge()) + " and " + speed(h, backward.gauge()) + ", not ±64");
        }).thenExecute(() -> {
            for (var rig : new Rig[] {forward, backward}) {
                var train = GearTrain.find(kinetic(h.getLevel(), rig.gauge()));
                h.assertTrue(train != null && train.input().getBlockPos().equals(rig.a()) && train.output().getBlockPos().equals(rig.d()),
                        "the train was not traced from its gauge through A to D");
                h.assertTrue(speed(h, rig.b()) == -2 * speed(h, rig.a()) && speed(h, rig.c()) == speed(h, rig.b())
                        && speed(h, rig.d()) == 4 * speed(h, rig.a()), "Create's own cog speeds disagree with the lesson");
                var p = read(h, rig.gauge(), rig == forward ? "Forward" : "Backward");
                h.assertTrue(Copperline.has(p, GearTrain.LESSON), "a two-stage train on a motor did not teach the lesson");
                h.assertTrue(IntegrationPlan.Mastery.GEAR_TRAIN.in(IntegrationPlan.Mastery.earned(p)),
                        "the lesson did not open the Compound Gearbox plans");
                h.assertTrue(!Copperline.has(p, "hydraulics/geared_line"), "a motor-driven train signed the water-wheel reading");
            }
        }).thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 200)
    public static void oneStageOrCogsOnOneAxleTeachNothing(GameTestHelper h) {
        var level = h.getLevel();
        // One stage: A meshes B, and the gauge sits on B's axle.
        var single = h.absolutePos(new BlockPos(1, 2, 1));
        RollCrusherGameTests.motor(level, single, Direction.EAST, 16);
        cog(level, single.east(), true);
        var b = single.east().above().south();
        cog(level, b, false);
        gauge(level, b.east());
        // Large and small cogs alternating on one axle: they share it and never mesh.
        var axle = h.absolutePos(new BlockPos(1, 2, 5));
        RollCrusherGameTests.motor(level, axle, Direction.EAST, 16);
        for (int i = 1; i <= 4; i++) cog(level, axle.east(i), i % 2 == 1);
        gauge(level, axle.east(5));
        h.startSequence().thenWaitUntil(() -> h.assertTrue(speed(h, b.east()) == -32 && speed(h, axle.east(5)) == 16,
                "rigs not running: " + speed(h, b.east()) + ", " + speed(h, axle.east(5))))
                .thenExecute(() -> {
                    h.assertTrue(!Copperline.has(read(h, b.east(), "OneStage"), GearTrain.LESSON), "one stage taught two");
                    h.assertTrue(!Copperline.has(read(h, axle.east(5), "OneAxle"), GearTrain.LESSON), "coaxial cogs counted as meshing");
                }).thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 200)
    public static void aTrainDrivenFromItsFastEndTeachesNothing(GameTestHelper h) {
        var level = h.getLevel();
        var rig = train(h, new BlockPos(1, 2, 1), 0);
        // Drive D from the east and read the slow end on A's axle instead.
        level.removeBlock(rig.gauge(), false);
        RollCrusherGameTests.motor(level, rig.gauge(), Direction.WEST, 16);
        gauge(level, rig.source());
        h.startSequence().thenWaitUntil(() -> h.assertTrue(Math.abs(speed(h, rig.source())) == 4,
                "the reducing train reads " + speed(h, rig.source())))
                .thenExecute(() -> h.assertTrue(!Copperline.has(read(h, rig.source(), "SlowEnd"), GearTrain.LESSON),
                        "a speed-reducing train taught the speed-up lesson"))
                .thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 200)
    public static void stoppedOrOverstressedTrainsTeachNothing(GameTestHelper h) {
        var unpowered = train(h, new BlockPos(1, 2, 1), 0);
        var loaded = train(h, new BlockPos(1, 2, 5), 16);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(speed(h, loaded.gauge()) == 64, "the powered rig never ran"))
                .thenExecute(() -> {
                    h.assertTrue(!Copperline.has(read(h, unpowered.gauge(), "Unpowered"), GearTrain.LESSON),
                            "an unpowered train taught the lesson");
                    // Create stops an overstressed network's parts. Report the load the gauge would see.
                    var meter = kinetic(h.getLevel(), loaded.gauge());
                    meter.updateFromNetwork(1, 2, 6);
                    h.assertTrue(meter.isOverStressed() && GearTrain.find(meter) == null, "an overstressed train was traced");
                    h.assertTrue(!Copperline.has(read(h, loaded.gauge(), "Overloaded"), GearTrain.LESSON),
                            "an overstressed train taught the lesson");
                }).thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 200)
    public static void aCompoundGearboxIsNotTheLesson(GameTestHelper h) {
        var level = h.getLevel();
        var motor = h.absolutePos(new BlockPos(1, 2, 3));
        var box = motor.east();
        var out = box.east();
        RollCrusherGameTests.motor(level, motor, Direction.EAST, 16);
        level.setBlockAndUpdate(box, CompoundGearboxContent.TIERS.get(1).get().defaultBlockState()
                .setValue(CompoundGearboxBlock.FACING, Direction.EAST));
        gauge(level, out);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(speed(h, out) == 64, "the 4× case reads " + speed(h, out)))
                .thenExecute(() -> h.assertTrue(!Copperline.has(read(h, out, "CasedGears"), GearTrain.LESSON),
                        "a Compound Gearbox stood in for the cogs"))
                .thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void plansNeedTheLessonAndEarlierMakersKeepThem(GameTestHelper h) {
        var level = h.getLevel();
        var plan = (IntegrationPlan) level.getRecipeManager().byKey(Copperline.id("integration/compound_gearbox")).orElseThrow().value();
        var laid = new ArrayList<ItemStack>();
        for (var part : plan.shape().getIngredients())
            laid.add(part.getItems().length == 0 ? ItemStack.EMPTY : part.getItems()[0].copyWithCount(1));
        var input = CraftingInput.of(plan.shape().getWidth(), plan.shape().getHeight(), laid);
        h.assertTrue(level.getRecipeManager().getRecipeFor(IntegrationContent.PLANS.get(), input, level)
                .map(r -> r.value() == plan).orElse(false), "the laid-out parts do not find the Compound Gearbox plan");

        var newcomer = reader(h, "Newcomer");
        h.assertTrue(plan.blockers(IntegrationPlan.Mastery.earned(newcomer), input, level.registryAccess())
                == IntegrationPlan.Mastery.GEAR_TRAIN.bit, "the plan opened without the lesson");
        GearTrain.creditEarlierMakers(newcomer);
        h.assertTrue(!Copperline.has(newcomer, GearTrain.LESSON), "a player who never made a gearbox was credited");
        Copperline.record(newcomer, GearTrain.LESSON);
        h.assertTrue(plan.blockers(IntegrationPlan.Mastery.earned(newcomer), input, level.registryAccess()) == 0,
                "the lesson did not open the plan");
        h.assertTrue((Copperline.data(newcomer).getInt("FabricationKnowledge") & IntegrationPlan.Mastery.GEAR_TRAIN.bit) != 0,
                "the plan is not kept in fabrication knowledge");

        // A save from before #268: this player crafted a gearbox at a crafting table and logs in again.
        var maker = reader(h, "EarlyMaker");
        maker.getStats().setValue(maker, Stats.ITEM_CRAFTED.get(CompoundGearboxContent.TIERS.get(3).get().asItem()), 1);
        GearTrain.creditEarlierMakers(maker);
        h.assertTrue(Copperline.has(maker, GearTrain.LESSON)
                && plan.blockers(IntegrationPlan.Mastery.earned(maker), input, level.registryAccess()) == 0,
                "an earlier gearbox maker lost the plans");
        h.succeed();
    }
}
