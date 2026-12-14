package dev.mycraft.copperline.client;

import dev.mycraft.copperline.BeltContent;
import dev.mycraft.copperline.OpenBeltPayload;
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
@EventBusSubscriber(modid = "mycraft", value = Dist.CLIENT)
public final class BeltInventoryKey {
    private static boolean bypass;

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

    /** Leave a station for the worn belt. The server sees the close before the request. */
    static void openWornBelt() {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.getConnection() == null) return;
        mc.player.closeContainer();
        PacketDistributor.sendToServer(OpenBeltPayload.INSTANCE);
    }

    /** Leave the belt or a station for the plain player inventory. */
    static void openPlayerInventory() {
        var mc = Minecraft.getInstance();
        if (mc.player == null) return;
        var inventory = new InventoryScreen(mc.player);
        if (mc.screen instanceof ProjectTableScreen table && !ProjectTableInventoryClient.prepare(table, inventory)) return;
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
