package dev.mycraft.copperline;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Three-row barrel view over a Cobble Crucible's output buffer. Rejects foreign deposits. */
public final class CobbleCrucibleMenu extends AbstractContainerMenu {
    private static final int ROWS = 3, COLS = 9, BARREL_SLOTS = ROWS * COLS;
    private final Container barrel;

    public CobbleCrucibleMenu(int id, Inventory playerInv, Container barrel) {
        super(MenuType.GENERIC_9x3, id);
        checkContainerSize(barrel, BARREL_SLOTS);
        this.barrel = barrel;
        barrel.startOpen(playerInv.player);

        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLS; col++) {
                addSlot(new Slot(barrel, col + row * COLS, 8 + col * 18, 18 + row * 18) {
                    @Override public boolean mayPlace(ItemStack stack) { return false; }
                });
            }
        }
        int yOffset = (ROWS - 4) * 18;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInv, col + row * 9 + 9, 8 + col * 18, 103 + row * 18 + yOffset));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInv, col, 8 + col * 18, 161 + yOffset));
        }
    }

    @Override
    public boolean stillValid(Player player) {
        return barrel.stillValid(player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= BARREL_SLOTS) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (!moveItemStackTo(stack, BARREL_SLOTS, slots.size(), true)) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return copy;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        barrel.stopOpen(player);
    }
}
