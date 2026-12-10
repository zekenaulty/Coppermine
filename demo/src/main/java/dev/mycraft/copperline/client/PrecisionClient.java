package dev.mycraft.copperline.client;
import dev.mycraft.copperline.PrecisionContent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
@EventBusSubscriber(modid="mycraft",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class PrecisionClient{
    @SubscribeEvent public static void screens(RegisterMenuScreensEvent e){e.register(PrecisionContent.MENU.get(),PrecisionScreen::new);}
}
