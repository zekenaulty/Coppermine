package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerSynchronizer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;

/**
 * What the server sends a player who is using a workbench (#250). Clicks go through the real click packet
 * handler, and a synchronizer that mirrors the player's own counts the packets instead of sending them.
 */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public class InventorySyncGameTests {
    private static final Logger LOG = LogUtils.getLogger();

    /** Packet for packet what ServerPlayer's synchronizer sends, state ids included. */
    static final class Wire implements ContainerSynchronizer {
        int contents, slots, cursor, data;
        void reset() { contents = slots = cursor = data = 0; }
        int total() { return contents + slots + cursor + data; }
        @Override public void sendInitialData(AbstractContainerMenu m, NonNullList<ItemStack> items, ItemStack carried, int[] values) {
            m.incrementStateId(); contents++; data += values.length;
        }
        @Override public void sendSlotChange(AbstractContainerMenu m, int slot, ItemStack stack) { m.incrementStateId(); slots++; }
        @Override public void sendCarriedChange(AbstractContainerMenu m, ItemStack stack) { cursor++; }
        @Override public void sendDataChange(AbstractContainerMenu m, int id, int value) { data++; }
        @Override public String toString() { return total() + " packets (" + contents + " full contents, " + slots + " slots, " + cursor + " cursor, " + data + " data)"; }
    }

    /** A click as the client sends it: the state id it last saw, and what it predicted. */
    static void click(ServerPlayer p, AbstractContainerMenu m, int stateId, int slot, ItemStack predictedCursor) {
        p.connection.handleContainerClick(new ServerboundContainerClickPacket(m.containerId, stateId, slot, 0, ClickType.PICKUP,
                predictedCursor, new Int2ObjectOpenHashMap<>()));
    }

    @GameTest(template = "test_room")
    public static void workbenchClicksReportWhatTheServerSends(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var p = bench.p;
        var m = new ProjectTableMenu(1, p.getInventory(), bench.table);
        p.containerMenu = m;
        var wire = new Wire();
        var payloads = new ArrayList<DrawerCountsPayload>();
        m.countSink = payloads::add;

        // Opening the menu sends everything once.
        long start = System.nanoTime();
        m.setSynchronizer(wire);
        long openMicros = (System.nanoTime() - start) / 1000;
        String opened = wire.toString();
        int dataSlots = wire.data;

        var iron = new ItemStack(Items.IRON_INGOT);
        CountedDrawerMenuGameTests.add(h, bench.table, 0, iron, 300);
        m.broadcastChanges();

        // A server tick with nothing new to say.
        wire.reset();
        start = System.nanoTime();
        for (int i = 0; i < 100; i++) m.broadcastChanges();
        long idleMicros = (System.nanoTime() - start) / 100_000;
        int idle = wire.total();

        // A click the client predicted, sent with the state it had seen: take a stack of the 300 iron.
        int drawer = CountedDrawerMenuGameTests.slot(0);
        wire.reset();
        click(p, m, m.getStateId(), drawer, iron.copyWithCount(64));
        String inStep = wire.toString();
        h.assertTrue(m.getCarried().getCount() == 64 && m.drawerTotal(0) == 236, "the click did not take one stack: " + m.getCarried() + ", " + m.drawerTotal(0) + " left");
        click(p, m, m.getStateId(), drawer, ItemStack.EMPTY);
        h.assertTrue(m.getCarried().isEmpty() && m.drawerTotal(0) == 300, "the stack did not go back");

        // A golem stocks another cell. The tick tells the client, but the client clicks before that arrives.
        int seen = m.getStateId();
        CountedDrawerMenuGameTests.add(h, bench.table, 3, new ItemStack(Items.COPPER_INGOT), 5);
        m.broadcastChanges();
        boolean moved = m.getStateId() != seen;
        wire.reset();
        payloads.clear();
        start = System.nanoTime();
        click(p, m, seen, drawer, iron.copyWithCount(64));
        long staleMicros = (System.nanoTime() - start) / 1000;
        String stale = wire.toString() + " and " + payloads.size() + " count payload(s)";
        int staleTotal = wire.total() + payloads.size();
        h.assertTrue(m.getCarried().getCount() == 64 && m.drawerTotal(0) == 236, "the late click did not take one stack");

        LOG.info("INVENTORY SYNC (#250): {} items registered; the workbench menu has {} slots and {} data slots. "
                        + "Opening it sends {} in {} us. An idle tick sends {} packets and takes {} us. "
                        + "A drawer click sent in step gets back {}. Stocking another cell {} the state id. "
                        + "A click sent before that update arrived gets back {}, in {} us.",
                BuiltInRegistries.ITEM.size(), m.slots.size(), dataSlots, opened, openMicros, idle, idleMicros,
                inStep, moved ? "moved" : "did not move", stale, staleMicros);
        // Before #250 the drawer counts were 10,000 data slots, so this resync was over 10,000 packets.
        h.assertTrue(dataSlots < 300 && staleTotal < 300, "a full resync still sends " + stale + " for " + dataSlots + " data slots");
        h.succeed();
    }

    private static void replay(ProjectTableMenu client, List<DrawerCountsPayload> sent) {
        for (var update : sent) client.readCounts(update.ordinals(), update.counts());
    }

    private static int reported(List<DrawerCountsPayload> batches, int ordinal) {
        for (var update : batches) if (update.belt())
            for (int i = 0; i < update.ordinals().length; i++)
                if (update.ordinals()[i] == ordinal) return update.counts()[i];
        return -1;
    }

    /** The same paid click in each menu, deliberately sent one slot update late. */
    private static void measure(GameTestHelper h, BeltCursorTransitionGameTests.Viewer player, AbstractContainerMenu menu) {
        String name = menu.getClass().getSimpleName() + "[" + menu.containerId + "]";
        player.containerMenu = menu;
        var panel = ((StationPlayerMenu) menu).playerInventory();
        var wire = new Wire();
        var batches = new ArrayList<DrawerCountsPayload>();
        panel.countSink = batches::add;
        if (menu instanceof ProjectTableMenu table) table.countSink = batches::add;
        player.sent.clear();
        menu.setSynchronizer(wire);
        int open = wire.total() + batches.size();
        int openBelt = (int) batches.stream().filter(DrawerCountsPayload::belt).count();
        h.assertTrue(wire.contents == 1 && open <= 96 && openBelt == 1 && reported(batches, 0) == 37,
            name + " opening cost " + open + " packets with " + openBelt + " belt batches");
        menu.broadcastChanges();
        boolean host = panel.hostSuppliesVisible();
        if (!host) h.assertTrue(menu.clickMenuButton(player, StationPlayerInventory.BELT), name + " refused the belt");
        int slot = !host ? panel.beltSlot(0).index : menu instanceof BeltMenu ? 0 : ProjectTableMenu.drawerMenuSlot(0);
        h.assertTrue(menu.getSlot(slot).getItem().is(Items.IRON_INGOT), name + " lost the first group");

        wire.reset();
        batches.clear();
        player.sent.clear();
        menu.broadcastChanges();
        int idle = wire.total() + batches.size();
        h.assertTrue(idle == 0, name + " idle tick sent " + idle + " inventory packets");
        int seen = menu.getStateId();
        player.getInventory().setItem(2, new ItemStack(Items.STICK, menu.containerId));
        menu.broadcastChanges();
        h.assertTrue(menu.getStateId() != seen, name + " did not send a changed hotbar slot");
        wire.reset();
        batches.clear();
        long start = System.nanoTime();
        click(player, menu, seen, slot, ItemStack.EMPTY);
        long micros = (System.nanoTime() - start) / 1000;
        int stale = wire.total() + batches.size();
        int staleBelt = (int) batches.stream().filter(DrawerCountsPayload::belt).count();
        LOG.info("INVENTORY SYNC (#250): {} open={} belt={} idle={} stale={} belt={} full={} in {} us",
            name, open, openBelt, idle, stale, staleBelt, wire.contents, micros);
        h.assertTrue(menu.getCarried().is(Items.IRON_INGOT) && menu.getCarried().getCount() == 37,
            name + " stale click expected 37 iron on cursor, got " + menu.getCarried());
        checkIron(h, player, panel, name, 0);
        h.assertTrue(wire.contents == 1 && stale <= 96 && staleBelt == 1 && reported(batches, 0) == 0,
            name + " stale click cost " + stale + " packets with " + staleBelt + " belt batches, reported " + reported(batches, 0));
        wire.reset();
        batches.clear();
        click(player, menu, menu.getStateId(), slot, menu.getCarried().copy());
        h.assertTrue(wire.contents == 0 && wire.total() + batches.size() <= 12 && reported(batches, 0) == 37,
            name + " incremental reply sent " + wire + " and " + batches.size() + " batches");
        h.assertTrue(menu.getCarried().isEmpty(), name + " failed to return the iron");
        checkIron(h, player, panel, name, 37);
        player.containerMenu = player.inventoryMenu;
    }

    private static void checkIron(GameTestHelper h, ServerPlayer player, StationPlayerInventory panel, String name, int expected) {
        var stored = BeltContent.storage(BeltContent.read(BeltContent.worn(player)), player.registryAccess());
        long iron = stored.exactCount(new ItemStack(Items.IRON_INGOT));
        int shown = panel.beltCount(panel.beltSlot(0));
        h.assertTrue(iron == expected, name + " expected " + expected + " iron in belt, found " + iron);
        h.assertTrue(shown == expected, name + " panel shows " + shown + " with " + expected + " in belt");
    }

    @GameTest(template = "test_room")
    public static void stationMenusKeepBeltClicksWithinTheSyncBudget(GameTestHelper h) {
        var b = new ProjectTableGameTests.Bench(h);
        var player = new BeltCursorTransitionGameTests.Viewer(h);
        player.setPos(b.at.getX() + .5, b.at.getY(), b.at.getZ() + 1.5);
        var belt = BeltCursorTransitionGameTests.stockedBelt(player);
        var inv = player.getInventory();
        // Count actual access checks instead of making the test depend on wall time.
        class Table extends ProjectTableEntity {
            int checks;
            Table() { super(b.at, b.table.getBlockState()); setLevel(h.getLevel()); }
            @Override public boolean stillValid(net.minecraft.world.entity.player.Player p) {
                checks++;
                return b.table.stillValid(p);
            }
        }
        var table = new Table();
        measure(h, player, new ProjectTableMenu(1, inv, table));
        LOG.info("INVENTORY SYNC (#250): {} table validity checks for {} possible belt groups", table.checks, ProjectTableMenu.MAX_DRAWER);
        h.assertTrue(table.checks < 40, "slot sync repeated live JEI access checks " + table.checks + " times");
        measure(h, player, new ToolmakingMenu(2, inv, b.table));
        measure(h, player, new StationComponentsMenu(3, inv, b.table));
        measure(h, player, new StationChannelsMenu(4, inv, b.table));
        measure(h, player, new StationFluidsMenu(5, inv, b.table));
        var supplies = new BeltMenu(6, inv, BeltContent.identify(belt), null, null);
        measure(h, player, supplies);
        player.containerMenu = supplies;
        var stock = belt.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        h.assertTrue(supplies.clickMenuButton(player, 1) && supplies.pageIndex() == 1 && supplies.count(0) == 3
            && supplies.clickMenuButton(player, 0) && supplies.pageIndex() == 0 && supplies.count(0) == 37
            && belt.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA) == stock,
            "page navigation rewrote the belt or showed stale counts");
        player.containerMenu = player.inventoryMenu;

        BeltWorkshopGameTests.socket(belt);
        h.assertTrue(BeltWorkshop.fit(belt, new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()), player) == 1,
            "the portable refinery did not fit");
        var work = BeltWorkshop.live(player, belt);
        var plant = work.refinery();
        h.assertTrue(work.table().installModule(new ItemStack(GridCraftingContent.MODULE.get()))
            && plant.installEngine(new ItemStack(WaterMillContent.INDUSTRIAL_HEAVY.get())), "missing portable fixtures");
        measure(h, player, new ProjectTableMenu(7, inv, work.table()));
        measure(h, player, new AdvancedRefineryMenu(8, inv, plant));
        measure(h, player, new GridCraftingMenu(9, inv, plant));
        measure(h, player, new BeltDockMenu(10, inv, work.docks, -1));
        measure(h, player, new WorkshopRequestMenu(11, inv, work.table(), ItemStack.EMPTY));
        BeltWorkshop.forget(player);
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void aShorterBeltRetiresOldCountsEvenWhenUpdatesAreHeld(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var player = new BeltCursorTransitionGameTests.Viewer(h);
        player.setPos(bench.at.getX() + .5, bench.at.getY(), bench.at.getZ() + 1.5);
        BeltCursorTransitionGameTests.stockedBelt(player);
        var menu = new StationChannelsMenu(11, player.getInventory(), bench.table);
        player.containerMenu = menu;
        var sent = new ArrayList<DrawerCountsPayload>();
        menu.playerInventory().countSink = sent::add;
        menu.setSynchronizer(new Wire());
        h.assertTrue(reported(sent, 27) == 3, "no opening count for the second page");
        sent.clear();
        menu.suppressRemoteUpdates();
        BeltCursorTransitionGameTests.wear(player, ItemStack.EMPTY);
        menu.broadcastChanges();
        menu.broadcastChanges();
        h.assertTrue(sent.isEmpty(), "belt counts escaped a suppressed click");
        menu.resumeRemoteUpdates();
        menu.broadcastFullState();
        h.assertTrue(sent.size() == 1 && reported(sent, 0) == 0 && reported(sent, 27) == 0,
            "the old belt pages were not cleared together");
        sent.clear();
        menu.broadcastChanges();
        h.assertTrue(sent.isEmpty(), "cleared counts were resent on an idle tick");
        h.succeed();
    }

    /** Drawer counts reach a viewer as one payload of changed cells, held while a click is applied (#250). */
    @GameTest(template = "test_room")
    public static void drawerCountsReachAViewerAsChangesOnly(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var p = bench.p;
        var m = new ProjectTableMenu(1, p.getInventory(), bench.table);
        p.containerMenu = m;
        var sent = new ArrayList<DrawerCountsPayload>();
        m.countSink = sent::add;
        m.setSynchronizer(new Wire());
        int cells = m.drawerSlots();
        h.assertTrue(sent.size() == 1 && sent.getFirst().ordinals().length == cells, "opening did not send every installed cell once");

        // The client's own copy of the menu, as its screen reads it.
        var opening = new RegistryFriendlyByteBuf(Unpooled.buffer(), h.getLevel().registryAccess());
        opening.writeBlockPos(bench.at);
        var client = new ProjectTableMenu(1, p.getInventory(), opening);
        replay(client, sent);

        CountedDrawerMenuGameTests.add(h, bench.table, 0, new ItemStack(Items.IRON_INGOT), 300);
        CountedDrawerMenuGameTests.add(h, bench.table, 4, new ItemStack(Items.COPPER_INGOT), 70);
        sent.clear();
        m.broadcastChanges();
        h.assertTrue(sent.size() == 1 && Arrays.equals(sent.getFirst().ordinals(), new int[]{0, 4}), "a tick did not send just the two changed cells");
        replay(client, sent);
        h.assertTrue(client.drawerTotal(0) == 300 && client.drawerTotal(4) == 70 && client.drawerTotal(1) == 0,
            "the client reads " + client.drawerTotal(0) + " iron and " + client.drawerTotal(4) + " copper");
        sent.clear();
        m.broadcastChanges();
        h.assertTrue(sent.isEmpty(), "an idle tick resent counts");

        // A click's new count goes out once, after vanilla has applied the click.
        int drawer = CountedDrawerMenuGameTests.slot(0);
        click(p, m, m.getStateId(), drawer, new ItemStack(Items.IRON_INGOT, 64));
        h.assertTrue(sent.size() == 1 && Arrays.equals(sent.getFirst().ordinals(), new int[]{0}) && sent.getFirst().counts()[0] == 236,
            "the click's count went out as " + sent.stream().map(u -> Arrays.toString(u.ordinals()) + "=" + Arrays.toString(u.counts())).toList());

        // A click sent after a change the client hadn't seen resends every installed cell, in one payload.
        int seen = m.getStateId();
        CountedDrawerMenuGameTests.add(h, bench.table, 6, new ItemStack(Items.GOLD_INGOT), 3);
        m.broadcastChanges();
        sent.clear();
        click(p, m, seen, drawer, ItemStack.EMPTY);
        h.assertTrue(sent.size() == 1 && sent.getFirst().ordinals().length == cells, "the full resync sent " + sent.size() + " payloads");
        replay(client, sent);
        h.assertTrue(client.drawerTotal(0) == 300 && client.drawerTotal(6) == 3, "the resync left the client at " + client.drawerTotal(0) + " iron");

        // The worn belt's groups reach the client's inventory panel the same way, as changes only.
        var belt = new ItemStack(BeltContent.BELT.get());
        BeltContent.identify(belt);
        var data = BeltContent.read(belt);
        data.putInt("Pages", 1);
        BeltContent.write(belt, data);
        data = BeltContent.read(belt);
        var stock = BeltContent.storage(data, p.registryAccess());
        BeltContent.insert(stock, new ItemStack(Items.COBBLESTONE, 40));
        BeltContent.insert(stock, new ItemStack(Items.TORCH, 9));
        BeltContent.saveStorage(belt, data, stock, p.registryAccess());
        if (net.neoforged.fml.ModList.get().isLoaded("curios")) top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(p).orElseThrow()
            .getStacksHandler("belt").orElseThrow().getStacks().setStackInSlot(0, belt);
        else p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, belt);
        var groups = new ArrayList<DrawerCountsPayload>();
        m.playerInventory().countSink = groups::add;
        m.broadcastChanges();
        h.assertTrue(groups.size() == 1 && groups.getFirst().belt() && groups.getFirst().ordinals().length == 2,
            "the belt's two groups went out as " + groups.stream().map(u -> Arrays.toString(u.ordinals())).toList());
        for (var update : groups) client.playerInventory().readCounts(update.ordinals(), update.counts());
        var panel = client.playerInventory();
        h.assertTrue(panel.beltCount(panel.beltSlot(0)) + panel.beltCount(panel.beltSlot(1)) == 49,
            "the client's panel reads " + panel.beltCount(panel.beltSlot(0)) + " and " + panel.beltCount(panel.beltSlot(1)));
        groups.clear();
        m.broadcastChanges();
        h.assertTrue(groups.isEmpty(), "an idle tick resent the belt's counts");

        // The network codec carries an update unchanged.
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), h.getLevel().registryAccess());
        DrawerCountsPayload.CODEC.encode(buf, sent.getFirst());
        var back = DrawerCountsPayload.CODEC.decode(buf);
        h.assertTrue(back.menuId() == m.containerId && Arrays.equals(back.ordinals(), sent.getFirst().ordinals())
            && Arrays.equals(back.counts(), sent.getFirst().counts()), "the codec changed the update");
        h.succeed();
    }
}
