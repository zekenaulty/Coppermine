package dev.zythis.coppermine.client;

import dev.zythis.coppermine.TieredStorageFindPayload;
import dev.zythis.coppermine.TieredStorageMenu;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * The tiered chest and barrel screen (#392): vanilla's chest panel with up to six rows on screen, a scrollbar for the
 * rest and a Sort button for the whole storage. The wheel over the rows scrolls one row per notch. Find, under the
 * rows where the inventory label was, searches the whole storage on the server: matching slots on screen light up,
 * the scrollbar marks every row with a match, and Enter jumps to the next.
 */
public final class TieredStorageScreen extends AbstractContainerScreen<TieredStorageMenu> {
    private static final ResourceLocation BACKGROUND = ResourceLocation.withDefaultNamespace("textures/gui/container/generic_54.png");
    private static final long PENDING_MS = 600;
    private PageScrollbar scrollbar;
    private int pendingRow = -1;
    private long pendingAt;
    private double wheelRest;
    private long lastWheel;
    private EditBox find;
    private int findDelay;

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
        // Find fills the band under the rows, leaving room for the rows label when the storage scrolls.
        String query = find == null ? "" : find.getValue();
        int right = imageWidth - 8 - (menu.positions() > 1 ? font.width(rowsLabel(menu.rows(), menu.rows(), menu.rows())) + 6 : 0);
        find = new EditBox(font, leftPos + 7, topPos + 18 + menu.shownRows() * 18, right - 7, 12,
                Component.translatable("gui.coppermine.tiered_storage.find"));
        find.setMaxLength(TieredStorageFindPayload.MAX_LENGTH);
        find.setHint(Component.translatable("gui.coppermine.tiered_storage.find").withStyle(ChatFormatting.DARK_GRAY));
        find.setTooltip(Tooltip.create(Component.translatable("gui.coppermine.tiered_storage.find_help")));
        find.setValue(query);
        find.setResponder(value -> findDelay = 4);
        addRenderableWidget(find);
    }

    private String query() { return find == null ? "" : TieredStorageMenu.normalize(find.getValue()); }

    private void sendFind() {
        findDelay = 0;
        PacketDistributor.sendToServer(new TieredStorageFindPayload(menu.containerId, find.getValue()));
    }

    @Override protected void containerTick() {
        super.containerTick();
        // A short pause after typing, so the server searches once per word rather than once per key.
        if (findDelay > 0 && --findDelay == 0) sendFind();
    }

    @Override public boolean keyPressed(int key, int scancode, int modifiers) {
        if (find != null && getFocused() == find && key != GLFW.GLFW_KEY_ESCAPE) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                if (findDelay > 0) sendFind();
                if (minecraft != null && minecraft.gameMode != null)
                    minecraft.gameMode.handleInventoryButtonClick(menu.containerId, TieredStorageMenu.NEXT_FOUND);
                return true;
            }
            // Typing stays in the box: E, number keys and the sort key mean letters here.
            if (key != GLFW.GLFW_KEY_TAB) {
                find.keyPressed(key, scancode, modifiers);
                return true;
            }
        }
        if (focusFind(key)) return true;
        return super.keyPressed(key, scancode, modifiers);
    }

    /**
     * Ctrl+F moves the keys to Find. {@link TieredStorageFindInput} calls this before other mods see the press,
     * because JEI binds the same keys to its own search box and handles key presses before the screen does.
     */
    boolean focusFind(int key) {
        if (find == null || key != GLFW.GLFW_KEY_F || !hasControlDown()) return false;
        setFocused(find);
        find.moveCursorToEnd(false);
        return true;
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
        String query = query();
        if (!query.isEmpty()) {
            // Behind the items, so a match reads as a lit slot.
            for (int i = 0; i < rows * 9; i++) {
                Slot slot = menu.slots.get(i);
                if (TieredStorageMenu.matches(slot.getItem(), query))
                    graphics.fill(leftPos + slot.x, topPos + slot.y, leftPos + slot.x + 16, topPos + slot.y + 16, 0xC0E8B34A);
            }
        }
        scrollbar.render(graphics, mouseX, mouseY);
        int found = query.isEmpty() ? 0 : menu.foundRows();
        if (found != 0 && menu.positions() > 1) {
            // One mark on the scrollbar track per row holding a match, including rows off screen.
            int top = topPos + 18, height = rows * 18, x = leftPos + 170;
            for (int row = 0; row < menu.rows(); row++) {
                if ((found & (1 << row)) == 0) continue;
                int middle = top + (2 * row + 1) * height / (2 * menu.rows());
                graphics.fill(x + 1, middle - 1, x + PageScrollbar.WIDTH - 1, middle + 1, 0xFFF2C14E);
            }
        }
    }

    private static Component rowsLabel(int first, int last, int total) {
        return Component.translatable("gui.coppermine.tiered_storage.rows", first, last, total);
    }

    @Override protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        // The title only: Find sits where the inventory label was.
        graphics.drawString(font, title, titleLabelX, titleLabelY, 0x404040, false);
        if (menu.positions() > 1) {
            var rows = rowsLabel(menu.firstRow() + 1, menu.firstRow() + menu.shownRows(), menu.rows());
            graphics.drawString(font, rows, imageWidth - 8 - font.width(rows), inventoryLabelY, 0x404040, false);
        }
    }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        super.render(graphics, mouseX, mouseY, partialTicks);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        // A click anywhere else gives the keys back to the inventory.
        if (find != null && getFocused() == find && !find.isMouseOver(x, y)) setFocused(null);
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
