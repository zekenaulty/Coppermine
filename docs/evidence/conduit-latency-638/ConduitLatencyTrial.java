package dev.zythis.coppermine;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.ConduitDomain.ITEM;
import static dev.zythis.coppermine.ConduitSchedule.Stages.*;

/** Evidence overlay, never part of the required suite. Copy beside the testmod sources to run. See README.md. */
@EventBusSubscriber(modid = "coppermine")
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ConduitLatencyTrial {
    private static final Direction IN = Direction.WEST, OUT = Direction.DOWN;
    private static final ConduitSchedule.Stages[] MODES = ConduitSchedule.Stages.values();
    private static final Item[] GOODS = {Items.IRON_INGOT, Items.COPPER_INGOT, Items.COAL};

    private static void say(String s) { System.out.println("TRIAL," + s); }

    // ---- loaded server

    enum Stock { SUPPLIED, IDLE, BLOCKED }

    record Case(String name, int arms, int length, int receivers, int colors, int count, ConduitSchedule.Stages mode,
                boolean reuse, Stock stock, boolean aligned, boolean extracting) {
        Case(String name, int arms, int length, int receivers, int count, ConduitSchedule.Stages mode, boolean reuse) {
            this(name, arms, length, receivers, 1, count, mode, reuse, Stock.SUPPLIED, false, true);
        }
    }

    private static List<Case> cases() {
        var out = new ArrayList<Case>();
        out.add(new Case("control-64", 64, 16, 1, 1, 0, OFF, true, Stock.SUPPLIED, false, false));
        for (boolean reuse : new boolean[] {false, true}) {
            out.add(new Case("base", 64, 16, 1, 0, OFF, reuse));
            out.add(new Case("equal-rate-5-plain-arms", 320, 16, 1, 0, OFF, reuse));
            out.add(new Case("equal-rate-together", 64, 16, 1, 4, TOGETHER, reuse));
            out.add(new Case("equal-rate-spread", 64, 16, 1, 4, SPREAD, reuse));
            out.add(new Case("long-route-base", 64, 128, 1, 0, OFF, reuse));
            out.add(new Case("long-route-together", 64, 128, 1, 4, TOGETHER, reuse));
            out.add(new Case("long-route-spread", 64, 128, 1, 4, SPREAD, reuse));
            out.add(new Case("16-receivers-spread", 64, 16, 16, 4, SPREAD, reuse));
            out.add(new Case("16-colors-all-fitted", 16, 16, 16, 16, 4, SPREAD, reuse, Stock.SUPPLIED, false, true));
            out.add(new Case("hundreds-base", 512, 16, 1, 0, OFF, reuse));
            out.add(new Case("hundreds-spread", 512, 16, 1, 4, SPREAD, reuse));
        }
        out.add(new Case("control-512", 512, 16, 1, 1, 0, OFF, true, Stock.SUPPLIED, false, false));
        out.add(new Case("hundreds-two-stages", 512, 16, 1, 2, SPREAD, true));
        out.add(new Case("hundreds-together", 512, 16, 1, 4, TOGETHER, true));
        out.add(new Case("aligned-together", 64, 16, 1, 1, 4, TOGETHER, true, Stock.SUPPLIED, true, true));
        out.add(new Case("aligned-spread", 64, 16, 1, 1, 4, SPREAD, true, Stock.SUPPLIED, true, true));
        out.add(new Case("idle-base", 512, 16, 1, 1, 0, OFF, true, Stock.IDLE, false, true));
        out.add(new Case("idle-spread", 512, 16, 1, 1, 4, SPREAD, true, Stock.IDLE, false, true));
        out.add(new Case("blocked-base", 512, 16, 1, 1, 0, OFF, true, Stock.BLOCKED, false, true));
        out.add(new Case("blocked-spread", 512, 16, 1, 1, 4, SPREAD, true, Stock.BLOCKED, false, true));
        return out;
    }

    private static final int WARM = 60, REST = 200, MEASURE = 400, ROUNDS = 2;
    private static Run run;
    private static long began, allocated;

    private static final class Run {
        final ServerLevel level;
        final BlockPos origin;
        final List<Case> cases = new ArrayList<>();
        final List<BlockPos> placed = new ArrayList<>();
        final List<BarrelBlockEntity> sources = new ArrayList<>(), sinks = new ArrayList<>();
        final long[] nanos = new long[MEASURE], rest = new long[REST];
        final List<CopperlineConduitEntity> starts = new ArrayList<>();
        boolean resting;
        long restBytes;
        int index = -1, tick, round;
        long delivered, arrived, bytes, walks, gcs, sent;
        boolean done;

        Run(ServerLevel level, BlockPos origin) {
            this.level = level;
            this.origin = origin;
            cases.addAll(cases());
        }

        Case now() { return cases.get(index); }

        void next() {
            for (var b : sources) b.clearContent();
            for (var b : sinks) b.clearContent();
            for (var p : placed) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16);
            placed.clear(); sources.clear(); sinks.clear(); starts.clear();
            if (++index == cases.size()) {
                index = 0;
                if (++round == ROUNDS) { done = true; ConduitSchedule.stages = OFF; return; }
            }
            var c = now();
            ConduitSchedule.stages = c.mode;
            int dx = c.aligned ? 5 : 2, dy = c.aligned ? 5 : 4, wide = 64;
            for (int i = 0; i < c.arms; i++) arm(c, origin.offset(i % wide * dx, i / wide * dy, 0));
            tick = -WARM;
            sent = arrived = 0;
            resting = true;
            restBytes = 0;
        }

        private BarrelBlockEntity barrel(BlockPos p) {
            level.setBlock(p, Blocks.BARREL.defaultBlockState(), 2 | 16);
            placed.add(p);
            return (BarrelBlockEntity) level.getBlockEntity(p);
        }

        // The source sits above the first segment, so neighboring lines two blocks away never touch.
        private void arm(Case c, BlockPos at) {
            var nodes = new ArrayList<CopperlineConduitEntity>();
            for (int z = 0; z < c.length; z++) {
                var p = at.south(z);
                level.setBlock(p, SolarThermalContent.CONDUIT.get().defaultBlockState(), 2 | 16);
                placed.add(p);
                nodes.add((CopperlineConduitEntity) level.getBlockEntity(p));
            }
            var source = barrel(at.above());
            sources.add(source);
            for (int r = 0; r < c.receivers; r++) {
                var end = nodes.get(c.length - 1 - r);
                var sink = barrel(end.getBlockPos().below());
                sinks.add(sink);
                if (c.stock == Stock.BLOCKED) for (int i = 0; i < 27; i++) sink.setItem(i, new ItemStack(Items.COAL, 64));
                end.rule(ITEM, OUT, Direction.UP, 0).insert = true;
                end.rule(ITEM, OUT, Direction.UP, 0).insertChannel = c.colors == 1 ? 0 : r;
                end.portsChanged();
            }
            var node = nodes.getFirst();
            var fitted = node.hardware();
            for (int k = 0; k < c.colors; k++) {
                var p = node.rule(ITEM, Direction.UP, Direction.DOWN, k);
                p.extractChannel = k;
                p.extract = false;
                p.speed = ConduitPort.ITEM_RATES.length - 1;
                p.control = ConduitPort.Control.ALWAYS;
                if (c.count > 0) fitted = fitted.with(new ConduitHardware.Key(Direction.UP, ITEM, k), c.count);
            }
            starts.add(node);
            node.hardwareChanged(fitted);
            node.portsChanged();
        }

        void begin() {
            resting = false;
            tick = -WARM;
            var c = now();
            if (c.extracting) for (var node : starts) {
                for (int k = 0; k < c.colors; k++) node.rule(ITEM, Direction.UP, Direction.DOWN, k).extract = true;
                node.portsChanged();
            }
        }

        /** Outside the timed interval. Empty what arrived and top the source up again. */
        void service() {
            var c = now();
            if (c.stock != Stock.BLOCKED) for (var b : sinks) for (int i = 0; i < 27; i++) {
                int n = b.getItem(i).getCount();
                if (n == 0) break;
                delivered += n;
                arrived += n;
                b.setItem(i, ItemStack.EMPTY);
            }
            if (c.stock != Stock.IDLE) for (var b : sources) for (int i = 0; i < 27; i++) {
                int n = b.getItem(i).getCount();
                if (n == 64) break;
                sent += 64 - n;
                b.setItem(i, new ItemStack(Items.IRON_INGOT, 64));
            }
        }
    }

    /** Trimmed by one percent at the top, where collections and the host intrude. */
    private static double mean(long[] sorted) {
        return Arrays.stream(sorted, 0, sorted.length * 99 / 100).average().orElse(0);
    }

    private static long collections() {
        return ManagementFactory.getGarbageCollectorMXBeans().stream().mapToLong(GarbageCollectorMXBean::getCollectionCount).sum();
    }

    private static long bytes() {
        return ((com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean()).getCurrentThreadAllocatedBytes();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void before(ServerTickEvent.Pre event) {
        if (run == null || run.done || run.index < 0) return;
        // Dropping the topology before every tick makes each arm search again, as main does today.
        if (!run.now().reuse) ConduitRedstone.invalidate(run.level);
        allocated = bytes();
        began = System.nanoTime();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void after(ServerTickEvent.Post event) {
        long ended = System.nanoTime(), used = bytes() - allocated;
        var r = run;
        if (r == null || r.done) return;
        if (r.index < 0) { r.next(); return; }
        if (r.resting) {
            if (r.tick >= 0) { r.rest[r.tick] = ended - began; r.restBytes += used; }
            if (++r.tick == REST) r.begin();
            return;
        }
        if (r.tick >= 0) {
            r.nanos[r.tick] = ended - began;
            r.bytes += used;
        }
        r.service();
        if (++r.tick == 0) {
            r.delivered = r.bytes = 0;
            r.walks = ConduitRoutes.walks;
            r.gcs = collections();
        }
        if (r.tick < MEASURE) return;
        var c = r.now();
        var t = r.nanos.clone();
        Arrays.sort(t);
        var idle = r.rest.clone();
        Arrays.sort(idle);
        int entities = 0, loose = 0;
        var kinds = new java.util.TreeMap<String, Integer>();
        for (var e : r.level.getAllEntities()) {
            entities++;
            if (e instanceof net.minecraft.world.entity.item.ItemEntity) loose++;
            kinds.merge(net.minecraft.world.entity.EntityType.getKey(e.getType()).getPath(), 1, Integer::sum);
        }
        say("entities," + c.name + "," + kinds);
        // Service has just topped every source up, so everything ever supplied is either still there or arrived.
        long supplied = 0;
        for (var b : r.sources) for (int i = 0; i < 27; i++) supplied += b.getItem(i).getCount();
        long missing = r.sent - supplied - r.arrived;
        int late = 0;
        for (long n : t) if (n > 50_000_000) late++;
        say(String.format("load,%d,%s,%s,%d,%d,%d,%d,%d,%s,%.0f,%.3f,%.3f,%.3f,%.3f,%.3f,%.3f,%d,%.1f,%.0f,%.0f,%d,%d,%d,%d", r.round, c.name, c.reuse ? "kept" : "searched",
                c.arms, c.length, c.receivers, c.colors, c.count, c.mode, r.delivered * 20.0 / MEASURE / c.arms,
                mean(idle) / 1e6, mean(t) / 1e6, t[MEASURE / 2] / 1e6, t[MEASURE * 95 / 100] / 1e6, t[MEASURE * 99 / 100] / 1e6, t[MEASURE - 1] / 1e6, late,
                (ConduitRoutes.walks - r.walks) / (double) MEASURE, r.restBytes / 1024.0 / REST, r.bytes / 1024.0 / MEASURE, collections() - r.gcs, entities, loose, missing));
        r.next();
    }

    @GameTest(template = "test_room", batch = "latency_load", timeoutTicks = 200_000)
    public static void loadedServer(GameTestHelper h) {
        var origin = h.absolutePos(new BlockPos(0, 20, 64));
        var level = h.getLevel();
        for (int x = -1; x <= 21; x++) for (int z = -1; z <= 9; z++)
            level.setChunkForced((origin.getX() >> 4) + x, (origin.getZ() >> 4) + z, true);
        say("load,round,case,routes,arms,length,receivers,colors,stages,mode,items_per_20t_per_arm,rest_mean_ms,mean_ms,p50_ms,p95_ms,p99_ms,max_ms,over50,walks_per_tick,rest_kib_per_tick,kib_per_tick,gcs,entities,loose_items,missing_items");
        // Force-loaded ground otherwise fills with slimes and animals during the run.
        level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING).set(false, level.getServer());
        h.runAfterDelay(200, () -> {
            for (var e : level.getAllEntities()) if (e instanceof net.minecraft.world.entity.Mob) e.discard();
            run = new Run(level, origin);
        });
        h.succeedWhen(() -> h.assertTrue(run != null && run.done, "measuring"));
    }

    // ---- one arm, stepped directly through every phase

    private record Rig(GameTestHelper h, CopperlineConduitEntity node, ConduitTestEndpoint source, ConduitTestEndpoint[] sinks) {
        void tick(int t) {
            var s = node.port(ITEM, Direction.WEST).schedule;
            if (t % 5 == 0) s.pull(h.getLevel(), node, Direction.WEST, t);
            s.extra(h.getLevel(), node, Direction.WEST, t);
        }
    }

    /** Sinks hang below a straight line, one color each. */
    private static Rig rig(GameTestHelper h, int colors, int fitted, int sinkSlots) {
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(0, 40, 0));
        var source = ConduitTestEndpoint.place(level, at.west(), 64, 1);
        var sinks = new ConduitTestEndpoint[colors];
        for (int i = 0; i < 16; i++) level.setBlock(at.east(i), Blocks.AIR.defaultBlockState(), 2);
        for (int i = 0; i < colors; i++) {
            level.setBlockAndUpdate(at.east(i), SolarThermalContent.CONDUIT.get().defaultBlockState());
            sinks[i] = ConduitTestEndpoint.place(level, at.east(i).below(), sinkSlots, 1);
            var c = (CopperlineConduitEntity) level.getBlockEntity(at.east(i));
            var p = c.port(ITEM, Direction.DOWN);
            p.insert = true;
            p.insertChannel = i;
            c.portsChanged();
        }
        var node = (CopperlineConduitEntity) level.getBlockEntity(at);
        for (int i = 0; i < colors; i++) {
            var p = node.rule(ITEM, Direction.WEST, Direction.EAST, i);
            p.extract = true;
            p.extractChannel = i;
            p.speed = ConduitPort.ITEM_RATES.length - 1;
            p.control = ConduitPort.Control.ALWAYS;
        }
        node.portsChanged();
        node.hardwareChanged(node.hardware().with(new ConduitHardware.Key(Direction.WEST, ITEM, 0), fitted));
        return new Rig(h, node, source, sinks);
    }

    private static int take(ConduitTestEndpoint e, Item item) {
        int n = 0;
        for (int i = 0; i < e.items.getSlots(); i++) if (e.items.getStackInSlot(i).is(item)) {
            n += e.items.getStackInSlot(i).getCount();
            e.items.setStackInSlot(i, ItemStack.EMPTY);
        }
        return n;
    }

    private static int count(ConduitTestEndpoint e, Item item) {
        int n = 0;
        for (int i = 0; i < e.items.getSlots(); i++) if (e.items.getStackInSlot(i).is(item)) n += e.items.getStackInSlot(i).getCount();
        return n;
    }

    @GameTest(template = "test_room", batch = "latency_arm")
    public static void oneArm(GameTestHelper h) {
        batch(h);
        recipe(h);
        contest(h);
        arms(h);
        ConduitSchedule.stages = OFF;
        h.succeed();
    }

    /** Seven full piles through one inlet: three of iron and four of copper, as in the Wash comparison. */
    private static void batch(GameTestHelper h) {
        say("batch,mode,stages,first_arrival_by_phase,last_arrival_by_phase");
        for (var mode : MODES) for (int n = mode == OFF ? 0 : 1; n <= (mode == OFF ? 0 : 4); n++) {
            ConduitSchedule.stages = mode;
            var first = new int[5];
            var last = new int[5];
            for (int phase = 0; phase < 5; phase++) {
                var r = rig(h, 1, n, 9);
                // Run the empty arm first. Stock that arrives mid-window must wait for the base pull.
                for (int t = 0; t < 5 + phase; t++) r.tick(t);
                for (int i = 0; i < 7; i++) r.source.items.setStackInSlot(i, new ItemStack(GOODS[i < 3 ? 0 : 1], 64));
                first[phase] = -1;
                int had = 0;
                for (int t = 5 + phase, waited = 0; had < 448 && waited < 200; t++, waited++) {
                    r.tick(t);
                    int now = count(r.sinks[0], GOODS[0]) + count(r.sinks[0], GOODS[1]);
                    if (now > had) { if (first[phase] < 0) first[phase] = waited; last[phase] = waited; }
                    had = now;
                }
            }
            say("batch," + mode + "," + n + "," + Arrays.toString(first).replace(", ", "/") + "," + Arrays.toString(last).replace(", ", "/"));
        }
    }

    /** A machine holding one stack of each ingredient that consumes a full set at once. Transport is the only limit. */
    private static void recipe(GameTestHelper h) {
        say("recipe,mode,stages,ingredients,sets_per_1200_ticks");
        for (int kinds = 1; kinds <= 3; kinds++) for (var mode : MODES) for (int n = mode == OFF ? 0 : 1; n <= (mode == OFF ? 0 : 4); n++) {
            ConduitSchedule.stages = mode;
            var r = rig(h, 1, n, 9);
            var filter = r.node.port(ITEM, Direction.DOWN).insertFilter;
            filter.limit = true;
            for (int k = 0; k < kinds; k++) filter.items[k] = new ItemStack(GOODS[k], 64);
            r.node.portsChanged();
            int sets = 0;
            for (int t = 0; t < 1200; t++) {
                for (int i = 0; i < kinds * 8; i++) r.source.items.setStackInSlot(i, new ItemStack(GOODS[i / 8], 64));
                r.tick(t);
                boolean ready = true;
                for (int k = 0; k < kinds; k++) ready &= count(r.sinks[0], GOODS[k]) >= 64;
                if (ready) { sets++; for (int k = 0; k < kinds; k++) take(r.sinks[0], GOODS[k]); }
            }
            say("recipe," + mode + "," + n + "," + kinds + "," + sets);
        }
    }

    /** A fitted arm and a plain one on opposite sides of the same barrel, two ticks apart. */
    private static void arms(GameTestHelper h) {
        say("arms,mode,iron_per_tick,fitted_arm,plain_arm,left");
        for (int rate : new int[] {1, 8, 16, 64}) for (var mode : MODES) {
            ConduitSchedule.stages = mode;
            var r = rig(h, 1, mode == OFF ? 0 : 4, 64);
            var level = h.getLevel();
            var at = r.node.getBlockPos().west(2);
            level.setBlockAndUpdate(at, SolarThermalContent.CONDUIT.get().defaultBlockState());
            var sink = ConduitTestEndpoint.place(level, at.below(), 64, 1);
            var node = (CopperlineConduitEntity) level.getBlockEntity(at);
            node.port(ITEM, Direction.DOWN).insert = true;
            var p = node.port(ITEM, Direction.EAST);
            p.extract = true;
            p.speed = ConduitPort.ITEM_RATES.length - 1;
            p.control = ConduitPort.Control.ALWAYS;
            node.portsChanged();
            int a = 0, b = 0;
            for (int t = 0; t < 4800; t++) {
                for (int left = rate, i = 0; left > 0 && i < 32; i++)
                    left = r.source.items.insertItem(i, new ItemStack(Items.IRON_INGOT, left), false).getCount();
                r.tick(t);
                if (t % 5 == 2) node.port(ITEM, Direction.EAST).schedule.pull(level, node, Direction.EAST, t - 2);
                a += take(r.sinks[0], Items.IRON_INGOT);
                b += take(sink, Items.IRON_INGOT);
            }
            say("arms," + mode + "," + rate + "," + a + "," + b + "," + count(r.source, Items.IRON_INGOT));
            level.removeBlock(at, false);
        }
    }

    /** One fitted color against unfitted ones on the same arm. Share of iron, and the longest wait of an unfitted color. */
    private static void contest(GameTestHelper h) {
        say("contest,mode,colors,iron_per_tick,filler_for_fitted,fitted_iron,unfitted_iron_each_min,unfitted_iron_each_max,unfitted_longest_wait,left");
        for (int colors : new int[] {2, 16}) for (boolean filler : new boolean[] {false, true}) for (int rate : new int[] {1, 4, 8, 16, 64, 320})
            for (var mode : MODES) {
                ConduitSchedule.stages = mode;
                var r = rig(h, colors, mode == OFF ? 0 : 4, 64);
                if (filler) for (int i = 1; i < colors; i++) {
                    var c = (CopperlineConduitEntity) h.getLevel().getBlockEntity(r.node.getBlockPos().east(i));
                    c.port(ITEM, Direction.DOWN).insertFilter.items[0] = new ItemStack(Items.IRON_INGOT);
                    c.portsChanged();
                }
                var got = new int[colors];
                var seen = new int[colors];
                int wait = 0, added = 0, horizon = 4800;
                for (int t = 0; t < horizon; t++) {
                    for (int left = rate, i = 0; left > 0 && i < 32; i++) {
                        int n = Math.min(64, left);
                        var rest = r.source.items.insertItem(i, new ItemStack(Items.IRON_INGOT, n), false);
                        left -= n - rest.getCount();
                        added += n - rest.getCount();
                    }
                    if (filler) for (int i = 40; i < 48; i++) r.source.items.setStackInSlot(i, new ItemStack(Items.COAL, 64));
                    r.tick(t);
                    for (int i = 0; i < colors; i++) {
                        int n = take(r.sinks[i], Items.IRON_INGOT);
                        take(r.sinks[i], Items.COAL);
                        got[i] += n;
                        if (n > 0) seen[i] = t;
                        else if (i > 0) wait = Math.max(wait, t - seen[i]);
                    }
                }
                int left = count(r.source, Items.IRON_INGOT);
                h.assertTrue(Arrays.stream(got).sum() + left == added, "lost iron");
                var rest = Arrays.stream(got, 1, colors).summaryStatistics();
                say("contest," + mode + "," + colors + "," + rate + "," + filler + "," + got[0] + "," + rest.getMin() + "," + rest.getMax() + "," + wait + "," + left);
            }
    }
}
