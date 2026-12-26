package dev.zythis.coppermine.client;

import dev.zythis.coppermine.FoundryContent;
import dev.zythis.coppermine.FoundryEntity.Status;
import dev.zythis.coppermine.FoundryMenu;
import dev.zythis.coppermine.FoundryStructure;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT)
public final class FoundryScreen extends StationScreen<FoundryMenu> {
    @SubscribeEvent public static void screens(RegisterMenuScreensEvent event) {
        event.register(FoundryContent.MENU.get(), FoundryScreen::new);
    }

    private final ItemStack[] icons = {new ItemStack(FoundryContent.MOLD.get()), new ItemStack(Items.IRON_BLOCK),
            new ItemStack(Items.WATER_BUCKET), new ItemStack(FoundryContent.BEDPLATE.get())};
    private Button form, pour, release;

    public FoundryScreen(FoundryMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 236;
        imageHeight = 181;
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("gui.coppermine.foundry." + key, args);
    }

    private Button action(int id, String key) {
        return addRenderableWidget(StationUi.button(text(key), b -> {
            if (minecraft != null && minecraft.gameMode != null)
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        }).bounds(leftPos + 8 + 75 * id, topPos + 155, 70, 18).tooltip(Tooltip.create(text(key + ".help"))).build());
    }

    @Override protected void init() {
        super.init();
        form = action(FoundryMenu.FORM, "form");
        pour = action(FoundryMenu.POUR, "pour");
        release = action(FoundryMenu.RELEASE, "release");
        sync();
    }

    private void sync() {
        form.active = !menu.formed();
        release.active = menu.formed();
        pour.active = menu.formed() && menu.status() == Status.READY && menu.hot() && menu.rpm() > 0;
        StationUi.select(pour, pour.active);
    }

    @Override protected void containerTick() {
        super.containerTick();
        sync();
    }

    @Override protected void renderBg(GuiGraphics g, float delta, int mx, int my) {
        stationFrame(g, StationArt.SMELT);
        int x = leftPos, y = topPos;
        StationUi.panel(g, x + 6, y + 6, 224, 34);
        StationUi.line(g, font, title, x + 12, y + 11, 117, StationUi.PANEL_TEXT);
        StationUi.line(g, font, text(menu.hot() ? "hot" : "cold", menu.rpm()), x + 131, y + 11, 94,
                menu.hot() ? StationUi.SUCCESS : StationUi.WARNING);
        var status = menu.status();
        StationUi.line(g, font, text("status." + status.name().toLowerCase(Locale.ROOT)),
                x + 12, y + 25, 212, status == Status.READY || status == Status.OUTPUT ? StationUi.SUCCESS : StationUi.PANEL_TEXT);

        if (!menu.formed()) {
            plan(g, x, y);
            return;
        }

        Component[] values = {text(menu.mold() ? "fitted" : "mold"), text("iron", menu.iron()),
                text("water", menu.water()), text(menu.output() ? "cooled" : "output")};
        for (int i = 0; i < 4; i++) {
            int cx = x + 7 + i * 56;
            StationUi.wash(g, cx, y + 44, 54, 34);
            g.renderItem(icons[i], cx + 19, y + 46);
            g.drawCenteredString(font, values[i], cx + 27, y + 65, StationUi.INK);
        }

        StationUi.panel(g, x + 6, y + 82, 224, 27);
        var label = !menu.commissioned() ? text("test")
                : menu.output() ? text("complete")
                : menu.tipping() ? text("turns")
                : menu.quenching() ? text("cooling")
                : text("heat", menu.heat());
        StationUi.line(g, font, label, x + 12, y + 87, 177, StationUi.PANEL_TEXT);
        StationUi.line(g, font, Component.literal(menu.progress() + "%"), x + 195, y + 87, 30, StationUi.PANEL_TEXT);
        StationUi.progress(g, x + 12, y + 99, 212, 4, menu.progress() / 100d, StationUi.COPPER);

        for (int i = 0; i < 3; i++)
            StationUi.line(g, font, text("service" + i), x + 10, y + 115 + i * 12, 216, StationUi.INK);
    }

    private void plan(GuiGraphics g, int x, int y) {
        for (int layer = 0; layer < 3; layer++) {
            int left = x + 7 + layer * 75;
            StationUi.panel(g, left, y + 44, 72, 55);
            g.drawCenteredString(font, text("layer" + layer), left + 36, y + 48, StationUi.PANEL_TEXT);
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 5; col++) {
                    int at = left + 6 + 12 * col, top = y + 60 + 12 * row;
                    char part = FoundryStructure.part(layer, row, col);
                    int color = switch (part) {
                        case '#' -> 0xff969b94;
                        case '.' -> StationUi.PAPER;
                        case 'H' -> StationUi.COPPER;
                        default -> StationUi.SUCCESS;
                    };
                    g.fill(at, top, at + 11, top + 11, color);
                    if (Character.isLetter(part))
                        g.drawString(font, String.valueOf(part), at + 3, top + 2, StationUi.INK, false);
                }
            }
        }
        for (int i = 0; i < 4; i++)
            StationUi.line(g, font, text("layout" + i), x + 10, y + 104 + i * 12, 216, StationUi.INK);
    }

    @Override protected void renderLabels(GuiGraphics g, int x, int y) {}
    @Override public void render(GuiGraphics g, int x, int y, float dt) {
        super.render(g, x, y, dt);
        renderTooltip(g, x, y);
    }
}
