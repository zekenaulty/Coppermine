package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Locale;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.SimpleContainerData;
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
    /** Return a single fitting, subject to the server's space and access checks. */
    public static final int EJECT = 2;
    /** Shows rows from SCROLL+n, the scrollbar's request. */
    public static final int SCROLL = 1000;

    private final TieredStorageEntity storage; // null on the client
    private final Player owner;
    private final TieredStorageStock stock; // captured once, never follow a replacement
    private final long lifetime;
    private boolean closed;
    private final int size, rows, shown;
    private final DataSlot firstRow = DataSlot.standalone();
    /** One bit per row holding a match for Find, so the scrollbar can mark rows the client can't see. 14 rows fit. */
    private final DataSlot found = DataSlot.standalone();
    private String query = "";
    // Signed 16-bit menu words. Two for depth, one each for grade and blocked slot (both +1).
    // Each visible address then has a two-word quantity and a three-word whole-store item total.
    private static final int HEADER = 4, WORDS = 5;
    private final SimpleContainerData counts;
    private int countedRow = -1;
    private long countedRevision;

    public TieredStorageMenu(int id, Inventory inventory, RegistryFriendlyByteBuf data) {
        this(id, inventory, null, data.readVarInt());
    }

    TieredStorageMenu(int id, Inventory inventory, TieredStorageEntity storage) {
        this(id, inventory, storage, storage.slots());
    }

    private TieredStorageMenu(int id, Inventory inventory, TieredStorageEntity storage, int size) {
        super(TieredStorageContent.MENU.get(), id);
        this.storage = storage;
        owner = inventory.player;
        stock = storage == null ? null : storage.stock();
        lifetime = storage == null ? 0 : storage.galleryLifetime();
        this.size = size;
        rows = Math.ceilDiv(size, 9);
        shown = Math.min(rows, VISIBLE_ROWS);
        Container view = storage != null ? new Window() : new SimpleContainer(shown * 9);
        if (storage != null) storage.startOpen(inventory.player);
        for (int row = 0; row < shown; row++)
            for (int column = 0; column < 9; column++)
                addSlot(new Slot(view, row * 9 + column, 8 + column * 18, 18 + row * 18) {
                    @Override public boolean mayPickup(Player player) { return !fitted() && super.mayPickup(player); }
                    @Override public boolean mayPlace(ItemStack stack) { return !fitted() && super.mayPlace(stack); }
                });
        int top = 31 + shown * 18; // the vanilla chest layout
        for (int row = 0; row < 3; row++)
            for (int column = 0; column < 9; column++)
                addSlot(new Slot(inventory, 9 + row * 9 + column, 8 + column * 18, top + row * 18));
        for (int column = 0; column < 9; column++) addSlot(new Slot(inventory, column, 8 + column * 18, top + 58));
        addDataSlot(firstRow);
        addDataSlot(found);
        // The opening buffer still carries only size. The client accepts the optional trailing words.
        // Ordinary server menus need not send hundreds of empty properties.
        counts = new SimpleContainerData(HEADER + shown * 9 * WORDS);
        if (storage == null || stock != null) addDataSlots(counts);
        refreshCounts();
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

    public boolean fitted() { return stock != null || counts.get(2) != 0; }
    public int depth() { return fitted() ? pair(0) : 1; }
    public int highestGrade() { return counts.get(2) - 1; }
    public int blockedSlot() { return counts.get(3) - 1; }
    public boolean lastFitting() { return depth() == 1 + StorageMatrixItem.TIER_STACKS[0]; }
    public boolean roomForRefund() {
        if (highestGrade() < 0) return false;
        var inventory = owner.getInventory();
        var fitting = new ItemStack(ProjectTableContent.MATRICES.get(highestGrade()).get());
        return inventory.getFreeSlot() >= 0 || inventory.getSlotWithRemainingSpace(fitting) >= 0;
    }
    public int quantity(int visible) {
        return current() ? pair(HEADER + visible * WORDS) : 0;
    }
    public long total(int visible) {
        int at = HEADER + visible * WORDS + 2;
        return current() ? Integer.toUnsignedLong(pair(at)) | (long) (counts.get(at + 2) & 0xffff) << 32 : 0;
    }

    private int pair(int at) { return (counts.get(at) & 0xffff) | (counts.get(at + 1) << 16); }

    private void pair(int at, long value) {
        counts.set(at, (short) value);
        counts.set(at + 1, (short) (value >>> 16));
    }

    private void refreshCounts() {
        if (stock == null || !current() || countedRow == firstRow() && countedRevision == stock.revision()) return;
        pair(0, stock.stacksPerSlot());
        counts.set(2, stock.highestGrade() + 1);
        counts.set(3, stock.refundBlockedSlot() + 1);
        for (int i = 0; i < shown * 9; i++) {
            int slot = storageSlot(i), at = HEADER + i * WORDS;
            int units = storage.quantity(slot);
            long total = units == 0 ? 0 : stock.total(storage.display(slot));
            pair(at, units);
            pair(at + 2, total);
            counts.set(at + 4, (short) (total >>> 32));
        }
        countedRow = firstRow();
        countedRevision = stock.revision();
    }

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
        if (storage != null && current() && !query.isEmpty())
            for (int i = 0; i < size; i++)
                if (matches(storage.display(i), query)) mask |= 1 << (i / 9);
        found.set(mask);
    }

    /** Scrolls so the given row is on screen, as near the top as the last page allows. */
    private void show(int row) {
        firstRow.set(Math.clamp(row, 0, positions() - 1));
        refreshCounts();
    }

    /** The first marked row below the screen, else the first marked row of all; -1 when nothing matches. */
    private int nextFoundRow() {
        int mask = found.get();
        if (mask == 0) return -1;
        int below = mask & -(1 << (firstRow.get() + shown));
        return Integer.numberOfTrailingZeros(below != 0 ? below : mask);
    }

    @Override public void broadcastChanges() {
        // Hoppers and other players change the contents, so the marked rows follow them.
        refreshCounts();
        if (storage != null && !query.isEmpty()) refreshFound();
        super.broadcastChanges();
    }

    @Override public void sendAllDataToRemote() {
        refreshCounts();
        super.sendAllDataToRemote();
    }

    @Override public boolean clickMenuButton(Player player, int id) {
        if (player != owner || !current()) return false;
        if (fitted()) {
            if (!(player instanceof ServerPlayer server) || player.containerMenu != this || !stillValid(player)) return false;
            if (id == SORT || id == EJECT) {
                if (!getCarried().isEmpty()) {
                    server.displayClientMessage(Component.translatable("gui.coppermine.tiered_storage.clear_cursor"), true);
                    return false;
                }
                if (id == EJECT) TieredStorageGuard.refund(server, storage);
                else {
                    stock.sort();
                    storage.stockChanged();
                }
                if (current()) broadcastChanges();
                return true;
            }
        }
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
            show(id - SCROLL);
            return true;
        }
        return false;
    }

    @Override public boolean canDragTo(Slot slot) {
        return (!fitted() || slot.index >= shown * 9) && super.canDragTo(slot);
    }

    @Override public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return (!fitted() || slot.index >= shown * 9) && super.canTakeItemForPickAll(stack, slot);
    }

    @Override public void clicked(int index, int button, ClickType type, Player player) {
        if (player != owner || !current() || index >= slots.size()) return;
        if (!fitted()) {
            super.clicked(index, button, type, player);
            return;
        }
        if (player.containerMenu != this || !stillValid(player)) return;
        // A held preview is never a mutable stack. Vanilla still owns the bag, hotbar and outside clicks.
        if (type == ClickType.QUICK_MOVE) {
            resetQuickCraft();
            if (button == 0 || button == 1) quickMoveStack(player, index);
        } else if (index < 0 || index >= shown * 9) {
            super.clicked(index, button, type, player);
        } else if (type == ClickType.PICKUP && (button == 0 || button == 1) && stock != null) {
            resetQuickCraft();
            pickup(storageSlot(index), button == 1);
        }
    }

    private void pickup(int slot, boolean right) {
        ItemStack cursor = getCarried();
        if (cursor.isEmpty()) {
            int visible = stock.view(slot).getCount();
            ItemStack taken = stock.take(slot, right ? (visible + 1) / 2 : visible, false);
            if (taken.isEmpty()) return;
            setCarried(taken);
        } else {
            int offered = right ? 1 : cursor.getCount();
            int moved = offered - stock.insertAt(slot, cursor.copyWithCount(offered), false).getCount();
            if (moved == 0) return;
            setCarried(cursor.copyWithCount(cursor.getCount() - moved));
        }
        storage.stockChanged();
        broadcastChanges();
    }

    /** A single Shift-click takes at most one ordinary stack, even when the preview still looks full. */
    private void shift(int index) {
        int view = shown * 9;
        if (index < view) {
            int slot = storageSlot(index);
            ItemStack stack = stock.view(slot);
            int before = stack.getCount();
            // This range contains only the player's vanilla inventory slots, never another storage handler.
            if (before == 0 || !moveItemStackTo(stack, view, slots.size(), true)) return;
            stock.take(slot, before - stack.getCount(), false);
        } else {
            Slot source = slots.get(index);
            if (!source.hasItem() || !source.mayPickup(owner)) return;
            ItemStack payment = source.getItem();
            ItemStack left = stock.insert(payment, false);
            if (left.getCount() == payment.getCount()) return;
            source.setByPlayer(left);
        }
        storage.stockChanged();
        broadcastChanges();
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (player != owner || !current() || index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        if (fitted()) {
            if (stock != null && player.containerMenu == this && getCarried().isEmpty() && stillValid(player)) shift(index);
            return ItemStack.EMPTY;
        }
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

    private boolean current() {
        return !closed && (storage == null || storage.available() && storage.galleryLifetime() == lifetime
                && storage.stock() == stock && (stock != null || storage.getContainerSize() == size));
    }

    @Override public boolean stillValid(Player player) {
        if (player != owner || !current()) return false;
        if (storage == null) return true;
        return stock == null ? Container.stillValidBlockEntity(storage, player)
                : player instanceof ServerPlayer server && TieredStorageGuard.canUse(server, storage);
    }

    @Override public void removed(Player player) {
        if (closed || player != owner) return;
        closed = true;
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
        private boolean live(int slot) { return current() && slot >= 0 && slot < getContainerSize() && at(slot) < size; }
        @Override public int getContainerSize() { return shown * 9; }
        @Override public boolean isEmpty() {
            for (int i = 0; i < getContainerSize(); i++) if (!getItem(i).isEmpty()) return false;
            return true;
        }
        @Override public ItemStack getItem(int slot) { return live(slot) ? storage.display(at(slot)) : ItemStack.EMPTY; }
        @Override public ItemStack removeItem(int slot, int amount) {
            return stock == null && live(slot) ? storage.removeItem(at(slot), amount) : ItemStack.EMPTY;
        }
        @Override public ItemStack removeItemNoUpdate(int slot) {
            return stock == null && live(slot) ? storage.removeItemNoUpdate(at(slot)) : ItemStack.EMPTY;
        }
        @Override public void setItem(int slot, ItemStack stack) {
            if (stock == null && live(slot)) storage.setItem(at(slot), stack);
        }
        @Override public boolean canPlaceItem(int slot, ItemStack stack) { return stock == null && live(slot); }
        @Override public int getMaxStackSize() { return storage.getMaxStackSize(); }
        @Override public void setChanged() { if (stock == null && current()) storage.setChanged(); }
        @Override public boolean stillValid(Player player) { return TieredStorageMenu.this.stillValid(player); }
        @Override public void clearContent() {}
    }
}
