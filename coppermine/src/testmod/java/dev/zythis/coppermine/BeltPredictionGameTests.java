package dev.zythis.coppermine;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetDataPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ServerboundContainerButtonClickPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** A correct final swap can still show a phantom empty player slot before the replies arrive (#250). */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class BeltPredictionGameTests {
    private BeltPredictionGameTests() {}
    private static final int TARGET = BeltMenu.GROUPS + 1;

    private static ItemStack emeralds() {
        var stack = new ItemStack(Items.EMERALD, 17);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Keep this name"));
        return stack;
    }

    // The mock takes the non-ServerPlayer path but still needs a valid belt on the test level.
    private static BeltMenu mirror(Player player, ItemStack belt, int id, int state) {
        player.setItemInHand(InteractionHand.OFF_HAND, belt);
        var menu = new BeltMenu(id, player.getInventory(), BeltContent.identify(belt), InteractionHand.OFF_HAND, null);
        player.containerMenu = menu;
        menu.broadcastChanges();
        menu.setItem(TARGET, state, emeralds());
        return menu;
    }

    /** As in MultiPlayerGameMode, run local prediction and send its changed slots and carried stack. */
    private static ServerboundContainerClickPacket click(Player player, BeltMenu menu, int slot) {
        var before = menu.getItems().stream().map(ItemStack::copy).toList();
        menu.clicked(slot, 0, ClickType.PICKUP, player);
        var changes = new Int2ObjectOpenHashMap<ItemStack>();
        for (int i = 0; i < before.size(); i++) {
            var after = menu.getSlot(i).getItem();
            if (!ItemStack.matches(before.get(i), after)) changes.put(i, after.copy());
        }
        return new ServerboundContainerClickPacket(menu.containerId, menu.getStateId(), slot, 0,
            ClickType.PICKUP, menu.getCarried().copy(), changes);
    }

    @GameTest(template = "test_room")
    public static void beltSwapPredictionKeepsOccupiedSlotThroughBothReplies(GameTestHelper h) {
        var player = new BeltCursorTransitionGameTests.Viewer(h);
        var belt = BeltCursorTransitionGameTests.stockedBelt(player);
        player.getInventory().setItem(10, emeralds());
        player.openMenu(new SimpleMenuProvider((id, inv, p) ->
            new BeltMenu(id, inv, BeltContent.identify(belt), null, null), Component.literal("Work Belt")));
        var server = (BeltMenu) player.containerMenu;
        var client = h.makeMockPlayer(GameType.SURVIVAL);
        var local = mirror(client, belt.copy(), server.containerId, server.getStateId());
        h.assertTrue(local.stillValid(client) && local.count(0) == 37 && local.getSlot(0).isActive()
            && local.getSlot(TARGET).mayPickup(client), "Inactive fixture");
        player.sent.clear();

        // Deliver both inputs without giving the client either reply.
        var first = click(client, local, 0);
        var second = click(client, local, TARGET);
        var iron = new ItemStack(Items.IRON_INGOT, 37);
        h.assertTrue(ItemStack.matches(first.getCarriedItem(), iron) && first.getChangedSlots().isEmpty()
            && local.count(0) == 37, "The first click should predict the cursor without editing the supply");
        h.assertTrue(ItemStack.matches(second.getCarriedItem(), emeralds()) && second.getChangedSlots().size() == 1
            && ItemStack.matches(second.getChangedSlots().get(TARGET), iron), "Did not predict the actual swap");
        player.connection.handleContainerClick(first);
        h.assertTrue(ItemStack.matches(server.getCarried(), iron) && server.count(0) == 0
            && ItemStack.matches(server.getSlot(TARGET).getItem(), emeralds()), "Server failed to withdraw once");
        player.connection.handleContainerClick(second);
        h.assertTrue(ItemStack.matches(server.getCarried(), emeralds()) && server.count(0) == 0
            && ItemStack.matches(server.getSlot(TARGET).getItem(), iron), "Server failed to swap immediately");

        // Apply the authoritative player-slot and carried replies in order, including stale-state recovery.
        boolean replayedFull = false;
        for (var packet : player.sent) {
            if (packet instanceof ClientboundContainerSetSlotPacket update) {
                if (update.getContainerId() == ClientboundContainerSetSlotPacket.CARRIED_ITEM)
                    local.setCarried(update.getItem().copy());
                else if (update.getContainerId() == local.containerId && update.getSlot() == TARGET)
                    local.setItem(TARGET, update.getStateId(), update.getItem().copy());
            } else if (packet instanceof ClientboundContainerSetContentPacket full && full.getContainerId() == local.containerId) {
                replayedFull = true;
                local.setItem(TARGET, full.getStateId(), full.getItems().get(TARGET).copy());
                local.setCarried(full.getCarriedItem().copy());
            } else continue;
            h.assertTrue(ItemStack.matches(local.getCarried(), emeralds()) && ItemStack.matches(local.getSlot(TARGET).getItem(), iron),
                "A reply reversed the predicted swap");
        }
        h.assertTrue(replayedFull, "Emptying the supply should have made the second packet's state stale");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void beltSwapPredictionCannotBypassThePageGuard(GameTestHelper h) {
        var player = new BeltCursorTransitionGameTests.Viewer(h);
        var belt = BeltCursorTransitionGameTests.stockedBelt(player);
        player.openMenu(new SimpleMenuProvider((id, inv, p) ->
            new BeltMenu(id, inv, BeltContent.identify(belt), null, null), Component.literal("Work Belt")));
        var server = (BeltMenu) player.containerMenu;
        var original = belt.get(DataComponents.CUSTOM_DATA);
        var client = h.makeMockPlayer(GameType.SURVIVAL);
        var local = mirror(client, belt.copy(), server.containerId, server.getStateId());
        player.sent.clear();
        local.notePageRequest(1);
        player.connection.handleContainerButtonClick(new ServerboundContainerButtonClickPacket(server.containerId, 1));
        h.assertTrue(click(client, local, 0).getCarriedItem().isEmpty(), "Predicted the old page while waiting for Next");
        h.assertTrue(server.pageIndex() == 1 && server.count(0) == 3, "Wrong page fixture");
        for (var packet : player.sent) {
            if (packet instanceof ClientboundContainerSetSlotPacket update && update.getContainerId() == local.containerId
                    && update.getSlot() == 0) local.setItem(0, update.getStateId(), update.getItem().copy());
            if (packet instanceof ClientboundContainerSetDataPacket data && data.getContainerId() == local.containerId)
                local.setData(data.getId(), data.getValue());
        }
        h.assertTrue(local.pageIndex() == 1 && local.count(0) == 3 && local.getSlot(0).getItem().is(Items.DIAMOND),
            "Did not deliver the second page");
        h.assertTrue(click(client, local, 0).getCarriedItem().isEmpty(), "Predicted an unrendered page");
        player.sent.clear();
        // Even a client claiming the NEW state and stack before confirmation has no authority to take it.
        InventorySyncGameTests.click(player, server, server.getStateId(), 0, new ItemStack(Items.DIAMOND, 3));
        h.assertTrue(server.getCarried().isEmpty() && belt.get(DataComponents.CUSTOM_DATA) == original
            && player.sent.stream().anyMatch(p -> p instanceof ClientboundContainerSetSlotPacket update
                && update.getContainerId() == ClientboundContainerSetSlotPacket.CARRIED_ITEM && update.getItem().isEmpty()),
            "An unconfirmed pickup changed stock or left a predicted cursor uncorrected");
        local.confirmRenderedPage(action -> player.connection.handleContainerButtonClick(
            new ServerboundContainerButtonClickPacket(server.containerId, action)));
        var fresh = click(client, local, 0);
        player.connection.handleContainerClick(fresh);
        h.assertTrue(ItemStack.matches(fresh.getCarriedItem(), new ItemStack(Items.DIAMOND, 3))
            && ItemStack.matches(server.getCarried(), fresh.getCarriedItem()) && server.count(0) == 0,
            "First confirmed pickup did not predict and withdraw exactly three diamonds");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void beltSwapPredictionDoesNotStickAfterRefusedOrRapidTurns(GameTestHelper h) {
        var client = h.makeMockPlayer(GameType.SURVIVAL);
        var belt = BeltCursorTransitionGameTests.stockedBelt(new BeltCursorTransitionGameTests.Viewer(h));
        var local = mirror(client, belt, 2, 1);
        var iron = new ItemStack(Items.IRON_INGOT, 37);
        local.notePageRequest(0); // Already at the first page.
        local.notePageRequest(BeltMenu.SELECT_PAGE + 2); // Only two pages.
        h.assertTrue(ItemStack.matches(click(client, local, 0).getCarriedItem(), iron), "Invalid request disabled prediction");
        local.setCarried(ItemStack.EMPTY);
        local.notePageRequest(1);
        local.setCarried(iron.copy()); // An earlier pickup arrived. The server refused to turn.
        local.confirmRenderedPage(action -> h.fail("Confirmed a refused turn"));
        local.setCarried(ItemStack.EMPTY);
        h.assertTrue(ItemStack.matches(click(client, local, 0).getCarriedItem(), iron), "Refused turn disabled prediction");

        local.setCarried(ItemStack.EMPTY);
        local.notePageRequest(1);
        local.notePageRequest(BeltMenu.SELECT_PAGE);
        local.confirmRenderedPage(action -> h.fail("Confirmed the old revision twice"));
        h.assertTrue(click(client, local, 0).getCarriedItem().isEmpty(), "Predicted before a round trip arrived");
        // Deliver a real server's two page data updates separately, allowing a render between them.
        var viewer = new BeltCursorTransitionGameTests.Viewer(h);
        var stock = BeltCursorTransitionGameTests.stockedBelt(viewer);
        viewer.openMenu(new SimpleMenuProvider((id, inv, p) ->
            new BeltMenu(id, inv, BeltContent.identify(stock), null, null), Component.literal("Work Belt")));
        var server = (BeltMenu) viewer.containerMenu;
        for (int button : new int[] {1, BeltMenu.SELECT_PAGE}) {
            viewer.sent.clear();
            viewer.connection.handleContainerButtonClick(new ServerboundContainerButtonClickPacket(server.containerId, button));
            for (var packet : viewer.sent)
                if (packet instanceof ClientboundContainerSetDataPacket data && data.getContainerId() == server.containerId)
                    local.setData(data.getId(), data.getValue());
            local.confirmRenderedPage(action -> viewer.connection.handleContainerButtonClick(
                new ServerboundContainerButtonClickPacket(server.containerId, action)));
            if (button == 1) h.assertTrue(click(client, local, 0).getCarriedItem().isEmpty(),
                "Predicted on an intermediate page while another turn was outstanding");
        }
        h.assertTrue(ItemStack.matches(click(client, local, 0).getCarriedItem(), iron), "Did not resume on the final page");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void beltSwapPredictionUsesTheDisplayedKeyAndStackLimit(GameTestHelper h) {
        var client = h.makeMockPlayer(GameType.SURVIVAL);
        var stock = BeltCursorTransitionGameTests.stockedBelt(new BeltCursorTransitionGameTests.Viewer(h));
        var local = mirror(client, stock, 3, 1);
        var key = new ItemStack(Items.ENDER_PEARL);
        key.set(DataComponents.CUSTOM_NAME, Component.literal("Pocket supply"));
        local.setItem(0, 1, key.copy());
        local.setData(6, 230); // First supply count, low half.
        local.clicked(0, 0, ClickType.QUICK_MOVE, client);
        local.clicked(0, 1, ClickType.PICKUP, client);
        local.clicked(1, 0, ClickType.PICKUP, client);
        h.assertTrue(local.getCarried().isEmpty(), "Predicted a shortcut, right-click or empty supply");
        local.coverSupplies(true);
        click(client, local, 0);
        h.assertTrue(local.getCarried().isEmpty(), "Predicted a covered supply");
        local.coverSupplies(false);
        click(client, local, 0);
        h.assertTrue(ItemStack.matches(local.getCarried(), key.copyWithCount(16)) && local.count(0) == 230
            && ItemStack.matches(local.getSlot(0).getItem(), key), "Wrong withdrawal limit, key or displayed count");
        h.assertFalse(local.canTakeItemForPickAll(ItemStack.EMPTY, local.getSlot(0)), "Double-click swallowed the return");
        local.setCarried(ItemStack.EMPTY);
        click(client, local, TARGET);
        h.assertTrue(ItemStack.matches(local.getCarried(), emeralds()) && !local.getSlot(TARGET).hasItem(),
            "Ordinary inventory pickup stopped predicting");
        h.succeed();
    }
}
