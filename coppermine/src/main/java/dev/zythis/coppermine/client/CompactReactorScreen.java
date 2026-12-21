package dev.zythis.coppermine.client;

import dev.zythis.coppermine.CompactReactorContent;
import dev.zythis.coppermine.CompactReactorEntity;
import dev.zythis.coppermine.CompactReactorMenu;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class CompactReactorScreen extends StationScreen<CompactReactorMenu> {
    @SubscribeEvent public static void screens(RegisterMenuScreensEvent event) {
        event.register(CompactReactorContent.MENU.get(), CompactReactorScreen::new);
    }

    private Button power, channels;
    private static final String[] INPUTS = { "fuel", "core", "spent", "bonus" };

    public CompactReactorScreen(CompactReactorMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageHeight = 200;
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("gui.coppermine.reactor." + key, args);
    }

    @Override protected void init() {
        super.init();
        power = addRenderableWidget(StationUi.button(Component.empty(), button -> {
            if (minecraft != null && minecraft.gameMode != null && menu.getCarried().isEmpty())
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, menu.enabled() ? 0 : 1);
        }).bounds(leftPos + 113, topPos + 5, 55, 15).tooltip(Tooltip.create(text("help"))).build());
        channels = addRenderableWidget(StationUi.button(text("channels"), button -> {
            if (minecraft != null && minecraft.gameMode != null && menu.getCarried().isEmpty())
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, CompactReactorMenu.CHANNELS);
        }).bounds(leftPos + 113, topPos + 103, 55, 13).tooltip(Tooltip.create(text("channels.help"))).build());
        syncPower();
    }

    private void syncPower() {
        channels.active = power.active = menu.getCarried().isEmpty();
        power.setMessage(text(menu.enabled() ? "stop" : "start"));
        StationUi.select(power, menu.enabled());
    }

    @Override protected void containerTick() {
        super.containerTick();
        syncPower();
    }

    @Override protected void renderBg(GuiGraphics g, float delta, int mouseX, int mouseY) {
        stationFrame(g, StationArt.ENGINE);
        for (var slot : menu.slots) StationUi.slot(g, leftPos + slot.x, topPos + slot.y);
        StationUi.panel(g, leftPos + 6, topPos + 55, 164, 49);
        int color = menu.status() == CompactReactorEntity.Status.HEATING ? StationUi.SUCCESS : StationUi.WARNING;
        StationUi.line(g, font, text(menu.status().name().toLowerCase(Locale.ROOT)),
                leftPos + 10, topPos + 59, 156, color);
        StationUi.line(g, font, text("output", String.format(Locale.ROOT, "%.2f", menu.outputKw()), menu.capacityKw()),
                leftPos + 10, topPos + 70, 156, StationUi.PANEL_TEXT);
        double output = Math.min(1.0, menu.outputKw() / Math.max(1, menu.capacityKw()));
        StationUi.progress(g, leftPos + 10, topPos + 80, 156, 3, output, StationUi.COPPER);
        if (output > 0) {
            int x = leftPos + 10 + (int)(net.minecraft.Util.getMillis() / 35 % Math.max(1, (int)(156 * output)));
            g.fill(x, topPos + 80, x + 1, topPos + 83, StationUi.WARNING);
        }
        StationUi.line(g, font, text("credit", menu.creditKj(), menu.capacityKj()),
                leftPos + 10, topPos + 86, 156, StationUi.PANEL_TEXT);
        StationUi.progress(g, leftPos + 10, topPos + 96, 156, 4,
                menu.creditKj() / (double)Math.max(1, menu.capacityKj()), StationUi.SUCCESS);
    }

    @Override protected void renderLabels(GuiGraphics g, int mx, int my) {
        StationUi.line(g, font, title, 8, 8, 101, StationUi.INK);
        for (int i = 0; i < INPUTS.length; i++) {
            Component label = text(INPUTS[i]);
            g.drawString(font, label, menu.getSlot(i).x + 8 - font.width(label) / 2, 23, StationUi.INK, false);
        }
        StationUi.line(g, font, text("mastery", menu.xp() / 4, menu.xp()), 8, 106, 103, StationUi.INK);
    }

    @Override public void render(GuiGraphics g, int mx, int my, float delta) {
        super.render(g, mx, my, delta);
        renderTooltip(g, mx, my);
        if (!menu.getCarried().isEmpty()) return;
        if (hoveredSlot != null && !hoveredSlot.hasItem() && hoveredSlot.index < INPUTS.length)
            g.renderTooltip(font, text(INPUTS[hoveredSlot.index] + ".help"), mx, my);
        if (mx >= leftPos + 8 && mx < leftPos + 112 && my >= topPos + 105 && my < topPos + 116)
            g.renderTooltip(font, text("mastery.help"), mx, my);
    }
}
