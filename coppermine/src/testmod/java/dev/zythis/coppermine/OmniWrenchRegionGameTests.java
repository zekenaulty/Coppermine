package dev.zythis.coppermine;

import dev.zythis.coppermine.WrenchTurn.Basis;
import dev.zythis.coppermine.WrenchTurn.Outcome;
import dev.zythis.coppermine.WrenchTurn.Region;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** #400: where the wrench lands on a face chooses the turn, as the player sees the face. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class OmniWrenchRegionGameTests {
    private static final Direction[] LEVEL = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    /** Every face, seen from every heading, splits into nine regions that the hit point finds again. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void everyFaceSplitsIntoNineRegionsAsThePlayerSeesIt(GameTestHelper h) {
        var pos = new BlockPos(10, 64, -3);
        for (var face : Direction.values())
            for (var heading : LEVEL) {
                var basis = Basis.of(face, heading);
                h.assertTrue(WrenchTurn.cross(basis.right(), basis.up()) == face && basis.up().getAxis() != face.getAxis(),
                    "the basis for " + face + " seen facing " + heading + " is not right-handed: " + basis);
                for (var region : Region.values())
                    h.assertTrue(WrenchTurn.region(basis, pos, basis.aim(pos, region)) == region,
                        region + " on " + face + " facing " + heading + " was read back as another region");
                // The thirds split cleanly either side of each boundary.
                var surface = Vec3.atCenterOf(pos).add(Vec3.atLowerCornerOf(face.getNormal()).scale(.5));
                var right = Vec3.atLowerCornerOf(basis.right().getNormal());
                var up = Vec3.atLowerCornerOf(basis.up().getNormal());
                h.assertTrue(WrenchTurn.region(basis, pos, surface.add(right.scale(WrenchTurn.THIRD - 1e-6))) == Region.CENTER
                        && WrenchTurn.region(basis, pos, surface.add(right.scale(WrenchTurn.THIRD + 1e-6))) == Region.RIGHT
                        && WrenchTurn.region(basis, pos, surface.add(right.scale(-WrenchTurn.THIRD - 1e-6))) == Region.LEFT
                        && WrenchTurn.region(basis, pos, surface.add(up.scale(WrenchTurn.THIRD + 1e-6))) == Region.TOP
                        && WrenchTurn.region(basis, pos, surface.add(up.scale(-WrenchTurn.THIRD + 1e-6))) == Region.CENTER,
                    "the boundaries on " + face + " facing " + heading + " are not at the thirds");
            }
        // On a side, up is up. On a top face, up is away from the player; on a bottom face, up is toward the player.
        h.assertTrue(Basis.of(Direction.NORTH, Direction.EAST).up() == Direction.UP, "a side's up is not up");
        for (var heading : LEVEL) {
            h.assertTrue(Basis.of(Direction.UP, heading).up() == heading, "looking down while facing " + heading + ", up is not ahead");
            h.assertTrue(Basis.of(Direction.DOWN, heading).up() == heading.getOpposite(), "looking up while facing " + heading + ", up is not behind");
            h.assertTrue(Basis.of(Direction.UP, heading).right() == heading.getClockWise(), "the right of a top face is not the player's right");
        }
        h.succeed();
    }

    /** The turns read as "push where you click": the far side of what you pushed comes toward you, the centre turns clockwise. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void edgesPushTheirSideAwayAndTheCentreTurnsClockwise(GameTestHelper h) {
        for (var face : Direction.values())
            for (var heading : LEVEL) {
                var b = Basis.of(face, heading);
                Direction toward = face, up = b.up(), right = b.right();
                expect(h, b, Region.TOP, up.getOpposite(), toward, "the bottom face comes toward the player");
                expect(h, b, Region.BOTTOM, up, toward, "the top face comes toward the player");
                expect(h, b, Region.LEFT, right, toward, "the right face comes toward the player");
                expect(h, b, Region.RIGHT, right.getOpposite(), toward, "the left face comes toward the player");
                expect(h, b, Region.CENTER, up, right, "the top turns to the right, clockwise as seen");
                expect(h, b, Region.CENTER, face, face, "the clicked face stays facing the player");
                // Corners tip first, then swing, both about the axes the player started with.
                for (var corner : new Region[]{Region.UPPER_LEFT, Region.UPPER_RIGHT, Region.LOWER_LEFT, Region.LOWER_RIGHT}) {
                    var tip = WrenchTurn.turn(Region.at(1, corner.row), b);
                    var swing = WrenchTurn.turn(Region.at(corner.column, 1), b);
                    for (var d : Direction.values())
                        h.assertTrue(WrenchTurn.turn(corner, b).apply(d) == swing.apply(tip.apply(d)),
                            corner + " on " + face + " is not a tip and then a swing for " + d);
                }
            }
        h.succeed();
    }

    private static void expect(GameTestHelper h, Basis b, Region region, Direction from, Direction to, String meaning) {
        h.assertTrue(WrenchTurn.turn(region, b).apply(from) == to,
            region + " on " + b.normal() + " seen with up " + b.up() + ": expected " + from + " -> " + to + " (" + meaning + ")");
    }

    /** A player in explicit Wrench mode, standing up and facing {@code heading}. */
    private static ServerPlayer wrencher(GameTestHelper h, Direction heading) {
        var p = OmniToolGameTests.smith(h);
        var tool = OmniToolGameTests.fresh();
        p.setItemInHand(InteractionHand.MAIN_HAND, tool);
        h.assertTrue(OmniActionPayload.select(OmniTool.id(tool), OmniTool.Mode.WRENCH).apply(p), "selecting Wrench failed");
        p.setShiftKeyDown(false);
        p.setYRot(heading.toYRot());
        return p;
    }

    private static InteractionResult click(ServerPlayer p, GameTestHelper h, BlockPos local, Direction face, Region region, boolean crouch) {
        p.setShiftKeyDown(crouch);
        var at = h.absolutePos(local);
        var hit = Basis.of(face, p.getDirection()).aim(at, region);
        return p.gameMode.useItemOn(p, h.getLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(hit, face, at, false));
    }

    private static BlockState put(GameTestHelper h, BlockPos local, BlockState state) {
        h.setBlock(local, state);
        return h.getBlockState(local);
    }

    private static void turns(GameTestHelper h, ServerPlayer p, BlockPos local, BlockState from, Direction face, Region region, BlockState to) {
        put(h, local, from);
        var r = click(p, h, local, face, region, false);
        h.assertTrue(r.consumesAction() && h.getBlockState(local).equals(to),
            region + " on the " + face + " face of " + from + " gave " + h.getBlockState(local) + " (" + r + "), expected " + to);
    }

    private static void refuses(GameTestHelper h, ServerPlayer p, BlockPos local, BlockState from, Direction face, Region region, Outcome why) {
        put(h, local, from);
        var at = h.absolutePos(local);
        var plan = WrenchTurn.plan(from, h.getLevel(), at, face, Basis.of(face, p.getDirection()).aim(at, region), p.getDirection());
        h.assertTrue(plan.outcome() == why, region + " on the " + face + " face of " + from + " planned " + plan.outcome() + ", expected " + why);
        var r = click(p, h, local, face, region, false);
        h.assertTrue(!r.consumesAction() && h.getBlockState(local).equals(from),
            region + " on the " + face + " face changed " + from + " to " + h.getBlockState(local) + " (" + r + ")");
    }

    private static BlockState facing(net.minecraft.world.level.block.Block block, Direction d) {
        var s = block.defaultBlockState();
        return s.hasProperty(BlockStateProperties.FACING) ? s.setValue(BlockStateProperties.FACING, d)
            : s.setValue(BlockStateProperties.HORIZONTAL_FACING, d);
    }

    private static BlockState log(Direction.Axis axis) { return Blocks.OAK_LOG.defaultBlockState().setValue(BlockStateProperties.AXIS, axis); }

    /** The player stands north of the block looking south, so its north face is the one they see. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void blocksTakeTheTurnTheirRegionAsks(GameTestHelper h) {
        var p = wrencher(h, Direction.SOUTH);
        var spot = new BlockPos(2, 2, 2);
        var n = Direction.NORTH;
        // A furnace facing the player swings away from the side pushed; its centre would only roll it about its own front.
        var furnace = facing(Blocks.FURNACE, n);
        turns(h, p, spot, furnace, n, Region.LEFT, facing(Blocks.FURNACE, Direction.EAST));
        turns(h, p, spot, furnace, n, Region.RIGHT, facing(Blocks.FURNACE, Direction.WEST));
        refuses(h, p, spot, furnace, n, Region.CENTER, Outcome.UNCHANGED);
        refuses(h, p, spot, furnace, n, Region.TOP, Outcome.UNSUPPORTED);
        h.assertTrue(p.containerMenu == p.inventoryMenu, "Wrench opened the furnace");
        // A dispenser points anywhere: tipping its top away points it up, and a corner tips and then swings.
        turns(h, p, spot, facing(Blocks.DISPENSER, n), n, Region.TOP, facing(Blocks.DISPENSER, Direction.UP));
        turns(h, p, spot, facing(Blocks.DISPENSER, n), n, Region.BOTTOM, facing(Blocks.DISPENSER, Direction.DOWN));
        turns(h, p, spot, facing(Blocks.DISPENSER, Direction.EAST), n, Region.UPPER_RIGHT, facing(Blocks.DISPENSER, n));
        turns(h, p, spot, facing(Blocks.DISPENSER, Direction.EAST), n, Region.LOWER_LEFT, facing(Blocks.DISPENSER, Direction.SOUTH));
        // Logs: the centre of a side lays an upright log down across the face; tipping it lays it toward the player.
        turns(h, p, spot, log(Direction.Axis.Y), n, Region.CENTER, log(Direction.Axis.X));
        turns(h, p, spot, log(Direction.Axis.Y), n, Region.TOP, log(Direction.Axis.Z));
        turns(h, p, spot, log(Direction.Axis.X), Direction.UP, Region.CENTER, log(Direction.Axis.Z));
        refuses(h, p, spot, log(Direction.Axis.Y), Direction.UP, Region.CENTER, Outcome.UNCHANGED);
        refuses(h, p, spot, log(Direction.Axis.X), n, Region.TOP, Outcome.UNCHANGED);
        // A stair rolls over its back edge onto its top half; on its side it has no state, so it stays put.
        var stair = Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, n);
        turns(h, p, spot, stair, n, Region.TOP, stair.setValue(StairBlock.HALF, Half.TOP));
        turns(h, p, spot, stair, n, Region.LEFT, stair.setValue(StairBlock.FACING, Direction.EAST));
        refuses(h, p, spot, stair, Direction.EAST, Region.TOP, Outcome.UNSUPPORTED);
        // A hopper never points up.
        var hopper = Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN);
        turns(h, p, spot, hopper, n, Region.BOTTOM, hopper.setValue(HopperBlock.FACING, Direction.SOUTH));
        refuses(h, p, spot, hopper.setValue(HopperBlock.FACING, n), n, Region.TOP, Outcome.UNSUPPORTED);
        // A slab can't stand on its edge, but crouching flips a single slab, and a double slab never changes.
        var slab = Blocks.OAK_SLAB.defaultBlockState();
        refuses(h, p, spot, slab, n, Region.TOP, Outcome.UNSUPPORTED);
        put(h, spot, slab);
        click(p, h, spot, n, Region.CENTER, true);
        h.assertTrue(h.getBlockState(spot).getValue(BlockStateProperties.SLAB_TYPE) == SlabType.TOP, "crouching did not flip a slab up");
        click(p, h, spot, n, Region.CENTER, true);
        h.assertTrue(h.getBlockState(spot).getValue(BlockStateProperties.SLAB_TYPE) == SlabType.BOTTOM, "crouching did not flip a slab back");
        put(h, spot, slab.setValue(BlockStateProperties.SLAB_TYPE, SlabType.DOUBLE));
        click(p, h, spot, n, Region.CENTER, true);
        h.assertTrue(h.getBlockState(spot).getValue(BlockStateProperties.SLAB_TYPE) == SlabType.DOUBLE, "crouching split a double slab");
        // Stone points nowhere; half a door never turns on its own.
        refuses(h, p, spot, Blocks.STONE.defaultBlockState(), n, Region.LEFT, Outcome.NOT_DIRECTIONAL);
        var door = new BlockPos(4, 2, 2);
        h.setBlock(door.above(), Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        refuses(h, p, door, Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER), n, Region.LEFT, Outcome.UNSUPPORTED);
        h.succeed();
    }

    /** On a top or bottom face, which way is up follows the player's heading, so the same region tips toward or away from them. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void topAndBottomFacesFollowThePlayersHeading(GameTestHelper h) {
        var spot = new BlockPos(2, 2, 2);
        for (var heading : LEVEL) {
            var p = wrencher(h, heading);
            // Looking down at a dispenser pointing up: pushing the far side away tips its top away from the player.
            turns(h, p, spot, facing(Blocks.DISPENSER, Direction.UP), Direction.UP, Region.TOP, facing(Blocks.DISPENSER, heading));
            turns(h, p, spot, facing(Blocks.DISPENSER, Direction.UP), Direction.UP, Region.BOTTOM, facing(Blocks.DISPENSER, heading.getOpposite()));
            // The centre of a top face turns clockwise from above whichever way the player faces.
            turns(h, p, spot, facing(Blocks.DISPENSER, Direction.NORTH), Direction.UP, Region.CENTER, facing(Blocks.DISPENSER, Direction.EAST));
            // Looking up at a dispenser pointing down: the near third is the top of the view.
            turns(h, p, spot, facing(Blocks.DISPENSER, Direction.DOWN), Direction.DOWN, Region.TOP, facing(Blocks.DISPENSER, heading.getOpposite()));
        }
        h.succeed();
    }

    /**
     * The preview draws the plan, settled against the neighbours as the server settles it, so for every region the plan
     * must be exactly what the click then places, and a refused plan must leave the block as it was.
     */
    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void thePreviewPlanIsWhatTheClickPlaces(GameTestHelper h) {
        var spot = new BlockPos(2, 2, 2);
        var at = h.absolutePos(spot);
        // A neighbouring stair gives the turned stair a corner to settle into.
        h.setBlock(new BlockPos(2, 2, 3), Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.WEST));
        var blocks = new BlockState[]{facing(Blocks.FURNACE, Direction.NORTH), facing(Blocks.DISPENSER, Direction.EAST), log(Direction.Axis.Y),
            Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH),
            Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN), Blocks.OAK_SLAB.defaultBlockState(),
            Blocks.OAK_TRAPDOOR.defaultBlockState(), Blocks.RAIL.defaultBlockState(), Blocks.OAK_SIGN.defaultBlockState()};
        int turned = 0;
        for (var heading : new Direction[]{Direction.SOUTH, Direction.EAST}) {
            var p = wrencher(h, heading);
            for (var block : blocks)
                for (var face : new Direction[]{Direction.NORTH, Direction.UP, Direction.WEST})
                    for (var region : Region.values()) {
                        var from = put(h, spot, block);
                        var hit = Basis.of(face, heading).aim(at, region);
                        var plan = WrenchTurn.plan(from, h.getLevel(), at, face, hit, heading);
                        var expected = plan.outcome() == Outcome.TURNED
                            ? net.minecraft.world.level.block.Block.updateFromNeighbourShapes(plan.result(), h.getLevel(), at) : from;
                        p.setShiftKeyDown(false);
                        p.gameMode.useItemOn(p, h.getLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(hit, face, at, false));
                        h.assertTrue(h.getBlockState(spot).equals(expected), region + " on the " + face + " face of " + from + " facing "
                            + heading + " planned " + plan.outcome() + " " + expected + " but placed " + h.getBlockState(spot));
                        if (plan.outcome() == Outcome.TURNED) turned++;
                    }
        }
        h.assertTrue(turned > 60, "only " + turned + " of the planned clicks turned anything");
        h.succeed();
    }
}
