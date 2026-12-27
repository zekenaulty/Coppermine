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
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.ConduitDomain.ITEM;

/** Disposable server only. No direct calls to the transfer or scheduling code. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
@EventBusSubscriber(modid = "coppermine")
public final class CombinedTickCosts {
    private static final int SIZE = 126, WARM = 12, MEASURED = 50;
    private static final int LOAD = (WARM + MEASURED) * 3 * 5, TOTAL = LOAD * 2;
    private static final Direction IN = Direction.WEST, OUT = Direction.EAST;
    private static final int[][] ORDER = {{0,1,2}, {1,2,0}, {2,0,1}, {0,2,1}, {2,1,0}, {1,0,2}};
    private static Run active;

    // Exactly one selection in Rule.move's ITEM branch. All other nodes use production behavior.
    static int selector(BlockPos pos) {
        var run = active;
        if (run != null && run.sampling) {
            for (var arm : run.arms) if (pos.equals(arm.pos)) {
                arm.calls++;
                return run.variant;
            }
        }
        return 2;
    }

    private static void check(boolean ok, String why) {
        if (!ok) throw new IllegalStateException(why);
    }

    private static ItemStack iron(int n) { return new ItemStack(Items.IRON_INGOT, n); }

    private static TieredStorageEntity barrel(ServerLevel level, BlockPos pos) {
        var block = TieredStorageContent.BARRELS.get(StorageTier.NETHERITE).get();
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        var barrel = (TieredStorageEntity) level.getBlockEntity(pos);
        check(barrel.getContainerSize() == SIZE, "Expected 126 slots");
        return barrel;
    }

    private enum Kind {
        HEALTHY(64), FRAGMENTED(64), FULL(0), LAST(1);
        final int items;
        Kind(int items) { this.items = items; }
    }

    private static final class Arm {
        final BlockPos pos;
        final CopperlineConduitEntity node;
        final ConduitPort port;
        final TieredStorageEntity source, sink;
        final ItemStack[] from = new ItemStack[SIZE], to = new ItemStack[SIZE];
        Kind kind;
        int cursor, calls, beforeSource, beforeSink;

        Arm(ServerLevel level, BlockPos pos) {
            this.pos = pos;
            source = barrel(level, pos.relative(IN));
            sink = barrel(level, pos.relative(OUT));
            level.setBlockAndUpdate(pos, SolarThermalContent.CONDUIT.get().defaultBlockState());
            node = (CopperlineConduitEntity) level.getBlockEntity(pos);
            port = node.port(ITEM, IN);
            port.control = ConduitPort.Control.ALWAYS;
            port.speed = ConduitPort.speeds(ITEM) - 1;
            port.extract = node.port(ITEM, OUT).insert = true;
            node.portsChanged();
            check(port.itemInterval() == 5 && port.itemBatch() == 64 && port.cursor == 0, "Bad setup");
        }

        // Independent expected post-pull stacks. Only the two load boundaries initialize all slots.
        void configure(Kind next) {
            kind = next;
            Arrays.fill(from, ItemStack.EMPTY);
            Arrays.fill(to, ItemStack.EMPTY);
            if (kind == Kind.FULL || kind == Kind.LAST) {
                for (int i = 0; i < 112; i++) {
                    from[i] = iron(64);
                    from[i].set(DataComponents.CUSTOM_NAME, Component.literal("Batch " + i));
                }
                from[112] = iron(64 - kind.items);
                Arrays.fill(to, iron(64));
            } else to[0] = iron(64);
            for (int i = 0; i < SIZE; i++) {
                source.getItems().set(i, from[i].copy());
                sink.getItems().set(i, to[i].copy());
            }
        }

        void prepare(boolean due) {
            check(!node.isRemoved() && !source.isRemoved() && !sink.isRemoved(), "Lost fixture");
            // Silent fixture refill outside timing. The scheduled transfer sees real block capabilities.
            if (due) switch (kind) {
                case HEALTHY, FRAGMENTED -> {
                    int slots = kind == Kind.HEALTHY ? 1 : 64;
                    for (int i = 0; i < slots; i++) source.getItems().set(i, iron(64 / slots));
                    sink.getItems().set(0, ItemStack.EMPTY);
                }
                case LAST -> {
                    source.getItems().set(112, iron(64));
                    sink.getItems().set(125, iron(63));
                }
                case FULL -> {}
            }
            calls = beforeSource = beforeSink = 0;
            for (int i = 0; i < SIZE; i++) {
                beforeSource += source.getItem(i).getCount();
                beforeSink += sink.getItem(i).getCount();
            }
        }

        int verify(boolean due) {
            int moved = due ? kind.items : 0;
            if (moved > 0) cursor++;
            if (calls != (due ? 1 : 0) || port.cursor != cursor)
                throw new IllegalStateException(kind + " due=" + due + " calls=" + calls
                        + " cursor=" + port.cursor + " expected=" + cursor);
            int taken = beforeSource, given = -beforeSink;
            for (int i = 0; i < SIZE; i++) {
                var a = source.getItem(i);
                var b = sink.getItem(i);
                if (!ItemStack.matches(a, from[i]) || !ItemStack.matches(b, to[i]))
                    throw new IllegalStateException(kind + " wrong stock or components in slot " + i);
                taken -= a.getCount();
                given += b.getCount();
            }
            check(taken == moved && given == moved, "Source, sink or throughput mismatch");
            return given;
        }
    }

    private record Row(long tick, int variant, int calls, int moved, long wallNs, long cpuNs, long bytes) {}

    private static final class Run {
        final ServerLevel level;
        final Arm[] arms = new Arm[4];
        final Row[] rows = new Row[TOTAL];
        final com.sun.management.ThreadMXBean bean = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        final long thread = Thread.currentThread().threadId();
        int n, variant;
        boolean sampling;
        long tick, wall, cpu, bytes;
        String failure;

        Run(GameTestHelper h) {
            level = h.getLevel();
            check(bean.isCurrentThreadCpuTimeSupported() && bean.isThreadCpuTimeEnabled()
                    && bean.isThreadAllocatedMemorySupported() && bean.isThreadAllocatedMemoryEnabled(),
                    "Need thread CPU and allocation counters");
            // The room is 8 x 7 x 8. Use actual packed world coordinates, including negative Z.
            int placed = 0;
            for (int z = 1; z <= 6 && placed < arms.length; z++) {
                for (int y = 1; y <= 5; y++) {
                    var pos = h.absolutePos(new BlockPos(3, y, z));
                    if (placed > 0 && (Math.floorMod(pos.asLong(), 5) != Math.floorMod(arms[0].pos.asLong(), 5)
                            || pos.distManhattan(arms[placed - 1].pos) <= 1)) continue;
                    check(level.hasChunkAt(pos) && level.hasChunkAt(pos.west()) && level.hasChunkAt(pos.east()),
                            "Test room not loaded");
                    arms[placed++] = new Arm(level, pos);
                    break;
                }
            }
            check(placed == arms.length, "Need four isolated arms with equal phase");
        }

        void begin() {
            check(!sampling, "Missing server post event");
            tick = level.getGameTime() + 1;
            int phase = Math.floorMod(tick + arms[0].pos.asLong(), 5);
            if (n == 0 && phase != 0) return;
            check(phase == n % 5 && (n == 0 || rows[n - 1].tick + 1 == tick), "Tick gap");
            if (n % LOAD == 0) {
                for (int i = 0; i < arms.length; i++)
                    arms[i].configure(n == 0 ? Kind.values()[i] : Kind.FRAGMENTED);
            }
            int round = n % LOAD / 15;
            variant = ORDER[round % ORDER.length][n / 5 % 3];
            for (var arm : arms) arm.prepare(phase == 0);
            sampling = true;
            bytes = bean.getThreadAllocatedBytes(thread);
            cpu = bean.getCurrentThreadCpuTime();
            wall = System.nanoTime();
        }

        void end() {
            long elapsed = System.nanoTime() - wall;
            long used = bean.getCurrentThreadCpuTime() - cpu;
            long allocated = bean.getThreadAllocatedBytes(thread) - bytes;
            sampling = false;
            check(level.getGameTime() == tick && Thread.currentThread().threadId() == thread, "Wrong tick or thread");
            check(cpu >= 0 && bytes >= 0 && used >= 0 && allocated >= 0, "Counter unavailable");
            int moved = 0, calls = 0;
            for (var arm : arms) {
                moved += arm.verify(n % 5 == 0);
                calls += arm.calls;
            }
            rows[n++] = new Row(tick, variant, calls, moved, elapsed, used, allocated);
            if (n == TOTAL) {
                active = null;
                for (var arm : arms) {
                    arm.port.extract = false;
                    arm.node.portsChanged();
                }
            }
        }

        void abort(RuntimeException ex) {
            active = null;
            failure = "Sample " + n + " at " + tick + " variant " + variant + " " + ex;
        }

        // Only report success or failure inside the GameTest callback. Keep logging out of all samples.
        void report(GameTestHelper h) {
            if (active == this) active = null;
            if (failure != null) h.fail(failure);
            h.assertTrue(n == TOTAL, "Incomplete server tick sample count " + n);
            for (int i = 0; i < n; i++) {
                var row = rows[i];
                int round = i % LOAD / 15;
                System.out.println("COMBINED shape=" + (i < LOAD ? "mixed" : "fragmented")
                        + " stage=" + (round < WARM ? "warm" : "measured")
                        + " variant=" + row.variant + " round=" + round + " phase=" + i % 5
                        + " tick=" + row.tick + " calls=" + row.calls + " moved=" + row.moved
                        + " wallNs=" + row.wallNs + " cpuNs=" + row.cpuNs + " bytes=" + row.bytes);
            }
            h.succeed();
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void pre(ServerTickEvent.Pre event) {
        var run = active;
        if (run == null || run.level.getServer() != event.getServer()) return;
        try { run.begin(); }
        catch (RuntimeException ex) { run.abort(ex); }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void post(ServerTickEvent.Post event) {
        var run = active;
        if (run == null || !run.sampling || run.level.getServer() != event.getServer()) return;
        try { run.end(); }
        catch (RuntimeException ex) { run.abort(ex); }
    }

    @SubscribeEvent
    public static void stopping(ServerStoppingEvent event) {
        if (active != null && active.level.getServer() == event.getServer()) active = null;
    }

    @GameTest(template = "test_room", batch = "combined_cost", timeoutTicks = 2500)
    public static void synchronizedNativePulls(GameTestHelper h) {
        h.assertTrue(active == null, "Concurrent combined measurement");
        var run = new Run(h);
        h.runAfterDelay(TOTAL + 16, () -> run.report(h));
        active = run;
    }
}
