package dev.mycraft.copperline;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * The Advanced Refinery's FE battery rack (#161): up to {@link #LIMIT} batteries of any tier. Each keeps its own
 * charge and moves at most its own rate, exactly as a placed battery does: it is filled by conduits, other sources and
 * the refinery's generator rack, and discharges to consumers on the line, never into another storage. A battery
 * comes back out with its charge in the item, as when a placed battery is broken.
 */
public final class RefineryBatteries {
    public static final int LIMIT = 16;
    private static final String KEY = "StoredEnergy";
    private static final class Cell {
        final ItemStack item;
        int energy;
        Cell(ItemStack item, int energy) { this.item = item; this.energy = energy; }
        PowerBatteryBlock block() { return (PowerBatteryBlock) ((BlockItem) item.getItem()).getBlock(); }
        int capacity() { return block().capacity(); }
        int step() { return block().rate() * FeNetwork.STEP; }
    }
    private final AdvancedRefineryEntity host;
    private final List<Cell> fitted = new ArrayList<>();

    RefineryBatteries(AdvancedRefineryEntity host) { this.host = host; }

    public static boolean accepts(ItemStack stack) {
        return stack.getItem() instanceof BlockItem b && b.getBlock() instanceof PowerBatteryBlock;
    }
    /** The charge a battery item carries, from a placed battery that was broken or a rack that ejected it. */
    public static int charge(ItemStack stack) {
        if (!accepts(stack)) return 0;
        var data = stack.get(FanModuleContent.CARGO.get());
        int cap = ((PowerBatteryBlock) ((BlockItem) stack.getItem()).getBlock()).capacity();
        return data == null ? 0 : Math.clamp(data.copyTag().getInt(KEY), 0, cap);
    }

    public boolean empty() { return fitted.isEmpty(); }
    public int count() { return fitted.size(); }
    public ItemStack sample() { return fitted.isEmpty() ? ItemStack.EMPTY : withCharge(fitted.getLast()); }
    public int stored() { int n = 0; for (var c : fitted) n += c.energy; return n; }
    public int capacity() { long n = 0; for (var c : fitted) n += c.capacity(); return (int) Math.min(Integer.MAX_VALUE, n); }
    /** FE/t the rack can move in or out: the sum of its batteries' rates. */
    public int rate() { int n = 0; for (var c : fitted) n += c.block().rate(); return n; }

    boolean install(ItemStack stack) {
        if (count() >= LIMIT || !accepts(stack)) return false;
        int energy = charge(stack);
        var item = stack.copyWithCount(1);
        strip(item);
        fitted.add(new Cell(item, energy));
        host.powerChanged();
        return true;
    }

    /** Takes the most recently fitted battery back out, carrying its charge. */
    public ItemStack remove() {
        if (empty()) return ItemStack.EMPTY;
        var result = withCharge(fitted.removeLast());
        host.powerChanged();
        return result;
    }

    private static void strip(ItemStack item) {
        var data = item.get(FanModuleContent.CARGO.get());
        if (data == null) return;
        var tag = data.copyTag();
        tag.remove(KEY);
        if (tag.isEmpty()) item.remove(FanModuleContent.CARGO.get());
        else item.set(FanModuleContent.CARGO.get(), CustomData.of(tag));
    }
    private static ItemStack withCharge(Cell cell) {
        var out = cell.item.copy();
        if (cell.energy > 0) CustomData.update(FanModuleContent.CARGO.get(), out, tag -> tag.putInt(KEY, cell.energy));
        return out;
    }

    /** Fills batteries in fitting order, each up to its own rate for one network step. */
    int receive(int max, boolean simulate) {
        int left = Math.max(0, max);
        for (var c : fitted) {
            if (left <= 0) break;
            int n = Math.min(Math.min(left, c.step()), c.capacity() - c.energy);
            if (n <= 0) continue;
            if (!simulate) c.energy += n;
            left -= n;
        }
        int taken = Math.max(0, max) - left;
        if (!simulate && taken > 0) host.setChanged();
        return taken;
    }

    /** Draws batteries in reverse fitting order, each up to its own rate for one network step. */
    int extract(int max, boolean simulate) {
        int left = Math.max(0, max);
        for (int i = fitted.size() - 1; i >= 0 && left > 0; i--) {
            var c = fitted.get(i);
            int n = Math.min(Math.min(left, c.step()), c.energy);
            if (n <= 0) continue;
            if (!simulate) c.energy -= n;
            left -= n;
        }
        int given = Math.max(0, max) - left;
        if (!simulate && given > 0) host.setChanged();
        return given;
    }

    /** Batteries discharge to consumers on the line, like placed batteries, and never into another storage. */
    void tick(ServerLevel level) {
        if (empty() || host.portable()) return;
        if ((level.getGameTime() + host.getBlockPos().asLong()) % FeNetwork.STEP != 0) return;
        int offer = extract(Integer.MAX_VALUE, true);
        if (offer <= 0) return;
        int sent = FeNetwork.push(level, host.getBlockPos(), offer, true);
        if (sent > 0) extract(sent, false);
    }

    void write(CompoundTag tag, HolderLookup.Provider regs) {
        if (empty()) return;
        var list = new ListTag();
        for (var c : fitted) {
            var entry = new CompoundTag();
            entry.put("Item", c.item.save(regs));
            if (c.energy > 0) entry.putInt("Energy", c.energy);
            list.add(entry);
        }
        tag.put("InstalledBatteries", list);
    }

    void read(CompoundTag tag, HolderLookup.Provider regs) {
        fitted.clear();
        for (var raw : tag.getList("InstalledBatteries", Tag.TAG_COMPOUND)) {
            var entry = (CompoundTag) raw;
            var item = ItemStack.parseOptional(regs, entry.getCompound("Item"));
            if (fitted.size() >= LIMIT || !accepts(item)) continue;
            var cell = new Cell(item.copyWithCount(1), 0);
            cell.energy = Math.clamp(entry.getInt("Energy"), 0, cell.capacity());
            fitted.add(cell);
        }
    }
}
