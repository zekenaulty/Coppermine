package dev.zythis.coppermine;

import java.util.IdentityHashMap;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.wrapper.InvWrapper;

/** A physical slot per counted address. A captured port stays bound to one installation. */
public final class TieredStoragePort implements IItemHandler {
    private final TieredStorageEntity storage;
    private final TieredStorageStock stock;
    private final long lifetime;

    private TieredStoragePort(TieredStorageEntity storage) {
        this.storage = storage;
        this.stock = storage.stock();
        this.lifetime = storage.galleryLifetime();
    }

    static IItemHandler of(TieredStorageEntity storage) {
        if (!storage.available()) return null;
        if (!storage.protectedStock()) return new Ordinary(storage);
        return storage.stock() == null ? null : new TieredStoragePort(storage);
    }

    /** Preserve InvWrapper semantics while unfitted. A refund cannot revive a pre-fit handle. */
    static final class Ordinary extends InvWrapper {
        private final TieredStorageEntity storage;
        private final long lifetime;

        private Ordinary(TieredStorageEntity storage) {
            super(storage);
            this.storage = storage;
            this.lifetime = storage.galleryLifetime();
        }

        boolean live() {
            return lifetime == storage.galleryLifetime() && !storage.protectedStock() && storage.available();
        }

        @Override public boolean equals(Object other) {
            return other instanceof Ordinary raw && storage == raw.storage && lifetime == raw.lifetime;
        }
        @Override public int hashCode() { return 31 * storage.hashCode() + Long.hashCode(lifetime); }

        @Override public int getSlots() { return live() ? super.getSlots() : 0; }
        @Override public int getSlotLimit(int slot) { return live() ? super.getSlotLimit(slot) : 0; }
        @Override public boolean isItemValid(int slot, ItemStack stack) {
            return live() && super.isItemValid(slot, stack);
        }
        @Override public ItemStack getStackInSlot(int slot) {
            return live() ? super.getStackInSlot(slot) : ItemStack.EMPTY;
        }
        @Override public void setStackInSlot(int slot, ItemStack stack) {
            if (live()) super.setStackInSlot(slot, stack);
        }
        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return live() ? super.insertItem(slot, stack, simulate) : stack;
        }
        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return live() ? super.extractItem(slot, amount, simulate) : ItemStack.EMPTY;
        }
    }

    private boolean live() {
        return storage.stock() == stock && storage.galleryLifetime() == lifetime && storage.available();
    }

    @Override public int getSlots() { return live() ? stock.size() : 0; }

    private boolean valid(int slot) { return slot >= 0 && slot < stock.size() && live(); }

    @Override public ItemStack getStackInSlot(int slot) {
        return valid(slot) ? stock.view(slot) : ItemStack.EMPTY;
    }

    @Override public int getSlotLimit(int slot) {
        if (!valid(slot)) return 0;
        var held = stock.view(slot);
        return held.isEmpty() ? 99 * stock.stacksPerSlot() : stock.capacity(held);
    }

    @Override public boolean isItemValid(int slot, ItemStack stack) {
        return valid(slot) && !stack.isEmpty();
    }

    @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (!valid(slot)) return ItemStack.EMPTY;
        var taken = stock.take(slot, amount, simulate);
        if (!simulate && !taken.isEmpty()) storage.stockChanged();
        return taken;
    }

    @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        if (!valid(slot)) return stack;
        return finish(stack, stock.insertAt(slot, stack, simulate), simulate);
    }

    /** For callers that explicitly target the entire inventory, including Create's stacked insertion. */
    public ItemStack insert(ItemStack stack, boolean simulate) {
        if (!live()) return stack;
        return finish(stack, stock.insert(stack, simulate), simulate);
    }

    private ItemStack finish(ItemStack stack, ItemStack left, boolean simulate) {
        if (!simulate && stack.getCount() != left.getCount()) storage.stockChanged();
        return left;
    }

    /** One draft per backing store, even when multiple faces return different port instances. */
    static final class Deposits {
        private record Entry(TieredStoragePort port, TieredStorageStock.Deposit draft) {}
        private final IdentityHashMap<TieredStorageStock, Entry> entries = new IdentityHashMap<>();

        ItemStack offer(TieredStoragePort port, ItemStack stack) {
            if (!port.live()) return stack;
            return entries.computeIfAbsent(port.stock, s -> new Entry(port, s.new Deposit())).draft.insert(stack);
        }

        boolean publish() {
            for (var entry : entries.values()) {
                if (!entry.port.live() || !entry.draft.current()) return false;
            }
            // No external handler calls or neighbour updates between validation and the last copy.
            for (var entry : entries.values()) entry.draft.publish();
            return true;
        }

        void notifyStores() {
            for (var entry : entries.values()) {
                if (entry.draft.changed() && entry.port.live()) entry.port.storage.stockChanged();
            }
        }
    }

    /** Match with the reader's existing predicate, then count the entire matched address. */
    static int quantity(IItemHandler handler, int slot, ItemStack visible) {
        if (handler instanceof ConduitItemRouting.Filtered filter) return filter.quantity(slot, visible);
        if (handler instanceof TieredStoragePort port) return port.valid(slot) ? port.stock.count(slot) : 0;
        return visible.getCount();
    }
}
