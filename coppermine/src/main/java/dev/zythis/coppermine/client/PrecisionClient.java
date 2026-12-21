package dev.zythis.coppermine.client;
import dev.zythis.coppermine.PrecisionContent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
@EventBusSubscriber(modid="coppermine",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class PrecisionClient{
    @SubscribeEvent public static void screens(RegisterMenuScreensEvent e){e.register(PrecisionContent.MENU.get(),PrecisionScreen::new);}
}
