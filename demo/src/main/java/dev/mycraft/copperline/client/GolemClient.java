package dev.mycraft.copperline.client;

import dev.mycraft.copperline.GolemContent;
import dev.mycraft.copperline.ProcessGolemContent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = "mycraft", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class GolemClient {
    private GolemClient() {}

    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(GolemContent.ASSEMBLY_GOLEM_MENU.get(), AssemblyGolemScreen::new);
        event.register(ProcessGolemContent.MENU.get(), ProcessGolemScreen::new);
        event.register(dev.mycraft.copperline.ArtisanGolemContent.MENU.get(), ArtisanGolemScreen::new);
    }

    @SubscribeEvent
    public static void registerLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(AssemblyGolemRenderer.LAYER, AssemblyGolemRenderer::createBodyLayer);
        event.registerLayerDefinition(BenchGolemRenderer.LAYER, BenchGolemRenderer::createBodyLayer);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(GolemContent.ASSEMBLY_GOLEM_ENTITY.get(), c->new BenchGolemRenderer<>(c));
        event.registerBlockEntityRenderer(ProcessGolemContent.ENTITY.get(), c->new BenchGolemRenderer<>(c));
        event.registerBlockEntityRenderer(dev.mycraft.copperline.ArtisanGolemContent.ENTITY.get(), c->new BenchGolemRenderer<>(c));
    }
}
