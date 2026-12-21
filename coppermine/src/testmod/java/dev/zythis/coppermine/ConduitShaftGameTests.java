package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.crusher.CrushingWheelControllerBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ConduitShaftGameTests {
    private static CopperlineConduitEntity segment(ServerLevel level, BlockPos pos) {
        level.setBlockAndUpdate(pos, SolarThermalContent.CONDUIT.get().defaultBlockState());
        return (CopperlineConduitEntity)level.getBlockEntity(pos);
    }

    private static KineticBlockEntity output(ServerLevel level, BlockPos p, Direction face) {
        var pos = p.relative(face);
        level.setBlockAndUpdate(pos, AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, face.getAxis()));
        return (KineticBlockEntity)level.getBlockEntity(pos);
    }

    @GameTest(template = "test_room", timeoutTicks = 160)
    public static void bevelJunctionTracksEachOutputAndKeepsItsCrownWhenClosed(GameTestHelper h) {
        var l = h.getLevel();
        var p = h.absolutePos(new BlockPos(4, 4, 4));
        var joint = segment(l, p);
        for (var face : Direction.values()) joint.toggleShaft(face, false);
        var east = output(l, p, Direction.EAST);
        var west = output(l, p, Direction.WEST);
        var south = output(l, p, Direction.SOUTH);
        var north = output(l, p, Direction.NORTH);
        var down = output(l, p, Direction.DOWN);
        RollCrusherGameTests.motor(l, p.above(), Direction.DOWN, 64);
        h.startSequence().thenWaitUntil(() -> {
            h.assertTrue(east.getSpeed() == -64 && west.getSpeed() == 64 && south.getSpeed() == 64
                    && north.getSpeed() == -64 && down.getSpeed() == -64, "incorrect staggered crown speeds");
            h.assertTrue(joint.shaftSpeed(Direction.EAST) == -64 && joint.shaftSpeed(Direction.UP) == 64,
                    "port map should report world-axis speed");
        }).thenExecute(() -> {
            joint.setSideClosed(Direction.WEST, true);
            joint.setSideClosed(Direction.EAST, true);
        }).thenIdle(6).thenExecute(() -> {
            h.assertTrue(east.getSpeed() == 0 && west.getSpeed() == 0 && north.getSpeed() == -64,
                    "closed outputs changed another port's ratio");
            var copy = new CopperlineConduitEntity(p, joint.getBlockState());
            copy.loadWithComponents(joint.saveWithoutMetadata(l.registryAccess()), l.registryAccess());
            h.assertTrue(copy.doubleCrown() && !copy.shaftOpen(Direction.WEST)
                    && copy.shaftSpeed(Direction.NORTH) == -64, "lost junction on reload");
            joint.setSideClosed(Direction.EAST, false);
        }).thenWaitUntil(() -> h.assertTrue(east.getSpeed() == -64, "reopened shaft did not reconnect"))
          .thenExecute(() -> l.removeBlock(p.above(), false))
          .thenIdle(6).thenExecute(() -> {
            h.assertTrue(east.getSpeed() == 0 && north.getSpeed() == 0 && down.getSpeed() == 0, "stale torque");
            l.removeBlock(p.south(), false);
            RollCrusherGameTests.motor(l, p.south(), Direction.NORTH, -32);
          }).thenWaitUntil(() -> h.assertTrue(east.getSpeed() == 32 && down.getSpeed() == 32
                    && north.getSpeed() == 32 && west.getSpeed() == 0, "new source or reversal ignored")).thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 160)
    public static void automaticElbowGrowsIntoACrossAndBackToStraight(GameTestHelper h) {
        var l = h.getLevel();
        var p = h.absolutePos(new BlockPos(4, 3, 4));
        var joint = segment(l, p);
        var branch = segment(l, p.north());
        joint.awaitShaft();
        branch.awaitShaft();
        var end = output(l, p.north(), Direction.NORTH);
        RollCrusherGameTests.motor(l, p.west(), Direction.EAST, 32);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(end.getSpeed() == -32
                && joint.bevelJoint() && !joint.shaftOpen(Direction.EAST), "no turn into adjacent conduit"))
          .thenExecute(() -> {
              output(l, p, Direction.EAST);
              output(l, p, Direction.SOUTH);
          }).thenWaitUntil(() -> {
              h.assertTrue(((KineticBlockEntity)l.getBlockEntity(p.east())).getSpeed() == -32
                      && ((KineticBlockEntity)l.getBlockEntity(p.south())).getSpeed() == 32
                      && end.getSpeed() == -32, "cross should follow Create gearbox direction");
          }).thenExecute(() -> {
              l.removeBlock(p.north(), false);
              l.removeBlock(p.south(), false);
          }).thenWaitUntil(() -> h.assertTrue(!joint.bevelJoint() && end.getSpeed() == 0
                  && ((KineticBlockEntity)l.getBlockEntity(p.east())).getSpeed() == 32, "straight did not recover"))
            .thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 120)
    public static void placedConduitsFitPhysicalShaftsAndKeepManualOff(GameTestHelper h) {
        var level = h.getLevel();
        var start = h.absolutePos(new BlockPos(3, 3, 3));
        var a = segment(level, start);
        var b = segment(level, start.east());
        var c = segment(level, start.east(2));
        var elbow = segment(level, start.south(3));
        var shaft = AllBlocks.SHAFT.getDefaultState();
        for (var segment : java.util.List.of(a, b, c, elbow)) segment.awaitShaft();
        level.setBlockAndUpdate(start.south(3).west(), shaft.setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        level.setBlockAndUpdate(start.south(4), shaft.setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
        h.startSequence().thenIdle(5).thenExecute(() -> {
            h.assertTrue(a.shaftAxis() == null && b.shaftAxis() == null, "idle run selected an axis");
            h.assertTrue(elbow.shaftOpen(Direction.WEST) && elbow.shaftOpen(Direction.SOUTH)
                    && !elbow.shaftOpen(Direction.EAST) && elbow.getSpeed() == 0, "idle elbow fitted incorrectly");
            level.setBlockAndUpdate(start.west(), shaft.setValue(BlockStateProperties.AXIS, Direction.Axis.X));
            RollCrusherGameTests.motor(level, start.west(2), Direction.EAST, 64);
        }).thenWaitUntil(() -> {
            h.assertTrue(c.getSpeed() == 64 && c.shaftOpen(Direction.EAST), "drive did not propagate");
        }).thenExecute(() -> {
            h.assertTrue(b.toggleShaft(Direction.EAST, true), "could not disengage");
            level.scheduleTick(b.getBlockPos(), b.getBlockState().getBlock(), 1);
        }).thenIdle(8).thenExecute(() -> {
            h.assertTrue(b.shaftAxis() == null && c.getSpeed() == 0 && a.getSpeed() == 64,
                    "explicit off was overwritten");
            var copy = new CopperlineConduitEntity(b.getBlockPos(), b.getBlockState());
            copy.loadWithComponents(b.saveWithoutMetadata(level.registryAccess()), level.registryAccess());
            h.assertTrue(!copy.awaitingShaft() && copy.shaftAxis() == null, "manual off lost after reload");
        }).thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 120)
    public static void coupledConduitIsolatesTheOtherArmsAndSurvivesCoverChanges(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(3, 3, 3));
        var a = segment(level, pos);
        var b = segment(level, pos.east());
        var shaft = AllBlocks.SHAFT.getDefaultState();
        level.setBlockAndUpdate(pos.east(2), shaft.setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        level.setBlockAndUpdate(pos.north(), shaft.setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
        var end = (KineticBlockEntity)level.getBlockEntity(pos.east(2));
        var branch = (KineticBlockEntity)level.getBlockEntity(pos.north());
        RollCrusherGameTests.motor(level, pos.west(), Direction.EAST, 32);
        level.setBlockAndUpdate(pos.above(), Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(pos.east().above(), Blocks.BARREL.defaultBlockState());
        var from = (Container)level.getBlockEntity(pos.above());
        var to = (Container)level.getBlockEntity(pos.east().above());
        h.startSequence().thenIdle(5).thenExecute(() -> {
            h.assertTrue(a.shaftAxis() == null && end.getSpeed() == 0, "unconfigured run engaged");
            h.assertTrue(a.toggleShaft(Direction.WEST, true) && b.toggleShaft(Direction.EAST, true), "cannot fit X shafts");
            h.assertTrue(!a.shaftOpen(Direction.NORTH), "manual straight selection powered a side branch");
            b.setFacade(Blocks.STONE_BRICKS.defaultBlockState());
            from.setItem(0, new ItemStack(Items.APPLE, 4));
            a.port(ConduitDomain.ITEM, Direction.UP).extract = true;
            b.port(ConduitDomain.ITEM, Direction.UP).insert = true;
            a.portsChanged();
            b.portsChanged();
        }).thenWaitUntil(() -> {
            h.assertTrue(to.countItem(Items.APPLE) == 4 && from.isEmpty(), "shaft stopped item transport");
            h.assertTrue(end.getSpeed() == 32 && branch.getSpeed() == 0, "incorrect straight/side speed");
        }).thenExecute(() -> {
            var nbt = b.saveWithoutMetadata(level.registryAccess());
            var copy = new CopperlineConduitEntity(b.getBlockPos(), b.getBlockState());
            copy.loadWithComponents(nbt, level.registryAccess());
            h.assertTrue(copy.shaftOpen(Direction.WEST) && copy.shaftOpen(Direction.EAST)
                    && copy.getSpeed() == 32 && copy.hasSource() && b.network.equals(copy.network),
                    "save/load lost the shaft or its native source");
            var missing = pos.offset(1_000_000, 0, 1_000_000);
            var block = (CopperlineConduitBlock)b.getBlockState().getBlock();
            h.assertTrue(!level.hasChunkAt(missing)
                    && !block.hasShaftTowards(level, missing, b.getBlockState(), Direction.WEST)
                    && !level.hasChunkAt(missing), "shaft lookup loaded an absent chunk");
            var turned = ConduitTurnProcessor.turn(nbt, Mirror.NONE, Rotation.CLOCKWISE_90);
            copy.loadWithComponents(turned, level.registryAccess());
            h.assertTrue(copy.shaftOpen(Direction.NORTH) && copy.shaftOpen(Direction.SOUTH)
                    && !copy.hasSource() && copy.getSpeed() == 0 && copy.facade() != null, "incorrect rotated copy");
            b.toggleShaft(Direction.WEST, false);
        }).thenIdle(6).thenExecute(() -> {
            h.assertTrue(end.getSpeed() == 0 && a.getSpeed() == 32 && !b.isSideClosed(Direction.WEST), "stale split network");
            b.toggleShaft(Direction.WEST, false);
        }).thenIdle(6).thenExecute(() -> {
            h.assertTrue(end.getSpeed() == 32, "shaft failed to restart");
            a.setSideClosed(Direction.EAST, true);
        }).thenIdle(6).thenExecute(() -> {
            h.assertTrue(end.getSpeed() == 0, "closed arm still transmits");
            a.setSideClosed(Direction.EAST, false);
        }).thenIdle(6).thenExecute(() -> {
            h.assertTrue(end.getSpeed() == 32, "reopening lost the shaft");
            level.removeBlock(pos, false);
        }).thenIdle(6).thenExecute(() -> h.assertTrue(end.getSpeed() == 0, "broken run kept powering")).thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 180)
    public static void conduitSharesOverloadAndFollowsNativeClutch(GameTestHelper h) {
        var level = h.getLevel();
        var power = SealedWaterMillGameTests.place(h, new BlockPos(2, 3, 3), WaterMillTier.ADVANCED_HEAVY);
        var mill = (CompactWaterMillEntity)level.getBlockEntity(power);
        var clutch = power.east();
        level.setBlockAndUpdate(clutch, AllBlocks.CLUTCH.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        var shaft = segment(level, clutch.east());
        shaft.toggleShaft(Direction.WEST, true);
        level.setBlockAndUpdate(clutch.east(2), AdvancedWorksContent.REFINERY.get().defaultBlockState());
        var plant = (AdvancedRefineryEntity)level.getBlockEntity(clutch.east(2));
        float impact = plant.calculateStressApplied();
        h.startSequence().thenWaitUntil(() -> {
            h.assertTrue(plant.isOverStressed() && shaft.isOverStressed() && shaft.getSpeed() == 0,
                    "one advanced heavy mill should stall at 256 RPM");
            h.assertTrue(mill.networkDemand() == 256 * impact && mill.networkBudget() == mill.availableBudget(),
                    "conduit changed the load or capacity");
        }).thenExecute(() -> mill.setSelectedRpm(64))
          .thenWaitUntil(() -> h.assertTrue(plant.getSpeed() == 64 && shaft.getSpeed() == 64 && mill.networkDemand() == 64 * impact,
                  "reducing speed did not clear the overload"))
          .thenExecute(() -> level.setBlockAndUpdate(clutch.below(), Blocks.REDSTONE_BLOCK.defaultBlockState()))
          .thenWaitUntil(() -> h.assertTrue(plant.getSpeed() == 0 && shaft.getSpeed() == 0 && mill.getSpeed() == 64,
                  "powered clutch failed to isolate the load"))
          .thenExecute(() -> level.removeBlock(clutch.below(), false))
          .thenWaitUntil(() -> h.assertTrue(plant.getSpeed() == 64 && mill.networkDemand() == 64 * impact,
                  "clutch failed to reconnect")).thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 120)
    public static void parallelConduitLoopCannotPowerItself(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(3, 3, 3));
        var lower = segment(level, pos);
        var upper = segment(level, pos.above());
        lower.toggleShaft(Direction.WEST, true);
        upper.toggleShaft(Direction.WEST, true);
        for (var at : new BlockPos[]{pos.west(), pos.east(), pos.west().above(), pos.east().above()})
            level.setBlockAndUpdate(at, AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        RollCrusherGameTests.motor(level, pos.west(2), Direction.EAST, 32);
        h.startSequence().thenWaitUntil(() -> {
            h.assertTrue(lower.getSpeed() == 32 && upper.getSpeed() == -32 && lower.network.equals(upper.network),
                    "loop should have one network with opposite parallel runs");
            h.assertTrue(lower.getOrCreateNetwork().sources.size() == 1, "loop created an extra source");
        }).thenExecute(() -> level.removeBlock(pos.west(2), false))
          .thenIdle(10).thenExecute(() -> h.assertTrue(lower.getSpeed() == 0 && upper.getSpeed() == 0,
                  "loop kept turning without its motor")).thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 120)
    public static void openingBetweenOpposedSourcesPreservesCreatesBreakage(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(3, 3, 3));
        var shaft = segment(level, pos);
        shaft.toggleShaft(Direction.WEST, true);
        CopperlineConduitBlock.toggleFace(level, pos, Direction.EAST);
        RollCrusherGameTests.motor(level, pos.west(), Direction.EAST, 32);
        RollCrusherGameTests.motor(level, pos.east(), Direction.WEST, -32);
        var other = (KineticBlockEntity)level.getBlockEntity(pos.east());
        h.startSequence().thenWaitUntil(() -> h.assertTrue(shaft.getSpeed() == 32 && other.getSpeed() == -32,
                "opposed drives should start independently"))
          .thenExecute(() -> CopperlineConduitBlock.toggleFace(level, pos, Direction.EAST))
          .thenWaitUntil(() -> h.assertTrue(level.isEmptyBlock(pos) || level.isEmptyBlock(pos.west()) || level.isEmptyBlock(pos.east()),
                  "opposing live drives did not break the conflicting path")).thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 540)
    public static void oneIndustrialMillDrivesOpposedConduitCrushersDownward(GameTestHelper h) {
        var level = h.getLevel();
        var mid = h.absolutePos(new BlockPos(3, 4, 2));
        var left = mid.west();
        var right = mid.east();
        var wheel = AllBlocks.CRUSHING_WHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z);
        level.setBlockAndUpdate(left, wheel);
        level.setBlockAndUpdate(right, wheel);
        var a = segment(level, left.south());
        var b = segment(level, right.south());
        for (var line : new CopperlineConduitEntity[]{a, b, segment(level, left.south(2))})
            h.assertTrue(line.toggleShaft(Direction.NORTH, true), "could not configure shaft");
        // The central cog reverses both branches. Only the powered native gearshift reverses the east line again.
        var shift = right.south(2);
        level.setBlockAndUpdate(shift.below(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(shift, AllBlocks.GEARSHIFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z)
                .setValue(BlockStateProperties.POWERED, true));
        for (var p : new BlockPos[]{left, mid, right})
            level.setBlockAndUpdate(p.south(3), AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
        var power = mid.south(4);
        level.setBlockAndUpdate(power, WaterMillContent.INDUSTRIAL_HEAVY.get().defaultBlockState());
        var mill = (CompactWaterMillEntity)level.getBlockEntity(power);
        mill.setSelectedRpm(64);
        level.setBlockAndUpdate(mid.below(2), Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(mid.below(), Blocks.HOPPER.defaultBlockState());
        level.setBlockAndUpdate(mid.above(), Blocks.HOPPER.defaultBlockState());
        var feed = (Container)level.getBlockEntity(mid.above());
        var output = (Container)level.getBlockEntity(mid.below(2));
        var grit = BuiltInRegistries.ITEM.get(Copperline.id("redstone_grit"));
        h.startSequence().thenWaitUntil(() -> {
            var state = level.getBlockState(mid);
            h.assertTrue(AllBlocks.CRUSHING_WHEEL_CONTROLLER.has(state) && state.getValue(CrushingWheelControllerBlock.VALID)
                    && state.getValue(CrushingWheelControllerBlock.FACING) == Direction.DOWN, "crusher not pulling down");
            h.assertTrue(a.getSpeed() == -64 && b.getSpeed() == 64 && a.network.equals(b.network), "wrong signed RPM or split network");
            h.assertTrue(mill.networkBudget() == mill.availableBudget()
                    && mill.networkDemand() == 2 * 64 * BlockStressValues.getImpact(AllBlocks.CRUSHING_WHEEL.get()),
                    "expected exactly one mill and two crusher loads");
        }).thenExecute(() -> feed.setItem(0, new ItemStack(Items.COBBLED_DEEPSLATE)))
          .thenWaitUntil(() -> h.assertTrue(feed.isEmpty() && output.countItem(grit) >= 1 && output.countItem(Items.GRAVEL) == 1,
                  "real crushing output did not reach the lower barrel")).thenSucceed();
    }
}
