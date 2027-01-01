package dev.zythis.coppermine;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

/**
 * Belt stock on the cursor of a menu that isn't ours: what it is, how much of the cursor it can be, and the belt it
 * came from (#955). Station menus keep the same record in {@link StationPlayerInventory} (#542).
 */
public final class BeltLoan {
    /** Every container menu, through a mixin. The loan ends with its menu. */
    public interface Holder {
        BeltLoan coppermine$beltLoan();
        void coppermine$beltLoan(BeltLoan loan);
    }

    private final ItemStack belt, lent;
    private final int cell;

    BeltLoan(ItemStack belt, int cell, ItemStack lent) { this.belt = belt; this.cell = cell; this.lent = lent; }

    static boolean active(AbstractContainerMenu menu) {
        trim(menu);
        return ((Holder) menu).coppermine$beltLoan() != null;
    }

    /** Items merged in from elsewhere never count as belt stock, and an emptied or changed cursor ends the loan. */
    public static void trim(AbstractContainerMenu menu) {
        var holder = (Holder) menu;
        var loan = holder.coppermine$beltLoan();
        if (loan == null) return;
        var cursor = menu.getCarried();
        if (cursor.isEmpty() || !ItemStack.isSameItemSameComponents(cursor, loan.lent)) holder.coppermine$beltLoan(null);
        else if (cursor.getCount() < loan.lent.getCount()) loan.lent.setCount(cursor.getCount());
    }

    /** Closing the screen sends belt stock home before vanilla hands over the rest. Death and disconnection stay native. */
    public static void close(AbstractContainerMenu menu, ServerPlayer player) {
        trim(menu);
        var holder = (Holder) menu;
        var loan = holder.coppermine$beltLoan();
        if (loan == null) return;
        holder.coppermine$beltLoan(null);
        if (!player.isAlive() || player.hasDisconnected() || BeltContent.worn(player) != loan.belt) return;
        int count = loan.lent.getCount();
        var left = BeltSwitch.deposit(player, loan.belt, loan.cell, loan.lent, count);
        var cursor = menu.getCarried();
        menu.setCarried(cursor.copyWithCount(cursor.getCount() - count + left.getCount()));
    }
}
