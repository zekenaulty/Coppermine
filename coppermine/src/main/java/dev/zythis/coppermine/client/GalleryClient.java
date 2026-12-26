package dev.zythis.coppermine.client;

import dev.zythis.coppermine.FoldGallery;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

@EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT)
final class GalleryClient {
    private GalleryClient() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void opening(ScreenEvent.Opening event) {
        var player = Minecraft.getInstance().player;
        if (player != null && FoldGallery.inside(player) && event.getNewScreen() instanceof AbstractContainerScreen<?>)
            event.setCanceled(true);
    }
}
