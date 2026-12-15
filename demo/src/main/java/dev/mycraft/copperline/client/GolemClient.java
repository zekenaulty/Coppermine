package dev.mycraft.copperline.client;

import dev.mycraft.copperline.GolemContent;
import dev.mycraft.copperline.ProcessGolemContent;
import dev.mycraft.copperline.ArtisanGolemContent;
import dev.mycraft.copperline.GardenContent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ItemLike;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

@EventBusSubscriber(modid = "mycraft", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class GolemClient {
    private GolemClient() {}

    @SubscribeEvent
    public static void itemModels(ModelEvent.RegisterGeometryLoaders event) {
        event.register(ResourceLocation.fromNamespaceAndPath("mycraft", "bench_golem"), BenchGolemItemModel.LOADER);
    }

    @SubscribeEvent
    public static void itemColors(RegisterColorHandlersEvent.Item event) {
        paint(event, GolemContent.ASSEMBLY_GOLEM_ITEM.get(), BenchGolemRenderer.Role.ASSEMBLY);
        paint(event, ProcessGolemContent.MIXER_ITEM.get(), BenchGolemRenderer.Role.MIXER);
        paint(event, ProcessGolemContent.PRESS_ITEM.get(), BenchGolemRenderer.Role.PRESS);
        paint(event, ArtisanGolemContent.ITEM.get(), BenchGolemRenderer.Role.ARTISAN);
        paint(event, GardenContent.GARDENER_ITEM.get(), BenchGolemRenderer.Role.GARDENER);
    }

    private static void paint(RegisterColorHandlersEvent.Item event, ItemLike item, BenchGolemRenderer.Role role) {
        event.register((stack, tint) -> role.finish(stack.get(DataComponents.BASE_COLOR)), item);
    }

    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(dev.mycraft.copperline.CompanionContent.MENU.get(),CompanionScreen::new);
        event.register(dev.mycraft.copperline.MobileGolemContent.MENU.get(),GolemMobilityScreen::new);
        event.register(GolemContent.ASSEMBLY_GOLEM_MENU.get(), AssemblyGolemScreen::new);
        event.register(GolemContent.PRODUCTION_MENU.get(), WorkerProductionScreen::new);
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
        event.registerEntityRenderer(dev.mycraft.copperline.MobileGolemContent.TYPE.get(),MobileGolemRenderer::new);
        event.registerEntityRenderer(dev.mycraft.copperline.CompanionContent.TYPE.get(),MobileGolemRenderer::new);
        event.registerBlockEntityRenderer(GolemContent.ASSEMBLY_GOLEM_ENTITY.get(), c->new BenchGolemRenderer<>(c));
        event.registerBlockEntityRenderer(ProcessGolemContent.ENTITY.get(), c->new BenchGolemRenderer<>(c));
        event.registerBlockEntityRenderer(dev.mycraft.copperline.ArtisanGolemContent.ENTITY.get(), c->new BenchGolemRenderer<>(c));
    }
}
