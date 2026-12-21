package dev.zythis.coppermine.client;

import dev.zythis.coppermine.PrecisionContent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/** Oxidized green trim on the existing mesh, preserving Create's exact fitting geometry. */
@EventBusSubscriber(modid="coppermine",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class PrecisionColors {
    @SubscribeEvent public static void blocks(RegisterColorHandlersEvent.Block e){e.register((s,l,p,i)->i==0?0xff70d8c4:0xffffffff,PrecisionContent.FUNNEL.get(),PrecisionContent.CHUTE.get());}
    @SubscribeEvent public static void items(RegisterColorHandlersEvent.Item e){e.register((s,i)->i==0?0xff70d8c4:0xffffffff,PrecisionContent.FUNNEL.get().asItem(),PrecisionContent.CHUTE.get().asItem());}
}
