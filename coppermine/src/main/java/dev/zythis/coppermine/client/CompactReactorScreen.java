package dev.zythis.coppermine.client;

import dev.zythis.coppermine.CompactReactorContent;
import dev.zythis.coppermine.CompactReactorEntity;
import dev.zythis.coppermine.CompactReactorMenu;
import dev.zythis.coppermine.ReactorJacket.Check;
import dev.zythis.coppermine.ReactorJacket.Side;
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

    private Button power, channels, jacket;
    private final Button[] banks = new Button[2];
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
        power = addRenderableWidget(StationUi.button(Component.empty(), button -> send(menu.enabled() ? 0 : 1))
                .bounds(leftPos + 113, topPos + 5, 55, 15).tooltip(Tooltip.create(text("help"))).build());
        channels = addRenderableWidget(StationUi.button(text("channels"), button -> send(CompactReactorMenu.CHANNELS))
                .bounds(leftPos + 113, topPos + 103, 55, 13).tooltip(Tooltip.create(text("channels.help"))).build());
        jacket = addRenderableWidget(StationUi.button(Component.empty(), button -> send(menu.jacketView()
                ? CompactReactorMenu.CLOSE_JACKET : CompactReactorMenu.OPEN_JACKET))
                .bounds(leftPos + 63, topPos + 103, 48, 13).tooltip(Tooltip.create(text("jacket.help"))).build());
        for (Side side : Side.values()) {
            banks[side.ordinal()] = addRenderableWidget(StationUi.button(Component.empty(), button -> send(menu.action(side)))
                    .bounds(leftPos + 10, topPos + 70 + side.ordinal() * 16, 73, 14).build());
        }
        syncPower();
    }

    private void send(int action) {
        if (minecraft != null && minecraft.gameMode != null && menu.getCarried().isEmpty())
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
    }

    private void syncPower() {
        jacket.active = menu.getCarried().isEmpty();
        jacket.setMessage(text(menu.jacketView() ? "gauges" : "jacket.open"));
        StationUi.select(jacket, menu.jacketView() || menu.status() == CompactReactorEntity.Status.JACKET);
        for (Side side : Side.values()) {
            var button = banks[side.ordinal()];
            button.visible = menu.jacketView();
            if (!button.visible) continue;
            boolean fitted = menu.fitted(side);
            button.active = jacket.active && !menu.enabled() && (fitted || menu.preview(side) == Check.READY);
            button.setMessage(text((fitted ? "release." : "fit.") + side.name().toLowerCase(Locale.ROOT)));
            StationUi.select(button, fitted);
        }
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
        if (menu.jacketView()) {
            StationUi.line(g, font, text(menu.enabled() ? "jacket.disable" : "jacket.rate"),
                    leftPos + 10, topPos + 59, 156, StationUi.PANEL_TEXT);
            for (Side side : Side.values()) {
                Check check = menu.preview(side);
                String label = menu.fitted(side) && check == Check.READY ? "fitted" : check.name().toLowerCase(Locale.ROOT);
                StationUi.line(g, font, text("check." + label), leftPos + 87, topPos + 73 + side.ordinal() * 16, 80,
                        check == Check.READY ? StationUi.SUCCESS : StationUi.WARNING);
            }
            return;
        }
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
        StationUi.line(g, font, text("mastery", menu.xp() / 4, menu.xp()), 8, 106, 53, StationUi.INK);
    }

    @Override public void render(GuiGraphics g, int mx, int my, float delta) {
        super.render(g, mx, my, delta);
        renderTooltip(g, mx, my);
        if (!menu.getCarried().isEmpty()) return;
        if (hoveredSlot != null && !hoveredSlot.hasItem() && hoveredSlot.index < INPUTS.length)
            g.renderTooltip(font, text(INPUTS[hoveredSlot.index] + ".help"), mx, my);
        if (mx >= leftPos + 8 && mx < leftPos + 62 && my >= topPos + 105 && my < topPos + 116)
            g.renderTooltip(font, text("mastery.help", menu.xp()), mx, my);
        if (menu.jacketView() && mx >= leftPos + 9 && mx < leftPos + 167 && my >= topPos + 70 && my < topPos + 102) {
            Side side = my < topPos + 86 ? Side.LEFT : Side.RIGHT;
            String check = menu.preview(side).name().toLowerCase(Locale.ROOT);
            Component tip = text("tip." + check, menu.target(side).toShortString());
            g.renderComponentTooltip(font, java.util.List.of(tip, text("jacket.build")), mx, my);
        }
    }
}
