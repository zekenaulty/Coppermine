package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.List;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.infrastructure.config.AllConfigs;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class CompoundGearboxGameTests {
    private static KineticBlockEntity kinetic(ServerLevel level, BlockPos pos) {
        return (KineticBlockEntity) level.getBlockEntity(pos);
    }

    private static void shaft(ServerLevel level, BlockPos pos, Direction.Axis axis) {
        level.setBlockAndUpdate(pos, AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, axis));
    }

    private static Direction side(Direction high) { return high.getAxis() == Direction.Axis.Y ? Direction.NORTH : Direction.UP; }

    private static void clear(ServerLevel level, BlockPos at) {
        for (var face : Direction.values()) level.setBlockAndUpdate(at.relative(face), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
    }

    private static void checkDrive(GameTestHelper helper, BlockPos at, CompoundGearboxBlock block,
            Direction high, Direction sourceFace, float inputRpm) {
        var level = helper.getLevel();
        var gearbox = (CompoundGearboxEntity) level.getBlockEntity(at);
        var outputFace = sourceFace.getOpposite();
        var output = kinetic(level, at.relative(outputFace));
        var motor = kinetic(level, at.relative(sourceFace));
        float sign = (block.stages() & 1) == 0 ? 1 : -1;
        float expected = inputRpm * sign * (sourceFace == high ? 1f / block.ratio() : block.ratio());
        String context = "stage=" + block.stages() + " high=" + high + " source=" + sourceFace + " RPM=" + inputRpm;
        helper.assertTrue(gearbox != null && gearbox.hasSource() && gearbox.getSourceFacing() == sourceFace
                && gearbox.getSpeed() == inputRpm && output != null && Math.abs(output.getSpeed() - expected) < .0001,
                "wrong shaft speed: " + context + ", output=" + (output == null ? "missing" : output.getSpeed()));
        helper.assertTrue(gearbox.shaftSpeed(sourceFace) == inputRpm
                && Math.abs(gearbox.shaftSpeed(outputFace) - expected) < .0001, "goggle/render speeds disagree: " + context);
        helper.assertTrue(!gearbox.isSource() && gearbox.getGeneratedSpeed() == 0
                && gearbox.calculateStressApplied() == 0 && gearbox.calculateAddedStressCapacity() == 0,
                "a gearbox generated capacity or consumed extra stress: " + context);
        helper.assertTrue(gearbox.network.equals(motor.network) && gearbox.network.equals(output.network)
                && gearbox.getOrCreateNetwork().sources.size() == 1
                && gearbox.getOrCreateNetwork().sources.containsKey(motor), "gearbox split or manufactured a source: " + context);
        helper.assertTrue(kinetic(level, at.relative(side(high))).getSpeed() == 0, "a side wall exposed a shaft: " + context);
    }

    @GameTest(template = "test_room", timeoutTicks = 1600)
    public static void everyStageAndOrientationBoostsReversesReducesAndStopsWithItsSource(GameTestHelper helper) {
        var level = helper.getLevel();
        var at = helper.absolutePos(new BlockPos(4, 14, 4));
        var sequence = helper.startSequence();
        for (var tier : CompoundGearboxContent.TIERS) for (var high : Direction.values()) {
            var block = tier.get();
            var low = high.getOpposite();
            sequence.thenExecute(() -> {
                level.setBlockAndUpdate(at, block.defaultBlockState().setValue(CompoundGearboxBlock.FACING, high));
                shaft(level, at.relative(high), high.getAxis());
                shaft(level, at.relative(side(high)), side(high).getAxis());
                RollCrusherGameTests.motor(level, at.relative(low), high, 4);
            }).thenIdle(10).thenExecute(() -> {
                checkDrive(helper, at, block, high, low, 4);
                RollCrusherGameTests.motor(level, at.relative(low), high, -4);
            }).thenIdle(10).thenExecute(() -> {
                checkDrive(helper, at, block, high, low, -4);
                level.setBlockAndUpdate(at.relative(low), Blocks.AIR.defaultBlockState());
            }).thenIdle(10).thenExecute(() -> {
                var gearbox = (CompoundGearboxEntity) level.getBlockEntity(at);
                helper.assertTrue(gearbox.getTheoreticalSpeed() == 0 && !gearbox.hasSource()
                        && kinetic(level, at.relative(high)).getSpeed() == 0, "removed input left a turning train");
                shaft(level, at.relative(low), high.getAxis());
                RollCrusherGameTests.motor(level, at.relative(high), low, 256);
            }).thenIdle(10).thenExecute(() -> {
                checkDrive(helper, at, block, high, high, 256);
                clear(level, at);
            }).thenIdle(2);
        }
        sequence.thenSucceed();
    }

    private record WheelRig(BlockPos wheel, BlockPos gearbox, BlockPos gauge, boolean large) {}

    @GameTest(template = "test_room", timeoutTicks = 400)
    public static void realSmallAndLargeWheelsReach256WithoutExtraCapacityAndRecoverAfterOverstress(GameTestHelper helper) {
        var level = helper.getLevel();
        var rigs = new ArrayList<WheelRig>();
        for (boolean large : new boolean[]{false, true}) {
            var wheel = helper.absolutePos(new BlockPos(3, large ? 30 : 16, 4));
            HydraulicRigGameTests.flume(level, wheel.below(large ? 2 : 1).north(3), Direction.SOUTH, 1, 7);
            HydraulicRigGameTests.putWheel(level, wheel, large, false);
            var box = CompoundGearboxContent.TIERS.get(large ? 5 : 4).get();
            level.setBlockAndUpdate(wheel.east(), box.defaultBlockState().setValue(CompoundGearboxBlock.FACING, Direction.EAST));
            HydraulicRigGameTests.gauge(level, wheel.east(2));
            rigs.add(new WheelRig(wheel, wheel.east(), wheel.east(2), large));
        }
        helper.startSequence().thenWaitUntil(() -> {
            for (var rig : rigs) {
                var wheel = HydraulicRigGameTests.wheel(level, rig.wheel());
                var gauge = HydraulicRigGameTests.meter(level, rig.gauge());
                int rpm = rig.large() ? 4 : 8;
                float capacity = rpm * (float) BlockStressValues.getCapacity(rig.large()
                        ? AllBlocks.LARGE_WATER_WHEEL.get() : AllBlocks.WATER_WHEEL.get());
                helper.assertTrue(Math.abs(wheel.getGeneratedSpeed()) == rpm && Math.abs(gauge.getSpeed()) == 256
                        && gauge.getNetworkCapacity() == capacity && gauge.getNetworkStress() == 0,
                        "native wheel/gearbox has wrong RPM, capacity or idle load (large=" + rig.large() + "): "
                                + gauge.getSpeed() + " RPM, " + gauge.getNetworkCapacity() + " SU");
            }
        }).thenExecute(() -> {
            for (var rig : rigs) level.setBlockAndUpdate(rig.gauge().east(), AllBlocks.MECHANICAL_PRESS.getDefaultState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        }).thenWaitUntil(() -> {
            for (var rig : rigs) {
                var gauge = HydraulicRigGameTests.meter(level, rig.gauge());
                var gearbox = (CompoundGearboxEntity) level.getBlockEntity(rig.gearbox());
                float load = 256 * (float) BlockStressValues.getImpact(AllBlocks.MECHANICAL_PRESS.get());
                helper.assertTrue(gauge.isOverStressed() && gauge.getSpeed() == 0 && gauge.getNetworkStress() == load
                        && gearbox.isOverStressed() && gearbox.shaftSpeed(Direction.EAST) == 0
                        && gearbox.shaftSpeed(Direction.WEST) == 0, "high-speed press bypassed native overstress");
            }
        }).thenExecute(() -> {
            for (var rig : rigs) level.setBlockAndUpdate(rig.gauge().east(), Blocks.AIR.defaultBlockState());
        }).thenWaitUntil(() -> {
            for (var rig : rigs) helper.assertTrue(Math.abs(HydraulicRigGameTests.meter(level, rig.gauge()).getSpeed()) == 256,
                    "removing the overload did not restart the gear train");
        }).thenExecute(() -> {
            for (var rig : rigs) level.setBlockAndUpdate(rig.wheel(), Blocks.AIR.defaultBlockState());
        }).thenWaitUntil(() -> {
            for (var rig : rigs) {
                var gauge = HydraulicRigGameTests.meter(level, rig.gauge());
                helper.assertTrue(gauge.getSpeed() == 0 && gauge.getNetworkCapacity() == 0,
                        "a gearbox retained generation after the water wheel was removed");
            }
        }).thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void overspeedUsesCreatesNativeFailureAndASafeRatioRestarts(GameTestHelper helper) {
        var level = helper.getLevel();
        var at = helper.absolutePos(new BlockPos(4, 14, 4));
        int maxRpm = AllConfigs.server().kinetics.maxRotationSpeed.get();
        int inputRpm = maxRpm / 64 + 1;
        var unsafe = CompoundGearboxContent.TIERS.get(5).get();
        level.setBlockAndUpdate(at, unsafe.defaultBlockState().setValue(CompoundGearboxBlock.FACING, Direction.EAST));
        shaft(level, at.east(), Direction.Axis.X);
        RollCrusherGameTests.motor(level, at.west(), Direction.EAST, inputRpm);
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(level.getBlockState(at).isAir()
                && kinetic(level, at.east()).getSpeed() == 0, "overspeed was silently clamped or allowed through"))
                .thenExecute(() -> level.setBlockAndUpdate(at, CompoundGearboxContent.TIERS.getFirst().get().defaultBlockState()
                        .setValue(CompoundGearboxBlock.FACING, Direction.EAST)))
                .thenWaitUntil(() -> helper.assertTrue(kinetic(level, at.east()).getSpeed() == -2 * inputRpm,
                        "the surviving source could not drive a safe replacement ratio"))
                .thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void anUnconnectedHighShaftStillRejectsOverspeedAndDropsOneGearbox(GameTestHelper helper) {
        var level = helper.getLevel();
        var at = helper.absolutePos(new BlockPos(4, 14, 4));
        var block = CompoundGearboxContent.TIERS.get(5).get();
        int maxRpm = AllConfigs.server().kinetics.maxRotationSpeed.get();
        level.setBlockAndUpdate(at, block.defaultBlockState().setValue(CompoundGearboxBlock.FACING, Direction.EAST));
        RollCrusherGameTests.motor(level, at.west(), Direction.EAST, maxRpm / 64 + 1);
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(level.getBlockState(at).isAir(),
                "unconnected HIGH hid an overspeeding final cog inside the casing"))
                .thenExecute(() -> {
                    var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(1.5),
                            entity -> entity.getItem().is(block.asItem()));
                    helper.assertTrue(drops.stream().mapToInt(entity -> entity.getItem().getCount()).sum() == 1,
                            "unloaded overspeed did not return one gearbox");
                    RollCrusherGameTests.motor(level, at.west(), Direction.EAST, maxRpm / 64);
                    level.setBlockAndUpdate(at, block.defaultBlockState().setValue(CompoundGearboxBlock.FACING, Direction.EAST));
                }).thenIdle(10).thenExecute(() -> {
                    var gearbox = (CompoundGearboxEntity) level.getBlockEntity(at);
                    helper.assertTrue(gearbox != null && gearbox.shaftSpeed(Direction.EAST) == (maxRpm / 64) * 64,
                            "a safe unloaded gearbox failed at the speed boundary");
                }).thenSucceed();
    }

    private static void wrench(ServerPlayer player, BlockPos at, Direction face) {
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AllItems.WRENCH.get()));
        player.gameMode.useItemOn(player, player.serverLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(at).add(Vec3.atLowerCornerOf(face.getNormal()).scale(.5)), face, at, false));
    }

    @GameTest(template = "test_room", timeoutTicks = 160)
    public static void nativeWrenchSwapsPortsWithoutStaleSpeedAndRotatesOutOfTheNetwork(GameTestHelper helper) {
        var level = helper.getLevel();
        var at = helper.absolutePos(new BlockPos(4, 14, 4));
        var block = CompoundGearboxContent.TIERS.get(4).get();
        level.setBlockAndUpdate(at, block.defaultBlockState().setValue(CompoundGearboxBlock.FACING, Direction.EAST));
        shaft(level, at.east(), Direction.Axis.X);
        RollCrusherGameTests.motor(level, at.west(), Direction.EAST, 8);
        var player = RollCrusherGameTests.actor(level);
        player.setPos(at.getX() + 2, at.getY(), at.getZ() + .5);
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(kinetic(level, at.east()).getSpeed() == -256,
                "initial five-stage train did not run"))
                .thenExecute(() -> wrench(player, at, Direction.EAST))
                .thenWaitUntil(() -> helper.assertTrue(level.getBlockState(at).getValue(CompoundGearboxBlock.FACING) == Direction.WEST
                        && kinetic(level, at.east()).getSpeed() == -.25f, "end-for-end flip retained the boost ratio"))
                .thenExecute(() -> {
                    var gearbox = (CompoundGearboxEntity) level.getBlockEntity(at);
                    var lines = new ArrayList<Component>();
                    gearbox.addToGoggleTooltip(lines, false);
                    helper.assertTrue(lines.stream().anyMatch(line -> line.getString().contains("0.25")),
                            "goggles rounded a fractional reduction to zero");
                    wrench(player, at, Direction.EAST);
                }).thenWaitUntil(() -> helper.assertTrue(kinetic(level, at.east()).getSpeed() == -256,
                        "flipping back did not restore the boost"))
                .thenExecute(() -> wrench(player, at, Direction.UP))
                .thenWaitUntil(() -> helper.assertTrue(block.getRotationAxis(level.getBlockState(at)) == Direction.Axis.Z
                        && kinetic(level, at).getSpeed() == 0 && kinetic(level, at.east()).getSpeed() == 0,
                        "axis rotation left a phantom kinetic connection"))
                .thenSucceed();
    }

    private static Item item(String name) { return BuiltInRegistries.ITEM.get(Copperline.id(name)); }

    /**
     * Since #268 every tier is a Project Table plan that needs the two-stage gear train lesson. The plan must pay for
     * exactly {@code ingredients}, make one gearbox of the tier, and refuse a layout missing a part.
     */
    private static void recipe(GameTestHelper helper, String id, List<ItemStack> ingredients, CompoundGearboxBlock output) {
        var level = helper.getLevel();
        var plan = (IntegrationPlan) level.getRecipeManager().byKey(Copperline.id("integration/" + id)).orElseThrow().value();
        helper.assertTrue(plan.requires().equals(List.of(IntegrationPlan.Mastery.GEAR_TRAIN)), "plan not gated by the gear train: " + id);
        var expected = new java.util.HashMap<Item, Integer>();
        for (var stack : ingredients) expected.merge(stack.getItem(), 1, Integer::sum);
        var laid = new ArrayList<ItemStack>();
        var paid = new java.util.HashMap<Item, Integer>();
        for (var part : plan.shape().getIngredients()) {
            var stack = part.getItems().length == 0 ? ItemStack.EMPTY : part.getItems()[0].copyWithCount(1);
            laid.add(stack);
            if (!stack.isEmpty()) paid.merge(stack.getItem(), 1, Integer::sum);
        }
        helper.assertTrue(paid.equals(expected), "plan " + id + " pays " + paid + ", not " + expected);
        int width = plan.shape().getWidth(), height = plan.shape().getHeight();
        var grid = CraftingInput.of(width, height, laid);
        var made = plan.assemble(grid, level.registryAccess());
        helper.assertTrue(plan.matches(grid, level) && made.is(output.asItem()) && made.getCount() == 1, "paid plan failed: " + id);
        helper.assertTrue(level.getRecipeManager().getRecipeFor(IntegrationContent.PLANS.get(), grid, level).orElseThrow().value()
                == plan, "another plan shadows " + id);
        for (int slot = laid.size() - 1; slot >= 0; slot--) {
            if (laid.get(slot).isEmpty()) continue;
            laid.set(slot, ItemStack.EMPTY);
            break;
        }
        helper.assertTrue(!plan.matches(CraftingInput.of(width, height, laid), level), "plan accepted missing parts: " + id);
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void recipesPayForEveryStageAndAllOrientationsDropTheCorrectTier(GameTestHelper helper) {
        var level = helper.getLevel();
        var at = helper.absolutePos(new BlockPos(4, 14, 4));
        // The plans are the only way to make a gearbox: no crafting-table recipe may skip the lesson (#268).
        for (var holder : level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            var result = holder.value().getResultItem(level.registryAccess());
            for (var tier : CompoundGearboxContent.TIERS)
                helper.assertTrue(!result.is(tier.get().asItem()), "crafting recipe " + holder.id() + " still makes " + tier.getId());
        }
        for (int stage = 1; stage <= 6; stage++) {
            var block = CompoundGearboxContent.TIERS.get(stage - 1).get();
            String id = CompoundGearboxContent.id(stage);
            var base = new ItemStack(stage == 1 ? AllBlocks.ANDESITE_CASING.get() : CompoundGearboxContent.TIERS.get(stage - 2).get());
            var raw = new ArrayList<>(List.of(base, new ItemStack(AllBlocks.LARGE_COGWHEEL.get()),
                    new ItemStack(AllBlocks.COGWHEEL.get()), new ItemStack(AllBlocks.SHAFT.get())));
            if (stage == 1) raw.add(new ItemStack(AllBlocks.SHAFT.get()));
            recipe(helper, id, raw, block);
            var component = new ArrayList<>(List.of(base.copy(), new ItemStack(item("mill_gear_stage"))));
            if (stage == 1) component.add(new ItemStack(AllBlocks.SHAFT.get()));
            recipe(helper, id + "_from_stage", component, block);
            if (stage >= 5) recipe(helper, id + "_from_train", List.of(new ItemStack(AllBlocks.ANDESITE_CASING.get()),
                    new ItemStack(AllBlocks.SHAFT.get()), new ItemStack(item(stage == 5 ? "five_stage_gear_train" : "six_stage_gear_train"))), block);
            for (var high : Direction.values()) {
                var state = block.defaultBlockState().setValue(CompoundGearboxBlock.FACING, high);
                level.setBlockAndUpdate(at, state);
                var drops = Block.getDrops(state, level, at, level.getBlockEntity(at));
                helper.assertTrue(drops.size() == 1 && drops.getFirst().is(block.asItem()) && drops.getFirst().getCount() == 1,
                        "mining changed or duplicated tier " + stage + " facing " + high);
                for (var direction : Direction.values()) helper.assertTrue(block.hasShaftTowards(level, at, state, direction)
                        == (direction.getAxis() == high.getAxis()), "wrong shaft face");
                helper.assertTrue(state.rotate(Rotation.CLOCKWISE_90).getValue(CompoundGearboxBlock.FACING)
                        == Rotation.CLOCKWISE_90.rotate(high), "structure rotation lost the HIGH face");
                helper.assertTrue(state.mirror(Mirror.LEFT_RIGHT).getValue(CompoundGearboxBlock.FACING)
                        == Mirror.LEFT_RIGHT.mirror(high), "structure mirror lost the HIGH face");
            }
        }
        level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
        shaft(level, at.west(), Direction.Axis.X);
        level.setBlockAndUpdate(at.below(), Blocks.STONE.defaultBlockState());
        var player = RollCrusherGameTests.actor(level);
        player.setPos(at.getX() + .5, at.getY(), at.getZ() + 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CompoundGearboxContent.TIERS.getFirst().get()));
        player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(at.below()).add(0, .5, 0), Direction.UP, at.below(), false));
        helper.assertTrue(level.getBlockState(at).is(CompoundGearboxContent.TIERS.getFirst().get())
                && level.getBlockState(at).getValue(CompoundGearboxBlock.FACING) == Direction.EAST
                && player.getMainHandItem().isEmpty(), "native placement did not connect LOW to the existing shaft");
        helper.succeed();
    }
}
