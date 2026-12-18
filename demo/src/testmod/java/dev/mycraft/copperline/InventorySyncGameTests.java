package dev.mycraft.copperline;

import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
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
@GameTestHolder("mycraft") @PrefixGameTestTemplate(false)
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
        int inStepTotal = wire.total();
        h.assertTrue(m.getCarried().getCount() == 64 && m.drawerTotal(0) == 236, "the click did not take one stack: " + m.getCarried() + ", " + m.drawerTotal(0) + " left");
        click(p, m, m.getStateId(), drawer, ItemStack.EMPTY);
        h.assertTrue(m.getCarried().isEmpty() && m.drawerTotal(0) == 300, "the stack did not go back");

        // A golem stocks another cell. The tick tells the client, but the client clicks before that arrives.
        int seen = m.getStateId();
        CountedDrawerMenuGameTests.add(h, bench.table, 3, new ItemStack(Items.COPPER_INGOT), 5);
        m.broadcastChanges();
        boolean moved = m.getStateId() != seen;
        wire.reset();
        start = System.nanoTime();
        click(p, m, seen, drawer, iron.copyWithCount(64));
        long staleMicros = (System.nanoTime() - start) / 1000;
        String stale = wire.toString();
        int staleTotal = wire.total();
        h.assertTrue(m.getCarried().getCount() == 64 && m.drawerTotal(0) == 236, "the late click did not take one stack");

        LOG.info("INVENTORY SYNC (#250): {} items registered; the workbench menu has {} slots and {} data slots. "
                        + "Opening it sends {} in {} us. An idle tick sends {} packets and takes {} us. "
                        + "A drawer click sent in step gets back {}. Stocking another cell {} the state id. "
                        + "A click sent before that update arrived gets back {}, in {} us.",
                BuiltInRegistries.ITEM.size(), m.slots.size(), dataSlots, opened, openMicros, idle, idleMicros,
                inStep, moved ? "moved" : "did not move", stale, staleMicros);
        h.assertTrue(inStepTotal > 0 && staleTotal >= inStepTotal, "the counts are inconsistent: " + inStep + " vs " + stale);
        h.succeed();
    }
}
