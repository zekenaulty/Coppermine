package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/**
 * One counted cell per physical chest or barrel slot. Duplicate keys are intentional. Only detached,
 * ordinary stacks cross the boundary. The owner is responsible for the live block and transfer permissions.
 */
final class TieredStorageStock {
    private final StorageTier tier;
    private final int[] matrices = new int[StorageMatrixItem.TIER_STACKS.length];
    private final ItemStack[] keys;
    private final int[] counts;
    private int depth = 1;
    private long revision;

    private TieredStorageStock(StorageTier tier) {
        this.tier = tier;
        keys = new ItemStack[tier.slots()];
        Arrays.fill(keys, ItemStack.EMPTY);
        counts = new int[tier.slots()];
    }

    /** Stage the first fitting without touching the old list, including partially filled duplicate stacks. */
    static Optional<TieredStorageStock> from(StorageTier tier, List<ItemStack> legacy) {
        if (tier == StorageTier.WOOD || legacy.size() != tier.slots()) return Optional.empty();
        var stock = new TieredStorageStock(tier);
        for (int slot = 0; slot < legacy.size(); slot++) {
            var stack = legacy.get(slot);
            if (stack.isEmpty()) continue;
            if (!ordinary(stack)) return Optional.empty();
            stock.keys[slot] = stack.copyWithCount(1);
            stock.counts[slot] = stack.getCount();
        }
        return Optional.of(stock);
    }

    /** Candidate for the next in-place kit. Only the owner can publish it in place of the old store. */
    Optional<TieredStorageStock> upgrade(StorageTier next) {
        if (next == null || tier.next() != next) return Optional.empty();
        return Optional.of(copyFor(next));
    }

    private TieredStorageStock copyFor(StorageTier next) {
        var larger = new TieredStorageStock(next);
        System.arraycopy(matrices, 0, larger.matrices, 0, matrices.length);
        larger.depth = depth;
        for (int slot = 0; slot < size(); slot++) {
            larger.keys[slot] = keys[slot].copy();
            larger.counts[slot] = counts[slot];
        }
        return larger;
    }

    int size() { return keys.length; }
    long revision() { return revision; }
    int stacksPerSlot() { return depth; }
    int matrixCount(int grade) { return matrices[grade]; }
    int count(int slot) { return counts[slot]; }

    // Even 99 × 16,126,385 fits one int. A sum over 126 cells needs a long.
    int capacity(ItemStack stack) {
        return stack.isEmpty() ? 0 : Math.multiplyExact(depth, stack.getMaxStackSize());
    }

    long total(ItemStack stack) {
        long total = 0;
        for (int slot = 0; slot < size(); slot++) {
            if (matches(slot, stack)) total += counts[slot];
        }
        return total;
    }

    int nextGrade() {
        for (int i = 0; i < matrices.length; i++) {
            if (matrices[i] < StorageMatrixItem.sockets(i)) return i;
        }
        return matrices.length;
    }

    int highestGrade() {
        for (int i = matrices.length - 1; i >= 0; i--) {
            if (matrices[i] != 0) return i;
        }
        return -1;
    }

    private static ItemStack fitting(int grade) {
        return new ItemStack(ProjectTableContent.MATRICES.get(grade).get());
    }

    /** Caller charges exactly the returned number. A grade counter cannot preserve a customized fitting. */
    int install(ItemStack offered) {
        int grade = nextGrade();
        if (grade == matrices.length || !ordinary(offered)
                || !ItemStack.isSameItemSameComponents(offered, fitting(grade))) return 0;
        int added = Math.min(offered.getCount(), StorageMatrixItem.sockets(grade) - matrices[grade]);
        matrices[grade] += added;
        depth += added * StorageMatrixItem.TIER_STACKS[grade];
        revision++;
        return added;
    }

    /** Do not silently shuffle a player's slots to make a refund fit. */
    int blockedSlot() {
        int grade = highestGrade();
        if (grade < 0) return -1;
        int next = depth - StorageMatrixItem.TIER_STACKS[grade];
        for (int slot = 0; slot < size(); slot++) {
            if (counts[slot] > 0 && counts[slot] > (long) next * keys[slot].getMaxStackSize()) return slot;
        }
        return -1;
    }

    /** The last fitting returns the block to a movable ordinary container. Empty it first. */
    int refundBlockedSlot() {
        if (matrices[0] == 1) {
            for (int slot = 0; slot < size(); slot++) if (counts[slot] != 0) return slot;
        }
        return blockedSlot();
    }

    /** Caller must provide room for the refund before ejecting. */
    ItemStack eject() {
        int grade = highestGrade();
        if (grade < 0 || blockedSlot() >= 0) return ItemStack.EMPTY;
        var refund = fitting(grade);
        matrices[grade]--;
        depth -= StorageMatrixItem.TIER_STACKS[grade];
        revision++;
        return refund;
    }

    private static boolean ordinary(ItemStack stack) {
        if (stack.isEmpty() || stack.getMaxStackSize() > 99 || stack.getCount() > stack.getMaxStackSize()
                || ItemStack.validateComponents(stack.getComponents()).isError()) return false;
        // A network-only patch (for instance an unfinished map operation) disappears on save.
        for (var component : stack.getComponentsPatch().entrySet()) {
            if (component.getKey().isTransient()) return false;
        }
        return true;
    }

    private boolean matches(int slot, ItemStack stack) {
        return counts[slot] != 0 && ItemStack.isSameItemSameComponents(keys[slot], stack);
    }

    ItemStack view(int slot) {
        return take(slot, Integer.MAX_VALUE, true);
    }

    ItemStack take(int slot, int amount, boolean simulate) {
        if (slot < 0 || slot >= size() || counts[slot] == 0 || amount <= 0) return ItemStack.EMPTY;
        int units = Math.min(amount, Math.min(counts[slot], keys[slot].getMaxStackSize()));
        var taken = keys[slot].copyWithCount(units);
        if (!simulate) {
            counts[slot] -= units;
            if (counts[slot] == 0) keys[slot] = ItemStack.EMPTY;
            revision++;
        }
        return taken;
    }

    private void add(int slot, ItemStack stack, int units) {
        if (counts[slot] == 0) keys[slot] = stack.copyWithCount(1);
        counts[slot] += units;
    }

    private static ItemStack remainder(ItemStack stack, int accepted) {
        if (accepted == 0) return stack;
        return accepted == stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - accepted);
    }

    /** One explicitly addressed cell. Never treat a previous simulation as a reservation. */
    ItemStack insertAt(int slot, ItemStack stack, boolean simulate) {
        if (slot < 0 || slot >= size() || !ordinary(stack)) return stack;
        int limit = capacity(stack);
        if (counts[slot] == 0) {
            for (int i = 0; i < size(); i++) {
                if (counts[i] < limit && matches(i, stack)) return stack;
            }
        } else if (!matches(slot, stack)) return stack;
        if (counts[slot] >= limit) return stack;
        int accepted = Math.min(limit - counts[slot], stack.getCount());
        if (!simulate && accepted > 0) {
            add(slot, stack, accepted);
            revision++;
        }
        return remainder(stack, accepted);
    }

    private record Addition(int slot, int units) {}

    /** One server-thread attempt against the same store and revision, even if the offer was refused. */
    final class Offer {
        private final long start = revision;
        private final ItemStack expected;
        private final List<Addition> additions;
        private final int accepted;
        private boolean spent;

        private Offer(ItemStack stack, List<Addition> additions, int accepted) {
            this.expected = stack.copy();
            this.additions = additions;
            this.accepted = accepted;
        }

        int accepted() { return accepted; }

        ItemStack commit(TieredStorageStock current, ItemStack stack) {
            if (spent) return stack;
            spent = true;
            if (current != TieredStorageStock.this || start != revision || accepted == 0
                    || !ItemStack.matches(expected, stack) || !ordinary(stack)) return stack;
            for (var a : additions) {
                if (counts[a.slot] > 0 && !matches(a.slot, stack)) return stack;
                if (a.units > capacity(stack) - counts[a.slot]) return stack;
            }
            for (var a : additions) add(a.slot, expected, a.units);
            revision++;
            return remainder(stack, accepted);
        }
    }

    /** Plan the entire offer before touching any cell. A normal input fits in at most one new cell. */
    Offer plan(ItemStack stack, boolean exact) {
        if (!ordinary(stack)) return new Offer(stack, List.of(), 0);
        int limit = capacity(stack), left = stack.getCount(), empty = -1;
        var additions = new ArrayList<Addition>();
        for (int i = 0; i < size() && left > 0; i++) {
            if (counts[i] == 0 && empty < 0) empty = i;
            if (counts[i] >= limit || !matches(i, stack)) continue;
            int units = Math.min(left, limit - counts[i]);
            additions.add(new Addition(i, units));
            left -= units;
        }
        if (left > 0 && empty >= 0) {
            additions.add(new Addition(empty, left));
            left = 0;
        }
        if (exact && left > 0) return new Offer(stack, List.of(), 0);
        return new Offer(stack, additions, stack.getCount() - left);
    }

    ItemStack insert(ItemStack stack, boolean simulate) {
        var offer = plan(stack, false);
        return simulate ? remainder(stack, offer.accepted()) : offer.commit(this, stack);
    }

    /** Consecutive offers in a golem payout must see the earlier writes in the same batch. */
    final class Deposit {
        private final long start = revision;
        private final TieredStorageStock staged = copyFor(tier);

        ItemStack insert(ItemStack stack) { return staged.insert(stack, false); }
        boolean current() { return revision == start; }

        void publish() {
            if (!current()) throw new IllegalStateException("Stale storage deposit");
            if (staged.revision != 0) replaceCells(staged);
        }

        boolean changed() { return staged.revision != 0; }
    }

    /** Merge only identical variants. Work is bounded by physical addresses, even for a full Industrial store. */
    void sort() {
        var order = new ArrayList<Integer>();
        for (int i = 0; i < size(); i++) if (counts[i] > 0) order.add(i);
        order.sort(Comparator.comparing(i -> BuiltInRegistries.ITEM.getKey(keys[i].getItem()).toString()));
        var sorted = new TieredStorageStock(tier);
        int end = 0;
        for (int source : order) {
            int remaining = counts[source], limit = capacity(keys[source]);
            for (int i = 0; i < end && remaining > 0; i++) {
                if (!sorted.matches(i, keys[source])) continue;
                int moved = Math.min(remaining, limit - sorted.counts[i]);
                sorted.counts[i] += moved;
                remaining -= moved;
            }
            if (remaining > 0) sorted.add(end++, keys[source], remaining);
        }
        replaceCells(sorted);
    }

    private void replaceCells(TieredStorageStock source) {
        System.arraycopy(source.keys, 0, keys, 0, size());
        System.arraycopy(source.counts, 0, counts, 0, size());
        revision++;
    }

    private static final int VERSION = 1;
    private static final Set<String> FIELDS = Set.of("Version", "Size", "Matrices", "Cells");
    private static final Set<String> CELL_FIELDS = Set.of("Slot", "Count", "Item");

    /** The ordinary list owns storage before the first fitting and after the last refund. */
    CompoundTag save(HolderLookup.Provider registries) {
        if (highestGrade() < 0) throw new IllegalStateException("Cannot save an unfitted matrix inventory");
        var data = new CompoundTag();
        data.putInt("Version", VERSION);
        data.putInt("Size", size());
        data.putIntArray("Matrices", matrices.clone());
        var cells = new ListTag();
        for (int slot = 0; slot < size(); slot++) {
            if (counts[slot] == 0) continue;
            var cell = new CompoundTag();
            cell.putInt("Slot", slot);
            cell.putLong("Count", counts[slot]);
            cell.put("Item", keys[slot].save(registries));
            cells.add(cell);
        }
        data.put("Cells", cells);
        return data;
    }

    /** Validate a detached candidate. On refusal the caller must keep the original payload for recovery. */
    static Optional<TieredStorageStock> load(StorageTier tier, CompoundTag data, HolderLookup.Provider registries) {
        if (tier == StorageTier.WOOD || !data.getAllKeys().equals(FIELDS)
                || !data.contains("Version", Tag.TAG_INT) || data.getInt("Version") != VERSION
                || !data.contains("Size", Tag.TAG_INT) || data.getInt("Size") != tier.slots()
                || !data.contains("Matrices", Tag.TAG_INT_ARRAY)
                || !(data.get("Cells") instanceof ListTag cells) || cells.size() > tier.slots())
            return Optional.empty();

        var stock = new TieredStorageStock(tier);
        int[] grades = data.getIntArray("Matrices");
        if (grades.length != stock.matrices.length || grades[0] == 0) return Optional.empty();
        for (int grade = 0; grade < grades.length; grade++) {
            int paid = grades[grade];
            if (paid < 0 || paid > StorageMatrixItem.sockets(grade)
                    || (paid > 0 && stock.nextGrade() != grade)) return Optional.empty();
            stock.matrices[grade] = paid;
            stock.depth += paid * StorageMatrixItem.TIER_STACKS[grade];
        }

        var ops = registries.createSerializationContext(NbtOps.INSTANCE);
        for (var entry : cells) {
            if (!(entry instanceof CompoundTag cell) || !cell.getAllKeys().equals(CELL_FIELDS)
                    || !cell.contains("Slot", Tag.TAG_INT) || !cell.contains("Count", Tag.TAG_LONG)
                    || !(cell.get("Item") instanceof CompoundTag item)) return Optional.empty();
            int slot = cell.getInt("Slot");
            long units = cell.getLong("Count");
            if (slot < 0 || slot >= stock.size() || stock.counts[slot] != 0 || units <= 0) return Optional.empty();
            var decoded = ItemStack.STRICT_CODEC.parse(ops, item).result();
            if (decoded.isEmpty()) return Optional.empty();
            var key = decoded.get();
            if (!ordinary(key) || key.getCount() != 1 || units > stock.capacity(key)) return Optional.empty();
            // The stack codec can default a malformed count to one or discard unknown fields.
            // A lossy round trip must leave the entire original payload with the caller.
            if (!key.save(registries).equals(item)) return Optional.empty();
            stock.keys[slot] = key;
            stock.counts[slot] = (int) units;
        }
        return Optional.of(stock);
    }
}
