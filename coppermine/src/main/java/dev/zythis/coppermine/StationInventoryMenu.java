package dev.zythis.coppermine;

import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;

/** One belt snapshot per vanilla synchronization, including menu opening and stale click recovery. */
public abstract class StationInventoryMenu extends AbstractContainerMenu implements StationPlayerMenu {
    private static final boolean TRACE = Boolean.getBoolean("copperline.traceInventory");
    private static final org.slf4j.Logger LOG = com.mojang.logging.LogUtils.getLogger();
    private boolean countsHeld;

    protected StationInventoryMenu(MenuType<?> type, int id) {
        super(type, id);
    }

    @Override public void broadcastChanges() {
        var panel = playerInventory();
        if (panel == null) { // A slot can change while the menu is being constructed.
            super.broadcastChanges();
            return;
        }
        panel.syncSlots(super::broadcastChanges);
        if (!countsHeld) panel.sendCounts(false);
    }

    @Override public void broadcastFullState() {
        // Vanilla first visits every slot for listeners, then calls sendAllDataToRemote for the viewer.
        // Neither pass should do a live JEI transfer lookup per possible group.
        long start = TRACE ? System.nanoTime() : 0;
        playerInventory().syncSlots(super::broadcastFullState);
        if (TRACE) LOG.info("INVENTORY FULL (#250) {} menu={} state={} in {} us",
            getClass().getSimpleName(), containerId, getStateId(), (System.nanoTime() - start) / 1000);
    }

    @Override public void sendAllDataToRemote() {
        var panel = playerInventory();
        panel.syncSlots(super::sendAllDataToRemote);
        if (!countsHeld) panel.sendCounts(true);
    }

    // A click may trigger multiple internal broadcasts while vanilla resolves the predicted cursor.
    // Send exact counts only with its final normal or full update.
    @Override public void suppressRemoteUpdates() {
        super.suppressRemoteUpdates();
        countsHeld = true;
    }

    @Override public void resumeRemoteUpdates() {
        super.resumeRemoteUpdates();
        countsHeld = false;
    }

    /** Every refill of the cursor passes here, so the loan follows whatever emptied, shrank or replaced it (#542). */
    @Override public void setCarried(net.minecraft.world.item.ItemStack stack) {
        var panel = playerInventory();
        if (panel != null) panel.trimBorrowed();
        super.setCarried(stack);
        if (panel != null) panel.trimBorrowed();
    }

    /** Belt stock still on the cursor goes home before vanilla hands the rest to the player (#542). */
    @Override public void removed(net.minecraft.world.entity.player.Player player) {
        if (player instanceof net.minecraft.server.level.ServerPlayer server) playerInventory().returnBorrowed(server);
        super.removed(player);
    }

    /** Vanilla's Shift-click in a player's own inventory: main inventory to hotbar and back. The hotbar is the last nine slots. */
    protected final net.minecraft.world.item.ItemStack moveWithinPlayer(net.minecraft.world.entity.player.Player player, int index, int first, int end) {
        var source = getSlot(index);
        if (!source.mayPickup(player) || !source.hasItem()) return net.minecraft.world.item.ItemStack.EMPTY;
        var stack = source.getItem();
        var before = stack.copy();
        int hotbar = end - 9;
        boolean main = index < hotbar;
        if (!moveItemStackTo(stack, main ? hotbar : first, main ? end : hotbar, false)) return net.minecraft.world.item.ItemStack.EMPTY;
        if (stack.isEmpty()) source.setByPlayer(net.minecraft.world.item.ItemStack.EMPTY); else source.setChanged();
        source.onTake(player, stack);
        return before;
    }

    protected final boolean countsHeld() { return countsHeld; }
}
