package dev.zythis.coppermine.client;

import dev.zythis.coppermine.TieredStorageMenu;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/**
 * The tiered chest and barrel screen (#392): vanilla's chest panel with up to six rows on screen, a scrollbar for the
 * rest and a Sort button for the whole storage. The wheel over the rows scrolls one row per notch.
 */
public final class TieredStorageScreen extends AbstractContainerScreen<TieredStorageMenu> {
    private static final ResourceLocation BACKGROUND = ResourceLocation.withDefaultNamespace("textures/gui/container/generic_54.png");
    private static final long PENDING_MS = 600;
    private PageScrollbar scrollbar;
    private int pendingRow = -1;
    private long pendingAt;
    private double wheelRest;
    private long lastWheel;

    public TieredStorageScreen(TieredStorageMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageHeight = 114 + menu.shownRows() * 18;
        inventoryLabelY = imageHeight - 94;
    }

    @Override protected void init() {
        super.init();
        // On the panel's right edge beside the rows, so a press there never counts as a click outside.
        scrollbar = new PageScrollbar(leftPos + 170, topPos + 18, menu.shownRows() * 18, menu::positions, menu::firstRow,
                this::scrollTo, () -> true, () -> true);
        var sort = addRenderableWidget(Button.builder(Component.translatable("gui.coppermine.tiered_storage.sort"), b -> sortStorage())
                .bounds(leftPos + imageWidth - 38, topPos + 4, 31, 12).build());
        sort.setTooltip(Tooltip.create(Component.translatable("gui.coppermine.tiered_storage.sort_help")));
    }

    /** Merges and orders everything in this chest or barrel, not just the rows on screen. */
    void sortStorage() {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, TieredStorageMenu.SORT);
    }

    /** True for the storage's own slots, which the sort key sorts as a whole. */
    boolean isStorageSlot(Slot slot) {
        return slot != null && slot.index < menu.shownRows() * 9;
    }

    private int row() {
        if (pendingRow >= 0 && (pendingRow == menu.firstRow() || Util.getMillis() - pendingAt > PENDING_MS)) pendingRow = -1;
        return pendingRow >= 0 ? pendingRow : menu.firstRow();
    }

    private void scrollTo(int row) {
        row = Math.clamp(row, 0, menu.positions() - 1);
        if (row == row() || minecraft == null || minecraft.gameMode == null) return;
        pendingRow = row;
        pendingAt = Util.getMillis();
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, TieredStorageMenu.SCROLL + row);
    }

    @Override protected void renderBg(GuiGraphics graphics, float partialTicks, int mouseX, int mouseY) {
        int rows = menu.shownRows();
        graphics.blit(BACKGROUND, leftPos, topPos, 0, 0, imageWidth, rows * 18 + 17);
        graphics.blit(BACKGROUND, leftPos, topPos + rows * 18 + 17, 0, 126, imageWidth, 96);
        scrollbar.render(graphics, mouseX, mouseY);
    }

    @Override protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        if (menu.positions() > 1) {
            int first = menu.firstRow() + 1, last = menu.firstRow() + menu.shownRows();
            var rows = Component.translatable("gui.coppermine.tiered_storage.rows", first, last, menu.rows());
            graphics.drawString(font, rows, imageWidth - 8 - font.width(rows), inventoryLabelY, 0x404040, false);
        }
    }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        super.render(graphics, mouseX, mouseY, partialTicks);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        return scrollbar.click(x, y, button) || super.mouseClicked(x, y, button);
    }

    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return scrollbar.drag(x, y) || super.mouseDragged(x, y, button, dx, dy);
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        return scrollbar.release() || super.mouseReleased(x, y, button);
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (scrollbar.scroll(x, y, dy)) return true;
        boolean over = x >= leftPos + 7 && x < leftPos + 169 && y >= topPos + 17 && y < topPos + 17 + menu.shownRows() * 18;
        if (!over || menu.positions() < 2 || !menu.getCarried().isEmpty() || hasShiftDown() || hasControlDown() || hasAltDown()
                || dy == 0 || Math.abs(dx) > Math.abs(dy)) {
            wheelRest = 0;
            return super.mouseScrolled(x, y, dx, dy);
        }
        long now = Util.getMillis();
        if (now - lastWheel > 350 || Math.signum(wheelRest) != Math.signum(dy)) wheelRest = 0;
        lastWheel = now;
        wheelRest += Math.clamp(dy, -1.0, 1.0);
        if (Math.abs(wheelRest) >= .9999) {
            int step = wheelRest > 0 ? -1 : 1;
            wheelRest -= Math.signum(wheelRest);
            scrollTo(row() + step);
        }
        return true;
    }

    @net.neoforged.fml.common.EventBusSubscriber(modid = "coppermine", value = net.neoforged.api.distmarker.Dist.CLIENT)
    public static final class NativeControls {
        /** InvTweaks would sort only the rows on screen; this screen's Sort button and sort key sort them all. */
        @net.neoforged.bus.api.SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
        public static void initialized(net.neoforged.neoforge.client.event.ScreenEvent.Init.Post event) {
            if (!(event.getScreen() instanceof TieredStorageScreen screen)) return;
            int bottom = screen.topPos + 17 + screen.menu.shownRows() * 18;
            for (var child : java.util.List.copyOf(event.getListenersList()))
                if (child instanceof invtweaks.gui.InvTweaksButton button && button.getY() < bottom) event.removeListener(child);
        }
    }
}
