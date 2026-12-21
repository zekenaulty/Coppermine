package dev.zythis.coppermine.client;

import com.simibubi.create.content.kinetics.base.ShaftVisual;
import dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer;
import dev.zythis.coppermine.WaterMillContent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid="coppermine",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class WaterMillClient {
    @SubscribeEvent public static void menus(RegisterMenuScreensEvent event){
        event.register(WaterMillContent.MENU.get(),CompactWaterMillScreen::new);
    }
    @SubscribeEvent public static void setup(FMLClientSetupEvent event){
        event.enqueueWork(()->SimpleBlockEntityVisualizer.builder(WaterMillContent.ENTITY.get())
            .factory(ShaftVisual::new).skipVanillaRender(be->false).apply());
    }
    @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers event){
        event.registerBlockEntityRenderer(WaterMillContent.ENTITY.get(),MachineDetailClient.MillRenderer::new);
    }
}
