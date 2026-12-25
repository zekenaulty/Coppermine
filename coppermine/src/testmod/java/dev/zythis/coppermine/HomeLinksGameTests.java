package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class HomeLinksGameTests {
    private static void paired(GameTestHelper h, BlockPos a, BlockPos b) {
        var first = h.getLevel().getBlockEntity(a);
        var second = h.getLevel().getBlockEntity(b);
        h.assertTrue(first != null && second != null && b.equals(RemotePair.peer(first))
            && a.equals(RemotePair.peer(second)), "expected mutually linked ends at " + a + " and " + b);
    }

    @GameTest(template = "test_room")
    public static void homePreviewBuildsAnIndependentConduitPairAndLeavesSplitPairsAlone(GameTestHelper h) {
        var level = h.getLevel();
        var a = h.absolutePos(new BlockPos(2, 2, 2));
        var b = a.east(3);
        var copy = a.above(4);
        var owner = UUID.randomUUID();
        HubContent.Registry.of(level.getServer()).register(owner, HubContent.Home.WILDS, a);
        level.setBlockAndUpdate(a, SolarThermalContent.REMOTE.get().defaultBlockState());
        level.setBlockAndUpdate(b, SolarThermalContent.REMOTE.get().defaultBlockState());
        RemotePair.connect(level, level.getBlockEntity(a), level.getBlockEntity(b), true);
        level.setBlockAndUpdate(copy, Blocks.DIAMOND_BLOCK.defaultBlockState());
        h.assertTrue(HomeClone.cloneBlocks(level, a, b.west(), a, copy).isPresent()
                && HomeRelocation.move(level, owner, a, a, b.west(), copy, null).isPresent()
                && level.getBlockState(copy).is(Blocks.DIAMOND_BLOCK)
                && !HomeRelocation.hasRecord(level.getServer(), owner),
            "a split pair modified a site or published a move");
        h.assertTrue(HomeRelocation.refusalBeforeSearch(level, owner, a, b.west()).filter(m -> m.contains("unlink")).isPresent()
                && HomeRelocation.refusalBeforeSearch(level, owner, a, b).isEmpty(),
            "the check before searching disagreed with the move about a split pair");
        paired(h, a, b);
        h.assertTrue(HomeClone.cloneBlocks(level, a, b, a, copy).isEmpty(), "complete pair refused");
        paired(h, a, b);
        paired(h, copy, copy.east(3));
        h.assertTrue(SolarThermalNetwork.inspect(level, copy).conduits() == 2, "preview reached original graph");
        var target = a.above(10);
        h.assertTrue(HomeRelocation.move(level, owner, a, a, b, target, null).isEmpty(), "complete pair move refused");
        paired(h, target, target.east(3));
        var outside = target.south(2);
        level.setBlockAndUpdate(outside, SolarThermalContent.REMOTE.get().defaultBlockState());
        var start = level.getBlockEntity(target);
        RemotePair.connect(level, start, level.getBlockEntity(target.east(3)), false);
        RemotePair.connect(level, start, level.getBlockEntity(outside), true);
        h.assertTrue(HomeRelocation.revert(level, owner).isPresent() && HomeRelocation.hasRecord(level.getServer(), owner),
            "revert severed a new external link");
        paired(h, target, outside);
        RemotePair.connect(level, start, level.getBlockEntity(outside), false);
        h.assertTrue(HomeRelocation.revert(level, owner).isEmpty(), "revert after unlink refused");
        paired(h, a, b);
        paired(h, copy, copy.east(3));
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 160)
    public static void movingAndRevertingTheDriveRestartsItsLinkedShaft(GameTestHelper h) {
        var level = h.getLevel();
        var drive = h.absolutePos(new BlockPos(2, 2, 2));
        var cog = drive.south(3);
        var shaft = cog.east();
        var target = drive.above(10);
        var owner = UUID.randomUUID();
        HubContent.Registry.of(level.getServer()).register(owner, HubContent.Home.WILDS, drive);
        var state = SolarThermalContent.COG.get().defaultBlockState().setValue(RemoteCogBlock.FACING, Direction.EAST);
        level.setBlockAndUpdate(drive, SolarThermalContent.DRIVE.get().withPropertiesOf(state));
        level.setBlockAndUpdate(cog, state);
        level.setBlockAndUpdate(shaft, AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        RollCrusherGameTests.motor(level, drive.west(), Direction.EAST, 32);
        h.startSequence().thenIdle(6).thenExecute(() ->
            RemotePair.connect(level, level.getBlockEntity(drive), level.getBlockEntity(cog), true))
        .thenWaitUntil(() -> spinning(h, shaft))
        .thenExecute(() -> {
            var result = HomeRelocation.move(level, owner, drive, drive.west(), shaft, target, null);
            h.assertTrue(result.isEmpty() && level.getBlockEntity(drive) == null, "drive move failed " + result);
            paired(h, target, cog.above(10));
        })
        .thenWaitUntil(() -> spinning(h, shaft.above(10)))
        .thenExecute(() -> {
            h.assertTrue(HomeRelocation.revert(level, owner).isEmpty(), "drive revert refused");
            paired(h, drive, cog);
        })
        .thenWaitUntil(() -> spinning(h, shaft)).thenSucceed();
    }

    private static void spinning(GameTestHelper h, BlockPos shaft) {
        h.assertTrue(h.getLevel().getBlockEntity(shaft) instanceof KineticBlockEntity axle && axle.getSpeed() == 32,
            "shaft at " + shaft + " did not receive 32 RPM");
    }

    @GameTest(template = "test_room")
    public static void lockedPartialBatchFollowsItsRecipientAndReturnsWithTheSnapshot(GameTestHelper h) {
        var level = h.getLevel();
        var funnel = h.absolutePos(new BlockPos(2, 2, 2));
        var receiver = funnel.east();
        var target = funnel.above(5);
        var owner = UUID.randomUUID();
        HubContent.Registry.of(level.getServer()).register(owner, HubContent.Home.WILDS, funnel);
        level.setBlockAndUpdate(receiver, Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(funnel, PrecisionContent.FUNNEL.get().defaultBlockState()
            .setValue(PrecisionExtractorBlock.FACING, Direction.EAST));
        var extractor = (PrecisionExtractorEntity)level.getBlockEntity(funnel);
        extractor.buffer.add(new ItemStack(Items.DIAMOND, 3));
        var tag = extractor.saveWithFullMetadata(level.registryAccess());
        tag.putLong("BatchTarget", receiver.asLong());
        extractor.loadWithComponents(tag, level.registryAccess());
        h.assertTrue(HomeRelocation.move(level, owner, funnel, funnel, funnel, target, null).isPresent(),
            "detached a pending batch from its receiver");
        var result = HomeRelocation.move(level, owner, funnel, funnel, receiver, target, null);
        h.assertTrue(result.isEmpty() && level.getBlockEntity(target) instanceof PrecisionExtractorEntity moved
                && moved.buffered() == 3 && target.east().equals(moved.batchTarget()),
            "pending destination or contents changed " + result);
        h.assertTrue(HomeRelocation.revert(level, owner).isEmpty()
                && level.getBlockEntity(funnel) instanceof PrecisionExtractorEntity back
                && back.buffered() == 3 && receiver.equals(back.batchTarget()) && level.getBlockEntity(target) == null,
            "undo moved the batch twice or changed its payment");
        h.succeed();
    }
}
