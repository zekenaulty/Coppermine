package dev.mycraft.copperline.client;

import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;

/** Keep the decorative plate outside the slot grid and below any fitted capabilities. */
public abstract class StationScreen<M extends AbstractContainerMenu> extends AbstractContainerScreen<M> {
    protected StationScreen(M menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    protected StationNavigation navigation() { return null; }

    public final List<Rect2i> portraitAreas() {
        var rail = navigation();
        int bottom = Math.min(height - 2, topPos + imageHeight);
        int top = Math.max(2, topPos);
        if (rail != null) top = Math.max(top, rail.area().getY() + rail.area().getHeight() + StationNavigation.GAP);
        int available = leftPos - StationNavigation.GAP - 2;
        int size = Math.min(StationNavigation.WIDTH, Math.min(available, bottom - top));
        if (size < 32) return List.of();
        return List.of(new Rect2i(leftPos - StationNavigation.GAP - size, bottom - size, size, size));
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top, int button) {
        // Clicking the framed illustration with a carried stack should never drop it.
        for (Rect2i area : portraitAreas()) {
            if (area.contains((int) mouseX, (int) mouseY)) return false;
        }
        return super.hasClickedOutside(mouseX, mouseY, left, top, button);
    }

    protected final void stationFrame(GuiGraphics g, StationArt art) {
        StationUi.frame(g, leftPos, topPos, imageWidth, imageHeight, art);
        for (Rect2i area : portraitAreas()) {
            int x = area.getX(), y = area.getY(), size = area.getWidth();
            StationUi.rim(g, x, y, size, size);
            art.draw(g, x + 3, y + 3, size - 6, size - 6);
            StationLoop.draw(g::fill, net.minecraft.Util.getMillis(), x + 3, y + 3, size - 6, size - 6, art.sparkColor(), true);
        }
    }
}
