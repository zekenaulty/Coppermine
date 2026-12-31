package dev.zythis.coppermine.client;

import dev.zythis.coppermine.CommissionSession;
import dev.zythis.coppermine.VillageBoardContent;
import dev.zythis.coppermine.VillageBoardMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class VillageBoardScreen extends AbstractContainerScreen<VillageBoardMenu> {
    private final CommissionPanel notices;

    public VillageBoardScreen(VillageBoardMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        notices = new CommissionPanel(CommissionSession.of(menu), menu.containerId, title, false);
        imageWidth = CommissionPanel.WIDTH;
        imageHeight = CommissionPanel.HEIGHT;
    }

    @SubscribeEvent public static void screens(RegisterMenuScreensEvent event) {
        event.register(VillageBoardContent.MENU.get(), VillageBoardScreen::new);
    }

    @Override protected void init() {
        super.init();
        notices.init(leftPos, topPos, this::addRenderableWidget);
        addRenderableWidget(StationUi.button(Component.literal("Buildings"), button -> BuildingScreen.directory(menu.containerId))
            .bounds(leftPos + 245, topPos + 31, 63, 14).build());
    }

    @Override protected void containerTick() { notices.sync(); }
    @Override protected void renderLabels(GuiGraphics g, int x, int y) {}

    @Override protected void renderBg(GuiGraphics g, float delta, int x, int y) {
        notices.draw(g, x, y);
    }

    @Override public void render(GuiGraphics g, int x, int y, float delta) {
        super.render(g, x, y, delta);
        notices.tooltips(g, x, y);
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        return notices.mouseClicked(x, y, button) || super.mouseClicked(x, y, button);
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        return notices.mouseScrolled(x, y, dx, dy) || super.mouseScrolled(x, y, dx, dy);
    }
}
