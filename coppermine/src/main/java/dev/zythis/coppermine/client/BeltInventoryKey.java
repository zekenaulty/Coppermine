package dev.zythis.coppermine.client;

import dev.zythis.coppermine.BeltContent;
import dev.zythis.coppermine.OpenBeltPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * With a Work Belt worn, the inventory key opens the belt instead of the player inventory: its workbench when a
 * Project Table is fitted, otherwise its supplies. Creative mode keeps its item tabs. The belt screens offer an
 * Inventory button for armor, curios and the 2×2 grid.
 */
@EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT)
public final class BeltInventoryKey {
    private static boolean bypass;
    private static int closedStationMenu = -1;

    private BeltInventoryKey() {}

    @SubscribeEvent
    public static void opening(ScreenEvent.Opening event) {
        var mc = Minecraft.getInstance();
        if (bypass || !(event.getNewScreen() instanceof InventoryScreen) || event.getCurrentScreen() != null
                || mc.player == null || mc.gameMode == null || mc.gameMode.hasInfiniteItems()
                || mc.getConnection() == null || BeltContent.worn(mc.player).isEmpty()) return;
        event.setCanceled(true);
        PacketDistributor.sendToServer(OpenBeltPayload.INSTANCE);
    }

    static boolean wearingBelt() {
        var mc = Minecraft.getInstance();
        return mc.player != null && !BeltContent.worn(mc.player).isEmpty();
    }

    /** The server validates the current menu, then replaces it with the worn belt. */
    static void openWornBelt() {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.getConnection() == null) return;
        PacketDistributor.sendToServer(OpenBeltPayload.INSTANCE);
    }

    static void stationClosed(int menuId) { closedStationMenu = menuId; }

    /** The server already closed and synchronized this menu. Do not send a second close or return its cursor. */
    public static void openAfterBeltRemoval(int sourceMenuId) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.getConnection() == null || closedStationMenu != sourceMenuId
                || mc.player.containerMenu != mc.player.inventoryMenu
                || !mc.player.inventoryMenu.getCarried().is(BeltContent.BELT.get())
                || mc.screen != null && !(mc.screen instanceof InventoryScreen)) return;
        closedStationMenu = -1;
        bypass = true;
        ProjectTableInventoryClient.beginServerInventoryHop();
        try {
            mc.setScreen(new InventoryScreen(mc.player));
        } finally {
            bypass = false;
            ProjectTableInventoryClient.completedInventoryHop();
        }
    }

    @SubscribeEvent
    public static void logout(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
        bypass = false;
        closedStationMenu = -1;
    }

    /** Leave the belt or a station for the plain player inventory. */
    static void openPlayerInventory() {
        var mc = Minecraft.getInstance();
        if (mc.player == null) return;
        var inventory = new InventoryScreen(mc.player);
        if (!ProjectTableInventoryClient.prepare(mc.screen)) return;
        bypass = true;
        try {
            mc.player.closeContainer();
            mc.setScreen(inventory);
        } finally {
            bypass = false;
            ProjectTableInventoryClient.completedInventoryHop();
        }
    }
}
