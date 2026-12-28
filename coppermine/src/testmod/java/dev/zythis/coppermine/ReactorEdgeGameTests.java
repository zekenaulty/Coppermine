package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ComparatorBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class ReactorEdgeGameTests {
    private static final String BATCH = "reactor_edges";
    private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    // Only the fixture chunk is requested. Its scheduled ticks need not run.
    private static BlockPos edge(ServerLevel level, int x) {
        var chunk = new ChunkPos(x, -748_103);
        level.getChunk(chunk.x, chunk.z);
        return chunk.getBlockAt(15, 216, 8);
    }

    private static void cold(GameTestHelper h, BlockPos far, String step) {
        var level = h.getLevel();
        var chunk = new ChunkPos(far);
        h.assertTrue(!level.hasChunkAt(far) && level.getChunkSource().getChunkNow(chunk.x, chunk.z) == null
                && !level.getForcedChunks().contains(chunk.toLong()), step + " loaded the east chunk");
    }

    private static CompactReactorEntity reactor(ServerLevel level, BlockPos at, boolean lit) {
        level.setBlock(at, CompactReactorContent.BLOCK.get().defaultBlockState().setValue(LIT, lit), QUIET);
        var core = (CompactReactorEntity) level.getBlockEntity(at);
        if (lit) core.publish(24_000); // Match the seeded block state without sending a rising edge.
        return core;
    }

    private static void comparator(ServerLevel level, BlockPos at, Direction input, boolean powered) {
        level.setBlock(at.below(), Blocks.STONE.defaultBlockState(), QUIET);
        level.setBlock(at, Blocks.COMPARATOR.defaultBlockState().setValue(HORIZONTAL_FACING, input)
                .setValue(POWERED, powered), QUIET);
        if (powered) ((ComparatorBlockEntity) level.getBlockEntity(at)).setOutputSignal(15);
    }

    private static void observer(ServerLevel level, BlockPos at) {
        level.setBlock(at, Blocks.OBSERVER.defaultBlockState().setValue(FACING, Direction.SOUTH), QUIET);
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void dirtyAndPublishedSignalsStopAtTheLastLoadedConductor(GameTestHelper h) {
        var level = h.getLevel();
        var stone = edge(level, 845_550);
        var at = stone.west();
        try {
            level.setBlock(stone, Blocks.STONE.defaultBlockState(), QUIET);
            var core = reactor(level, at, false);
            cold(h, stone.east(), "setup");
            core.setChanged();
            cold(h, stone.east(), "marking dirty");
            core.publish(24_000);
            cold(h, stone.east(), "publishing heat");
            h.assertTrue(core.signal() == 15 && level.getBlockState(at).getValue(LIT), "missing rising edge");
            core.deliver(0);
            cold(h, stone.east(), "stopping heat");
            h.assertTrue(core.signal() == 0 && !level.getBlockState(at).getValue(LIT)
                    && core.remaining() == 0 && core.port.getStackInSlot(1).isEmpty(), "zero delivery billed or stayed lit");
            // The neighbor's shape callback itself can sample the next block.
            level.setBlock(stone, Blocks.OAK_STAIRS.defaultBlockState().setValue(HORIZONTAL_FACING, Direction.EAST), QUIET);
            cold(h, stone.east(), "stair setup");
            core.publish(24_000);
            core.deliver(0);
            cold(h, stone.east(), "stair geometry");
        } finally {
            level.setBlock(stone, Blocks.AIR.defaultBlockState(), QUIET);
            level.setBlock(at, Blocks.AIR.defaultBlockState(), QUIET);
        }
        cold(h, stone.east(), "conductor cleanup");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void risingEdgeReachesLoadedNeighborsOnly(GameTestHelper h) {
        mixedEdge(h, 845_582, false);
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void fallingEdgeReachesLoadedNeighborsOnly(GameTestHelper h) {
        mixedEdge(h, 845_614, true);
    }

    private static void mixedEdge(GameTestHelper h, int chunkX, boolean lit) {
        var level = h.getLevel();
        var at = edge(level, chunkX);
        var ticks = level.getBlockTicks();
        try {
            comparator(level, at.west(), Direction.EAST, lit);
            observer(level, at.north());
            var core = reactor(level, at, lit);
            cold(h, at.east(), "setup");
            core.setChanged();
            cold(h, at.east(), "unchanged rack");
            h.assertTrue(!ticks.hasScheduledTick(at.west(), Blocks.COMPARATOR)
                    && !ticks.hasScheduledTick(at.north(), Blocks.OBSERVER), "unchanged output queued a signal");
            if (lit) core.deliver(0);
            else core.publish(24_000);
            cold(h, at.east(), "signal change");
            h.assertTrue(level.getBlockState(at).getValue(LIT) != lit && core.signal() == (lit ? 0 : 15),
                    "reactor skipped the signal change");
            h.assertTrue(ticks.hasScheduledTick(at.west(), Blocks.COMPARATOR), "loaded comparator missed the change");
            h.assertTrue(ticks.hasScheduledTick(at.north(), Blocks.OBSERVER), "loaded observer missed the change");
        } finally {
            for (var pos : new BlockPos[]{at.north(), at, at.west(), at.west().below()})
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), QUIET);
        }
        cold(h, at.east(), "mixed edge cleanup");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void outwardReaderDoesNotProbeBeyondAnUnrelatedConductor(GameTestHelper h) {
        var level = h.getLevel();
        var end = edge(level, 845_646);
        outward(h, end, false);
        outward(h, end.north(4), true);
        h.succeed();
    }

    private static void outward(GameTestHelper h, BlockPos end, boolean chest) {
        var level = h.getLevel();
        String layout = chest ? "outward chest" : "outward stone";
        var reader = end.west(chest ? 2 : 1);
        var at = reader.west(2);
        try {
            comparator(level, reader, Direction.EAST, false);
            level.setBlock(reader.east(), Blocks.STONE.defaultBlockState(), QUIET);
            if (chest) {
                level.setBlock(end, Blocks.CHEST.defaultBlockState().setValue(HORIZONTAL_FACING, Direction.NORTH)
                        .setValue(ChestBlock.TYPE, ChestType.LEFT), QUIET);
            }
            level.setBlock(at.east(), Blocks.STONE.defaultBlockState(), QUIET);
            var core = reactor(level, at, true);
            cold(h, end.east(), layout + " setup");
            core.setChanged();
            cold(h, end.east(), layout + " rack edit");
            core.deliver(0);
            cold(h, end.east(), layout + " shutdown");
            h.assertTrue(!level.getBlockTicks().hasScheduledTick(reader, Blocks.COMPARATOR),
                    "wrong-facing reader queued");
        } finally {
            // Even with QUIET, removing a block entity notifies through a conductor.
            // Remove the stone first so cleanup cannot warm the next layout's column.
            level.setBlock(reader.east(), Blocks.AIR.defaultBlockState(), QUIET);
            if (chest) level.setBlock(end, Blocks.AIR.defaultBlockState(), QUIET);
            for (var pos : new BlockPos[]{reader, reader.below(), at.east(), at})
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), QUIET);
        }
        cold(h, end.east(), layout + " cleanup");
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void correctionChecksTheReturningComparatorAndCurrentPath(GameTestHelper h) {
        var level = h.getLevel();
        var edge = edge(level, 845_678);
        var ticks = level.getBlockTicks();
        var readers = new BlockPos[]{edge.east().north(5), edge.east().north(2), edge.east().south(), edge.east().south(4)};
        var cores = new CompactReactorEntity[readers.length];
        try {
            for (int i = 0; i < readers.length; i++) {
                var source = readers[i].west();
                if (i == 3) {
                    level.setBlock(source, Blocks.STONE.defaultBlockState(), QUIET);
                    source = source.west();
                }
                cores[i] = reactor(level, source, true);
                cores[i].deliver(0);
            }
            cold(h, edge.east(), "waiting for readers");
            // Load the fixture explicitly and simulate the reminder reaching the head of the queue.
            level.getChunk(edge.east());
            level.setBlock(readers[3].west(), Blocks.AIR.defaultBlockState(), QUIET);
            for (int i = 0; i < readers.length; i++) {
                var reader = readers[i];
                comparator(level, reader, i == 1 ? Direction.NORTH : Direction.WEST, i != 2);
                h.assertTrue(!ticks.hasScheduledTick(reader, Blocks.COMPARATOR), "unexpected setup tick " + i);
                cores[i].refreshOutput(level, Direction.EAST);
                h.assertTrue(ticks.hasScheduledTick(reader, Blocks.COMPARATOR) == (i == 0),
                        "only the stale, facing reader should get a tick, case " + i);
            }
        } finally {
            for (var reader : readers) {
                if (level.hasChunkAt(reader)) {
                    level.setBlock(reader, Blocks.AIR.defaultBlockState(), QUIET);
                    level.setBlock(reader.below(), Blocks.AIR.defaultBlockState(), QUIET);
                }
                level.setBlock(reader.west(), Blocks.AIR.defaultBlockState(), QUIET);
                level.setBlock(reader.west(2), Blocks.AIR.defaultBlockState(), QUIET);
            }
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void paidHeatAndStopDriveBothComparatorPathsAndObserverPulses(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(3, 2, 3));
        comparator(level, at.west(), Direction.EAST, false);
        level.setBlock(at.east(), Blocks.STONE.defaultBlockState(), QUIET);
        comparator(level, at.east(2), Direction.WEST, false);
        observer(level, at.north());
        var core = reactor(level, at, false);
        core.port.insertItem(0, new ItemStack(CompactReactorContent.FUEL.get()), false);
        // Drive both edges between thermal steps. Each observer pulse runs from +2 to +4.
        h.startSequence().thenWaitUntil(() -> h.assertTrue(level.getGameTime() % SolarThermalNetwork.STEP_TICKS == 1,
                "waiting for the start of a thermal window")).thenExecute(() -> core.deliver(24_000))
                .thenExecuteAfter(3, () -> outputs(h, at, true, true))
                .thenExecuteAfter(2, () -> {
                    outputs(h, at, true, false);
                    core.deliver(0);
                }).thenExecuteAfter(3, () -> outputs(h, at, false, true))
                .thenExecuteAfter(2, () -> {
                    outputs(h, at, false, false);
                    var spent = core.port.getStackInSlot(1);
                    h.assertTrue(core.remaining() == core.fuelJoules() - 12_000 && core.port.getStackInSlot(0).isEmpty()
                            && spent.is(CompactReactorContent.SPENT.get()) && spent.getCount() == 1,
                            "expected exactly one half-second of billed heat");
                }).thenSucceed();
    }

    private static void outputs(GameTestHelper h, BlockPos at, boolean powered, boolean pulse) {
        var level = h.getLevel();
        for (var pos : new BlockPos[]{at.west(), at.east(2)})
            h.assertTrue(level.getBlockEntity(pos) instanceof ComparatorBlockEntity comparator
                    && comparator.getOutputSignal() == (powered ? 15 : 0) && level.getBlockState(pos).getValue(POWERED) == powered,
                    "wrong comparator output at " + pos + ", expected powered=" + powered);
        h.assertTrue(level.getBlockState(at.north()).getValue(POWERED) == pulse, "expected observer powered=" + pulse);
    }
}
