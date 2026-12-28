package dev.zythis.coppermine;

import java.util.Arrays;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * A conduit port's built-in filter. Every face has one for what it inserts and one for what it extracts, at no cost.
 * An empty filter passes everything. With samples it is an allow list, or a deny list when {@link #deny} is set.
 * {@link #matchComponents} also compares data such as enchantments and damage. With {@link #limit} a sample's
 * count is a stock level: an insert filter fills the target up to it, an extract filter leaves that much behind.
 */
public final class ConduitFilter {
    public static final int SIZE = 9;
    /** Fluid samples default to one bucket as their stock level. */
    public static final int BUCKET = 1000;
    public final ItemStack[] items = new ItemStack[SIZE];
    public final FluidStack[] fluids = new FluidStack[SIZE];
    public boolean deny, matchComponents, limit;

    public ConduitFilter() { clear(); }

    public void clear() {
        Arrays.fill(items, ItemStack.EMPTY);
        Arrays.fill(fluids, FluidStack.EMPTY);
        deny = matchComponents = limit = false;
    }

    public boolean emptyItems() {
        for (var s : items) if (!s.isEmpty()) return false;
        return true;
    }

    public boolean emptyFluids() {
        for (var s : fluids) if (!s.isEmpty()) return false;
        return true;
    }

    /** Compare extraction behavior at edit time. Slot order matters only for the first matching reserve. */
    boolean equivalent(ConduitFilter other, ConduitDomain domain) {
        boolean item = domain == ConduitDomain.ITEM;
        boolean empty = item ? emptyItems() : emptyFluids();
        boolean otherEmpty = item ? other.emptyItems() : other.emptyFluids();
        if (empty || otherEmpty) return empty == otherEmpty;
        return deny == other.deny && matchComponents == other.matchComponents
                && agreesOnSamples(other, item) && other.agreesOnSamples(this, item);
    }

    private boolean agreesOnSamples(ConduitFilter other, boolean item) {
        if (item) {
            for (var s : items)
                if (!s.isEmpty() && (test(s) != other.test(s) || level(s) != other.level(s))) return false;
        } else {
            for (var s : fluids)
                if (!s.isEmpty() && (test(s) != other.test(s) || level(s) != other.level(s))) return false;
        }
        return true;
    }

    private boolean same(ItemStack sample, ItemStack s) {
        return matchComponents ? ItemStack.isSameItemSameComponents(sample, s) : ItemStack.isSameItem(sample, s);
    }

    private boolean same(FluidStack sample, FluidStack s) {
        return matchComponents ? FluidStack.isSameFluidSameComponents(sample, s) : FluidStack.isSameFluid(sample, s);
    }

    private ItemStack sample(ItemStack s) {
        for (var g : items) if (!g.isEmpty() && same(g, s)) return g;
        return ItemStack.EMPTY;
    }

    private FluidStack sample(FluidStack s) {
        for (var g : fluids) if (!g.isEmpty() && same(g, s)) return g;
        return FluidStack.EMPTY;
    }

    public boolean test(ItemStack s) {
        if (s.isEmpty()) return false;
        if (emptyItems()) return true;
        return sample(s).isEmpty() == deny;
    }

    public boolean test(FluidStack s) {
        if (s.isEmpty()) return false;
        if (emptyFluids()) return true;
        return sample(s).isEmpty() == deny;
    }

    /** The stock level a limiting allow list sets for this item, or -1 when nothing limits it. */
    public int level(ItemStack s) {
        if (!limit || deny) return -1;
        var g = sample(s);
        return g.isEmpty() ? -1 : g.getCount();
    }

    public int level(FluidStack s) {
        if (!limit || deny) return -1;
        var g = sample(s);
        return g.isEmpty() ? -1 : g.getAmount();
    }

    /** How much of this item an inventory holds, counted the way the filter compares. */
    public int held(IItemHandler h, ItemStack like) {
        long n = 0;
        for (int i = 0; i < h.getSlots(); i++) {
            var s = h.getStackInSlot(i);
            if (!s.isEmpty() && same(like, s)) n += TieredStoragePort.quantity(h, i, s);
        }
        return (int) Math.min(n, Integer.MAX_VALUE);
    }

    public int held(IFluidHandler h, FluidStack like) {
        int n = 0;
        for (int i = 0; i < h.getTanks(); i++) {
            var s = h.getFluidInTank(i);
            if (!s.isEmpty() && same(like, s)) n += s.getAmount();
        }
        return n;
    }

    /** How many of {@code s} a target may take through an insert filter: 0 when refused. */
    public int room(IItemHandler target, ItemStack s) {
        if (!test(s)) return 0;
        int level = level(s);
        return level < 0 ? s.getCount() : Math.max(0, Math.min(s.getCount(), level - held(target, s)));
    }

    public int room(IFluidHandler target, FluidStack s) {
        if (!test(s)) return 0;
        int level = level(s);
        return level < 0 ? s.getAmount() : Math.max(0, Math.min(s.getAmount(), level - held(target, s)));
    }

    /** How many of {@code s} may leave a source through an extract filter: 0 when refused. */
    public int spare(IItemHandler source, ItemStack s) {
        if (!test(s)) return 0;
        int level = level(s);
        return level < 0 ? s.getCount() : Math.max(0, Math.min(s.getCount(), held(source, s) - level));
    }

    public int spare(IFluidHandler source, FluidStack s) {
        if (!test(s)) return 0;
        int level = level(s);
        return level < 0 ? s.getAmount() : Math.max(0, Math.min(s.getAmount(), held(source, s) - level));
    }

    public boolean isDefault() {
        return emptyItems() && emptyFluids() && !deny && !matchComponents && !limit;
    }

    public CompoundTag save(HolderLookup.Provider r) {
        var tag = new CompoundTag();
        if (deny) tag.putBoolean("Deny", true);
        if (matchComponents) tag.putBoolean("Components", true);
        if (limit) tag.putBoolean("Limit", true);
        var items = new ListTag();
        var fluids = new ListTag();
        for (int i = 0; i < SIZE; i++) {
            if (!this.items[i].isEmpty()) {
                var e = (CompoundTag) this.items[i].save(r, new CompoundTag());
                e.putByte("Slot", (byte) i);
                items.add(e);
            }
            if (!this.fluids[i].isEmpty()) {
                var e = (CompoundTag) this.fluids[i].save(r, new CompoundTag());
                e.putByte("Slot", (byte) i);
                fluids.add(e);
            }
        }
        if (!items.isEmpty()) tag.put("Items", items);
        if (!fluids.isEmpty()) tag.put("Fluids", fluids);
        return tag;
    }

    public void load(CompoundTag tag, HolderLookup.Provider r) {
        clear();
        deny = tag.getBoolean("Deny");
        matchComponents = tag.getBoolean("Components");
        limit = tag.getBoolean("Limit");
        for (var t : tag.getList("Items", Tag.TAG_COMPOUND)) {
            var e = (CompoundTag) t;
            int slot = e.getByte("Slot");
            if (slot >= 0 && slot < SIZE) items[slot] = ItemStack.parseOptional(r, e);
        }
        for (var t : tag.getList("Fluids", Tag.TAG_COMPOUND)) {
            var e = (CompoundTag) t;
            int slot = e.getByte("Slot");
            if (slot >= 0 && slot < SIZE) fluids[slot] = FluidStack.parseOptional(r, e);
        }
    }
}
