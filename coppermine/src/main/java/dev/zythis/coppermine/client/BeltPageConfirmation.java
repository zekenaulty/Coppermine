package dev.zythis.coppermine.client;

import dev.zythis.coppermine.BeltMenu;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ContainerScreenEvent;

/** A supply click queued before this page was drawn must reach the server before its confirmation (#250). */
@EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT)
public final class BeltPageConfirmation {
    private BeltPageConfirmation() {}

    @SubscribeEvent static void afterSlots(ContainerScreenEvent.Render.Foreground event) {
        var screen = event.getContainerScreen();
        if (!(screen.getMenu() instanceof BeltMenu menu)) return;
        var mc = Minecraft.getInstance();
        if (mc.screen != screen || mc.gameMode == null || mc.player == null || mc.player.containerMenu != menu) return;
        menu.confirmRenderedPage(action -> mc.gameMode.handleInventoryButtonClick(menu.containerId, action));
    }
}
