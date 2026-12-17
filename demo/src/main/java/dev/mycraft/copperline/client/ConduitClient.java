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

    /** Both conduit blocks draw their Cover Tool cover in place of themselves. */
    @SubscribeEvent
    public static void facades(ModelEvent.ModifyBakingResult event) {
        var wrapped = new java.util.IdentityHashMap<net.minecraft.client.resources.model.BakedModel, net.minecraft.client.resources.model.BakedModel>();
        for (var block : java.util.List.of(SolarThermalContent.CONDUIT.get(), SolarThermalContent.REMOTE.get()))
            for (var state : block.getStateDefinition().getPossibleStates()) {
                var key = net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(state);
                var model = event.getModels().get(key);
                if (model != null) event.getModels().put(key, wrapped.computeIfAbsent(model, ConduitFacadeModel::new));
            }
    }

    /** Grass, leaves-coloured and other tinted covers keep their tint. Conduits themselves have no tinted faces. */
    @SubscribeEvent
    public static void colors(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tint) -> {
            var facade = level == null || pos == null ? null : dev.mycraft.copperline.ConduitFacade.at(level, pos);
            return facade == null ? -1 : event.getBlockColors().getColor(facade, level, pos, tint);
        }, SolarThermalContent.CONDUIT.get(), SolarThermalContent.REMOTE.get());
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
