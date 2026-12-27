package dev.zythis.coppermine.client;

import dev.zythis.coppermine.FoundryContent;
import dev.zythis.coppermine.IndustrialProfile;
import dev.zythis.coppermine.RefineryHall.Status;
import dev.zythis.coppermine.RefineryHallBill;
import dev.zythis.coppermine.RefineryHallMenu;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT)
public final class RefineryHallScreen extends StationScreen<RefineryHallMenu> {
    @SubscribeEvent public static void screens(RegisterMenuScreensEvent event) {
        event.register(FoundryContent.HALL_MENU.get(), RefineryHallScreen::new);
    }

    private final ItemStack output = RefineryHallBill.output();
    private IndustrialProfile profile;
    private List<ItemStack> inputs;
    private ItemStack hovered = ItemStack.EMPTY;
    private Button form, draw, repeat, release;
    private boolean stopShown;

    public RefineryHallScreen(RefineryHallMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 256;
        imageHeight = 182;
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("gui.coppermine.hall." + key, args);
    }

    private Button action(int id, String key, int x, int width) {
        return addRenderableWidget(StationUi.button(text(key), b -> {
            if (minecraft != null && minecraft.gameMode != null && menu.getCarried().isEmpty())
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId,
                        id == RefineryHallMenu.REPEAT && stopShown ? RefineryHallMenu.STOP : id);
        }).bounds(leftPos + x, topPos + 155, width, 18).tooltip(Tooltip.create(text(key + ".help"))).build());
    }

    @Override protected void init() {
        super.init();
        form = action(RefineryHallMenu.FORM, "form", 8, 36);
        draw = action(RefineryHallMenu.DRAW, "draw", 48, 50);
        repeat = action(RefineryHallMenu.REPEAT, "repeat", 102, 47);
        release = action(RefineryHallMenu.RELEASE, "release", 153, 46);
        action(RefineryHallMenu.CHECK, "inspect", 203, 45);
        sync();
    }

    @Override protected void containerTick() {
        super.containerTick();
        sync();
    }

    private void sync() {
        if (profile != menu.profile()) {
            profile = menu.profile();
            inputs = RefineryHallBill.inputs(profile);
        }
        // A single draw can be retried after restocking. Stop remains available during a pause.
        boolean running = menu.formed() && menu.dry() == 100 && switch (menu.status()) {
            case DRY, READY, STOCK, RECIPE, DRAWING, RETURN, HELD -> true;
            default -> false;
        };
        form.active = !menu.formed();
        release.active = menu.formed();
        draw.active = running && !menu.repeat() && !menu.paid();
        repeat.active = running || menu.repeat();
        stopShown = menu.repeat();
        repeat.setMessage(text(stopShown ? "stop" : "repeat"));
        StationUi.select(repeat, menu.repeat());
        StationUi.select(draw, draw.active && menu.status() == Status.READY);
    }

    @Override protected void renderBg(GuiGraphics g, float delta, int mx, int my) {
        stationFrame(g, StationArt.PLANT);
        int x = leftPos, y = topPos;
        StationUi.panel(g, x + 6, y + 6, 244, 34);
        StationUi.line(g, font, title, x + 12, y + 11, 122, StationUi.PANEL_TEXT);
        StationUi.line(g, font, text(menu.hot() ? "hot" : "cold", menu.rpm()), x + 138, y + 11, 106,
                menu.hot() && menu.rpm() > 0 ? StationUi.SUCCESS : StationUi.WARNING);
        Status status = menu.status();
        int missing = menu.missing();
        Component message = missing >= 0 && missing < inputs.size()
                ? text("missing", inputs.get(missing).getHoverName())
                : text("status." + status.name().toLowerCase(Locale.ROOT));
        int color = switch (status) {
            case READY -> StationUi.SUCCESS;
            case LOOSE, DRY, DRAWING, RETURN -> StationUi.PANEL_TEXT;
            default -> StationUi.WARNING;
        };
        StationUi.line(g, font, message, x + 12, y + 25, 232, color);

        hovered = ItemStack.EMPTY;
        StationUi.wash(g, x + 6, y + 44, 176, 39);
        StationUi.line(g, font, text("bill", profile.id()), x + 12, y + 49, 164, StationUi.INK);
        int first = x + 94 - (inputs.size() - 1) * 12 - 8;
        for (int i = 0; i < inputs.size(); i++)
            sample(g, inputs.get(i), first + i * 24, y + 62, mx, my, i == missing);
        g.drawString(font, "→", x + 190, y + 66, StationUi.INK, false);
        StationUi.wash(g, x + 206, y + 44, 44, 39);
        StationUi.line(g, font, text("output"), x + 211, y + 49, 36, StationUi.INK);
        sample(g, output, x + 220, y + 62, mx, my, false);

        // Re-forming resets only the dry turn. Keep the paid draw visible throughout.
        StationUi.panel(g, x + 6, y + 87, 244, 40);
        meter(g, "dry", y + 94, menu.dry());
        meter(g, "travel", y + 111, menu.progress());
        String lot = status == Status.FAULT ? "locked" : menu.ready() ? "held" : menu.paid() ? "paid" : "empty";
        StationUi.line(g, font, text(lot), x + 10, y + 136, 236, StationUi.INK);
    }

    private void sample(GuiGraphics g, ItemStack stack, int x, int y, int mx, int my, boolean missing) {
        boolean over = mx >= x && mx < x + 16 && my >= y && my < y + 16;
        if (over) hovered = stack;
        if (over || missing) g.renderOutline(x - 2, y - 2, 20, 20, missing ? StationUi.ERROR : StationUi.COPPER);
        g.renderItem(stack, x, y);
        g.renderItemDecorations(font, stack, x, y);
    }

    private void meter(GuiGraphics g, String key, int y, int value) {
        StationUi.line(g, font, text(key), leftPos + 12, y, 80, StationUi.PANEL_TEXT);
        StationUi.progress(g, leftPos + 96, y + 2, 112, 5, value / 100d,
                value == 100 ? StationUi.SUCCESS : StationUi.COPPER);
        StationUi.line(g, font, Component.literal(value + "%"), leftPos + 215, y, 29, StationUi.PANEL_TEXT);
    }

    @Override protected void renderLabels(GuiGraphics g, int x, int y) {}

    @Override public void render(GuiGraphics g, int mx, int my, float delta) {
        super.render(g, mx, my, delta);
        renderTooltip(g, mx, my);
        if (!hovered.isEmpty()) g.renderTooltip(font, hovered, mx, my);
    }
}
