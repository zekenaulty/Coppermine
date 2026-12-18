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

    /**
     * Help tooltips on station controls wait for a short rest of the pointer (#242), so passing over buttons on the way
     * to a slot or scrollbar does not cover the grid. A control may still set its own delay after it is added.
     */
    static final java.time.Duration CONTROL_TOOLTIP_DELAY = java.time.Duration.ofMillis(500);
    @Override protected <W extends net.minecraft.client.gui.components.events.GuiEventListener
            & net.minecraft.client.gui.components.Renderable & net.minecraft.client.gui.narration.NarratableEntry>
            W addRenderableWidget(W widget) {
        if (widget instanceof net.minecraft.client.gui.components.AbstractWidget control) control.setTooltipDelay(CONTROL_TOOLTIP_DELAY);
        return super.addRenderableWidget(widget);
    }

    /**
     * Progression for this screen's context (#140), shown on the artwork plate, or null for none. Called on the
     * container tick, never per frame, so it may build its lines from the menu's synced values.
     */
    protected StationProgress progress() { return null; }
    private StationProgress shownProgress;
    private boolean progressRead;
    protected final StationProgress shownProgress() {
        if (!progressRead) { progressRead = true; shownProgress = progress(); }
        return shownProgress;
    }
    @Override protected void containerTick() {
        super.containerTick();
        progressRead = true;
        shownProgress = progress();
    }
    /** The plate's tooltip, for screens that also offer it from their own header. */
    protected final List<Component> progressTooltip() {
        var shown = shownProgress();
        return shown == null ? null : shown.tooltip();
    }
    @Override protected void renderTooltip(GuiGraphics g, int x, int y) {
        super.renderTooltip(g, x, y);
        var shown = shownProgress();
        if (shown == null || !menu.getCarried().isEmpty() || hoveredSlot != null && hoveredSlot.hasItem()) return;
        for (Rect2i area : portraitAreas())
            if (area.contains(x, y)) { g.renderComponentTooltip(font, shown.tooltip(), x, y); return; }
    }

    public List<Rect2i> portraitAreas() {
        var rail = navigation();
        if (rail != null) return rail.portraitAreas();
        int bottom = Math.min(height - 2, topPos + imageHeight);
        int top = Math.max(2, topPos);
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
        if (navigation() != null) navigation().position();
        StationUi.frame(g, leftPos, topPos, imageWidth, imageHeight, art);
        for (Rect2i area : portraitAreas()) {
            int x = area.getX(), y = area.getY(), size = area.getWidth();
            StationUi.rim(g, x, y, size, size);
            art.draw(g, x + 3, y + 3, size - 6, size - 6);
            StationLoop.draw(g::fill, net.minecraft.Util.getMillis(), x + 3, y + 3, size - 6, size - 6, art.sparkColor(), true);
            var shown = shownProgress();
            if (shown != null && size >= 40) shown.draw(g, font, x, y, size);
        }
    }
}
