package dev.zythis.coppermine.client;

import dev.zythis.coppermine.MetallurgyContent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/** The missing metal sheets share the native Create plate outline with their material colors. */
@EventBusSubscriber(modid="coppermine",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class MetallurgyClient {
    private MetallurgyClient(){}
    @SubscribeEvent public static void colors(RegisterColorHandlersEvent.Item event){
        event.register((stack,layer)->layer==0&&stack.getItem() instanceof MetallurgyContent.SheetItem sheet
            ?0xff000000|sheet.color():-1,
            MetallurgyContent.TIN_SHEET.get(),MetallurgyContent.ZINC_SHEET.get(),MetallurgyContent.ROSE_GOLD_SHEET.get(),
            MetallurgyContent.STEEL_SHEET.get(),MetallurgyContent.NETHERITE_SHEET.get());
    }
}
