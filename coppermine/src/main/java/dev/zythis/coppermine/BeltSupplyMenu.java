package dev.zythis.coppermine;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

/**
 * A menu that shows a belt's supplies above the player's inventory. Shift-click keeps its vanilla meaning there, hotbar
 * to inventory and back, and only the storage key with Shift stores a player stack in supplies (#128, #482).
 */
public interface BeltSupplyMenu {
    /** Menu button: store the player stack in this menu slot. Add the slot's index. */
    int STORE_PLAYER_SLOT = 128;
    /** Menu button: store every player stack that matches this menu slot's. Add the slot's index. When the first click of
     *  a double-click emptied that slot, the stack it stored is the one matched (#482). */
    int STORE_MATCHING = 512;

    /** Whether the storage gesture applies to this menu slot now. */
    boolean beltPlayerSlot(int index);

    /** The server's side of the gesture. It remembers a single store briefly, as the template for a double-click. */
    final class Store {
        /** Puts what fits in supplies and shrinks the stack by that much. */
        interface Supplies { boolean store(ItemStack stack); }

        private static final int WINDOW = 20;
        private ItemStack last = ItemStack.EMPTY;
        private int lastSlot = -1;
        private long lastAt;

        /**
         * Stores the clicked stack, or with {@code matching} every stack from {@code first} up to {@code end} with the
         * same item and components. The cursor is left alone. Whatever supplies can't take stays where it was.
         */
        boolean run(ServerPlayer player, AbstractContainerMenu menu, int first, int end, int index, boolean matching, Supplies supplies) {
            var clicked = menu.getSlot(index);
            if (!clicked.isActive()) return false;
            long now = player.level().getGameTime();
            var like = clicked.hasItem() ? clicked.getItem().copyWithCount(1)
                : matching && index == lastSlot && now - lastAt <= WINDOW ? last : ItemStack.EMPTY;
            if (like.isEmpty()) return false;
            boolean moved = false;
            var left = ItemStack.EMPTY;
            for (int i = matching ? first : index; i < (matching ? end : index + 1); i++) {
                var source = menu.getSlot(i);
                if (!source.isActive() || !source.mayPickup(player) || !source.hasItem()
                        || !ItemStack.isSameItemSameComponents(source.getItem(), like)) continue;
                var stack = source.getItem();
                boolean stored = supplies.store(stack);
                if (!stack.isEmpty()) left = stack;
                if (!stored) continue;
                if (stack.isEmpty()) source.setByPlayer(ItemStack.EMPTY); else source.setChanged();
                source.onTake(player, stack);
                moved = true;
            }
            boolean remember = moved && !matching;
            last = remember ? like : ItemStack.EMPTY;
            lastSlot = remember ? index : -1;
            lastAt = now;
            StationNotice.leftOver(player, left);
            return moved;
        }
    }
}
