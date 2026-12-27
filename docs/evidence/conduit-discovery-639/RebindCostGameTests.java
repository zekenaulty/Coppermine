package dev.zythis.coppermine;

import java.lang.management.ManagementFactory;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.ConduitDomain.ITEM;

/** Private same-thread paired timing. Only the call to items() is inside the measurement. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class RebindCostGameTests {
    private static final int WARM = 160, N = 400;

    private record Case(int slots, int count, int initial) {
        int expected() { return Math.min(64 - initial, slots * count); }
        String label() { return slots + "x" + count + (initial > 0 ? "-stock" + initial : ""); }
    }

    private static final class Stats {
        final long[] ns = new long[N], bytes = new long[N], sourceCalls = new long[N],
                sinkCalls = new long[N], probes = new long[N];
        long total;
        private static String p50p95(long[] values) {
            Arrays.sort(values);
            return values[N / 2 - 1] + "/" + values[N * 95 / 100 - 1];
        }
        void report(Case c, String implementation) {
            System.out.println("REBIND case=" + c.label() + " impl=" + implementation
                    + " warm=" + WARM + " pairs=" + N + " movedTotal=" + total
                    + " p50/p95 ns=" + p50p95(ns) + " B=" + p50p95(bytes)
                    + " sourceLookups=" + p50p95(sourceCalls) + " sinkLookups=" + p50p95(sinkCalls)
                    + " extractProbes=" + p50p95(probes));
        }
    }

    @GameTest(template = "test_room", batch = "rebind_cost")
    public static void rebindItemsCostProfile(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(2, 3, 3));
        var source = ConduitTestEndpoint.place(level, pos.west(), 27, 1);
        var sink = ConduitTestEndpoint.place(level, pos.south(), 1, 1);
        level.setBlockAndUpdate(pos, SolarThermalContent.CONDUIT.get().defaultBlockState());
        var node = (CopperlineConduitEntity) level.getBlockEntity(pos);
        var port = node.port(ITEM, Direction.WEST);
        port.extract = true;
        port.control = ConduitPort.Control.ALWAYS;
        port.speed = ConduitPort.speeds(ITEM) - 1;
        node.port(ITEM, Direction.SOUTH).insert = true;
        node.portsChanged();
        var bean = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        h.assertTrue(bean.isThreadAllocatedMemorySupported() && bean.isThreadAllocatedMemoryEnabled(),
                "Need thread allocation measurements enabled");
        long tid = Thread.currentThread().threadId();
        for (var c : new Case[]{new Case(1, 64, 0), new Case(4, 16, 0), new Case(16, 4, 0),
                new Case(27, 1, 0), new Case(27, 1, 63), new Case(27, 1, 64)}) {
            var reference = new Stats();
            var candidate = new Stats();
            for (int pair = -WARM; pair < N; pair++) {
                for (int phase = 0; phase < 2; phase++) {
                    boolean live = ((pair + phase) & 1) != 0;
                    var stats = live ? candidate : reference;
                    for (int i = 0; i < source.items.getSlots(); i++)
                        source.items.setStackInSlot(i, i < c.slots ? new ItemStack(Items.IRON_INGOT, c.count) : ItemStack.EMPTY);
                    sink.items.setStackInSlot(0, c.initial > 0 ? new ItemStack(Items.IRON_INGOT, c.initial) : ItemStack.EMPTY);
                    port.cursor = 0;
                    source.itemLookups = sink.itemLookups = source.itemProbes = 0;
                    long startBytes = bean.getThreadAllocatedBytes(tid);
                    long start = System.nanoTime();
                    int moved = live
                            ? ConduitTransfer.items(level, node, Direction.WEST, port, null, 64, null)
                            : ReferenceTransfer.items(level, node, Direction.WEST, port, null, 64, null);
                    long elapsed = System.nanoTime() - start;
                    long allocated = bean.getThreadAllocatedBytes(tid) - startBytes;
                    int left = 0;
                    for (int i = 0; i < source.items.getSlots(); i++)
                        left += source.items.getStackInSlot(i).getCount();
                    int end = sink.items.getStackInSlot(0).getCount();
                    if (moved != c.expected() || left != c.slots * c.count - moved
                            || end != c.initial + moved || allocated < 0)
                        throw new AssertionError("REBIND case=" + c.label() + " live=" + live + " pair=" + pair
                                + " moved=" + moved + " source=" + left + " sink=" + end + " bytes=" + allocated);
                    if (pair < 0) continue;
                    stats.total += moved;
                    stats.ns[pair] = elapsed;
                    stats.bytes[pair] = allocated;
                    stats.sourceCalls[pair] = source.itemLookups;
                    stats.sinkCalls[pair] = sink.itemLookups;
                    stats.probes[pair] = source.itemProbes;
                }
            }
            reference.report(c, "reference");
            candidate.report(c, "candidate");
        }
        h.succeed();
    }
}
