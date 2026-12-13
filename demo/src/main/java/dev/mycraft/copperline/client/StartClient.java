package dev.mycraft.copperline.client;

import dev.mycraft.copperline.StartContent;
import net.minecraft.client.renderer.BiomeColors;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/** The Spring's pool takes the local water color, like real water. */
@EventBusSubscriber(modid="mycraft",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class StartClient {
    private static final int WATER=0x3F76E4;
    private StartClient(){}
    @SubscribeEvent public static void setup(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            var angle = net.minecraft.resources.ResourceLocation.withDefaultNamespace("angle");
            var vanilla = net.minecraft.client.renderer.item.ItemProperties.getProperty(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COMPASS), angle);
            net.minecraft.client.renderer.item.ItemProperties.register(dev.mycraft.copperline.ExpeditionContent.COMPASS.get(), angle, vanilla);
        });
    }
    @SubscribeEvent public static void blocks(RegisterColorHandlersEvent.Block e){
        e.register((state,level,pos,tint)->tint!=0?-1:level!=null&&pos!=null?BiomeColors.getAverageWaterColor(level,pos):WATER,StartContent.SPRING.get());
    }
    @SubscribeEvent public static void items(RegisterColorHandlersEvent.Item e){
        e.register((stack,tint)->tint==0?0xFF000000|WATER:-1,StartContent.SPRING_ITEM.get());
    }
}
