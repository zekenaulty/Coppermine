package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Red alloy wire on walls and ceilings, joined around inner corners. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ClimbingWireGameTests {
    @GameTest(template = "test_room", timeoutTicks = 60)
    public static void coversIsolateSignalsButLeavePowerConnected(GameTestHelper h) {
        var source = new BlockPos(1, 1, 3);
        h.setBlock(source, Blocks.REDSTONE_BLOCK);
        h.setBlock(source.east(), wire(Direction.DOWN));
        h.setBlock(source.east(2), wire(Direction.DOWN));
        h.setBlock(source.east(3), PowerContent.BATTERIES.get(0).get());
        var left = (RedAlloyWireEntity) h.getBlockEntity(source.east());
        var right = (RedAlloyWireEntity) h.getBlockEntity(source.east(2));
        var cell = (PowerBatteryEntity) h.getBlockEntity(source.east(3));
        left.setCover(DyeColor.BLUE);
        right.setCover(DyeColor.RED);
        h.runAfterDelay(5, () -> {
            h.assertTrue(left.signal == 15 && right.signal == 0, "signal crossed colors");
            int sent = FeNetwork.push(h.getLevel(), h.absolutePos(source), 50, false);
            h.assertTrue(sent == 50 && cell.energy() == sent, "covers interfered with FE delivery");
            right.setCover(null);
        });
        h.runAfterDelay(10, () -> {
            h.assertTrue(right.signal == 0, "bare wire bridged a covered signal");
            right.setCover(DyeColor.BLUE);
        });
        h.runAfterDelay(15, () -> {
            h.assertTrue(right.signal == 14, "matching colors failed to reconnect");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void oneRecoverableCoverPerWireBlock(GameTestHelper h) {
        var at = new BlockPos(3, 1, 3);
        h.setBlock(at.north(), Blocks.STONE);
        h.setBlock(at, wire(Direction.DOWN, Direction.NORTH));
        var wire = (RedAlloyWireEntity) h.getBlockEntity(at);
        var pos = h.absolutePos(at);
        var player = IntegratedKilnGameTests.actor(h, pos);
        player.setShiftKeyDown(false);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        var hand = InteractionHand.MAIN_HAND;
        player.setItemInHand(hand, new ItemStack(Items.CYAN_CARPET, 2));
        player.gameMode.useItemOn(player, h.getLevel(), player.getMainHandItem(), hand, hit);
        h.assertTrue(wire.cover() == DyeColor.CYAN && player.getMainHandItem().getCount() == 1, "failed to fit carpet");
        var copy = new RedAlloyWireEntity(pos, wire.getBlockState());
        var lookup = h.getLevel().registryAccess();
        copy.loadWithComponents(wire.saveWithoutMetadata(lookup), lookup);
        h.assertTrue(copy.cover() == DyeColor.CYAN, "cover lost on reload");
        var drops = Block.getDrops(wire.getBlockState(), h.getLevel(), pos, wire);
        h.assertTrue(drops.stream().filter(s -> s.is(Items.CYAN_CARPET)).mapToInt(ItemStack::getCount).sum() == 1,
                "wrong cover count for two faces");
        player.setItemInHand(hand, new ItemStack(Items.SHEARS));
        player.gameMode.useItemOn(player, h.getLevel(), player.getMainHandItem(), hand, hit);
        h.assertTrue(wire.cover() == null && player.getInventory().countItem(Items.CYAN_CARPET) == 1,
                "shearing failed to return the cover");
        h.succeed();
    }

    static BlockState wire(Direction... faces) {
        var state = LightingContent.WIRE.get().defaultBlockState().setValue(RedAlloyWireBlock.FACES.get(Direction.DOWN), false);
        for (var f : faces) state = state.setValue(RedAlloyWireBlock.FACES.get(f), true);
        return state;
    }

    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void wireClimbsAWallAndCrossesTheCeilingToABattery(GameTestHelper h) {
        // Generator on the floor, wire along the floor, up the north wall, then along the ceiling under a stone slab.
        h.setBlock(new BlockPos(1, 1, 3), PowerContent.GLOWSTONE_GENERATORS.get(0).get());
        for (int y = 1; y <= 4; y++) h.setBlock(new BlockPos(3, y, 2), Blocks.STONE);
        h.setBlock(new BlockPos(3, 5, 3), Blocks.STONE);
        h.setBlock(new BlockPos(2, 1, 3), wire(Direction.DOWN));
        h.setBlock(new BlockPos(3, 1, 3), wire(Direction.DOWN, Direction.NORTH));
        h.setBlock(new BlockPos(3, 2, 3), wire(Direction.NORTH));
        h.setBlock(new BlockPos(3, 3, 3), wire(Direction.NORTH));
        h.setBlock(new BlockPos(3, 4, 3), wire(Direction.NORTH, Direction.UP));
        h.setBlock(new BlockPos(4, 4, 3), Blocks.STONE);
        h.setBlock(new BlockPos(4, 4, 4), PowerContent.BATTERIES.get(0).get());
        h.setBlock(new BlockPos(3, 4, 4), wire(Direction.UP));
        var cell = (PowerBatteryEntity) h.getBlockEntity(new BlockPos(4, 4, 4));
        h.succeedWhen(() -> {
            var floorStart = h.getBlockState(new BlockPos(2, 1, 3));
            var floorCorner = h.getBlockState(new BlockPos(3, 1, 3));
            var midWall = h.getBlockState(new BlockPos(3, 2, 3));
            var ceilingEnd = h.getBlockState(new BlockPos(3, 4, 4));
            h.assertTrue(floorStart.getValue(RedAlloyWireBlock.WEST) == RedAlloyWireBlock.WireLink.NODE
                    && floorStart.getValue(RedAlloyWireBlock.EAST) == RedAlloyWireBlock.WireLink.WIRE
                    && floorStart.getValue(RedAlloyWireBlock.DOWN) == RedAlloyWireBlock.WireLink.NONE,
                "floor wire failed to show a terminal node only at the generator: " + floorStart);
            h.assertTrue(floorCorner.getValue(RedAlloyWireBlock.UP) == RedAlloyWireBlock.WireLink.WIRE,
                "the corner did not join the wall wire smoothly above");
            h.assertTrue(midWall.getValue(RedAlloyWireBlock.DOWN) == RedAlloyWireBlock.WireLink.WIRE
                    && midWall.getValue(RedAlloyWireBlock.UP) == RedAlloyWireBlock.WireLink.WIRE
                    && midWall.getValue(RedAlloyWireBlock.NORTH) == RedAlloyWireBlock.WireLink.NONE,
                "mid-wall wire showed an unexpected node along a plain stone wall: " + midWall);
            h.assertTrue(h.getBlockState(new BlockPos(3, 4, 3)).getValue(RedAlloyWireBlock.SOUTH) == RedAlloyWireBlock.WireLink.WIRE,
                "the wall top did not join the ceiling wire smoothly");
            h.assertTrue(ceilingEnd.getValue(RedAlloyWireBlock.EAST) == RedAlloyWireBlock.WireLink.NODE,
                "ceiling wire failed to show a terminal node at the battery: " + ceilingEnd);
            h.assertTrue(cell.energy() > PowerContent.GLOWSTONE_FE * 10, "the battery got " + cell.energy() + " FE over the climbing wire");
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 60)
    public static void wiresOnDifferentPlanesDoNotTouch(GameTestHelper h) {
        h.setBlock(new BlockPos(1, 1, 3), PowerContent.GLOWSTONE_GENERATORS.get(0).get());
        h.setBlock(new BlockPos(3, 1, 2), Blocks.STONE);
        h.setBlock(new BlockPos(2, 1, 3), wire(Direction.DOWN));
        h.setBlock(new BlockPos(3, 1, 3), wire(Direction.NORTH));
        h.setBlock(new BlockPos(4, 1, 3), PowerContent.BATTERIES.get(0).get());
        var cell = (PowerBatteryEntity) h.getBlockEntity(new BlockPos(4, 1, 3));
        h.runAfterDelay(30, () -> {
            h.assertTrue(!RedAlloyWireBlock.isLinked(h.getBlockState(new BlockPos(2, 1, 3)), Direction.EAST), "floor wire drew an arm to a wall wire");
            h.assertTrue(cell.energy() == 0, "power jumped from the floor to a wall wire: " + cell.energy());
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void placingWireOnAWallAddsAFaceAndLosingTheWallDropsIt(GameTestHelper h) {
        var at = new BlockPos(3, 1, 3);
        h.setBlock(new BlockPos(3, 1, 2), Blocks.STONE);
        h.setBlock(at, wire(Direction.DOWN));
        var wall = h.absolutePos(new BlockPos(3, 1, 2));
        var p = IntegratedKilnGameTests.actor(h, h.absolutePos(at));
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(LightingContent.WIRE_ITEM.get(), 4));
        var result = p.gameMode.useItemOn(p, h.getLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(wall).add(0, 0, 0.5), Direction.SOUTH, wall, false));
        var state = h.getBlockState(at);
        h.assertTrue(RedAlloyWireBlock.hasFace(state, Direction.DOWN) && RedAlloyWireBlock.hasFace(state, Direction.NORTH),
                "the wall face was not added to the floor wire: " + result + " " + state);
        int drops = Block.getDrops(state, h.getLevel(), h.absolutePos(at), null).stream().mapToInt(ItemStack::getCount).sum();
        h.assertTrue(drops == 2, "two faces should drop two wire, dropped " + drops);
        h.setBlock(new BlockPos(3, 1, 2), Blocks.AIR);
        var after = h.getBlockState(at);
        h.assertTrue(RedAlloyWireBlock.hasFace(after, Direction.DOWN) && !RedAlloyWireBlock.hasFace(after, Direction.NORTH),
                "the unsupported wall face stayed");
        h.succeed();
    }
}
