package dev.zythis.coppermine.client;

import dev.zythis.coppermine.ProjectTableContent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class ProjectTableClient {
    private ProjectTableClient() {}

    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(ProjectTableContent.RESERVE_MENU.get(), DrawerReserveScreen::new);
        event.register(ProjectTableContent.COMPONENTS_MENU.get(), StationComponentsScreen::new);
        event.register(ProjectTableContent.FLUIDS_MENU.get(), StationFluidsScreen::new);
        event.register(ProjectTableContent.CHANNELS_MENU.get(), StationChannelsScreen::new);
        event.register(ProjectTableContent.MENU.get(), ProjectTableScreen::new);
    }
}
