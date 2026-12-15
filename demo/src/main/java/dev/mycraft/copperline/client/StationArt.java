package dev.mycraft.copperline.client;

import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** Square workshop plates. Use the same crop at every resource-pack resolution. */
enum StationArt {
    WATERMILL, KILN, COLUMN, QUARRY, FUNNEL, CHUTE, PLANT, FURNACE, SMELT,
    ASSEMBLY, ARTISAN, GARDENER, MIXER, PRESS, GARDEN, ENGINE, CREW, ORDERS,
    TABLE, TOOLING, GRID, DRAWER, COORDINATOR, NAVIGATION, PORTS, WATCH, PARCHMENT;

    private final ResourceLocation texture = ResourceLocation.fromNamespaceAndPath(
            "mycraft", "textures/gui/station/" + name().toLowerCase(Locale.ROOT) + ".png");

    void draw(GuiGraphics g, int x, int y, int width, int height) {
        int span = Math.max(width, height);
        g.blit(texture, x, y, width, height, (span - width) / 2f, (span - height) / 2f,
                width, height, span, span);
    }
}
