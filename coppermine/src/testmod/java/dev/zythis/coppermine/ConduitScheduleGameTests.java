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
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(2, 2, 3));
        var source = ConduitTestEndpoint.place(level, pos.west(), 64, 2);
        var near = ConduitTestEndpoint.place(level, pos.south(), 32, 2);
        var far = ConduitTestEndpoint.place(level, pos.east().south(), 32, 2);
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
