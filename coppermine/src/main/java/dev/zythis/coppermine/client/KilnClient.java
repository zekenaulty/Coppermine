package dev.zythis.coppermine.client;

import dev.zythis.coppermine.IntegrationContent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid="coppermine",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class KilnClient {
    @SubscribeEvent public static void register(RegisterMenuScreensEvent e){e.register(IntegrationContent.KILN_MENU.get(),KilnScreen::new);}
}
