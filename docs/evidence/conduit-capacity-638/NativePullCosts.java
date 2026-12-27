package dev.zythis.coppermine;

import java.lang.management.ManagementFactory;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.ConduitDomain.ITEM;

/** Private, paired measurement of one item pull. Setup and per-slot checks are outside the sample. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class NativePullCosts {
    private static final int SIZE = 126, WARM = 120, N = 500;
    private static final Direction IN = Direction.WEST, OUT = Direction.EAST;

    private enum Shape {
        empty(0), healthy(64), full(0), last(1), ambiguous(1), reopen(7);
        final int moved;
        Shape(int moved) { this.moved = moved; }
    }

    private static ItemStack iron(int count) { return new ItemStack(Items.IRON_INGOT, count); }

    private static ItemStack named(int index) {
        var stack = iron(64);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Batch " + index));
        return stack;
    }

    private static TieredStorageEntity barrel(GameTestHelper h, BlockPos pos) {
        var block = TieredStorageContent.BARRELS.get(StorageTier.NETHERITE).get();
        h.getLevel().setBlockAndUpdate(pos, block.defaultBlockState());
        var barrel = (TieredStorageEntity) h.getLevel().getBlockEntity(pos);
        h.assertTrue(barrel.getContainerSize() == SIZE, "Expected 126 slots");
        return barrel;
    }

    private record Line(ServerLevel level, CopperlineConduitEntity node, ConduitPort port,
                        TieredStorageEntity source, TieredStorageEntity sink) {
        int pull(boolean live) {
            return live ? ConduitTransfer.items(level, node, IN, port, null, 64, null)
                    : ReferenceTransfer.items(level, node, IN, port, null, 64, null);
        }
    }

    private static final class Trial {
        final Shape shape;
        final ItemStack[] from = new ItemStack[SIZE], to = new ItemStack[SIZE];
        final ItemStack initial = iron(32);

        Trial(Line line, Shape shape) {
            this.shape = shape;
            // Independent expected post-pull stacks. Install copies once, then reset only changed slots.
            Arrays.fill(from, ItemStack.EMPTY);
            Arrays.fill(to, shape == Shape.empty || shape == Shape.healthy ? ItemStack.EMPTY : iron(64));
            switch (shape) {
                case empty -> {}
                case healthy -> to[0] = iron(64);
                case full, last, ambiguous -> {
                    for (int i = 0; i < 112; i++) from[i] = named(i);
                    from[112] = iron(64 - shape.moved);
                    if (shape == Shape.ambiguous) to[124] = named(999).copyWithCount(63);
                }
                case reopen -> { from[0] = iron(25); from[1] = iron(32); }
            }
            for (int i = 0; i < SIZE; i++) {
                line.source.setItem(i, from[i].copy());
                line.sink.setItem(i, to[i].copy());
            }
        }

        void prepare(Line line, boolean live) {
            line.port.cursor = 0;
            switch (shape) {
                case healthy -> { line.source.setItem(0, iron(64)); line.sink.setItem(0, ItemStack.EMPTY); }
                case last, ambiguous -> { line.source.setItem(112, iron(64)); line.sink.setItem(125, iron(63)); }
                case reopen -> {
                    line.source.setItem(0, initial.copy());
                    verify(line, live, line.pull(live), true);
                    line.sink.getItem(125).shrink(7); // no notification before the measured pull
                }
                default -> {}
            }
        }

        void verify(Line line, boolean live, int moved, boolean priming) {
            int expected = priming ? 0 : shape.moved;
            if (moved != expected || line.port.cursor != (expected == 0 ? 0 : 1))
                throw new AssertionError(shape + " live=" + live + " moved=" + moved + " cursor=" + line.port.cursor);
            for (int i = 0; i < SIZE; i++) {
                var stack = priming && i == 0 ? initial : from[i];
                if (!ItemStack.matches(stack, line.source.getItem(i)) || !ItemStack.matches(to[i], line.sink.getItem(i)))
                    throw new AssertionError(shape + " live=" + live + " priming=" + priming + " wrong slot " + i);
            }
        }
    }

    private static final class Samples {
        final long[] ns = new long[N], bytes = new long[N];
        int total;
        private static String percentiles(long[] values) {
            Arrays.sort(values);
            return values[N / 2 - 1] + "/" + values[95 * N / 100 - 1];
        }
        void report(Shape shape, String name) {
            System.out.println("NATIVE shape=" + shape + " impl=" + name + " warm=" + WARM + " count=" + N
                    + " movedTotal=" + total + " p50/p95 ns=" + percentiles(ns) + " B=" + percentiles(bytes));
        }
    }

    @GameTest(template = "test_room", batch = "native_cost")
    public static void nativePullCostsPaired(GameTestHelper h) {
        var pos = h.absolutePos(new BlockPos(3, 3, 3));
        var source = barrel(h, pos.relative(IN));
        var sink = barrel(h, pos.relative(OUT));
        var level = h.getLevel();
        level.setBlockAndUpdate(pos, SolarThermalContent.CONDUIT.get().defaultBlockState());
        var node = (CopperlineConduitEntity) level.getBlockEntity(pos);
        var port = node.port(ITEM, IN);
        port.control = ConduitPort.Control.ALWAYS;
        port.speed = ConduitPort.speeds(ITEM) - 1;
        port.extract = node.port(ITEM, OUT).insert = true;
        node.port(ITEM, OUT).priority = 5;
        node.portsChanged();
        var line = new Line(level, node, port, source, sink);
        var bean = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        h.assertTrue(bean.isThreadAllocatedMemorySupported() && bean.isThreadAllocatedMemoryEnabled(),
                "Need server thread allocation measurements");
        long tid = Thread.currentThread().threadId();
        for (var shape : Shape.values()) {
            var trial = new Trial(line, shape);
            var reference = new Samples();
            var candidate = new Samples();
            for (int pair = -WARM; pair < N; pair++) {
                for (int phase = 0; phase < 2; phase++) {
                    boolean live = ((pair + phase) & 1) != 0;
                    var samples = live ? candidate : reference;
                    trial.prepare(line, live);
                    long before = bean.getThreadAllocatedBytes(tid);
                    long start = System.nanoTime();
                    int moved = line.pull(live);
                    long elapsed = System.nanoTime() - start;
                    long allocated = bean.getThreadAllocatedBytes(tid) - before;
                    trial.verify(line, live, moved, false);
                    if (before < 0 || allocated < 0) throw new AssertionError("No allocation reading");
                    if (pair < 0) continue;
                    samples.ns[pair] = elapsed;
                    samples.bytes[pair] = allocated;
                    samples.total += moved;
                }
            }
            reference.report(shape, "reference");
            candidate.report(shape, "candidate");
        }
        h.succeed();
    }
}
