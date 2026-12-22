package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Locale;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * The screen of a tiered chest or barrel (#392). At most six rows show at once; the rest scroll by row. Scrolling and
 * sorting run on the server, which owns the window onto the storage, like the belt's supply pages (#242).
 */
public final class TieredStorageMenu extends AbstractContainerMenu {
    public static final int VISIBLE_ROWS = 6;
    /** Sorts the whole storage: merges partial stacks, then orders by item ID. */
    public static final int SORT = 0;
    /** Shows the next rows holding something that matches Find, wrapping round to the first. */
    public static final int NEXT_FOUND = 1;
    /** Shows rows from SCROLL+n, the scrollbar's request. */
    public static final int SCROLL = 1000;

    private final TieredStorageEntity storage; // null on the client
    private final int size, rows, shown;
    private final DataSlot firstRow = DataSlot.standalone();
    /** One bit per row holding a match for Find, so the scrollbar can mark rows the client can't see. 14 rows fit. */
    private final DataSlot found = DataSlot.standalone();
    private String query = "";

    public TieredStorageMenu(int id, Inventory inventory, RegistryFriendlyByteBuf data) {
        this(id, inventory, null, data.readVarInt());
    }

    TieredStorageMenu(int id, Inventory inventory, TieredStorageEntity storage) {
        this(id, inventory, storage, storage.getContainerSize());
    }

    private TieredStorageMenu(int id, Inventory inventory, TieredStorageEntity storage, int size) {
        super(TieredStorageContent.MENU.get(), id);
        this.storage = storage;
        this.size = size;
        rows = Math.ceilDiv(size, 9);
        shown = Math.min(rows, VISIBLE_ROWS);
        Container view = storage != null ? new Window() : new SimpleContainer(shown * 9);
        if (storage != null) storage.startOpen(inventory.player);
        for (int row = 0; row < shown; row++)
            for (int column = 0; column < 9; column++)
                addSlot(new Slot(view, row * 9 + column, 8 + column * 18, 18 + row * 18));
        int top = 31 + shown * 18; // the vanilla chest layout
        for (int row = 0; row < 3; row++)
            for (int column = 0; column < 9; column++)
                addSlot(new Slot(inventory, 9 + row * 9 + column, 8 + column * 18, top + row * 18));
        for (int column = 0; column < 9; column++) addSlot(new Slot(inventory, column, 8 + column * 18, top + 58));
        addDataSlot(firstRow);
        addDataSlot(found);
    }

    /** The storage this menu shows, or null on the client. */
    public TieredStorageEntity storage() { return storage; }
    public int size() { return size; }
    public int rows() { return rows; }
    public int shownRows() { return shown; }
    public int firstRow() { return firstRow.get(); }
    /** How many scroll positions there are: one per row the window can start at. */
    public int positions() { return rows - shown + 1; }
    /** The storage slot behind a visible slot, at the current scroll. */
    public int storageSlot(int visible) { return firstRow.get() * 9 + visible; }
    /** Rows holding a match for Find, one bit per row from row 0. */
    public int foundRows() { return found.get(); }

    /** Find's rule, shared by both sides: the name a player sees contains the query, ignoring case. */
    public static boolean matches(ItemStack stack, String query) {
        return !stack.isEmpty() && !query.isEmpty() && stack.getHoverName().getString().toLowerCase(Locale.ROOT).contains(query);
    }

    public static String normalize(String query) { return query.strip().toLowerCase(Locale.ROOT); }

    /**
     * Searches the whole storage, not just the rows on screen. When no match is on screen, scrolls to the first; the
     * marked rows follow the contents until the query changes.
     */
    void find(ServerPlayer player, String text) {
        if (storage == null || player.containerMenu != this || !stillValid(player)) return;
        query = normalize(text);
        refreshFound();
        int rowsOnScreen = ((1 << shown) - 1) << firstRow.get();
        if (found.get() != 0 && (found.get() & rowsOnScreen) == 0) show(Integer.numberOfTrailingZeros(found.get()));
        broadcastChanges();
    }

    private void refreshFound() {
        int mask = 0;
        if (storage != null && !query.isEmpty())
            for (int i = 0; i < storage.getContainerSize(); i++)
                if (matches(storage.getItem(i), query)) mask |= 1 << (i / 9);
        found.set(mask);
    }

    /** Scrolls so the given row is on screen, as near the top as the last page allows. */
    private void show(int row) { firstRow.set(Math.clamp(row, 0, positions() - 1)); }

    /** The first marked row below the screen, else the first marked row of all; -1 when nothing matches. */
    private int nextFoundRow() {
        int mask = found.get();
        if (mask == 0) return -1;
        int below = mask & -(1 << (firstRow.get() + shown));
        return Integer.numberOfTrailingZeros(below != 0 ? below : mask);
    }

    @Override public void broadcastChanges() {
        // Hoppers and other players change the contents, so the marked rows follow them.
        if (storage != null && !query.isEmpty()) refreshFound();
        super.broadcastChanges();
    }

    @Override public boolean clickMenuButton(Player player, int id) {
        if (id == SORT) {
            if (storage != null) sort(storage);
            return true;
        }
        if (id == NEXT_FOUND) {
            if (storage != null && !query.isEmpty()) refreshFound();
            int row = nextFoundRow();
            if (row >= 0) show(row);
            return row >= 0;
        }
        if (id >= SCROLL && id < SCROLL + positions()) {
            firstRow.set(id - SCROLL);
            return true;
        }
        return false;
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), before = stack.copy();
        int view = shown * 9;
        if (index < view) {
            if (!moveItemStackTo(stack, view, slots.size(), true)) return ItemStack.EMPTY;
        } else if (storage != null) {
            // The whole storage takes it, not just the rows on screen.
            if (insert(storage, stack) == 0) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(stack, 0, view, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return before;
    }

    @Override public boolean stillValid(Player player) {
        return storage == null || Container.stillValidBlockEntity(storage, player);
    }

    @Override public void removed(Player player) {
        super.removed(player);
        if (storage != null) storage.stopOpen(player);
    }

    /** Moves as much of the stack as fits: onto matching stacks first, then into empty slots. Returns how many moved. */
    static int insert(Container target, ItemStack stack) {
        int start = stack.getCount();
        for (int pass = 0; pass < 2 && !stack.isEmpty(); pass++) {
            for (int i = 0; i < target.getContainerSize() && !stack.isEmpty(); i++) {
                ItemStack there = target.getItem(i);
                if (!target.canPlaceItem(i, stack)) continue;
                int limit = Math.min(stack.getMaxStackSize(), target.getMaxStackSize(stack));
                if (pass == 0 && !there.isEmpty() && ItemStack.isSameItemSameComponents(there, stack) && there.getCount() < limit) {
                    int moved = Math.min(stack.getCount(), limit - there.getCount());
                    there.grow(moved);
                    stack.shrink(moved);
                    target.setItem(i, there);
                } else if (pass == 1 && there.isEmpty()) {
                    target.setItem(i, stack.split(Math.min(stack.getCount(), limit)));
                }
            }
        }
        if (stack.getCount() != start) target.setChanged();
        return start - stack.getCount();
    }

    /** Merges partial stacks and orders the contents by item ID, keeping every item. */
    static void sort(Container target) {
        var merged = new ArrayList<ItemStack>();
        for (int i = 0; i < target.getContainerSize(); i++) {
            ItemStack stack = target.getItem(i).copy();
            for (ItemStack kept : merged) {
                if (stack.isEmpty()) break;
                if (ItemStack.isSameItemSameComponents(kept, stack) && kept.getCount() < kept.getMaxStackSize()) {
                    int moved = Math.min(stack.getCount(), kept.getMaxStackSize() - kept.getCount());
                    kept.grow(moved);
                    stack.shrink(moved);
                }
            }
            if (!stack.isEmpty()) merged.add(stack);
        }
        // A stable sort keeps the first-seen order of different component variants of one item.
        merged.sort(Comparator.comparing((ItemStack s) -> BuiltInRegistries.ITEM.getKey(s.getItem()).toString()));
        for (int i = 0; i < target.getContainerSize(); i++) target.setItem(i, i < merged.size() ? merged.get(i) : ItemStack.EMPTY);
        target.setChanged();
    }

    /** The rows on screen: visible slot i is storage slot firstRow*9+i. Only the server has one. */
    private final class Window implements Container {
        private int at(int slot) { return storageSlot(slot); }
        @Override public int getContainerSize() { return shown * 9; }
        @Override public boolean isEmpty() {
            for (int i = 0; i < getContainerSize(); i++) if (!getItem(i).isEmpty()) return false;
            return true;
        }
        @Override public ItemStack getItem(int slot) { return at(slot) < size ? storage.getItem(at(slot)) : ItemStack.EMPTY; }
        @Override public ItemStack removeItem(int slot, int amount) { return at(slot) < size ? storage.removeItem(at(slot), amount) : ItemStack.EMPTY; }
        @Override public ItemStack removeItemNoUpdate(int slot) { return at(slot) < size ? storage.removeItemNoUpdate(at(slot)) : ItemStack.EMPTY; }
        @Override public void setItem(int slot, ItemStack stack) { if (at(slot) < size) storage.setItem(at(slot), stack); }
        @Override public int getMaxStackSize() { return storage.getMaxStackSize(); }
        @Override public void setChanged() { storage.setChanged(); }
        @Override public boolean stillValid(Player player) { return storage.stillValid(player); }
        @Override public void clearContent() {}
    }
}
