package dev.zythis.coppermine;

import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.ConduitDomain.ITEM;

/** The spread trial for fitted stages (#638), the production setting, and the routes kept between pulls. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ConduitTurnGameTests {
    private static final String TURNS = "conduit_turns", ROUTES = "conduit_routes";
    private static final Direction IN = Direction.WEST, OUT = Direction.SOUTH;

    @BeforeBatch(batch = TURNS) public static void enable(ServerLevel level) { ConduitSchedule.stages = ConduitSchedule.Stages.SPREAD; }
    @AfterBatch(batch = TURNS) public static void disable(ServerLevel level) { ConduitSchedule.stages = ConduitSchedule.Stages.TOGETHER; }

    private record Line(CopperlineConduitEntity node, CopperlineConduitEntity end, ConduitTestEndpoint source,
                        ConduitTestEndpoint near, ConduitTestEndpoint far) {
        ConduitPort rule(int n) { return node.rule(ITEM, IN, IN.getOpposite(), n); }

        void configure() {
            end.portsChanged();
            node.portsChanged();
        }

        /** One game tick of this arm's item service at a chosen phase. */
        void tick(GameTestHelper h, int time) {
            var schedule = node.port(ITEM, IN).schedule;
            if (time % 5 == 0) schedule.pull(h.getLevel(), node, IN, time);
            schedule = node.port(ITEM, IN).schedule;
            schedule.extra(h.getLevel(), node, IN, time);
        }

        void fit(int color, int count) {
            node.hardwareChanged(node.hardware().with(new ConduitHardware.Key(IN, ITEM, color), count));
        }
    }

    /** Color 0 reaches only the near endpoint and color 1 only the far one. Never ticks by itself. */
    private static Line line(GameTestHelper h, int colors) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(2, 2, 3));
        var source = ConduitTestEndpoint.place(level, pos.west(), 64, 1);
        var near = ConduitTestEndpoint.place(level, pos.south(), 64, 1);
        var far = ConduitTestEndpoint.place(level, pos.east().south(), 64, 1);
        level.setBlockAndUpdate(pos, SolarThermalContent.CONDUIT.get().defaultBlockState());
        level.setBlockAndUpdate(pos.east(), SolarThermalContent.CONDUIT.get().defaultBlockState());
        var line = new Line((CopperlineConduitEntity) level.getBlockEntity(pos),
                (CopperlineConduitEntity) level.getBlockEntity(pos.east()), source, near, far);
        for (int i = 0; i < colors; i++) {
            var p = line.rule(i);
            p.extract = true;
            p.speed = ConduitPort.ITEM_RATES.length - 1;
            p.control = ConduitPort.Control.ALWAYS;
        }
        line.node.rule(ITEM, OUT, Direction.NORTH, 0).insert = true;
        line.end.rule(ITEM, OUT, Direction.NORTH, 1).insert = true;
        line.configure();
        return line;
    }

    private static int total(ConduitTestEndpoint e, Item item) {
        int n = 0;
        for (int i = 0; i < e.items.getSlots(); i++) if (e.items.getStackInSlot(i).is(item)) n += e.items.getStackInSlot(i).getCount();
        return n;
    }

    private static int iron(ConduitTestEndpoint e) { return total(e, Items.IRON_INGOT); }

    private static void supply(Line line, int stacks) {
        for (int i = 0; i < stacks; i++) line.source.items.setStackInSlot(i, new ItemStack(Items.IRON_INGOT, 64));
    }

    @GameTest(template = "test_room", batch = TURNS)
    public static void everyStageAddsOneStackPerWindowAndFourArriveEveryTick(GameTestHelper h) {
        var line = line(h, 1);
        for (int count = 0; count <= ConduitHardware.MAX; count++) {
            line.fit(0, count);
            supply(line, 20);
            for (int i = 0; i < 64; i++) line.near.items.setStackInSlot(i, ItemStack.EMPTY);
            for (int t = 0; t < 10; t++) {
                int before = iron(line.near);
                line.tick(h, t);
                int moved = iron(line.near) - before;
                h.assertTrue(moved == 0 || moved == 64, "more than one stack in one tick");
                if (count == 4) h.assertTrue(moved == 64, "four stages missed tick " + t);
            }
            h.assertTrue(iron(line.near) == 128 * (1 + count) && iron(line.source) == 20 * 64 - iron(line.near),
                    count + " stages delivered " + iron(line.near));
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = TURNS)
    public static void extraTurnsLeaveAnotherColorsServiceAlone(GameTestHelper h) {
        var line = line(h, 2);
        int[] plain = new int[2];
        for (int pass = 0; pass < 2; pass++) {
            line.fit(0, pass * 4);
            for (int i = 0; i < 64; i++) { line.near.items.setStackInSlot(i, ItemStack.EMPTY); line.far.items.setStackInSlot(i, ItemStack.EMPTY); }
            for (int t = 0; t < 40; t++) {
                supply(line, 6);
                line.tick(h, t);
            }
            if (pass == 0) { plain[0] = iron(line.near); plain[1] = iron(line.far); }
        }
        h.assertTrue(plain[0] == 256 && plain[1] == 256, "unequal base service");
        h.assertTrue(iron(line.far) == 256 && iron(line.near) == 256 + 32 * 64,
                "fitted " + iron(line.near) + ", other color " + iron(line.far));
        h.succeed();
    }

    @GameTest(template = "test_room", batch = TURNS)
    public static void scarceArrivalsStayWithTheBaseTurn(GameTestHelper h) {
        var line = line(h, 2);
        line.fit(0, 4);
        // Eight items a tick is under the base allowance, so a stage must not reach them first.
        for (int t = 0; t < 400; t++) {
            line.source.items.insertItem(0, new ItemStack(Items.IRON_INGOT, 8), false);
            line.tick(h, t);
        }
        int a = iron(line.near), b = iron(line.far);
        h.assertTrue(a + b + iron(line.source) == 3200 && Math.abs(a - b) <= 64, "scarce split " + a + " / " + b);
        // Common filler keeps every fitted turn full. It still must not carry off the other color's iron.
        line.end.rule(ITEM, OUT, Direction.NORTH, 1).insertFilter.items[0] = new ItemStack(Items.IRON_INGOT);
        line.configure();
        int[] share = new int[2];
        for (int pass = 0; pass < 2; pass++) {
            line.fit(0, pass * 4);
            line.source.items.setStackInSlot(0, ItemStack.EMPTY);
            for (int i = 0; i < 64; i++) line.far.items.setStackInSlot(i, ItemStack.EMPTY);
            for (int t = 0; t < 400; t++) {
                line.source.items.insertItem(0, new ItemStack(Items.IRON_INGOT, 4), false);
                for (int i = 1; i < 9; i++) line.source.items.setStackInSlot(i, new ItemStack(Items.COAL, 64));
                for (int i = 0; i < 64; i++) if (line.near.items.getStackInSlot(i).is(Items.COAL)) line.near.items.setStackInSlot(i, ItemStack.EMPTY);
                line.tick(h, t);
            }
            share[pass] = iron(line.far);
        }
        h.assertTrue(share[0] > 0 && share[1] >= share[0], "filler cost the other color iron " + share[0] + " -> " + share[1]);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = TURNS)
    public static void idleAndBlockedStagesStopAfterOneRefusal(GameTestHelper h) {
        var line = line(h, 1);
        line.fit(0, 4);
        line.tick(h, 0);
        int probes = line.source.itemProbes;
        for (int t = 1; t < 5; t++) line.tick(h, t);
        h.assertTrue(line.source.itemProbes == probes, "an idle stage kept polling");
        supply(line, 4);
        for (int i = 1; i < 64; i++) line.near.items.setStackInSlot(i, new ItemStack(Items.COAL, 64));
        line.tick(h, 5);
        h.assertTrue(iron(line.near) == 64, "missing base delivery");
        line.tick(h, 6);
        probes = line.source.itemProbes;
        for (int t = 7; t < 10; t++) line.tick(h, t);
        h.assertTrue(line.source.itemProbes == probes && iron(line.source) == 192, "a full receiver was offered stock every tick");
        line.near.items.setStackInSlot(1, ItemStack.EMPTY);
        line.tick(h, 10);
        h.assertTrue(iron(line.near) == 128, "no recovery on the next base pull");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = TURNS)
    public static void slowerRatesRemovalAndReloadGrantNothing(GameTestHelper h) {
        var line = line(h, 1);
        line.fit(0, 4);
        supply(line, 20);
        line.tick(h, 0);
        line.fit(0, 0);
        line.tick(h, 1);
        h.assertTrue(iron(line.near) == 64, "a removed stage still served");
        line.fit(0, 4);
        line.tick(h, 2);
        h.assertTrue(iron(line.near) == 64, "a new stage acted before a base pull");
        line.tick(h, 5);
        var registries = h.getLevel().registryAccess();
        line.node.loadWithComponents(line.node.saveWithoutMetadata(registries), registries);
        line.tick(h, 6);
        h.assertTrue(iron(line.near) == 128, "a reload carried a turn over");
        line.rule(0).speed--;
        line.configure();
        for (int t = 10; t < 20; t++) line.tick(h, t);
        h.assertTrue(iron(line.near) == 192, "a stage overrode the chosen rate");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = TURNS)
    public static void editingTheArmDuringAnExtraTurnEndsIt(GameTestHelper h) {
        var line = line(h, 1);
        line.fit(0, 4);
        supply(line, 20);
        line.tick(h, 0);
        line.near.beforeInsert = () -> line.node.setSideClosed(OUT, true);
        line.tick(h, 1);
        int taken = iron(line.near);
        for (int t = 2; t < 10; t++) line.tick(h, t);
        h.assertTrue(taken == 128 && iron(line.near) == taken && iron(line.source) + taken == 20 * 64,
                "delivered through a closed face");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = ROUTES)
    public static void fittedStagesEnlargeTheSamePullByDefault(GameTestHelper h) {
        var line = line(h, 1);
        line.fit(0, 4);
        supply(line, 20);
        for (int t = 0; t < 10; t++) {
            line.tick(h, t);
            h.assertTrue(iron(line.near) == (t / 5 + 1) * 320, "tick " + t + " delivered " + iron(line.near));
        }
        h.assertTrue(ConduitSchedule.stages == ConduitSchedule.Stages.TOGETHER && iron(line.source) == 640, "production setting changed");
        h.succeed();
    }

    /** The world's own ticks, with a reload midway. */
    @GameTest(template = "test_room", batch = ROUTES)
    public static void fittedStagesWorkInTheRunningWorldAndAfterReload(GameTestHelper h) {
        var line = line(h, 1);
        line.fit(0, 4);
        supply(line, 64);
        int[] before = new int[1];
        h.startSequence().thenIdle(10).thenExecute(() -> {
            h.assertTrue(iron(line.near) == 640, "delivered " + iron(line.near));
            var pos = line.node.getBlockPos();
            ConduitPrecisionGameTests.reload(h.getLevel(), pos);
            before[0] = iron(line.near);
        }).thenIdle(20).thenExecute(() -> {
            int moved = iron(line.near) - before[0];
            h.assertTrue(moved >= 960 && moved <= 1280 && iron(line.near) + iron(line.source) == 64 * 64, "after reload " + moved);
        }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = ROUTES)
    public static void fittedStagesKeepRatiosWholeAndPulsesSingle(GameTestHelper h) {
        var line = line(h, 1);
        line.fit(0, 4);
        var rule = line.rule(0);
        rule.extractFilter.items[0] = new ItemStack(Items.IRON_INGOT);
        rule.extractFilter.items[1] = new ItemStack(Items.FLINT);
        for (boolean pulse : new boolean[]{false, true}) {
            h.assertTrue(rule.precision(new ConduitPrecision(ConduitPrecision.Mode.RECIPE_RATIO, 1, 0, true, pulse,
                    List.of(8, 1, 1, 1, 1, 1, 1, 1, 1))), "configure");
            line.configure();
            for (int i = 0; i < 64; i++) line.near.items.setStackInSlot(i, ItemStack.EMPTY);
            line.source.items.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 60));
            line.source.items.setStackInSlot(1, new ItemStack(Items.FLINT, 64));
            if (pulse) line.rule(0).order.pending = true;
            for (int t = 0; t < 100; t++) line.tick(h, t);
            int orders = total(line.near, Items.FLINT);
            h.assertTrue(orders == (pulse ? 1 : 7) && iron(line.near) == orders * 8 && iron(line.source) == 60 - orders * 8
                    && total(line.source, Items.FLINT) == 64 - orders && !line.node.hasPrecisionWork(),
                    (pulse ? "pulse" : "steady") + " order delivered " + iron(line.near) + "/" + orders);
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = ROUTES)
    public static void keptRoutesMatchAFreshWalkAfterEveryEdit(GameTestHelper h) {
        var line = line(h, 2);
        var level = h.getLevel();
        var pos = line.node.getBlockPos();
        var known = new ConduitRoutes.Known();
        var random = new Random(638);
        var nodes = new CopperlineConduitEntity[] {line.node, line.end};
        for (int i = 0; i < 400; i++) {
            var node = nodes[random.nextInt(2)];
            switch (random.nextInt(5)) {
                case 0 -> node.setSideClosed(Direction.values()[random.nextInt(6)], random.nextBoolean());
                case 1 -> {
                    node.port(ITEM, OUT).insertChannel = random.nextInt(2);
                    node.port(ITEM, OUT).insert = random.nextBoolean();
                    node.portsChanged();
                }
                case 2 -> { node.port(ITEM, OUT).priority = random.nextInt(5) - 2; node.portsChanged(); }
                case 3 -> {
                    level.removeBlock(pos.east(), false);
                    if (random.nextBoolean()) level.setBlockAndUpdate(pos.east(), SolarThermalContent.CONDUIT.get().defaultBlockState());
                    if (level.getBlockEntity(pos.east()) instanceof CopperlineConduitEntity next) {
                        next.rule(ITEM, OUT, Direction.NORTH, 1).insert = true;
                        next.portsChanged();
                        nodes[1] = next;
                    } else nodes[1] = line.node;
                }
                default -> { }
            }
            for (int c = 0; c < 2; c++) {
                var port = line.rule(c);
                port.selfFeed = random.nextBoolean();
                var skip = port.selfFeed ? new BlockPos[0] : new BlockPos[] {pos.west()};
                h.assertTrue(ConduitRoutes.Known.find(known, level, pos, pos.west(), port)
                        .equals(ConduitRoutes.receivers(level, pos, ITEM, port.extractChannel, skip)), "stale route after edit " + i);
            }
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = ROUTES)
    public static void unchangedLineSearchesOnce(GameTestHelper h) {
        var line = line(h, 2);
        supply(line, 20);
        line.tick(h, 0);
        long walks = ConduitRoutes.walks;
        for (int t = 5; t < 50; t += 5) line.tick(h, t);
        h.assertTrue(ConduitRoutes.walks == walks && iron(line.source) == 640, "repeated the same search");
        h.succeed();
    }

    private static void sample(ConduitPort port, Item item) { port.insertFilter.items[0] = new ItemStack(item); }

    /** One arm over a furnace serves its top and its fuel side. Only the selected face, rule or filter changes. */
    @GameTest(template = "test_room", batch = ROUTES)
    public static void changingOnlyTheMachineFaceRedirectsAKeptRoute(GameTestHelper h) {
        var line = line(h, 1);
        var level = h.getLevel();
        var at = line.node.getBlockPos();
        level.setBlockAndUpdate(at.below(), Blocks.FURNACE.defaultBlockState());
        var furnace = (FurnaceBlockEntity) level.getBlockEntity(at.below());
        line.node.port(ITEM, OUT).insert = false;
        var top = line.node.rule(ITEM, Direction.DOWN, Direction.UP, 0);
        var side = line.node.rule(ITEM, Direction.DOWN, Direction.NORTH, 1);
        side.insertChannel = 0;
        sample(top, Items.RAW_IRON);
        sample(side, Items.COAL);
        top.insert = true;
        line.configure();
        var from = List.of(new ConduitObservation.Endpoint(at, IN, IN.getOpposite(), 0, 0));
        var toTop = ConduitObservation.watch(level, new ConduitObservation.Endpoint(at, Direction.DOWN, Direction.UP, 0, 0), from, 20);
        var toSide = ConduitObservation.watch(level, new ConduitObservation.Endpoint(at, Direction.DOWN, Direction.NORTH, 1, 0), from, 20);
        var stock = line.source.items;
        h.runAfterDelay(2, () -> {
            stock.setStackInSlot(0, new ItemStack(Items.RAW_IRON, 32));
            line.tick(h, 0);
            h.assertTrue(stock.getStackInSlot(0).isEmpty() && furnace.getItem(0).getCount() == 32, "missing ore");

            top.insert = false;
            side.insert = true;
            line.configure();
            stock.setStackInSlot(0, new ItemStack(Items.RAW_IRON, 32));
            stock.setStackInSlot(1, new ItemStack(Items.COAL, 64));
            line.tick(h, 5);
            h.assertTrue(stock.getStackInSlot(0).getCount() == 32 && furnace.getItem(0).getCount() == 32
                    && stock.getStackInSlot(1).isEmpty() && furnace.getItem(1).is(Items.COAL)
                    && furnace.getItem(1).getCount() == 64, "the old machine face still took stock");

            // Full fuel, then a filter the fuel side can never satisfy. Both leave the source alone.
            stock.setStackInSlot(1, new ItemStack(Items.COAL, 16));
            line.tick(h, 10);
            sample(side, Items.RAW_IRON);
            line.tick(h, 15);
            h.assertTrue(stock.getStackInSlot(0).getCount() == 32 && stock.getStackInSlot(1).getCount() == 16
                    && furnace.getItem(1).getCount() == 64, "a refusal changed stock");

            side.insert = false;
            top.insert = true;
            line.configure();
            line.node.setSideClosed(Direction.DOWN, true);
            line.tick(h, 20);
            h.assertTrue(stock.getStackInSlot(0).getCount() == 32 && furnace.getItem(0).getCount() == 32, "used a closed arm");
            line.node.setSideClosed(Direction.DOWN, false);
            line.tick(h, 25);
            h.assertTrue(stock.getStackInSlot(0).isEmpty() && furnace.getItem(0).getCount() == 64, "did not resume");
            stock.setStackInSlot(1, ItemStack.EMPTY);
        });
        h.runAfterDelay(4, () -> {
            try (toTop; toSide) {
                var a = toTop.read(level).sources().getFirst();
                var b = toSide.read(level).sources().getFirst();
                h.assertTrue(a.accepted() == 64 && a.elsewhere() == 64 && b.accepted() == 64 && b.elsewhere() == 64,
                        "wrong delivery credit " + a + " " + b);
            }
            h.succeed();
        });
    }

    @GameTest(template = "test_room", batch = TURNS)
    public static void aSecondRuleBuysNoExtraTurn(GameTestHelper h) {
        var line = line(h, 2);
        line.rule(1).extractChannel = 0;
        line.rule(0).extractFilter.items[0] = new ItemStack(Items.IRON_INGOT);
        line.rule(1).extractFilter.items[0] = new ItemStack(Items.GOLD_INGOT);
        line.configure();
        line.fit(0, 4);
        supply(line, 20);
        for (int i = 20; i < 40; i++) line.source.items.setStackInSlot(i, new ItemStack(Items.GOLD_INGOT, 64));
        for (int t = 0; t < 10; t++) line.tick(h, t);
        int iron = iron(line.near), gold = total(line.near, Items.GOLD_INGOT);
        h.assertTrue(iron == 320 && gold == 320, "two rules moved " + iron + " + " + gold + " of one 640 budget");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = ROUTES)
    public static void anUnrelatedEditReleasesAnIdleArmsSearch(GameTestHelper h) {
        var line = line(h, 1);
        var level = h.getLevel();
        var port = line.rule(0);
        var pos = line.node.getBlockPos();
        var arm = new ConduitRoutes.Known();
        ConduitRoutes.Known.find(arm, level, pos, pos.west(), port);
        long walks = ConduitRoutes.walks;
        ConduitRoutes.Known.find(arm, level, pos, pos.west(), port);
        h.assertTrue(ConduitRoutes.walks == walks && ConduitRedstone.keepsRoutes(level, arm), "searched again while unchanged");

        // A separate conduit, never part of this line. The idle arm must not wait for stock to let go.
        var apart = h.absolutePos(new BlockPos(5, 4, 5));
        level.setBlockAndUpdate(apart, SolarThermalContent.CONDUIT.get().defaultBlockState());
        ((CopperlineConduitEntity) level.getBlockEntity(apart)).setSideClosed(Direction.UP, true);
        h.assertTrue(!ConduitRedstone.keepsRoutes(level, arm), "an idle arm kept a retired search");

        supply(line, 1);
        line.tick(h, 0);
        h.assertTrue(iron(line.near) == 64 && iron(line.source) == 0, "missed the next stocked pull");
        h.succeed();
    }
}
