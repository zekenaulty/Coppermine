package dev.zythis.coppermine;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.ArrayList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class FilteredDrawerGameTests {
    private static ItemStack sand(String name, int variant, int count) {
        var stack = ProjectTableGameTests.marked(Items.SAND, name, count);
        var tag = new CompoundTag();
        tag.putInt("Case", variant);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    private static final class Pair {
        final GameTestHelper h;
        final ProjectTableGameTests.Bench bench;
        final ServerPlayer peer;
        final ProjectTableMenu a, b;
        final int cell, ordinal;
        final ItemStack red = sand("Red28", 1, 6);
        final InventorySyncGameTests.Wire wire = new InventorySyncGameTests.Wire();
        final ArrayList<DrawerCountsPayload> counts = new ArrayList<>();

        Pair(GameTestHelper h, int ordinal) {
            this.h = h;
            this.ordinal = ordinal;
            cell = ProjectTableMenu.drawerMenuSlot(ordinal);
            bench = new ProjectTableGameTests.Bench(h);
            bench.table.installDrawer(false);
            CountedDrawerMenuGameTests.add(h, bench.table, ordinal, red, 6);
            peer = bench.viewer("Exchange");
            a = bench.open(bench.p);
            b = bench.open(peer);
            a.setDrawerView(true, new int[]{ordinal});
            b.setDrawerView(true, new int[]{ordinal});
            a.countSink = counts::add;
            a.setSynchronizer(wire);
            counts.clear();
            wire.reset();
        }

        void exchange(ItemStack stack) {
            b.setCarried(stack.copy());
            b.clicked(cell, 0, ClickType.PICKUP, peer);
            h.assertTrue(ItemStack.matches(b.getCarried(), red) && ItemStack.matches(a.getSlot(cell).getItem(), stack),
                    "peer exchange");
        }

        ServerboundContainerClickPacket click(int id, int button, ItemStack predicted) {
            return new ServerboundContainerClickPacket(a.containerId, a.getStateId(), id, button, ClickType.PICKUP,
                    predicted.copy(), new Int2ObjectOpenHashMap<>());
        }

        void send(ServerboundContainerClickPacket click) { bench.p.connection.handleContainerClick(click); }

        void untouched(ItemStack live) {
            h.assertTrue(a.getCarried().isEmpty() && ItemStack.matches(a.getSlot(cell).getItem(), live)
                    && a.drawerTotal(ordinal) == live.getCount() && ItemStack.matches(b.getCarried(), red)
                    && bench.p.getInventory().countItem(Items.SAND) == 0 && peer.getInventory().countItem(Items.SAND) == 0,
                    "refusal changed custody");
            h.assertTrue(wire.contents > 0 && !counts.isEmpty(), "missing slot, cursor or counted stock refresh");
        }
    }

    @GameTest(template="test_room", batch="filtered_pickup")
    public static void filteredReplacementAndQueuedStow(GameTestHelper h) {
        var p = new Pair(h, 53);
        var blue = sand("Blue29", 3, 4);
        var gold = new ItemStack(Items.GOLD_INGOT);
        p.a.getSlot(66).set(gold.copy());
        p.a.broadcastChanges();
        var first = p.click(p.cell, 0, p.red);
        var changes = new Int2ObjectOpenHashMap<ItemStack>();
        changes.put(66, p.red.copy());
        var queued = new ServerboundContainerClickPacket(p.a.containerId, p.a.getStateId(), 66, 0,
                ClickType.PICKUP, gold, changes);
        p.exchange(blue);
        p.a.broadcastChanges();
        p.send(first);
        int seen = p.a.getStateId();
        p.send(queued);
        p.untouched(blue);
        h.assertTrue(ItemStack.matches(p.a.getSlot(66).getItem(), gold), "queued stow took gold");
        p.a.setDrawerView(true, new int[]{});
        p.a.setDrawerView(true, new int[]{53});
        InventorySyncGameTests.click(p.bench.p, p.a, seen, p.cell, blue);
        h.assertTrue(ItemStack.matches(p.a.getCarried(), blue) && p.a.drawerTotal(53) == 0, "fresh blue click");
        h.succeed();
    }

    @GameTest(template="test_room", batch="filtered_pickup")
    public static void filteredComponentChangedAtSameRevision(GameTestHelper h) {
        var p = new Pair(h, 4);
        var renamed = sand("Red28", 4, 6);
        var first = p.click(p.cell, 1, p.red.copyWithCount(3));
        p.exchange(renamed);
        h.assertTrue(first.getStateId() == p.a.getStateId(), "fixture already broadcast");
        p.send(first);
        p.untouched(renamed);
        p.send(p.click(p.cell, 1, renamed.copyWithCount(3)));
        h.assertTrue(ItemStack.matches(p.a.getCarried(), renamed.copyWithCount(3))
                && p.a.drawerTotal(4) == 3, "fresh right pickup");
        h.succeed();
    }

    @GameTest(template="test_room", batch="filtered_pickup")
    public static void filteredCountAndUnrelatedUpdates(GameTestHelper h) {
        var p = new Pair(h, 53);
        var click = p.click(p.cell, 0, p.red);
        p.b.clicked(p.cell, 1, ClickType.PICKUP, p.peer);
        CountedDrawerMenuGameTests.add(h, p.bench.table, 7, new ItemStack(Items.COPPER_INGOT), 128);
        p.a.broadcastChanges();
        h.assertTrue(p.a.getStateId() != click.getStateId(), "expected delayed update");
        p.send(click);
        var half = p.red.copyWithCount(3);
        h.assertTrue(ItemStack.matches(p.a.getCarried(), half) && ItemStack.matches(p.b.getCarried(), half)
                && p.a.drawerTotal(53) == 0 && p.a.drawerTotal(7) == 128, "count-only pickup");
        h.succeed();
    }

    @GameTest(template="test_room", batch="filtered_pickup")
    public static void filteredEmptyPredictionsAndEmptyTargets(GameTestHelper h) {
        var p = new Pair(h, 0);
        p.send(p.click(p.cell, 0, ItemStack.EMPTY));
        h.assertTrue(p.a.getCarried().isEmpty() && p.a.drawerTotal(0) == 6 && p.wire.contents > 0, "missing prediction");
        var old = p.click(p.cell, 0, p.red);
        p.counts.clear();
        p.wire.reset();
        p.exchange(ItemStack.EMPTY);
        p.send(old);
        p.untouched(ItemStack.EMPTY);
        h.succeed();
    }

    @GameTest(template="test_room", batch="filtered_pickup")
    public static void filteredPageAndReopenedMenu(GameTestHelper h) {
        var p = new Pair(h, 53);
        var previous = p.click(p.cell, 0, p.red);
        p.a.setDrawerView(true, new int[]{0});
        p.send(previous);
        h.assertTrue(p.a.getCarried().isEmpty() && p.a.drawerTotal(53) == 6 && p.wire.contents == 1, "old page");
        var player = p.bench.p;
        player.closeContainer();
        var current = new ProjectTableMenu(2, player.getInventory(), p.bench.table);
        player.containerMenu = current;
        current.setDrawerView(true, new int[]{53});
        p.send(previous);
        h.assertTrue(current.getCarried().isEmpty() && current.drawerTotal(53) == 6, "old opening");
        InventorySyncGameTests.click(player, current, current.getStateId(), p.cell, p.red);
        h.assertTrue(ItemStack.matches(current.getCarried(), p.red) && current.drawerTotal(53) == 0, "new opening");
        h.succeed();
    }

    @GameTest(template="test_room", batch="filtered_pickup")
    public static void filteredRefreshAcrossWrapAndInterruptedDrag(GameTestHelper h) {
        var p = new Pair(h, 2);
        var next = sand("Red29", 1, 6);
        for (int i = p.a.getStateId(); i < 0x7fff; i++) p.a.incrementStateId();
        var old = p.click(p.cell, 0, p.red);
        p.a.setCarried(new ItemStack(Items.GOLD_INGOT));
        p.a.clicked(-999, AbstractContainerMenu.getQuickcraftMask(0, 0), ClickType.QUICK_CRAFT, p.bench.p);
        p.a.clicked(37, AbstractContainerMenu.getQuickcraftMask(1, 0), ClickType.QUICK_CRAFT, p.bench.p);
        p.a.getSlot(38).set(p.a.getCarried());
        p.a.setCarried(ItemStack.EMPTY);
        p.exchange(next);
        p.send(old);
        p.untouched(next);
        h.assertTrue(p.a.getStateId() == 0, "expected wrapped refresh");
        p.send(old);
        p.untouched(next);
        var retry = p.click(p.cell, 0, next);
        p.a.getSlot(40).set(new ItemStack(Items.COPPER_INGOT));
        p.a.broadcastChanges();
        p.send(retry);
        h.assertTrue(ItemStack.matches(p.a.getCarried(), next) && p.a.drawerTotal(2) == 0
                && p.a.getSlot(37).getItem().isEmpty() && p.a.getSlot(38).getItem().is(Items.GOLD_INGOT),
                "retry after wrap and unrelated broadcast");
        h.succeed();
    }
}
