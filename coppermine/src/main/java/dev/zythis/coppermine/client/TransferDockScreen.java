package dev.zythis.coppermine.client;

import dev.zythis.coppermine.BeltStoreKeys;
import dev.zythis.coppermine.BeltSupplyMenu;
import dev.zythis.coppermine.StorageTransferMenu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Keeps a real external item slot and its controls inside the native container interaction boundary. */
public abstract class TransferDockScreen<T extends AbstractContainerMenu & StorageTransferMenu> extends StationInventoryScreen<T> {
    private TransferDockUi transferUi;

    protected TransferDockScreen(T menu, Inventory inventory, Component title) { super(menu, inventory, title); }

    private long storeClickAt;
    private int storeClickSlot = -1;
    private boolean swallowRelease;

    /** A player stack on a screen that shows belt supplies, where the storage gesture applies. */
    private boolean storable(Slot slot) {
        return slot != null && menu instanceof BeltSupplyMenu supplies && supplies.beltPlayerSlot(slot.index);
    }

    /**
     * Ctrl+Shift-click a player stack beside belt supplies to store it (#132), and Ctrl+Shift+double-click to store every
     * matching stack (#482). Ctrl is the default storage key, which players rebind in Controls (BeltStoreKey).
     * Handled here rather than through vanilla's quick move: its double-click sweep matches what it saw in the slot at the
     * second click, which the first click has usually emptied by then, and it only runs with a carried stack, which the
     * store refused. Either way the carried stack stays on the cursor.
     */
    private boolean storeClick(double x, double y) {
        var slot = hoveredSlot;
        if (!BeltStoreKey.held() || !storable(slot) || overStationControls(x, y)) return false;
        long now = net.minecraft.Util.getMillis();
        boolean twice = storeClickSlot == slot.index && now - storeClickAt < 250L; // vanilla's double-click window
        if (!twice && !slot.hasItem()) return false;
        stationButton((twice ? BeltSupplyMenu.STORE_MATCHING : BeltSupplyMenu.STORE_PLAYER_SLOT) + slot.index);
        storeClickAt = twice ? 0L : now;
        storeClickSlot = twice ? -1 : slot.index;
        swallowRelease = true;
        return true;
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        return button == 0 && storeClick(x, y) || super.mouseClicked(x, y, button);
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        // The press was a store click: vanilla's release would quick-move or place the carried stack.
        if (button == 0 && swallowRelease) { swallowRelease = false; return true; }
        return super.mouseReleased(x, y, button);
    }

    @Override protected void slotClicked(Slot slot, int index, int button, ClickType type) {
        if (type == ClickType.QUICK_MOVE && storable(slot) && BeltStoreKey.held()) {
            if (menu.getCarried().isEmpty()) stationButton(BeltSupplyMenu.STORE_PLAYER_SLOT + index);
            return;
        }
        super.slotClicked(slot, index, button, type);
    }

    /** What Shift and the storage key do to a player stack here, naming the key bound in Controls (#482). */
    protected final List<Component> storeHints() {
        var hints = new ArrayList<Component>();
        hints.add(Component.translatableWithFallback("gui.coppermine.project_table.hint.hotbar", "Shift-click: hotbar ↔ inventory"));
        if (BeltStoreKey.usable()) {
            var key = BeltStoreKey.label();
            hints.add(Component.translatableWithFallback(BeltStoreKeys.STORE_KEY, BeltStoreKeys.STORE, key));
            hints.add(Component.translatableWithFallback(BeltStoreKeys.STORE_ALL_KEY, BeltStoreKeys.STORE_ALL, key));
        } else hints.add(Component.translatableWithFallback(BeltStoreKeys.UNUSABLE_KEY, BeltStoreKeys.UNUSABLE));
        return hints;
    }

    /** Called after the screen has positioned its existing content and navigation rail. */
    protected final void initTransferDock() {
        initStationInventory();
        transferUi = new TransferDockUi(leftPos, topPos, width, menu.transferDock(),
            () -> menu.getCarried().isEmpty(), this::addRenderableWidget, this::stationButton);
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

    @Override protected boolean overStationControls(double x, double y) {
        return super.overStationControls(x, y) || overTransfer(x, y) && !transferUi.overSlot(x, y);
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
