package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class GolemDockDriveGameTests {
    private static void shaft(ServerLevel level, BlockPos at, Direction.Axis axis) {
        level.setBlockAndUpdate(at, AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, axis));
    }

    private static void rpm(GameTestHelper h, BlockPos at, float expected) {
        var be = h.getLevel().getBlockEntity(at);
        h.assertTrue(be instanceof KineticBlockEntity, "lost kinetic block at " + at);
        float actual = ((KineticBlockEntity) be).getSpeed();
        h.assertTrue(actual == expected, h.getLevel().getBlockState(at) + " at " + at
                + " expected " + expected + " RPM, got " + actual);
    }

    /** Model pixels for a north-facing dock, rotated with the actual block. */
    private static Vec3 dockPoint(BlockPos at, Direction front, double x, double y, double z) {
        return Vec3.atBottomCenterOf(at).add(0, y / 16, 0)
                .relative(front.getClockWise(), (x - 8) / 16)
                .relative(front, (8 - z) / 16);
    }

    private static BlockHitResult pick(ServerPlayer player, Vec3 from, Vec3 to) {
        return player.serverLevel().clip(new ClipContext(from, to, ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE, player));
    }

    @GameTest(template = "test_room")
    public static void collarAndWorkerAreTargetableThroughAnOpenFrameInAllFacings(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(4, 3, 4));
        var player = IntegratedKilnGameTests.actor(h, at);
        player.setGameMode(GameType.SURVIVAL);
        player.setShiftKeyDown(false);
        for (var front : Direction.Plane.HORIZONTAL) {
            level.setBlockAndUpdate(at, ArtisanGolemContent.BLOCK.get().defaultBlockState().setValue(AbstractMechanicalGolemBlock.FACING, front));
            var bearing = pick(player, dockPoint(at, front, 8, 20, 8), dockPoint(at, front, 8, 12, 8));
            h.assertTrue(bearing.getType() == HitResult.Type.BLOCK && bearing.getBlockPos().equals(at)
                            && bearing.getDirection() == Direction.UP && Math.abs(bearing.getLocation().y - (at.getY() + 1)) < .0001,
                    "missed top bearing surface facing " + front);

            var from = dockPoint(at, front, 8, 8.5, -18);
            player.setPos(from.x, from.y - player.getEyeHeight(), from.z);
            var body = pick(player, from, dockPoint(at, front, 8, 8.5, 4));
            h.assertTrue(body.getType() == HitResult.Type.BLOCK && body.getBlockPos().equals(at) && body.getDirection() == front,
                    "could not pick seated worker from the front facing " + front);
            var dye = new ItemStack(Items.CYAN_DYE);
            player.setItemInHand(InteractionHand.MAIN_HAND, dye);
            player.gameMode.useItemOn(player, level, dye, InteractionHand.MAIN_HAND, body);
            var golem = (AbstractMechanicalGolemEntity) level.getBlockEntity(at);
            h.assertTrue(dye.isEmpty() && golem.paintColor() == DyeColor.CYAN, "worker pick failed to apply dye facing " + front);

            var gap = pick(player, dockPoint(at, front, -2, 8, 9), dockPoint(at, front, 18, 8, 9));
            h.assertTrue(gap.getType() == HitResult.Type.MISS, "open side of dock caught a selection ray facing " + front);
            level.removeBlock(at, false);
        }
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 180)
    public static void everyDockDrivesAMillstoneThroughItsTopShaft(GameTestHelper h) {
        var level = h.getLevel();
        var workers = List.of(GolemContent.ASSEMBLY_GOLEM.get(), ProcessGolemContent.MIXER.get(),
                ProcessGolemContent.PRESS.get(), ArtisanGolemContent.BLOCK.get(), GardenContent.GARDENER.get());
        // Separate networks share a footprint, with several blocks of air between test rigs.
        var docks = new java.util.ArrayList<BlockPos>();
        for (var worker : workers) {
            var at = h.absolutePos(new BlockPos(4, 4 + 7 * docks.size(), 4));
            docks.add(at);
            level.setBlockAndUpdate(at, worker.defaultBlockState().setValue(AbstractMechanicalGolemBlock.FACING, Direction.NORTH));
            shaft(level, at.above(), Direction.Axis.Y);
            level.setBlockAndUpdate(at.above(2), AllBlocks.MILLSTONE.getDefaultState());
            var inventory = level.getCapability(Capabilities.ItemHandler.BLOCK, at.above(2), Direction.UP);
            h.assertTrue(inventory != null, "missing millstone input");
            OreAssayMachineGameTests.insert(h, inventory, new ItemStack(Items.COBBLESTONE), 1);
            RollCrusherGameTests.motor(level, at.below(), Direction.UP, 128);
        }
        h.startSequence().thenWaitUntil(() -> {
            for (var at : docks) {
                rpm(h, at, 128);
                rpm(h, at.above(), 128);
                rpm(h, at.above(2), 128);
                var inventory = level.getCapability(Capabilities.ItemHandler.BLOCK, at.above(2), Direction.UP);
                h.assertTrue(OreAssayMachineGameTests.count(inventory, Items.SAND) == 1,
                        "powered millstone above " + level.getBlockState(at) + " has not yielded sand");
            }
        }).thenExecute(() -> {
            for (var at : docks) {
                ((CreativeMotorBlockEntity) level.getBlockEntity(at.below())).generatedSpeed.setValue(-64);
            }
        }).thenWaitUntil(() -> {
            for (var at : docks) {
                rpm(h, at, -64);
                rpm(h, at.above(), -64);
                rpm(h, at.above(2), -64);
            }
        }).thenExecute(() -> docks.forEach(at -> level.removeBlock(at.below(), false)))
        .thenWaitUntil(() -> {
            for (var at : docks) {
                rpm(h, at, 0);
                rpm(h, at.above(), 0);
                rpm(h, at.above(2), 0);
            }
        }).thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void rearAndTopCanDriveDockWhileFrontAndBothSidesStayClosed(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(4, 4, 4));
        // Turn the dock sideways so an implementation fixed to world north cannot pass.
        var facing = Direction.EAST;
        var rear = at.relative(facing.getOpposite());
        level.setBlockAndUpdate(at, ArtisanGolemContent.BLOCK.get().defaultBlockState().setValue(AbstractMechanicalGolemBlock.FACING, facing));
        for (var face : Direction.values()) {
            if (face != facing.getOpposite()) shaft(level, at.relative(face), face.getAxis());
        }
        RollCrusherGameTests.motor(level, rear, facing, 32);
        h.startSequence().thenWaitUntil(() -> {
            rpm(h, at, 32);
            rpm(h, at.above(), 32);
            rpm(h, at.below(), 32);
            rpm(h, at.relative(facing), 0);
            rpm(h, at.north(), 0);
            rpm(h, at.south(), 0);
        }).thenExecute(() -> level.removeBlock(rear, false))
        .thenWaitUntil(() -> {
            rpm(h, at.above(), 0);
            rpm(h, at.below(), 0);
        }).thenExecute(() -> {
            shaft(level, rear, facing.getAxis());
            level.removeBlock(at.above(), false);
            RollCrusherGameTests.motor(level, at.above(), Direction.DOWN, -96);
        }).thenWaitUntil(() -> {
            rpm(h, at, -96);
            rpm(h, at.below(), -96);
            rpm(h, rear, -96);
            rpm(h, at.relative(facing), 0);
            rpm(h, at.north(), 0);
            rpm(h, at.south(), 0);
        }).thenSucceed();
    }
}
