package dev.mycraft.copperline;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * The Advanced Refinery's ThermoCell rack (#161): up to {@link #LIMIT} Insulated Thermal Cells of any tier, held on
 * the fitted Solar Hearth's heat node. Each cell is its own heat store with a placed cell's capacity, charge and
 * discharge rates and standby loss. It joins the heat network beside the hearth when the refinery is placed, and the
 * hearth's own portable heat loop on a belt or companion. A cell comes back out with its stored heat in the item, as
 * when a placed cell is broken.
 */
public final class RefineryThermalCells {
    public static final int LIMIT = 16;
    private static final String KEY = "StoredJoules";
    private final AdvancedRefineryEntity host;
    private final List<Cell> fitted = new ArrayList<>();

    final class Cell implements ThermalStore {
        final ItemStack item;
        long joules;
        Cell(ItemStack item, long joules) { this.item = item; this.joules = joules; }
        int multiplier() { return RefineryThermalCells.multiplier(item); }
        @Override public long storedJoules() { return joules; }
        @Override public long capacity() { return SolarThermalNetwork.CELL_CAPACITY_JOULES * multiplier(); }
        @Override public long maxChargeWatts() { return (long) SolarThermalNetwork.CELL_MAX_CHARGE_WATTS * multiplier(); }
        @Override public long maxDischargeWatts() { return (long) SolarThermalNetwork.CELL_MAX_DISCHARGE_WATTS * multiplier(); }
        @Override public long standbyLossJoules() { return SolarThermalNetwork.CELL_STANDBY_LOSS_JOULES * multiplier(); }
        /** The hearth's redstone hold covers its whole rack. */
        @Override public boolean isHoldingReserve() { return host.hearth.isPaused(); }
        @Override public long insertJoules(long amount) {
            long n = Math.min(Math.max(0, amount), capacity() - joules);
            if (n > 0) { joules += n; host.setChanged(); }
            return n;
        }
        @Override public long extractJoules(long amount) {
            long n = Math.min(Math.max(0, amount), joules);
            if (n > 0) { joules -= n; host.setChanged(); }
            return n;
        }
        @Override public void applyNetworkSummary(SolarThermalNetwork.Summary summary) {}
    }

    RefineryThermalCells(AdvancedRefineryEntity host) { this.host = host; }

    public static boolean accepts(ItemStack stack) {
        return stack.getItem() instanceof BlockItem b && b.getBlock() instanceof InsulatedThermalCellBlock;
    }
    private static int multiplier(ItemStack stack) {
        return stack.getItem() instanceof BlockItem b && b.getBlock() instanceof InsulatedThermalCellBlock cell ? cell.multiplier : 1;
    }
    /** The heat a cell item carries, from a placed cell that was broken or a rack that ejected it. */
    public static long charge(ItemStack stack) {
        if (!accepts(stack)) return 0;
        var data = stack.get(FanModuleContent.CARGO.get());
        return data == null ? 0 : Math.clamp(data.copyTag().getLong(KEY), 0, SolarThermalNetwork.CELL_CAPACITY_JOULES * multiplier(stack));
    }

    public boolean empty() { return fitted.isEmpty(); }
    public int count() { return fitted.size(); }
    public ItemStack sample() { return fitted.isEmpty() ? ItemStack.EMPTY : withCharge(fitted.getLast()); }
    public long storedJoules() { long n = 0; for (var c : fitted) n += c.joules; return n; }
    public long capacity() { long n = 0; for (var c : fitted) n += c.capacity(); return n; }
    long maxChargeWatts() { long n = 0; for (var c : fitted) n += c.maxChargeWatts(); return n; }
    /** Watts the rack can give this tick: each cell up to its rate, from the heat it holds. */
    long dischargeWatts() { long n = 0; for (var c : fitted) n += Math.min(c.maxDischargeWatts(), c.joules * 20); return n; }
    List<ThermalStore> stores() { return List.copyOf(fitted); }

    boolean install(ItemStack stack) {
        if (count() >= LIMIT || !accepts(stack)) return false;
        long joules = charge(stack);
        var item = stack.copyWithCount(1);
        var data = item.get(FanModuleContent.CARGO.get());
        if (data != null) {
            var tag = data.copyTag();
            tag.remove(KEY);
            if (tag.isEmpty()) item.remove(FanModuleContent.CARGO.get());
            else item.set(FanModuleContent.CARGO.get(), CustomData.of(tag));
        }
        fitted.add(new Cell(item, joules));
        host.heatChanged();
        return true;
    }

    /** Takes the most recently fitted cell back out, carrying its stored heat. */
    public ItemStack remove() {
        if (empty()) return ItemStack.EMPTY;
        var result = withCharge(fitted.removeLast());
        host.heatChanged();
        return result;
    }

    private static ItemStack withCharge(Cell cell) {
        var out = cell.item.copy();
        if (cell.joules > 0) CustomData.update(FanModuleContent.CARGO.get(), out, tag -> tag.putLong(KEY, cell.joules));
        return out;
    }

    /** Charges cells in fitting order, each up to its own rate for one tick. */
    long insert(long joules) {
        long left = Math.max(0, joules);
        for (var c : fitted) {
            if (left <= 0) break;
            left -= c.insertJoules(Math.min(left, c.maxChargeWatts() / 20));
        }
        return Math.max(0, joules) - left;
    }

    /** Draws cells in reverse fitting order, each up to its own rate for one tick. */
    long extract(long joules) {
        long left = Math.max(0, joules);
        for (int i = fitted.size() - 1; i >= 0 && left > 0; i--) {
            var c = fitted.get(i);
            left -= c.extractJoules(Math.min(left, c.maxDischargeWatts() / 20));
        }
        return Math.max(0, joules) - left;
    }

    void write(CompoundTag tag, HolderLookup.Provider regs) {
        if (empty()) return;
        var list = new ListTag();
        for (var c : fitted) {
            var entry = new CompoundTag();
            entry.put("Item", c.item.save(regs));
            if (c.joules > 0) entry.putLong("Joules", c.joules);
            list.add(entry);
        }
        tag.put("InstalledThermalCells", list);
    }

    void read(CompoundTag tag, HolderLookup.Provider regs) {
        fitted.clear();
        for (var raw : tag.getList("InstalledThermalCells", Tag.TAG_COMPOUND)) {
            var entry = (CompoundTag) raw;
            var item = ItemStack.parseOptional(regs, entry.getCompound("Item"));
            if (fitted.size() >= LIMIT || !accepts(item)) continue;
            var cell = new Cell(item.copyWithCount(1), 0);
            cell.joules = Math.clamp(entry.getLong("Joules"), 0, cell.capacity());
            fitted.add(cell);
        }
    }
}
