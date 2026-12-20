package dev.mycraft.copperline.client;

import com.mojang.logging.LogUtils;
import dev.mycraft.copperline.AdvancedRefineryMenu;
import dev.mycraft.copperline.BeltMenu;
import dev.mycraft.copperline.ProjectTableMenu;
import dev.mycraft.copperline.StationPlayerMenu;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

/** Opt-in input-to-frame observations. A visible change can be predicted or unrelated to the last click. */
final class StationClickTrace {
    private static final org.slf4j.Logger LOG = LogUtils.getLogger();
    private final AbstractContainerMenu menu;
    private String action;
    private int slot, state, count, view, beltPage;
    private ItemStack stack, cursor;
    private long start;

    StationClickTrace(AbstractContainerMenu menu) { this.menu = menu; }

    void begin(String description, int index) {
        if (action != null) report("overlapping input");
        start = Util.getMillis();
        action = description;
        slot = index >= 0 && index < menu.slots.size() ? index : -1;
        state = menu.getStateId();
        view = view();
        beltPage = beltPage();
        stack = slot < 0 ? ItemStack.EMPTY : menu.getSlot(slot).getItem().copy();
        cursor = menu.getCarried().copy();
        count = count();
    }

    private int view() {
        if (menu instanceof ProjectTableMenu table) return table.showingSides() ? -1 : table.page();
        if (menu instanceof BeltMenu belt) return belt.editingFilters() ? -1 : belt.pageIndex();
        return menu instanceof AdvancedRefineryMenu plant ? plant.view : 0;
    }

    private int beltPage() {
        var panel = ((StationPlayerMenu) menu).playerInventory();
        return panel.showingBelt() ? panel.beltPage() : -1;
    }

    private int count() {
        if (slot < 0) return 0;
        if (menu instanceof BeltMenu belt && slot < BeltMenu.GROUPS) return belt.count(slot);
        var cell = menu.getSlot(slot);
        if (ProjectTableMenu.isDrawerSlot(cell)) return ProjectTableMenu.storedCount(cell);
        return ((StationPlayerMenu) menu).playerInventory().beltCount(cell);
    }

    void frame() {
        if (action == null) return;
        if (view != view() || beltPage != beltPage()) report("page or view changed");
        else if (!ItemStack.matches(cursor, menu.getCarried())) report("cursor changed");
        else if (slot >= 0 && (count != count() || !ItemStack.matches(stack, menu.getSlot(slot).getItem()))) report("slot changed");
        else if (slot < 0 && menu.getStateId() != state) report("other slot update");
        else if (Util.getMillis() - start >= 2000) report("no observed change");
    }

    void report(String outcome) {
        if (action == null) return;
        LOG.info("INVENTORY INPUT (#250) {} {} menu={} {} slot={} state={}->{} {} after {} ms",
            Minecraft.getInstance().hasSingleplayerServer() ? "integrated" : "remote", menu.getClass().getSimpleName(),
            menu.containerId, action, slot, state, menu.getStateId(), outcome, Util.getMillis() - start);
        action = null;
        stack = cursor = ItemStack.EMPTY;
    }
}
