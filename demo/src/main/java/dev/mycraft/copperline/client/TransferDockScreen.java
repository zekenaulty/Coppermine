package dev.mycraft.copperline.client;

import dev.mycraft.copperline.StorageTransferMenu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

/** Keeps a real external item slot and its controls inside the native container interaction boundary. */
public abstract class TransferDockScreen<T extends AbstractContainerMenu & StorageTransferMenu> extends StationInventoryScreen<T> {
    private TransferDockUi transferUi;
    private int transferMouseButton = -1;

    protected TransferDockScreen(T menu, Inventory inventory, Component title) { super(menu, inventory, title); }

    /** Called after the screen has positioned its existing content and navigation rail. */
    protected final void initTransferDock() {
        initStationInventory();
        int x = leftPos + imageWidth + 4;
        int cardWidth = Math.clamp(width - x - 2, TransferDockUi.MIN_WIDTH, TransferDockUi.WIDTH);
        transferUi = new TransferDockUi(x, topPos, cardWidth, menu.transferDock(),
            () -> menu.getCarried().isEmpty(), this::addRenderableWidget, action -> {
                if (minecraft != null && minecraft.gameMode != null)
                    minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
            });
        transferMouseButton = -1;
    }

    protected final void renderTransferDock(GuiGraphics graphics) {
        renderStationInventory(graphics);
        if (transferUi != null) transferUi.render(graphics, font);
    }

    protected final List<Rect2i> withTransferArea(List<Rect2i> areas) {
        areas = withStationInventoryArea(areas);
        if (transferUi == null || !transferUi.visible()) return areas;
        var result = new ArrayList<>(areas); result.add(transferUi.area()); return List.copyOf(result);
    }

    public List<Rect2i> capabilityAreas() { return withTransferArea(List.of()); }

    private boolean overTransfer(double x, double y) { return transferUi != null && transferUi.contains(x, y); }
    private boolean overTransferSlot(double x, double y) {
        var slot = menu.getSlot(menu.transferDock().slotIndex());
        return slot.isActive() && x >= leftPos + slot.x - 1 && x < leftPos + slot.x + 17
            && y >= topPos + slot.y - 1 && y < topPos + slot.y + 17;
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (!overTransfer(x, y) || overTransferSlot(x, y)) return super.mouseClicked(x, y, button);
        transferMouseButton = button;
        var control = transferUi.controlAt(x, y);
        if (control != null && control.mouseClicked(x, y, button)) {
            setFocused(control); setDragging(button == 0);
        }
        return true;
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        if (button != transferMouseButton && (!overTransfer(x, y) || overTransferSlot(x, y)))
            return super.mouseReleased(x, y, button);
        transferMouseButton = -1;
        if (getFocused() != null) getFocused().mouseReleased(x, y, button);
        setDragging(false); isQuickCrafting = false; quickCraftSlots.clear(); clearDraggingState();
        return true;
    }

    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return button == transferMouseButton || super.mouseDragged(x, y, button, dx, dy);
    }

    @Override protected boolean hasClickedOutside(double x, double y, int left, int top, int button) {
        return !overTransfer(x, y) && super.hasClickedOutside(x, y, left, top, button);
    }

    @Override protected List<Component> getTooltipFromContainerItem(ItemStack stack) {
        var lines = super.getTooltipFromContainerItem(stack);
        if (hoveredSlot == null || hoveredSlot.index != menu.transferDock().slotIndex()) return lines;
        var result = new ArrayList<>(lines);
        result.add(menu.transferDock().status());
        return result;
    }

    @Override protected void containerTick() {
        super.containerTick(); if (transferUi != null) transferUi.sync();
    }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (transferUi != null) transferUi.sync();
        super.render(graphics, mouseX, mouseY, partialTick);
        if (transferUi != null) transferUi.renderTooltip(graphics, font, mouseX, mouseY,
            !menu.getSlot(menu.transferDock().slotIndex()).hasItem());
    }
}
