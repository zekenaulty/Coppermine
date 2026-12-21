package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ConduitCasingGameTests {
    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void itemGearsHoldTheirAngleAcrossCasingChangesAndIdleTicks(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(3, 2, 3));
        level.setBlockAndUpdate(pos, SolarThermalContent.CONDUIT.get().defaultBlockState());
        var conduit = (CopperlineConduitEntity) level.getBlockEntity(pos);
        h.assertTrue(conduit.itemGearAngle(.5f) == 0, "Idle gears moved");
        conduit.turnItemGears(level.getGameTime());
        conduit.turnItemGears(level.getGameTime());
        h.assertTrue(conduit.itemGearAngle(.5f) == 4.5f, "Overlapping samples accelerated the gears");
        ConduitVisualization.set(level, pos, true);
        ConduitVisualization.process(level);
        h.runAfterDelay(6, () -> {
            var clear = (CopperlineConduitEntity) level.getBlockEntity(pos);
            h.assertTrue(clear.transparent() && clear.itemGearAngle(.5f) == 36, "Lost the resting angle under glass");
            clear.turnItemGears(level.getGameTime());
            h.assertTrue(clear.itemGearAngle(.5f) == 40.5f, "Clear casing failed to resume from rest");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void precisionOutletsShowAnEntryArmWithoutBridgingNetworks(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(3, 2, 3));
        var block = SolarThermalContent.CONDUIT.get();
        level.setBlockAndUpdate(at, block.defaultBlockState());
        level.setBlockAndUpdate(at.west(2), block.defaultBlockState());
        level.setBlockAndUpdate(at.west(), PrecisionContent.FUNNEL.get().defaultBlockState()
                .setValue(PrecisionExtractorBlock.FACING, Direction.EAST));
        level.setBlockAndUpdate(at.above(), PrecisionContent.CHUTE.get().defaultBlockState());
        var receiver = (CopperlineConduitEntity) level.getBlockEntity(at);
        var other = (CopperlineConduitEntity) level.getBlockEntity(at.west(2));
        ConduitVisualization.set(level, at, true);
        ConduitVisualization.process(level);
        var state = block.computeArms(level, at, receiver.getBlockState());
        h.assertTrue(state.getValue(CopperlineConduitBlock.WEST) == CopperlineConduitBlock.Link.ENDPOINT
                && state.getValue(CopperlineConduitBlock.UP) == CopperlineConduitBlock.Link.ENDPOINT,
                "precision funnel or chute entry arm did not show an endpoint connection node");
        var back = block.computeArms(level, at.west(2), other.getBlockState());
        h.assertTrue(!CopperlineConduitBlock.connected(back, Direction.EAST) && !other.transparent(),
                "a precision input joined two otherwise separate conduit networks");
        ConduitVisualization.set(level, at.west(2), true);
        h.assertTrue(ConduitVisualization.settled(level, at) && !ConduitVisualization.settled(level, at.west(2)),
                "an unrelated casing change paused this route");
        receiver.setSideClosed(Direction.WEST, true);
        var closed = block.computeArms(level, at, state);
        h.assertTrue(!CopperlineConduitBlock.connected(closed, Direction.WEST)
                && CopperlineConduitBlock.connected(closed, Direction.UP), "closed inlet kept its arm or hid the open outlet");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void conduitLineStaysSmoothBetweenSegmentsAndShowsNodesOnlyAtEndpoints(GameTestHelper h) {
        var level = h.getLevel();
        var west = h.absolutePos(new BlockPos(2, 2, 3));
        var mid = west.east();
        var east = mid.east();
        var block = SolarThermalContent.CONDUIT.get();
        level.setBlockAndUpdate(west.west(), SolarThermalContent.SOLAR_PANEL.get().defaultBlockState());
        level.setBlockAndUpdate(west, block.defaultBlockState());
        level.setBlockAndUpdate(mid, block.defaultBlockState());
        level.setBlockAndUpdate(east, block.defaultBlockState());
        level.setBlockAndUpdate(east.east(), PowerContent.BATTERIES.get(0).get().defaultBlockState());
        level.setBlockAndUpdate(mid.north(), net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState());
        var midEntity = (CopperlineConduitEntity) level.getBlockEntity(mid);
        midEntity.setItemMode(Direction.NORTH, CopperlineConduitEntity.ItemMode.INSERT);

        var westState = block.computeArms(level, west, level.getBlockState(west));
        var midState = block.computeArms(level, mid, level.getBlockState(mid));
        var eastState = block.computeArms(level, east, level.getBlockState(east));

        h.assertTrue(westState.getValue(CopperlineConduitBlock.WEST) == CopperlineConduitBlock.Link.ENDPOINT
                && westState.getValue(CopperlineConduitBlock.EAST) == CopperlineConduitBlock.Link.CONDUIT,
                "west segment did not distinguish heat endpoint node from smooth conduit span: " + westState);
        h.assertTrue(midState.getValue(CopperlineConduitBlock.WEST) == CopperlineConduitBlock.Link.CONDUIT
                && midState.getValue(CopperlineConduitBlock.EAST) == CopperlineConduitBlock.Link.CONDUIT
                && midState.getValue(CopperlineConduitBlock.NORTH) == CopperlineConduitBlock.Link.INSERT
                && midState.getValue(CopperlineConduitBlock.SOUTH) == CopperlineConduitBlock.Link.NONE,
                "middle segment did not stay smooth along the line while showing an insert port at the chest: " + midState);
        h.assertTrue(eastState.getValue(CopperlineConduitBlock.WEST) == CopperlineConduitBlock.Link.CONDUIT
                && eastState.getValue(CopperlineConduitBlock.EAST) == CopperlineConduitBlock.Link.ENDPOINT,
                "east segment did not show an energy endpoint node at the battery: " + eastState);
        h.succeed();
    }
}
