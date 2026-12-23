package dev.zythis.coppermine.client;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** Ctrl+F in a chest or barrel opens its own Find, not JEI's search box, which is bound to the same keys (#392). */
@EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT)
public final class TieredStorageFindInput {
    private TieredStorageFindInput() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void key(ScreenEvent.KeyPressed.Pre e) {
        if (e.getScreen() instanceof TieredStorageScreen storage && storage.focusFind(e.getKeyCode())) e.setCanceled(true);
    }
}
