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

    /** A Survival viewer on the real packet handler and a separate non-ServerPlayer local menu. */
    private static final class Pair {
        final BeltCursorTransitionGameTests.Viewer player;
        final ItemStack belt;
        final Player client;
        final BeltMenu server, local;

        Pair(GameTestHelper h) {
            player = new BeltCursorTransitionGameTests.Viewer(h);
            belt = BeltCursorTransitionGameTests.stockedBelt(player);
            player.getInventory().setItem(10, emeralds());
            player.openMenu(new SimpleMenuProvider((id, inv, p) ->
                new BeltMenu(id, inv, BeltContent.identify(belt), null, null), Component.literal("Work Belt")));
            server = (BeltMenu) player.containerMenu;
            client = h.makeMockPlayer(GameType.SURVIVAL);
            var copy = belt.copy();
            client.setItemInHand(InteractionHand.OFF_HAND, copy);
            local = new BeltMenu(server.containerId, client.getInventory(), BeltContent.identify(copy), InteractionHand.OFF_HAND, null);
            client.containerMenu = local;
            local.broadcastChanges();
            local.setItem(TARGET, server.getStateId(), emeralds());
            player.sent.clear();
        }

        void button(int action) {
            player.connection.handleContainerButtonClick(new ServerboundContainerButtonClickPacket(server.containerId, action));
        }

        void deliverPage() {
            for (var packet : player.sent) {
                if (packet instanceof ClientboundContainerSetSlotPacket update && update.getContainerId() == local.containerId
                        && update.getSlot() == 0) local.setItem(0, update.getStateId(), update.getItem().copy());
                if (packet instanceof ClientboundContainerSetDataPacket data && data.getContainerId() == local.containerId)
                    local.setData(data.getId(), data.getValue());
            }
            player.sent.clear();
        }

        void leftClick(int slot) {
            local.clicked(slot, 0, ClickType.PICKUP, client);
        }

        /** As in MultiPlayerGameMode, run local prediction and send its changed slots and carried stack. */
        ServerboundContainerClickPacket click(int slot) {
            var before = local.getItems().stream().map(ItemStack::copy).toList();
            leftClick(slot);
            var changes = new Int2ObjectOpenHashMap<ItemStack>();
            for (int i = 0; i < before.size(); i++) {
                var after = local.getSlot(i).getItem();
                if (!ItemStack.matches(before.get(i), after)) changes.put(i, after.copy());
            }
            return new ServerboundContainerClickPacket(local.containerId, local.getStateId(), slot, 0,
                ClickType.PICKUP, local.getCarried().copy(), changes);
        }
    }

    @GameTest(template = "test_room")
    public static void beltSwapPredictionKeepsOccupiedSlotThroughBothReplies(GameTestHelper h) {
        var pair = new Pair(h);
        var player = pair.player;
        var server = pair.server;
        var local = pair.local;
        h.assertTrue(local.stillValid(pair.client) && local.count(0) == 37 && local.getSlot(0).isActive()
            && local.getSlot(TARGET).mayPickup(pair.client), "Inactive fixture");

        // Deliver both inputs without giving the client either reply.
        var first = pair.click(0);
        var second = pair.click(TARGET);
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
        var pair = new Pair(h);
        var player = pair.player;
        var server = pair.server;
        var local = pair.local;
        var original = pair.belt.get(DataComponents.CUSTOM_DATA);
        local.notePageRequest(1);
        pair.button(1);
        pair.leftClick(0);
        h.assertTrue(local.getCarried().isEmpty(), "Predicted the old page while waiting for Next");
        h.assertTrue(server.pageIndex() == 1 && server.count(0) == 3, "Wrong page fixture");
        pair.deliverPage();
        h.assertTrue(local.pageIndex() == 1 && local.count(0) == 3 && local.getSlot(0).getItem().is(Items.DIAMOND),
            "Did not deliver the second page");
        pair.leftClick(0);
        h.assertTrue(local.getCarried().isEmpty(), "Predicted an unrendered page");
        // Even a client claiming the NEW state and stack before confirmation has no authority to take it.
        InventorySyncGameTests.click(player, server, server.getStateId(), 0, new ItemStack(Items.DIAMOND, 3));
        h.assertTrue(server.getCarried().isEmpty() && pair.belt.get(DataComponents.CUSTOM_DATA) == original
            && player.sent.stream().anyMatch(p -> p instanceof ClientboundContainerSetSlotPacket update
                && update.getContainerId() == ClientboundContainerSetSlotPacket.CARRIED_ITEM && update.getItem().isEmpty()),
            "An unconfirmed pickup changed stock or left a predicted cursor uncorrected");
        local.confirmRenderedPage(pair::button);
        var fresh = pair.click(0);
        player.connection.handleContainerClick(fresh);
        h.assertTrue(ItemStack.matches(fresh.getCarriedItem(), new ItemStack(Items.DIAMOND, 3))
            && ItemStack.matches(server.getCarried(), fresh.getCarriedItem()) && server.count(0) == 0,
            "First confirmed pickup did not predict and withdraw exactly three diamonds");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void beltSwapPredictionWaitsForTheLastVisitToTheSamePage(GameTestHelper h) {
        var pair = new Pair(h);
        var local = pair.local;
        int[] turns = {BeltMenu.SELECT_PAGE + 1, BeltMenu.SELECT_PAGE, BeltMenu.SELECT_PAGE + 1};
        for (int button : turns) local.notePageRequest(button);
        for (int i = 0; i < turns.length; i++) {
            pair.button(turns[i]);
            pair.deliverPage();
            boolean diamond = i != 1;
            h.assertTrue(local.pageIndex() == (diamond ? 1 : 0) && local.count(0) == (diamond ? 3 : 37)
                && local.getSlot(0).getItem().is(diamond ? Items.DIAMOND : Items.IRON_INGOT), "Wrong page delivered");
            local.confirmRenderedPage(pair::button);
            pair.leftClick(0);
            if (i < 2) h.assertTrue(local.getCarried().isEmpty(), "Predicted a pickup on an intermediate visit");
        }
        h.assertTrue(ItemStack.matches(local.getCarried(), new ItemStack(Items.DIAMOND, 3)), "Did not resume on the final page");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void beltSwapPredictionKeepsPendingTurnsDuringLocalMoves(GameTestHelper h) {
        var pair = new Pair(h);
        var local = pair.local;
        local.notePageRequest(1);
        // A local move during the round trip does not mean the server refused a turn.
        pair.leftClick(TARGET);
        h.assertTrue(ItemStack.matches(local.getCarried(), emeralds()), "Did not lift the emeralds");
        local.confirmRenderedPage(action -> h.fail("Confirmed the unchanged page twice"));
        pair.leftClick(TARGET + 1);
        h.assertTrue(local.getCarried().isEmpty() && ItemStack.matches(local.getSlot(TARGET + 1).getItem(), emeralds()),
            "Did not move the emeralds to the empty slot");
        pair.leftClick(0);
        h.assertTrue(local.getCarried().isEmpty(), "Predicted before any of the turns arrived");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void beltSwapPredictionRecoversFromRefusalBetweenFrames(GameTestHelper h) {
        var pair = new Pair(h);
        var local = pair.local;
        var iron = new ItemStack(Items.IRON_INGOT, 37);
        local.notePageRequest(0); // Already at the first page.
        local.notePageRequest(BeltMenu.SELECT_PAGE + 2); // Only two pages.
        pair.leftClick(0);
        h.assertTrue(ItemStack.matches(local.getCarried(), iron), "Invalid request disabled prediction");
        local.setCarried(ItemStack.EMPTY);
        // A right pickup occupied the server cursor before Next. The cursor emptied again before render.
        local.notePageRequest(1);
        local.setCarried(iron.copyWithCount(19));
        local.setCarried(ItemStack.EMPTY);
        local.confirmRenderedPage(action -> h.fail("Confirmed a refused turn"));
        pair.leftClick(0);
        h.assertTrue(ItemStack.matches(local.getCarried(), iron), "Refusal between frames disabled prediction");
        local.setCarried(ItemStack.EMPTY);
        local.notePageRequest(1);
        local.initializeContents(local.getStateId(), local.getItems(), iron.copyWithCount(19));
        h.assertTrue(local.stillValid(pair.client), "Resync detached the mock belt");
        local.setCarried(ItemStack.EMPTY);
        pair.leftClick(0);
        h.assertTrue(ItemStack.matches(local.getCarried(), iron), "Full resync left prediction disabled");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void beltSwapPredictionUsesTheDisplayedKeyAndStackLimit(GameTestHelper h) {
        var pair = new Pair(h);
        var local = pair.local;
        var key = new ItemStack(Items.ENDER_PEARL);
        key.set(DataComponents.CUSTOM_NAME, Component.literal("Pocket supply"));
        local.setItem(0, 1, key.copy());
        local.setData(6, 230); // First supply count, low half.
        local.clicked(0, 0, ClickType.QUICK_MOVE, pair.client);
        local.clicked(0, 1, ClickType.PICKUP, pair.client);
        local.clicked(1, 0, ClickType.PICKUP, pair.client);
        h.assertTrue(local.getCarried().isEmpty(), "Predicted a shortcut, right-click or empty supply");
        local.coverSupplies(true);
        pair.leftClick(0);
        h.assertTrue(local.getCarried().isEmpty(), "Predicted a covered supply");
        local.coverSupplies(false);
        pair.leftClick(0);
        h.assertTrue(ItemStack.matches(local.getCarried(), key.copyWithCount(16)) && local.count(0) == 230
            && ItemStack.matches(local.getSlot(0).getItem(), key), "Wrong withdrawal limit, key or displayed count");
        h.assertFalse(local.canTakeItemForPickAll(ItemStack.EMPTY, local.getSlot(0)), "Double-click swallowed the return");
        local.setCarried(ItemStack.EMPTY);
        pair.leftClick(TARGET);
        h.assertTrue(ItemStack.matches(local.getCarried(), emeralds()) && !local.getSlot(TARGET).hasItem(),
            "Ordinary inventory pickup stopped predicting");
        h.succeed();
    }
}
