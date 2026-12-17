package dev.mycraft.copperline.client;

import dev.mycraft.copperline.ConduitContent;
import dev.mycraft.copperline.LightingContent;
import dev.mycraft.copperline.SolarThermalContent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = "mycraft", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class ConduitClient {
    private ConduitClient() {}

    @SubscribeEvent
    public static void models(ModelEvent.RegisterAdditional event) {
        event.register(ConduitCogRenderer.MODEL);
        event.register(ConduitCogRenderer.AXLE_PLATE);
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(LightingContent.WIRE_ENTITY.get(), context -> new WireCoverRenderer());
        event.registerBlockEntityRenderer(LightingContent.SWITCH_ENTITY.get(), context -> new ChannelSwitchRenderer());
        event.registerBlockEntityRenderer(SolarThermalContent.COG_ENTITY.get(), RemoteCogRenderer::new);
        event.registerBlockEntityRenderer(SolarThermalContent.CONDUIT_ENTITY.get(), context -> new ConduitCogRenderer());
    }

    @SubscribeEvent
    public static void screens(RegisterMenuScreensEvent e) {
        e.register(ConduitContent.MENU.get(), ConduitScreen::new);
    }
}
