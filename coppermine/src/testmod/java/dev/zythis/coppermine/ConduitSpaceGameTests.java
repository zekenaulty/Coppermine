package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.wrapper.InvWrapper;

import static dev.zythis.coppermine.ConduitDomain.ITEM;
import static dev.zythis.coppermine.ConduitItemRouting.Space;
import static dev.zythis.coppermine.ConduitItemRouting.Target;

/** Compare actual delivery with physical space in placed native stores. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ConduitSpaceGameTests {
    private static final String BATCH = "conduit_space";
    private static final Direction IN = Direction.WEST, OUT = Direction.EAST, OTHER = Direction.SOUTH;

    private record Line(CopperlineConduitEntity node, TieredStorageEntity source, TieredStorageEntity sink) {
        void pulse(GameTestHelper h) { node.port(ITEM, IN).schedule.pull(h.getLevel(), node, IN, 0); }
        BlockPos other() { return node.getBlockPos().relative(OTHER); }

        Space inspect(GameTestHelper h) {
            var target = new Target(sink.getBlockPos(), new InvWrapper(sink));
            return Space.inspect(h.getLevel(), source.getBlockPos(), new InvWrapper(source), List.of(target));
        }
    }

    private static TieredStorageEntity barrel(GameTestHelper h, BlockPos pos) {
        var block = TieredStorageContent.BARRELS.get(StorageTier.NETHERITE).get();
        h.getLevel().setBlockAndUpdate(pos, block.defaultBlockState());
        var storage = (TieredStorageEntity) h.getLevel().getBlockEntity(pos);
        h.assertTrue(storage.getContainerSize() == 126, "need 126 slots");
        return storage;
    }

    private static Line line(GameTestHelper h) {
        var pos = h.absolutePos(new BlockPos(3, 3, 3));
        var source = barrel(h, pos.relative(IN));
        var sink = barrel(h, pos.relative(OUT));
        h.getLevel().setBlockAndUpdate(pos, SolarThermalContent.CONDUIT.get().defaultBlockState());
        var node = (CopperlineConduitEntity) h.getLevel().getBlockEntity(pos);
        ConduitTestEndpoint.stopAfterTest(h, node, IN);
        var extract = node.port(ITEM, IN);
        extract.control = ConduitPort.Control.ALWAYS;
        extract.speed = ConduitPort.speeds(ITEM) - 1;
        extract.extract = node.port(ITEM, OUT).insert = true;
        node.port(ITEM, OUT).priority = 5;
        node.portsChanged();
        return new Line(node, source, sink);
    }

    private static ItemStack iron(int count) { return new ItemStack(Items.IRON_INGOT, count); }

    private static ItemStack named(int i) {
        var stack = iron(64);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Batch " + i));
        return stack;
    }

    private static void fill(TieredStorageEntity store) {
        for (int i = 0; i < store.getContainerSize(); i++) store.setItem(i, iron(64));
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void lastCompatibleStackStillReachesTheOnlyOpening(GameTestHelper h) {
        var line = line(h);
        fill(line.sink);
        line.sink.setItem(125, iron(63));
        for (int i = 0; i < 112; i++) line.source.setItem(i, named(i));
        line.source.setItem(112, iron(64));
        var slots = line.inspect(h);
        h.assertTrue(slots != null && slots.refused(0, new InvWrapper(line.sink))
                && slots.excludes(0, named(0)) && !slots.excludes(0, iron(1)), "lost component distinction");
        line.pulse(h);
        for (int i = 0; i < 112; i++) h.assertTrue(ItemStack.matches(named(i), line.source.getItem(i)), "wrong stack " + i);
        h.assertTrue(line.source.getItem(112).getCount() == 63 && line.sink.getItem(125).getCount() == 64,
                "missed the last plain offer");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void eachPullChecksAFullBarrelAgain(GameTestHelper h) {
        var line = line(h);
        fill(line.sink);
        line.source.setItem(0, iron(32));
        line.source.setItem(1, iron(32));
        line.pulse(h);
        h.assertTrue(line.node.port(ITEM, IN).cursor == 0 && line.source.getItem(0).getCount() == 32,
                "full barrel spent a turn");
        line.sink.getItem(125).shrink(7); // no notification
        line.pulse(h);
        h.assertTrue(line.source.getItem(0).getCount() == 25 && line.source.getItem(1).getCount() == 32
                && line.sink.getItem(125).getCount() == 64 && line.node.port(ITEM, IN).cursor == 1, "stale refusal");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void aWriteCanOpenAnEarlierSelfFeedSlot(GameTestHelper h) {
        var line = line(h);
        fill(line.source);
        line.source.setItem(0, new ItemStack(Items.IRON_SWORD));
        line.source.setItem(1, new ItemStack(Items.IRON_AXE));
        var p = line.node.port(ITEM, IN);
        p.insert = p.selfFeed = true;
        p.priority = 9;
        p.extractFilter.items[0] = new ItemStack(Items.IRON_SWORD);
        p.extractFilter.items[1] = new ItemStack(Items.IRON_AXE);
        line.node.port(ITEM, OUT).insertFilter.items[0] = new ItemStack(Items.IRON_SWORD);
        line.node.portsChanged();
        line.pulse(h);
        h.assertTrue(line.sink.getItem(0).is(Items.IRON_SWORD) && line.source.getItem(0).is(Items.IRON_AXE)
                && line.source.getItem(1).isEmpty(), "self-feed missed the slot opened by extraction");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void foreignSimulationCanOpenAnEarlierReceiver(GameTestHelper h) {
        var line = line(h);
        fill(line.sink);
        var peer = ConduitTestEndpoint.place(h.getLevel(), line.other(), 1, 1);
        peer.items.setStackInSlot(0, iron(64));
        peer.onInsertProbe = () -> line.sink.getItem(125).shrink(1);
        line.node.port(ITEM, OTHER).insert = true;
        line.node.portsChanged();
        line.source.setItem(0, iron(8));
        line.source.setItem(1, iron(8));
        line.pulse(h);
        h.assertTrue(peer.onInsertProbe == null && line.source.getItem(0).getCount() == 8
                && line.source.getItem(1).getCount() == 7 && line.sink.getItem(125).getCount() == 64
                && peer.items.getStackInSlot(0).getCount() == 64, "foreign peer opened room during simulation");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void uncertainSpaceAndPendingLootStayOnTheRegularPath(GameTestHelper h) {
        var line = line(h);
        var handler = new InvWrapper(line.sink);
        var slots = line.inspect(h);
        h.assertTrue(slots != null && !slots.refused(0, handler), "empty receiver should stay live");
        fill(line.sink);
        line.sink.setItem(0, iron(32));
        line.sink.setItem(1, named(2).copyWithCount(63));
        h.assertTrue(!slots.refused(0, handler), "two partial kinds collapsed into one");
        line.source.setItem(0, named(1));
        line.source.setItem(1, named(2));
        line.pulse(h);
        h.assertTrue(line.source.getItem(0).getCount() == 64 && line.source.getItem(1).getCount() == 63
                && line.sink.getItem(1).getCount() == 64, "second partial kind missed");
        var subclass = new InvWrapper(line.source) {};
        var target = new Target(line.sink.getBlockPos(), handler);
        var level = h.getLevel();
        h.assertTrue(Space.inspect(level, line.source.getBlockPos(), subclass, List.of(target)) == null,
                "subclass could change simulation behavior");
        h.assertTrue(Space.inspect(level, line.sink.getBlockPos(), new InvWrapper(line.source), List.of(target)) == null,
                "wrapper does not match live block");
        line.sink.clearContent();
        line.sink.setLootTable(BuiltInLootTables.SIMPLE_DUNGEON);
        h.assertTrue(line.inspect(h) == null && line.sink.getLootTable() != null, "inspected pending loot");
        line.sink.setLootTable(null);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void observersSeparatePhysicalRefusalsFromFilteredOffers(GameTestHelper h) {
        var line = line(h);
        fill(line.sink);
        var other = barrel(h, line.other());
        line.node.port(ITEM, OTHER).insert = true;
        line.node.port(ITEM, OTHER).insertFilter.items[0] = new ItemStack(Items.GOLD_INGOT);
        line.node.port(ITEM, OUT).insertFilter.items[0] = iron(1);
        line.node.portsChanged();
        var pos = line.node.getBlockPos();
        // Supply only after the observation opens, before the next due tick.
        h.runAfterDelay(1, () -> observe(h, line, other, pos));
    }

    private static void observe(GameTestHelper h, Line line, TieredStorageEntity other, BlockPos pos) {
        var level = h.getLevel();
        if (Math.floorMod(level.getGameTime() + pos.asLong(), 5) != 1) {
            h.runAfterDelay(1, () -> observe(h, line, other, pos));
            return;
        }
        var from = new ConduitObservation.Endpoint(pos, IN, IN.getOpposite(), 0, 0);
        var to = new ConduitObservation.Endpoint(pos, OUT, OUT.getOpposite(), 0, 0);
        var window = ConduitObservation.watch(level, to, List.of(from), 5);
        line.source.setItem(0, iron(8));
        line.source.setItem(1, iron(8));
        line.source.setItem(2, new ItemStack(Items.GOLD_INGOT, 8));
        h.runAfterDelay(7, () -> {
            try (window) {
                var reading = window.read(level);
                var f = reading.sources().getFirst();
                h.assertTrue(reading.complete() && f.pulses() == 1 && f.offered() == 24 && f.attempted() == 16
                        && f.refused() == 2 && f.receiverExcluded() == 1 && f.accepted() == 0 && f.elsewhere() == 8
                        && other.getItem(0).is(Items.GOLD_INGOT) && other.getItem(0).getCount() == 8
                        && line.source.getItem(0).getCount() == 8 && line.source.getItem(1).getCount() == 8,
                        "wrong accounting for the higher priority barrel " + f);
            }
            h.succeed();
        });
    }
}
