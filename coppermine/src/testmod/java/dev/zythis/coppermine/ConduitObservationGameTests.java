package dev.zythis.coppermine;

import dev.zythis.coppermine.ConduitObservation.Endpoint;
import dev.zythis.coppermine.ConduitObservation.Flow;
import dev.zythis.coppermine.ConduitObservation.Window;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ConduitObservationGameTests {
    private static final String BATCH = "conduit_observation";
    private static final Direction IN = Direction.WEST, OUT = Direction.EAST;
    private static final ConduitDomain ITEM = ConduitDomain.ITEM;

    private static Endpoint key(BlockPos pos, Direction arm, int channel) {
        return new Endpoint(pos, arm, arm.getOpposite(), 0, channel);
    }

    private static CopperlineConduitEntity line(GameTestHelper h, BlockPos pos) {
        h.getLevel().setBlockAndUpdate(pos, SolarThermalContent.CONDUIT.get().defaultBlockState());
        var node = (CopperlineConduitEntity) h.getLevel().getBlockEntity(pos);
        var source = node.port(ITEM, IN);
        source.control = ConduitPort.Control.ALWAYS;
        source.speed = ConduitPort.ITEM_RATES.length - 1;
        source.extract = node.port(ITEM, OUT).insert = true;
        node.portsChanged();
        return node;
    }

    private static Window watch(GameTestHelper h, BlockPos pos) {
        return ConduitObservation.watch(h.getLevel(), key(pos, OUT, 0), List.of(key(pos, IN, 0)), 5);
    }

    private static Flow finish(GameTestHelper h, Window window) {
        try (window) {
            var reading = window.read(h.getLevel());
            h.assertTrue(reading.complete() && reading.ticks() == 5 && reading.sources().getFirst().pulses() == 1,
                    "Window must include exactly one scheduled pulse: " + reading);
            return reading.sources().getFirst();
        }
    }

    private static ChestBlockEntity chest(GameTestHelper h, BlockPos pos) {
        h.getLevel().setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        return (ChestBlockEntity) h.getLevel().getBlockEntity(pos);
    }

    private static int total(ChestBlockEntity chest) {
        int n = 0;
        for (int i = 0; i < chest.getContainerSize(); i++) n += chest.getItem(i).getCount();
        return n;
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void twoReadersCountActualChestCreditsAcrossSplitOffers(GameTestHelper h) {
        var pos = h.absolutePos(new BlockPos(3, 2, 3));
        var stock = chest(h, pos.west());
        var first = chest(h, pos.east());
        var other = chest(h, pos.south());
        var node = line(h, pos);
        node.port(ITEM, Direction.SOUTH).insert = true;
        node.portsChanged();
        // Supply exactly the four in-window pulls. Align the opening away from a scheduled tick.
        h.runAfterDelay(1, () -> supply(h, node, stock, first, other));
    }

    private static void supply(GameTestHelper h, CopperlineConduitEntity node, ChestBlockEntity stock,
                               ChestBlockEntity first, ChestBlockEntity other) {
        var level = h.getLevel();
        var pos = node.getBlockPos();
        if (Math.floorMod(level.getGameTime() + pos.asLong(), 5) != 1) {
            h.runAfterDelay(1, () -> supply(h, node, stock, first, other));
            return;
        }
        for (int i = 0; i < 8; i++) stock.setItem(i, new ItemStack(Items.COPPER_INGOT, 32));
        var sources = List.of(key(pos, IN, 0), key(pos, IN, 9),
                new Endpoint(pos, IN, Direction.DOWN, 0, 0), new Endpoint(pos, IN, OUT, 1, 0));
        var a = ConduitObservation.watch(level, key(pos, OUT, 0), sources, 20);
        var b = ConduitObservation.watch(level, key(pos, Direction.SOUTH, 0), sources, 20);
        var wrong = ConduitObservation.watch(level, new Endpoint(pos, OUT, Direction.UP, 0, 0), sources, 20);
        h.runAfterDelay(23, () -> {
            try (a; b; wrong) {
                h.assertTrue(total(stock) == 0 && total(first) == 128 && total(other) == 128,
                        "Observed chests lost stock or the receiver turn");
                for (var view : List.of(a, b)) {
                    var result = view.read(level);
                    var f = result.sources().getFirst();
                    h.assertTrue(result.complete() && result.ticks() == 20 && f.pulses() == 4 && f.fullPulses() == 4
                            && f.limit() == 256 && f.offered() == 256 && f.attempted() == 128
                            && f.accepted() == 128 && f.elsewhere() == 128, "Incorrect attribution: " + f);
                    h.assertTrue(result.sources().stream().skip(1).allMatch(row -> row.pulses() == 0),
                            "Unrelated source target, channel or rule received credit");
                }
                var missed = wrong.read(level).sources().getFirst();
                h.assertTrue(missed.attempted() == 0 && missed.accepted() == 0 && missed.elsewhere() == 256,
                        "Receiver identity ignored: " + missed);
            }
            h.succeed();
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void distinguishWrongChannelFromReceiverRefusalAndCorrection(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(3, 2, 3));
        var stock = ConduitTestEndpoint.place(level, pos.west(), 1, 1);
        var sink = ConduitTestEndpoint.place(level, pos.east(), 1, 1);
        var node = line(h, pos);
        var receiver = node.port(ITEM, OUT);
        receiver.insertChannel = 7;
        node.portsChanged();
        stock.items.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 64));
        var mismatch = ConduitObservation.watch(level, key(pos, OUT, 7), List.of(key(pos, IN, 0)), 5);
        h.runAfterDelay(8, () -> {
            var f = finish(h, mismatch);
            h.assertTrue(f.offered() == 64 && f.noRoute() == 1 && f.attempted() == 0 && f.accepted() == 0,
                    "Missing route confused with an attempt: " + f);
            receiver.insertChannel = 0;
            node.portsChanged();
            sink.items.setStackInSlot(0, new ItemStack(Items.STONE, 64));
            var full = watch(h, pos);
            h.runAfterDelay(8, () -> {
                var refusal = finish(h, full);
                h.assertTrue(refusal.attempted() == 64 && refusal.refused() == 1 && refusal.accepted() == 0
                        && refusal.fullPulses() == 0, "Full sink confused with saturation: " + refusal);
                // Ensure an opening-tick transfer cannot precede the first observed tick.
                long phase = Math.floorMod(level.getGameTime() + pos.asLong(), 5);
                if (phase == 0) h.runAfterDelay(1, () -> checkRecovery(h, pos, stock, sink));
                else checkRecovery(h, pos, stock, sink);
            });
        });
    }

    private static void checkRecovery(GameTestHelper h, BlockPos pos, ConduitTestEndpoint stock, ConduitTestEndpoint sink) {
        sink.items.setStackInSlot(0, ItemStack.EMPTY);
        var recovered = watch(h, pos);
        h.runAfterDelay(8, () -> {
            var f = finish(h, recovered);
            h.assertTrue(f.fullPulses() == 1 && f.accepted() == 64 && f.elsewhere() == 0
                    && stock.items.getStackInSlot(0).isEmpty() && sink.items.getStackInSlot(0).getCount() == 64,
                    "Recovery disagreed with actual stock: " + f);
            h.succeed();
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void observedPollsSeparateSignalMissingSourceEmptyAndReserve(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(3, 2, 3));
        var sink = ConduitTestEndpoint.place(level, pos.east(), 1, 1);
        var node = line(h, pos);
        var source = node.port(ITEM, IN);
        source.control = ConduitPort.Control.NEVER;
        var blocked = watch(h, pos);
        h.runAfterDelay(8, () -> {
            var f = finish(h, blocked);
            h.assertTrue(f.signalBlocked() == 1 && f.limit() == 0 && f.unavailable() == 0, "Signal: " + f);
            source.control = ConduitPort.Control.ALWAYS;
            var missing = watch(h, pos);
            h.runAfterDelay(8, () -> {
                var absent = finish(h, missing);
                h.assertTrue(absent.unavailable() == 1 && absent.empty() == 0, "No handler: " + absent);
                var stock = ConduitTestEndpoint.place(level, pos.west(), 1, 1);
                var empty = watch(h, pos);
                h.runAfterDelay(8, () -> {
                    var dry = finish(h, empty);
                    h.assertTrue(dry.empty() == 1 && dry.offered() == 0 && dry.excluded() == 0, "Empty: " + dry);
                    stock.items.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 64));
                    source.extractFilter.items[0] = new ItemStack(Items.IRON_INGOT, 64);
                    source.extractFilter.limit = true;
                    var reserve = watch(h, pos);
                    int before = sink.itemLookups;
                    h.runAfterDelay(8, () -> {
                        var held = finish(h, reserve);
                        h.assertTrue(held.excluded() == 1 && held.empty() == 0 && held.offered() == 0
                                && sink.itemLookups == before, "Reserve caused discovery or lost exclusion: " + held);
                        h.succeed();
                    });
                });
            });
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void watchedFilterAndLateRefusalGiveNoFalseCredit(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(3, 2, 3));
        var stock = ConduitTestEndpoint.place(level, pos.west(), 1, 1);
        var sink = ConduitTestEndpoint.place(level, pos.east(), 1, 1);
        var node = line(h, pos);
        var filter = node.port(ITEM, OUT).insertFilter;
        filter.items[0] = new ItemStack(Items.COPPER_INGOT);
        stock.items.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 64));
        var denied = watch(h, pos);
        h.runAfterDelay(8, () -> {
            var f = finish(h, denied);
            h.assertTrue(f.receiverExcluded() == 1 && f.refused() == 0 && f.attempted() == 0, "Receiver filter: " + f);
            sink.rejectCommit = true;
            filter.clear();
            var late = watch(h, pos);
            h.runAfterDelay(8, () -> {
                var returned = finish(h, late);
                h.assertTrue(returned.refused() == 1 && returned.accepted() == 0 && returned.attempted() == 64
                        && returned.fullPulses() == 0 && stock.items.getStackInSlot(0).getCount() == 64
                        && sink.items.getStackInSlot(0).isEmpty(), "Refund mistaken for delivery: " + returned);
                h.succeed();
            });
        });
    }

    @GameTest(template = "test_room", batch = "conduit_observation_bounds")
    public static void itemWindowsRejectExcessAndExpireWithoutKeepingAnObserver(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(3, 2, 3));
        var sink = key(pos, OUT, 0);
        var sources = new ArrayList<Endpoint>();
        for (int i = 0; i < 16; i++) sources.add(key(pos, IN, i));
        h.assertTrue(ConduitObservation.watch(level, sink, sources, 201) == null
                && ConduitObservation.watch(level, sink, List.of(sink, sink), 1) == null, "Invalid request accepted");
        var windows = new ArrayList<Window>();
        for (int i = 0; i < 16; i++) windows.add(ConduitObservation.watch(level, sink, sources, 2));
        sources.clear();
        h.assertTrue(watch(h, pos) == null, "Window cap evicted a viewer");
        var first = windows.getFirst();
        h.assertTrue(first.read(level).ticks() == 0 && first.read(level).sources().size() == 16,
                "Window included opening tick or retained mutable input");
        h.assertTrue(first.read(level.getServer().getLevel(net.minecraft.world.level.Level.NETHER)) == null,
                "Cross-level reading");
        first.close();
        first.close();
        h.assertTrue(first.read(level) == null && watch(h, pos) != null && watch(h, pos) == null,
                "Close should free exactly one slot");
        h.runAfterDelay(9, () -> {
            try (var fresh = watch(h, pos)) {
                h.assertTrue(fresh != null && windows.getLast().read(level).ticks() == 2, "Expiry or final reading failed");
            }
            h.succeed();
        });
    }
}
