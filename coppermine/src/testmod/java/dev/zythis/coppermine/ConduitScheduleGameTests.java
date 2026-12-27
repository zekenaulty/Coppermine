package dev.zythis.coppermine;

import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.ConduitDomain.ENERGY;
import static dev.zythis.coppermine.ConduitDomain.FLUID;
import static dev.zythis.coppermine.ConduitDomain.ITEM;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ConduitScheduleGameTests {
    private static final Direction IN = Direction.WEST, OUT = Direction.SOUTH;
    private static final String SHARED = "conduit_schedule", SPARSE = "conduit_schedule_sparse";

    private record Line(CopperlineConduitEntity node, CopperlineConduitEntity end, ConduitTestEndpoint source,
                        ConduitTestEndpoint near, ConduitTestEndpoint far) {
        ConduitPort rule(ConduitDomain domain, int n) {
            return node.rule(domain, IN, IN.getOpposite(), n);
        }

        void configure() {
            end.portsChanged();
            node.portsChanged();
        }

        void pulse(GameTestHelper h, ConduitDomain domain, int time) {
            node.port(domain, IN).schedule.pull(h.getLevel(), node, IN, time);
        }

        void reload(GameTestHelper h) {
            var registries = h.getLevel().registryAccess();
            var tag = node.saveWithoutMetadata(registries);
            node.loadWithComponents(tag, registries);
        }
    }

    private static void enable(ConduitPort p) {
        p.extract = true;
        p.speed = ConduitPort.speeds(p.domain) - 1;
        p.control = ConduitPort.Control.ALWAYS;
    }

    private static Line line(GameTestHelper h, ConduitDomain domain, int colors) {
        return line(h, domain, colors, 32);
    }

    private static Line line(GameTestHelper h, ConduitDomain domain, int colors, int slots) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(2, 2, 3));
        var source = ConduitTestEndpoint.place(level, pos.west(), Math.max(64, slots), 2);
        var near = ConduitTestEndpoint.place(level, pos.south(), slots, 2);
        var far = ConduitTestEndpoint.place(level, pos.east().south(), slots, 2);
        level.setBlockAndUpdate(pos, SolarThermalContent.CONDUIT.get().defaultBlockState());
        level.setBlockAndUpdate(pos.east(), SolarThermalContent.CONDUIT.get().defaultBlockState());
        var node = (CopperlineConduitEntity) level.getBlockEntity(pos);
        var end = (CopperlineConduitEntity) level.getBlockEntity(pos.east());
        var line = new Line(node, end, source, near, far);
        for (int i = 0; i < colors; i++) {
            enable(line.rule(domain, i));
            node.rule(domain, OUT, Direction.NORTH, i).insert = true;
            end.rule(domain, OUT, Direction.NORTH, i).insert = true;
        }
        return line;
    }

    private static int total(ConduitTestEndpoint endpoint, Item item) {
        int count = 0;
        for (int i = 0; i < endpoint.items.getSlots(); i++) {
            var stack = endpoint.items.getStackInSlot(i);
            if (stack.is(item)) count += stack.getCount();
        }
        return count;
    }

    private static void supply(Line line, int stacks, int count) {
        for (int i = 0; i < stacks; i++) line.source.items.setStackInSlot(i, new ItemStack(Items.IRON_INGOT, count));
    }

    private static final String RATE = "conduit_stage_rate";

    private static void fit(Line line, int color, int count) {
        var key = new ConduitHardware.Key(IN, ITEM, color);
        line.node.hardwareChanged(line.node.hardware().with(key, count));
    }

    private static int received(Line line, Item item) {
        return total(line.near, item) + total(line.far, item);
    }

    @GameTest(template = "test_room", batch = RATE)
    public static void equalStagesCannotStarveSlowerSiblings(GameTestHelper h) {
        var line = line(h, ITEM, 2);
        for (int i = 0; i < 2; i++) {
            line.rule(ITEM, i).extractFilter.items[0] = new ItemStack(Items.IRON_INGOT);
            var slow = line.rule(ITEM, i + 2);
            enable(slow);
            slow.speed = 6;
            slow.extractChannel = i;
            slow.extractFilter.items[0] = new ItemStack(i == 0 ? Items.GOLD_INGOT : Items.COAL);
            fit(line, i, 1);
        }
        line.configure();
        for (int t = 0; t < 16; t++) {
            supply(line, 3, 64);
            line.source.items.setStackInSlot(3, new ItemStack(Items.GOLD_INGOT, 64));
            line.source.items.setStackInSlot(4, new ItemStack(Items.COAL, 64));
            line.pulse(h, ITEM, 5 * t);
            if (t == 6) line.reload(h);
        }
        int gold = received(line, Items.GOLD_INGOT), coal = received(line, Items.COAL);
        int iron = received(line, Items.IRON_INGOT);
        h.assertTrue(gold == 192 && coal == 256 && iron == 2176, "gold/coal/iron " + gold + "/" + coal + "/" + iron);
        h.succeed();
    }

    private static ProjectTableEntity table(GameTestHelper h, Line line) {
        var pos = line.node.getBlockPos().west();
        h.getLevel().setBlockAndUpdate(pos, ProjectTableContent.BLOCK.get().defaultBlockState());
        var table = (ProjectTableEntity) h.getLevel().getBlockEntity(pos);
        line.configure();
        fit(line, 0, 4);
        return table;
    }

    @GameTest(template = "test_room", batch = RATE)
    public static void deepDrawerCanSupplyFiveStacksInOneReceiverTurn(GameTestHelper h) {
        var line = line(h, ITEM, 1);
        var table = table(h, line);
        h.assertTrue(table.feedMatrices(new ItemStack(ProjectTableContent.MATRICES.get(0).get())) == 1, "matrix rejected");
        for (int i = 0; i < 6; i++)
            h.assertTrue(table.depositDrawer(9, new ItemStack(Items.IRON_INGOT, 64), false).isEmpty(), "deposit rejected");
        h.assertTrue(table.drawerCount(9) == 384, "expected a single deep slot");
        line.pulse(h, ITEM, 0);
        h.assertTrue(table.drawerCount(9) == 64 && total(line.near, Items.IRON_INGOT) == 320
                && total(line.far, Items.IRON_INGOT) == 0 && line.rule(ITEM, 0).cursor == 1, "lost stack or receiver turn");
        line.reload(h);
        line.pulse(h, ITEM, 5);
        h.assertTrue(table.drawerCount(9) == 0 && total(line.far, Items.IRON_INGOT) == 64
                && received(line, Items.IRON_INGOT) == 384, "reload lost final stack");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = RATE)
    public static void smallPinnedOutputStillPaysForOneCraftPerPulse(GameTestHelper h) {
        var line = line(h, ITEM, 1);
        var table = table(h, line);
        for (int i = 0; i < 3; i++) table.setItem(i, new ItemStack(i == 1 ? Items.COPPER_INGOT : Items.REDSTONE, 3));
        table.setPinned(true);
        TableExtractionTransportGameTests.configure(h, table, Direction.EAST, ProjectTableEntity.PortMode.CRAFTED_OUTPUT);
        var wire = LightingContent.WIRE_ITEM.get();
        var offer = ProjectAutoCraft.peek(table);
        h.assertTrue(offer.is(wire) && offer.getCount() == 8, "wrong wire recipe " + offer);
        for (int t = 0; t < 2; t++) {
            line.pulse(h, ITEM, 5 * t);
            for (int i = 0; i < 3; i++) h.assertTrue(table.getItem(i).getCount() == 2 - t, "wrong ingredient debit");
            h.assertTrue(table.bufferedCraft().isEmpty() && total(line.near, wire) == 8 && total(line.far, wire) == 8 * t,
                    "small offer spent twice or lost its turn");
        }
        h.succeed();
    }

    private static void saturated(GameTestHelper h, boolean all) {
        var line = line(h, ITEM, 16, 80);
        var materials = new Item[] { Items.IRON_INGOT, Items.GOLD_INGOT, Items.COPPER_INGOT, Items.REDSTONE,
                Items.COAL, Items.LAPIS_LAZULI, Items.QUARTZ, Items.DIAMOND, Items.STONE, Items.DIRT,
                Items.GRAVEL, Items.SAND, Items.CLAY, Items.BRICK, Items.BOOK, Items.BONE };
        for (int i = 0; i < 16; i++) {
            line.rule(ITEM, i).extractFilter.items[0] = new ItemStack(materials[i]);
            if (i == 0 || all) fit(line, i, 4);
        }
        line.configure();
        int[] deliveries = new int[16];
        for (int t = 0; t < 16; t++) {
            for (int s = 0; s < 80; s++)
                line.source.items.setStackInSlot(s, new ItemStack(materials[s / 5], 64));
            line.pulse(h, ITEM, t * 5);
            int moved = 0;
            for (int i = 0; i < 16; i++) {
                int count = received(line, materials[i]);
                h.assertTrue(count + total(line.source, materials[i]) == 320, "stock changed on " + i);
                deliveries[i] += count;
                moved += count;
            }
            h.assertTrue(moved == (all ? 4160 : 320), "wrong contact debit " + moved);
            for (int s = 0; s < 80; s++) {
                line.near.items.setStackInSlot(s, ItemStack.EMPTY);
                line.far.items.setStackInSlot(s, ItemStack.EMPTY);
            }
            if (t == 6) line.reload(h);
        }
        for (int i = 0; i < 16; i++) {
            int expected = i == 0 || all ? 4160 : 64;
            h.assertTrue(deliveries[i] == expected, "color " + i + " delivered " + deliveries[i]);
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = RATE)
    public static void sixteenFullyFittedColorsShareOneBase(GameTestHelper h) {
        saturated(h, true);
    }

    @GameTest(template = "test_room", batch = RATE)
    public static void aFittedColorCannotRentOutStagesOrStealTheBase(GameTestHelper h) {
        saturated(h, false);
    }

    @GameTest(template = "test_room", batch = RATE)
    public static void intermittentStockStillReachesEveryColor(GameTestHelper h) {
        var line = line(h, ITEM, 16);
        line.configure();
        fit(line, 0, 4);
        for (int t = 0; t < 128; t++) {
            if (t % 2 == 0) supply(line, 1, 1);
            line.pulse(h, ITEM, t * 5);
            if (t == 50) line.reload(h);
        }
        for (int i = 0; i < 16; i++)
            h.assertTrue(line.rule(ITEM, i).cursor == 4, "unequal opportunities on " + i);
        h.assertTrue(total(line.near, Items.IRON_INGOT) == 32 && total(line.far, Items.IRON_INGOT) == 32,
                "scarce stock or receiver turn lost");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = RATE)
    public static void paidTurnsFollowExactArmColorSettingAndLiveRecovery(GameTestHelper h) {
        var line = line(h, ITEM, 1);
        var copy = line.rule(ITEM, 1);
        enable(copy);
        copy.extractChannel = 0;
        line.configure();
        line.node.hardwareChanged(ConduitHardware.EMPTY.with(new ConduitHardware.Key(OUT, ITEM, 0), 4)
                .with(new ConduitHardware.Key(IN, FLUID, 0), 4));
        fit(line, 1, 4);
        supply(line, 60, 64);
        int expected = 0;
        for (int count : new int[]{0, 1, 2, 3, 4, 0}) {
            fit(line, 0, count);
            line.pulse(h, ITEM, 0);
            expected += (1 + count) * 64;
            h.assertTrue(received(line, Items.IRON_INGOT) == expected, "wrong channel or alias at stage " + count);
        }
        fit(line, 0, 4);
        for (int speed = 0; speed < ConduitPort.ITEM_RATES.length - 1; speed++) {
            line.rule(ITEM, 0).speed = copy.speed = speed;
            line.configure();
            for (int t = 0; t < 20; t += 5) line.pulse(h, ITEM, t);
            expected += ConduitPort.ITEM_RATES[speed];
            h.assertTrue(received(line, Items.IRON_INGOT) == expected, "raised lower setting " + speed);
        }
        h.assertTrue(total(line.source, Items.IRON_INGOT) == 3840 - expected, "unaccounted stock");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = RATE)
    public static void stagesRespectReserveHeadroomAndLateRefusal(GameTestHelper h) {
        var line = line(h, ITEM, 1);
        line.end.port(ITEM, OUT).insert = false;
        var reserve = line.rule(ITEM, 0).extractFilter;
        reserve.limit = true;
        reserve.items[0] = new ItemStack(Items.IRON_INGOT, 40);
        var limit = line.node.port(ITEM, OUT).insertFilter;
        limit.limit = true;
        limit.items[0] = new ItemStack(Items.IRON_INGOT, 44);
        supply(line, 10, 32);
        fit(line, 0, 4);
        line.configure();
        line.near.rejectCommit = true;
        line.pulse(h, ITEM, 0);
        h.assertTrue(received(line, Items.IRON_INGOT) == 0 && total(line.source, Items.IRON_INGOT) == 320,
                "refused transfer lost stock");
        line.near.rejectCommit = false;
        line.pulse(h, ITEM, 5);
        line.pulse(h, ITEM, 10);
        h.assertTrue(received(line, Items.IRON_INGOT) == 44 && total(line.source, Items.IRON_INGOT) == 276,
                "ignored remaining room");
        limit.limit = false;
        line.configure();
        line.pulse(h, ITEM, 15);
        h.assertTrue(received(line, Items.IRON_INGOT) == 280 && total(line.source, Items.IRON_INGOT) == 40,
                "lost reserve or fragmented stock");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = RATE)
    public static void paidIronAndLargerFallbackCannotMonopolizeDifferentMaterials(GameTestHelper h) {
        var line = line(h, ITEM, 2);
        line.end.port(ITEM, OUT).insert = false;
        line.node.rule(ITEM, OUT, Direction.NORTH, 1).insert = false;
        for (int i = 0; i < 2; i++) line.rule(ITEM, i).extractFilter.items[0] = new ItemStack(Items.IRON_INGOT);
        var fallback = line.rule(ITEM, 2);
        enable(fallback);
        fallback.extractChannel = 1;
        fallback.extractFilter.items[0] = new ItemStack(Items.GOLD_INGOT);
        fit(line, 0, 1);
        line.configure();
        for (int t = 0; t < 16; t++) {
            supply(line, 1, 32);
            line.source.items.setStackInSlot(1, new ItemStack(Items.GOLD_INGOT, 64));
            line.pulse(h, ITEM, 5 * t);
            if (t == 8) line.reload(h);
        }
        int iron = total(line.far, Items.IRON_INGOT);
        h.assertTrue(iron >= 128 && iron <= 384 && received(line, Items.IRON_INGOT) == 512
                && total(line.far, Items.GOLD_INGOT) > 0, "fallback starved iron " + iron);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = RATE)
    public static void recoveryDuringInsertionStopsTheExtraBatch(GameTestHelper h) {
        var line = line(h, ITEM, 1);
        supply(line, 6, 64);
        line.configure();
        fit(line, 0, 4);
        line.near.beforeInsert = () -> fit(line, 0, 0);
        line.pulse(h, ITEM, 0);
        h.assertTrue(total(line.near, Items.IRON_INGOT) == 64 && total(line.source, Items.IRON_INGOT) == 320,
                "spent a removed stage");
        line.pulse(h, ITEM, 5);
        h.assertTrue(total(line.far, Items.IRON_INGOT) == 64 && total(line.source, Items.IRON_INGOT) == 256,
                "recovery changed the next turn");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = RATE)
    public static void activeReadoutCountsFourPulsesNotTwentyNewPulls(GameTestHelper h) {
        var line = line(h, ITEM, 1);
        supply(line, 30, 64);
        fit(line, 0, 4);
        line.configure();
        var pos = line.node.getBlockPos();
        var source = new ConduitObservation.Endpoint(pos, IN, Direction.EAST, 0, 0);
        var sink = new ConduitObservation.Endpoint(pos, OUT, Direction.NORTH, 0, 0);
        var view = ConduitObservation.watch(h.getLevel(), sink, java.util.List.of(source), 20);
        h.runAfterDelay(23, () -> {
            try (view) {
                var result = view.read(h.getLevel());
                var f = result.sources().getFirst();
                h.assertTrue(result.complete() && result.ticks() == 20 && f.pulses() == 4 && f.fullPulses() == 4
                        && f.limit() == 1280 && f.offered() == 1280 && f.accepted() == 640 && f.elsewhere() == 640,
                        "extra capacity changed observation cadence or receiver turn " + f);
                h.succeed();
            }
        });
    }

    private static final String ORDER = "conduit_stage_order";

    @GameTest(template = "test_room", batch = ORDER)
    public static void oneBusyProductsArmCanHideWaitingTracks(GameTestHelper h) {
        productOrder(h, line(h, ITEM, 1), false, false);
    }

    @GameTest(template = "test_room", batch = ORDER)
    public static void freeColorSplitDeliversTracksAtTheSameTotal(GameTestHelper h) {
        productOrder(h, line(h, ITEM, 2), true, false);
    }

    @GameTest(template = "test_room", batch = ORDER)
    public static void reversingTheDrawerOrderChangesTheFirstDelivery(GameTestHelper h) {
        productOrder(h, line(h, ITEM, 1), false, true);
    }

    private static void productOrder(GameTestHelper h, Line line, boolean split, boolean reverse) {
        var level = h.getLevel();
        var pos = line.node.getBlockPos();
        if (Math.floorMod(level.getGameTime() + pos.asLong(), 5) != 1) {
            h.runAfterDelay(1, () -> productOrder(h, line, split, reverse));
            return;
        }
        var pipe = SolarThermalContent.CONDUIT.get().asItem();
        var track = AdvancedWorksGameTests.item("create:track");
        level.setBlockAndUpdate(pos.west(), AdvancedWorksContent.REFINERY.get().defaultBlockState());
        var refinery = (AdvancedRefineryEntity) level.getBlockEntity(pos.west());
        refinery.cobbleEnabled = refinery.deepslateEnabled = refinery.refiningEnabled = false;
        var table = refinery.table();
        TableExtractionTransportGameTests.configure(h, table, Direction.EAST, ProjectTableEntity.PortMode.PRODUCTS);
        int pipes = reverse ? 19 : 18, tracks = reverse ? 18 : 19;
        for (int i = 0; i < 4; i++)
            h.assertTrue(table.depositDrawer(pipes, new ItemStack(pipe, 64), false).isEmpty(), "supply rejected");
        h.assertTrue(table.depositDrawer(tracks, new ItemStack(track, 8), false).isEmpty()
                && table.drawerCount(pipes) == 256 && table.drawerCount(tracks) == 8, "wrong drawer order");
        if (split) line.rule(ITEM, 1).extractFilter.items[0] = new ItemStack(track);
        line.configure();
        var key = new ConduitHardware.Key(IN, ITEM, 0);
        var actor = ConduitWorldGameTests.actor(h, pos.north(2));
        var watch = ConduitStageOrder.open(actor, line.node, key, 20);
        h.assertTrue(watch != null && watch.read(actor) == null, "early sample claimed a result");
        h.runAfterDelay(21, () -> {
            try (watch) {
                var r = watch.read(actor);
                int sent = split || reverse ? 8 : 0;
                h.assertTrue(r != null && r.ticks() == 20 && r.armDelivered() == 256 && r.full() == 4,
                        "missing busy arm " + r);
                h.assertTrue(received(line, pipe) == 256 - sent && received(line, track) == sent
                        && table.drawerCount(pipes) == sent && table.drawerCount(tracks) == 8 - sent,
                        "wrong product or drawer balance " + r);
                h.assertTrue(r.item() == (reverse ? pipe : track) && r.initial() == (reverse ? 256 : 8)
                        && r.stocked() == (reverse ? sent : 8 - sent) && r.delivered() == (reverse ? 248 : sent)
                        && (r.lastTick() > 0) == (sent > 0) && r.lastTick() <= 20
                        && r.trySplit() == (sent == 0) && r.nextColor() >= 0 && r.nextTarget() == Direction.EAST,
                        "wrong waiting product, last receipt or suggested split " + r);
                h.assertTrue(line.node.hardware().installed().isEmpty(), "charged hardware for a free split");
                h.succeed();
            }
        });
    }

    @GameTest(template = "test_room", batch = ORDER)
    public static void samplingIsSilentAndRejectsReplacement(GameTestHelper h) {
        var line = line(h, ITEM, 1);
        line.configure();
        // Let the newly placed arms finish connecting before starting a revision-bound window.
        h.runAfterDelay(3, () -> sampleStableSource(h, line));
    }

    private static void sampleStableSource(GameTestHelper h, Line line) {
        var key = new ConduitHardware.Key(IN, ITEM, 0);
        var level = h.getLevel();
        int probes = line.source.itemProbes;
        long revision = line.node.portRevision();
        var actor = ConduitWorldGameTests.actor(h, line.node.getBlockPos().north(2));
        var watch = ConduitStageOrder.open(actor, line.node, key, 5);
        h.assertTrue(watch != null && line.source.itemProbes == probes, "inspection polled the source");
        h.runAfterDelay(7, () -> {
            try (watch) {
                var r = watch.read(actor);
                h.assertTrue(r != null && r.item() == null && r.lastTick() == -1 && r.armDelivered() == 0
                        && !r.trySplit(), "unexpected sample " + r + ", revision " + revision + " to " + line.node.portRevision());
                level.setBlockAndUpdate(line.node.getBlockPos().west(), net.minecraft.world.level.block.Blocks.BARREL.defaultBlockState());
                h.assertTrue(watch.read(actor) == null, "sample followed a new source");
                h.succeed();
            }
        });
    }

    private static ProjectTableEntity products(GameTestHelper h, Line line) {
        var pos = line.node.getBlockPos().west();
        var level = h.getLevel();
        level.setBlockAndUpdate(pos, AdvancedWorksContent.REFINERY.get().defaultBlockState());
        var refinery = (AdvancedRefineryEntity) level.getBlockEntity(pos);
        refinery.cobbleEnabled = refinery.deepslateEnabled = refinery.refiningEnabled = false;
        var table = refinery.table();
        TableExtractionTransportGameTests.configure(h, table, Direction.EAST, ProjectTableEntity.PortMode.PRODUCTS);
        h.assertTrue(table.depositDrawer(18, new ItemStack(Items.IRON_INGOT, 64), false).isEmpty()
                && table.depositDrawer(19, new ItemStack(Items.COAL, 8), false).isEmpty(), "drawer setup rejected");
        line.configure();
        return table;
    }

    @GameTest(template = "test_room", batch = ORDER)
    public static void localSampleRequiresTheTableKeyTwice(GameTestHelper h) {
        var line = line(h, ITEM, 1);
        var table = products(h, line);
        var actor = ConduitWorldGameTests.actor(h, line.node.getBlockPos().north(2));
        var registry = h.getLevel().registryAccess();
        var tag = table.saveCustomOnly(registry);
        new net.minecraft.world.LockCode("Order key").addToTag(tag);
        table.loadCustomOnly(tag, registry);
        h.runAfterDelay(3, () -> {
            ConduitMenu.open(actor, line.node, IN);
            var stage = ((ConduitMenu) actor.containerMenu).stages;
            h.assertTrue(stage.select(actor, IN.ordinal(), 0, 0) != null && !stage.sample(actor), "sample bypassed lock");
            actor.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                    ProjectTableGameTests.marked(Items.TRIPWIRE_HOOK, "Order key", 1));
            h.assertTrue(stage.sample(actor), "key holder could not start a sample");
            h.runAfterDelay(21, () -> {
                actor.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                h.assertTrue(stage.report(actor) == null, "drawer revealed after losing key");
                h.succeed();
            });
        });
    }

    @GameTest(template = "test_room", batch = ORDER)
    public static void oldSampleCannotDescribeLaterStock(GameTestHelper h) {
        var line = line(h, ITEM, 1);
        products(h, line);
        var actor = ConduitWorldGameTests.actor(h, line.node.getBlockPos().north(2));
        h.runAfterDelay(3, () -> {
            var key = new ConduitHardware.Key(IN, ITEM, 0);
            var watch = ConduitStageOrder.open(actor, line.node, key, 5);
            h.assertTrue(watch != null, "sample did not start");
            h.runAfterDelay(6, () -> h.assertTrue(watch.read(actor) != null, "missing current reading"));
            h.runAfterDelay(12, () -> {
                try (watch) {
                    h.assertTrue(watch.read(actor) == null, "expired report remained readable");
                    h.succeed();
                }
            });
        });
    }

    @GameTest(template = "test_room", batch = ORDER)
    public static void unrelatedColorCannotSuggestSplittingDormantProducts(GameTestHelper h) {
        var line = line(h, ITEM, 2);
        line.rule(ITEM, 0).control = ConduitPort.Control.NEVER;
        products(h, line);
        var actor = ConduitWorldGameTests.actor(h, line.node.getBlockPos().north(2));
        h.runAfterDelay(3, () -> {
            var key = new ConduitHardware.Key(IN, ITEM, 0);
            var watch = ConduitStageOrder.open(actor, line.node, key, 5);
            h.assertTrue(watch != null, "missing observation");
            h.runAfterDelay(6, () -> {
                try (watch) {
                    var report = watch.read(actor);
                    h.assertTrue(report != null && report.item() == null && report.colorDelivered() == 0
                            && report.armDelivered() > 0 && !report.trySplit(), "unrelated traffic suggested split " + report);
                    h.succeed();
                }
            });
        });
    }

    @GameTest(template = "test_room", batch = ORDER)
    public static void productReceiptFollowsExecutionAfterChangedOffer(GameTestHelper h) {
        var line = line(h, ITEM, 1);
        supply(line, 1, 8);
        line.near.onInsertProbe = () -> line.source.items.setStackInSlot(0, new ItemStack(Items.COAL, 8));
        line.configure();
        var source = new ConduitObservation.Endpoint(line.node.getBlockPos(), IN, Direction.EAST, 0, 0);
        var product = new ConduitObservation.Product(Items.COAL, 0, Direction.EAST, 1, 64);
        var view = ConduitObservation.arm(h.getLevel(), java.util.List.of(source), 10, product);
        h.runAfterDelay(12, () -> {
            try (view) {
                var r = view.read(h.getLevel());
                h.assertTrue(r.complete() && product.delivered == 8 && received(line, Items.COAL) == 8
                        && received(line, Items.IRON_INGOT) == 0, "credited the simulation instead of the receipt");
                h.succeed();
            }
        });
    }

    @GameTest(template = "test_room", batch = SHARED, timeoutTicks = 190)
    public static void sixteenColorsShareOnePhysicalPullWithIndependentReceiverTurns(GameTestHelper h) {
        var line = line(h, ITEM, 16);
        h.runAfterDelay(1, () -> startWindow(h, line));
    }

    private static void startWindow(GameTestHelper h, Line line) {
        var pos = line.node.getBlockPos();
        if (Math.floorMod(h.getLevel().getGameTime() + pos.asLong(), 5) != 1) {
            h.runAfterDelay(1, () -> startWindow(h, line));
            return;
        }
        var keys = new ArrayList<ConduitObservation.Endpoint>();
        for (int n = 0; n < 16; n++) keys.add(new ConduitObservation.Endpoint(pos, IN, Direction.EAST, n, n));
        supply(line, 64, 32);
        line.configure();
        var sink = new ConduitObservation.Endpoint(pos, OUT, Direction.NORTH, 0, 0);
        var view = ConduitObservation.watch(h.getLevel(), sink, keys, 160);
        h.runAfterDelay(163, () -> {
            try (view) {
                var result = view.read(h.getLevel());
                h.assertTrue(result.complete() && result.sources().size() == 16, "incomplete schedule");
                for (var f : result.sources()) {
                    int i = f.source().rule();
                    h.assertTrue(f.pulses() == 32 && f.deferred() == 30 && f.fullPulses() == 2
                            && f.accepted() == (i == 0 ? 64 : 0) && f.accepted() + f.elsewhere() == 128
                            && f.limit() == 128 && f.empty() == 0 && f.noRoute() == 0 && line.rule(ITEM, i).cursor == 2,
                            "lost a color, receiver turn or scheduled check " + f);
                }
                h.assertTrue(total(line.source, Items.IRON_INGOT) == 0 && total(line.near, Items.IRON_INGOT) == 1024
                        && total(line.far, Items.IRON_INGOT) == 1024, "fragmented supply did not balance");
                h.succeed();
            }
        });
    }

    @GameTest(template = "test_room", batch = SHARED)
    public static void copiedFiltersDoNotOutvoteAnotherRuleEvenAfterReload(GameTestHelper h) {
        var line = line(h, ITEM, 1);
        for (int i = 0; i < 16; i++) {
            var p = line.rule(ITEM, i);
            enable(p);
            p.extractChannel = 0;
            p.priority = i;
            p.signalChannel = i; // irrelevant with ALWAYS
            p.extractFilter.items[i % 9] = new ItemStack(i == 15 ? Items.COAL : Items.IRON_INGOT, i + 1);
        }
        supply(line, 4, 64);
        for (int i = 4; i < 8; i++) line.source.items.setStackInSlot(i, new ItemStack(Items.COAL, 64));
        line.configure();
        for (int t = 0; t < 4; t++) {
            line.pulse(h, ITEM, 5 * t);
            if (t == 0) line.reload(h);
        }
        h.assertTrue(total(line.source, Items.IRON_INGOT) == 128 && total(line.source, Items.COAL) == 128,
                "identical pulls gained votes");
        h.assertTrue(total(line.near, Items.IRON_INGOT) == 128 && total(line.far, Items.COAL) == 128,
                "one channel must keep a single receiver order across its rules");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = SHARED)
    public static void physicalArmsAddButTargetSidesDoNotMultiplyItemsFluidOrEnergy(GameTestHelper h) {
        var line = line(h, ITEM, 1);
        var other = ConduitTestEndpoint.place(h.getLevel(), line.node.getBlockPos().north(), 2, 1);
        enable(line.node.port(ITEM, Direction.NORTH));
        for (var domain : new ConduitDomain[]{ITEM, FLUID, ENERGY}) {
            enable(line.rule(domain, 0));
            enable(line.node.rule(domain, IN, Direction.UP, 0));
            line.node.port(domain, OUT).insert = true;
        }
        line.node.port(ENERGY, Direction.NORTH).insert = false;
        supply(line, 2, 64);
        other.items.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 64));
        line.source.tanks[0].setFluid(new FluidStack(Fluids.WATER, 40_000));
        line.source.energy.receiveEnergy(500_000, false);
        line.configure();
        h.runAfterDelay(5, () -> {
            h.assertTrue(total(line.source, Items.IRON_INGOT) == 64 && total(other, Items.IRON_INGOT) == 0
                    && total(line.near, Items.IRON_INGOT) == 128, "physical arms or addressed sides miscounted");
            h.assertTrue(line.source.tanks[0].getFluidAmount() == 20_000 && line.near.tanks[0].getFluidAmount() == 20_000,
                    "wrong shared tank allowance");
            h.assertTrue(line.source.energy.getEnergyStored() == 172_320
                    && line.near.energy.getEnergyStored() + line.far.energy.getEnergyStored() == 327_680,
                    "FE should have one uncolored allowance");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", batch = SHARED)
    public static void partialAcceptanceLeavesOnlyTheRemainderForAnotherColor(GameTestHelper h) {
        var line = line(h, ITEM, 2);
        line.end.port(ITEM, OUT).insert = false;
        line.node.rule(ITEM, OUT, Direction.NORTH, 1).insert = false;
        var filter = line.node.port(ITEM, OUT).insertFilter;
        filter.items[0] = new ItemStack(Items.IRON_INGOT, 12);
        filter.limit = true;
        supply(line, 2, 64);
        line.configure();
        line.pulse(h, ITEM, 0);
        h.assertTrue(total(line.near, Items.IRON_INGOT) == 12 && total(line.far, Items.IRON_INGOT) == 52
                && total(line.source, Items.IRON_INGOT) == 64, "partial debit did not conserve the base");
        line.pulse(h, ITEM, 5);
        h.assertTrue(total(line.far, Items.IRON_INGOT) == 116 && total(line.source, Items.IRON_INGOT) == 0,
                "unused first-color capacity was stranded");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = SHARED)
    public static void lateRefusalLeavesTheTurnAndCreditForANeighbor(GameTestHelper h) {
        var line = line(h, ITEM, 2);
        line.end.port(ITEM, OUT).insert = false;
        line.node.rule(ITEM, OUT, Direction.NORTH, 1).insert = false;
        line.near.rejectCommit = true;
        supply(line, 1, 64);
        line.configure();
        line.pulse(h, ITEM, 0);
        h.assertTrue(line.rule(ITEM, 0).cursor == 0 && line.rule(ITEM, 1).cursor == 1
                && total(line.near, Items.IRON_INGOT) == 0 && total(line.far, Items.IRON_INGOT) == 64
                && total(line.source, Items.IRON_INGOT) == 0, "late refusal spent stock or a turn");
        line.near.rejectCommit = false;
        supply(line, 1, 64);
        line.pulse(h, ITEM, 5);
        h.assertTrue(total(line.near, Items.IRON_INGOT) == 64, "reopened color missed its turn");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = SPARSE)
    public static void mixedIntervalsDoNotStarveASlowColor(GameTestHelper h) {
        var line = line(h, ITEM, 3);
        line.rule(ITEM, 1).speed = 5; // once per 20 ticks, between two five-tick rules
        line.configure();
        for (int t = 5; t <= 40; t += 5) {
            supply(line, 1, 1);
            line.pulse(h, ITEM, t);
            if (t == 15) line.reload(h);
        }
        h.assertTrue(line.rule(ITEM, 0).cursor == 3 && line.rule(ITEM, 1).cursor == 2
                && line.rule(ITEM, 2).cursor == 3, "slow color missed its two eligible turns");
        h.assertTrue(total(line.near, Items.IRON_INGOT) == 5 && total(line.far, Items.IRON_INGOT) == 3,
                "per-color receiver order was lost");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = SPARSE)
    public static void sparseRefillsRotateRulesInsideOneColor(GameTestHelper h) {
        var line = line(h, ITEM, 1);
        var items = new Item[]{Items.IRON_INGOT, Items.GOLD_INGOT, Items.COAL};
        for (int i = 0; i < 3; i++) {
            var p = line.rule(ITEM, i);
            enable(p);
            p.extractChannel = 0;
            if (i == 1) p.speed = 5;
            p.extractFilter.items[0] = new ItemStack(items[i]);
            line.source.items.setStackInSlot(i, new ItemStack(items[i], 8));
        }
        line.configure();
        for (int t = 5; t <= 40; t += 5) {
            line.pulse(h, ITEM, t);
            if (t == 15) line.reload(h);
        }
        for (var item : items) {
            h.assertTrue(total(line.source, item) == 0 && total(line.near, item) + total(line.far, item) == 8,
                    "a rule was skipped or lost stock " + item);
        }
        h.assertTrue(total(line.near, Items.GOLD_INGOT) == 8, "slow rule did not receive the third successful turn");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = SPARSE)
    public static void dormantAndReservedRulesYieldWithoutLosingTheirPlace(GameTestHelper h) {
        var line = line(h, ITEM, 3);
        var red = line.rule(ITEM, 0);
        red.control = ConduitPort.Control.NEVER;
        var reserve = line.rule(ITEM, 1).extractFilter;
        reserve.limit = true;
        reserve.items[0] = new ItemStack(Items.IRON_INGOT, 32);
        supply(line, 1, 32);
        line.configure();
        line.pulse(h, ITEM, 0);
        h.assertTrue(line.rule(ITEM, 2).cursor == 1 && red.cursor == 0 && line.rule(ITEM, 1).cursor == 0,
                "signal or reserve took the working color's turn");
        red.control = ConduitPort.Control.ALWAYS;
        line.configure();
        supply(line, 1, 64);
        line.pulse(h, ITEM, 5);
        h.assertTrue(red.cursor == 1 && total(line.near, Items.IRON_INGOT) == 96, "signal recovery missed");
        supply(line, 1, 64);
        line.pulse(h, ITEM, 10);
        h.assertTrue(line.rule(ITEM, 1).cursor == 1 && line.rule(ITEM, 2).cursor == 2
                && total(line.near, Items.IRON_INGOT) == 128 && total(line.far, Items.IRON_INGOT) == 32,
                "reserve or remainder failed");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = SPARSE)
    public static void finiteTankSupplyReachesLateColorsAndClipboardOmitsTurns(GameTestHelper h) {
        var line = line(h, FLUID, 16);
        line.configure();
        for (int i = 0; i < 16; i++) {
            line.source.tanks[0].setFluid(new FluidStack(Fluids.WATER, 10_000));
            line.source.tanks[1].setFluid(new FluidStack(Fluids.WATER, 10_000));
            line.pulse(h, FLUID, 5 * i);
            h.assertTrue(line.source.tanks[0].isEmpty() && line.source.tanks[1].isEmpty(), "missed tank");
            if (i == 6) {
                var clip = ConduitClipboard.copy(line.node, ConduitClipboard.Scope.FACE_DOMAIN, IN, FLUID,
                        h.getLevel().registryAccess());
                var data = clip.ports().toString();
                h.assertTrue(!data.contains("Rank") && !data.contains("Cursor"), "clipboard copied turn data");
                line.reload(h);
            }
        }
        for (int i = 0; i < 16; i++) h.assertTrue(line.rule(FLUID, i).cursor == 1, "starved color " + i);
        h.assertTrue(line.near.tanks[0].getFluidAmount() == 320_000 && line.far.tanks[0].isEmpty(),
                "expected each channel's first turn");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = SPARSE)
    public static void aFastNeighborCannotTakeEveryTurnOfASlowerRuleInsideAnotherColor(GameTestHelper h) {
        var line = line(h, ITEM, 2);
        var slow = line.rule(ITEM, 1);
        slow.speed = 6; // every tenth tick
        slow.extractFilter.items[0] = new ItemStack(Items.GOLD_INGOT);
        var fast = line.rule(ITEM, 2);
        enable(fast);
        fast.extractChannel = 1;
        fast.extractFilter.items[0] = new ItemStack(Items.IRON_INGOT);
        line.rule(ITEM, 0).extractFilter.items[0] = new ItemStack(Items.IRON_INGOT);
        line.configure();
        for (int i = 0; i < 16; i++) {
            line.source.items.setStackInSlot(0, new ItemStack(Items.GOLD_INGOT, 64));
            line.source.items.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 64));
            line.pulse(h, ITEM, i * 5);
            if (i == 6) line.reload(h);
        }
        int gold = total(line.near, Items.GOLD_INGOT) + total(line.far, Items.GOLD_INGOT);
        int iron = total(line.near, Items.IRON_INGOT) + total(line.far, Items.IRON_INGOT);
        h.assertTrue(gold >= 128 && gold + iron == 1024, "mixed cadence starved gold, moved " + gold);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = SPARSE)
    public static void smallBatchesMustNotFavorTheSameLargeNeighbor(GameTestHelper h) {
        var line = line(h, ITEM, 16);
        for (int i = 0; i < 16; i++) {
            var rule = line.rule(ITEM, i);
            rule.speed = i < 14 ? 0 : 5;
            rule.extractFilter.items[0] = new ItemStack(i < 14 ? Items.COAL : Items.IRON_INGOT);
        }
        line.end.rule(ITEM, OUT, Direction.NORTH, 14).insert = false;
        line.node.rule(ITEM, OUT, Direction.NORTH, 15).insert = false;
        line.configure();
        int a = 0, b = 0;
        for (int i = 0; i < 32; i++) {
            supply(line, 1, 64);
            line.source.items.setStackInSlot(1, new ItemStack(Items.COAL, 14));
            int beforeA = line.rule(ITEM, 14).cursor;
            int beforeB = line.rule(ITEM, 15).cursor;
            line.pulse(h, ITEM, i * 20);
            if (line.rule(ITEM, 14).cursor > beforeA) a++;
            if (line.rule(ITEM, 15).cursor > beforeB) b++;
            h.assertTrue(total(line.source, Items.IRON_INGOT) + total(line.source, Items.COAL) == 14,
                    "unused base despite a full-size offer");
            if (i == 8) line.reload(h);
        }
        h.assertTrue(Math.abs(a - b) <= 1 && a + b == 32, "unequal large turns " + a + "/" + b);
        int near = total(line.near, Items.IRON_INGOT), far = total(line.far, Items.IRON_INGOT);
        h.assertTrue(Math.abs(near - far) <= 64, "equal turns hid unequal service " + near + "/" + far);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = SHARED)
    public static void nearestFirstDoesNotSpendARotatingNeighborsReceiverTurn(GameTestHelper h) {
        var line = line(h, ITEM, 1);
        var nearest = line.rule(ITEM, 1);
        enable(nearest);
        nearest.extractChannel = 0;
        nearest.roundRobin = false;
        nearest.extractFilter.items[0] = new ItemStack(Items.COAL);
        line.rule(ITEM, 0).extractFilter.items[0] = new ItemStack(Items.IRON_INGOT);
        line.configure();
        for (int i = 0; i < 4; i++) {
            supply(line, 1, 64);
            line.source.items.setStackInSlot(1, new ItemStack(Items.COAL, 64));
            line.pulse(h, ITEM, i * 5);
        }
        h.assertTrue(total(line.near, Items.COAL) == 128 && total(line.far, Items.COAL) == 0
                && total(line.near, Items.IRON_INGOT) == 64 && total(line.far, Items.IRON_INGOT) == 64,
                "nearest-first delivery consumed a rotating turn");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = SHARED)
    public static void addingACopyOrPastingSettingsKeepsTheLocalReceiverOrder(GameTestHelper h) {
        var line = line(h, ITEM, 1);
        line.rule(ITEM, 0).extract = false;
        var secondary = line.rule(ITEM, 1);
        enable(secondary);
        secondary.extractChannel = 0;
        line.configure();
        supply(line, 4, 64);
        line.pulse(h, ITEM, 0);
        enable(line.rule(ITEM, 0));
        line.configure();
        line.pulse(h, ITEM, 5);
        h.assertTrue(total(line.far, Items.IRON_INGOT) == 64, "a new primary copy stole the local turn");
        line.rule(ITEM, 0).extract = false;
        line.configure();
        line.pulse(h, ITEM, 10);
        var registries = h.getLevel().registryAccess();
        var clip = ConduitClipboard.copy(line.node, ConduitClipboard.Scope.FACE_DOMAIN, IN, ITEM, registries);
        secondary.priority = 4;
        line.configure();
        var result = ConduitClipboard.paste(line.node, clip, IN, side -> true, registries, true);
        h.assertTrue(result.changed() > 0 && line.rule(ITEM, 1).priority == 0, "paste did not replace the rule");
        line.pulse(h, ITEM, 15);
        h.assertTrue(total(line.near, Items.IRON_INGOT) == 128 && total(line.far, Items.IRON_INGOT) == 128,
                "settings paste replaced the local turn");
        enable(line.rule(ITEM, 0));
        enable(line.rule(ITEM, 2));
        line.configure();
        line.rule(ITEM, 0).extractChannel = 3;
        line.configure();
        line.reload(h);
        h.assertTrue(line.rule(ITEM, 0).cursor == 0 && line.rule(ITEM, 1).cursor == 4,
                "recolor moved the surviving channel's turn to a new one");
        // A setting change can also make an existing live port an alias of a newly enabled primary.
        line.rule(ITEM, 1).cursor = 5;
        line.rule(ITEM, 0).extractChannel = 0;
        line.configure();
        h.assertTrue(line.rule(ITEM, 0).cursor == 5 && line.rule(ITEM, 1).cursor == 5,
                "an older schedule overwrote the live turn when a primary joined");
        line.reload(h);
        h.assertTrue(line.rule(ITEM, 0).cursor == 5 && line.rule(ITEM, 1).cursor == 5,
                "live turn diverged on reload");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = SPARSE)
    public static void twoPartlyServedColorsShareAnOddRefill(GameTestHelper h) {
        var line = line(h, ITEM, 2);
        line.rule(ITEM, 0).speed = line.rule(ITEM, 1).speed = 4; // at most 32 each
        line.end.port(ITEM, OUT).insert = false;
        line.node.rule(ITEM, OUT, Direction.NORTH, 1).insert = false;
        line.configure();
        for (int i = 0; i < 12; i++) {
            supply(line, 1, 33);
            line.pulse(h, ITEM, i * 20);
            h.assertTrue(total(line.source, Items.IRON_INGOT) == 0, "a partial offer stranded stock");
            if (i == 4) line.reload(h);
        }
        int a = total(line.near, Items.IRON_INGOT), b = total(line.far, Items.IRON_INGOT);
        h.assertTrue(a == 198 && b == 198, "same color always received the remainder " + a + "/" + b);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = SPARSE)
    public static void aLateColorCanClaimTheFirstOfTwoAvailableMaterials(GameTestHelper h) {
        var line = line(h, ITEM, 2);
        line.end.port(ITEM, OUT).insert = false;
        line.node.rule(ITEM, OUT, Direction.NORTH, 1).insert = false;
        line.rule(ITEM, 0).extractFilter.items[0] = new ItemStack(Items.IRON_INGOT);
        line.rule(ITEM, 1).extractFilter.items[0] = new ItemStack(Items.IRON_INGOT);
        var fallback = line.rule(ITEM, 2);
        enable(fallback);
        fallback.extractChannel = 1;
        fallback.extractFilter.items[0] = new ItemStack(Items.GOLD_INGOT);
        line.configure();
        for (int i = 0; i < 8; i++) {
            supply(line, 1, 32);
            line.source.items.setStackInSlot(1, new ItemStack(Items.GOLD_INGOT, 32));
            line.pulse(h, ITEM, i * 5);
            h.assertTrue(total(line.source, Items.IRON_INGOT) == 0, "missed iron");
        }
        int iron = total(line.far, Items.IRON_INGOT);
        h.assertTrue(iron > 0 && iron < 256 && total(line.far, Items.GOLD_INGOT) > 0
                && total(line.near, Items.IRON_INGOT) + iron == 256, "fallback obscured iron starvation " + iron);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = SHARED)
    public static void receiverFallbackKeepsANarrowFilterInRotation(GameTestHelper h) {
        var line = line(h, ITEM, 1);
        var coal = line.rule(ITEM, 1);
        enable(coal);
        coal.extractChannel = 0;
        coal.extractFilter.items[0] = new ItemStack(Items.COAL);
        line.rule(ITEM, 0).extractFilter.items[0] = new ItemStack(Items.IRON_INGOT);
        line.end.port(ITEM, OUT).insertFilter.items[0] = new ItemStack(Items.IRON_INGOT);
        line.configure();
        for (int i = 0; i < 4; i++) {
            supply(line, 1, 64);
            line.source.items.setStackInSlot(1, new ItemStack(Items.COAL, 64));
            line.pulse(h, ITEM, i * 5);
            if (i == 1) line.reload(h);
        }
        h.assertTrue(total(line.far, Items.IRON_INGOT) == 64 && total(line.near, Items.IRON_INGOT) == 64
                && total(line.near, Items.COAL) == 128, "fallback bypassed the eligible iron receiver");
        h.succeed();
    }
}
