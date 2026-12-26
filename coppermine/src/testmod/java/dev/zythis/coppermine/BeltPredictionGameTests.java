package dev.zythis.coppermine;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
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
    public static void beltSwapPredictionKeepsOccupiedSlotUntilPickupReply(GameTestHelper h) {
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
        player.connection.handleContainerClick(first);
        var iron = new ItemStack(Items.IRON_INGOT, 37);
        h.assertTrue(ItemStack.matches(server.getCarried(), iron) && server.count(0) == 0
            && ItemStack.matches(server.getSlot(TARGET).getItem(), emeralds()), "Server failed to withdraw once");
        player.connection.handleContainerClick(second);
        h.assertTrue(ItemStack.matches(server.getCarried(), emeralds()) && server.count(0) == 0
            && ItemStack.matches(server.getSlot(TARGET).getItem(), iron), "Server failed to swap immediately");

        boolean blank = !local.getSlot(TARGET).hasItem();
        for (var packet : player.sent) {
            if (packet instanceof ClientboundContainerSetSlotPacket update) {
                if (update.getContainerId() == ClientboundContainerSetSlotPacket.CARRIED_ITEM)
                    local.setCarried(update.getItem().copy());
                else if (update.getContainerId() == local.containerId && update.getSlot() == TARGET)
                    local.setItem(TARGET, update.getStateId(), update.getItem().copy());
            } else if (packet instanceof ClientboundContainerSetContentPacket full && full.getContainerId() == local.containerId) {
                local.setItem(TARGET, full.getStateId(), full.getItems().get(TARGET).copy());
                local.setCarried(full.getCarriedItem().copy());
            }
            blank |= !local.getSlot(TARGET).hasItem();
        }
        h.assertTrue(ItemStack.matches(local.getCarried(), emeralds())
            && ItemStack.matches(local.getSlot(TARGET).getItem(), iron), "Replies did not reconcile the swap");
        h.assertFalse(blank, "Predicted an empty player slot while the supply pickup was still in flight");
        h.succeed();
    }
}
