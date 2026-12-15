package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public final class ConduitCasingGameTests {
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
        h.assertTrue(CopperlineConduitBlock.connected(state, Direction.WEST)
                && CopperlineConduitBlock.connected(state, Direction.UP), "missing precision funnel or chute entry arm");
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
}
