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

/**
 * The Advanced Refinery's generator rack (#161): up to {@link #LIMIT} solar or glowstone core generators, any mix of
 * kinds and tiers, which make the refinery a power plant. It sends FE out of its sides and bottom into conduits and
 * machines, charges the refinery's own battery rack with what nobody takes, and keeps a small buffer. Solar
 * generators still need the sky above the refinery; glowstone cores run day and night.
 */
public final class RefineryGenerator {
    public static final int LIMIT = 16;
    private final AdvancedRefineryEntity host;
    private final List<ItemStack> fitted = new ArrayList<>();
    private int energy, lastOutput;

    RefineryGenerator(AdvancedRefineryEntity host) { this.host = host; }

    public boolean empty() { return fitted.isEmpty(); }
    public int count() { return fitted.size(); }
    /** The most recently fitted generator: the one Eject returns next. */
    public ItemStack sample() { return fitted.isEmpty() ? ItemStack.EMPTY : fitted.getLast().copy(); }
    public int lastOutput() { return lastOutput; }
    public int stored() { return energy; }
    private static PowerGeneratorBlock block(ItemStack stack) {
        return stack.getItem() instanceof BlockItem b && b.getBlock() instanceof PowerGeneratorBlock g ? g : null;
    }
    /** The rack's full output: every generator at its rated FE/t. */
    public int rate() {
        int total = 0;
        for (var stack : fitted) { var b = block(stack); if (b != null) total += b.fePerTick; }
        return total;
    }
    private int buffer() { return Math.max(1000, rate() * FeNetwork.STEP * 4); }

    boolean install(ItemStack stack) {
        if (count() >= LIMIT || !PowerContent.isGenerator(stack)) return false;
        fitted.add(stack.copyWithCount(1));
        changed();
        return true;
    }

    /** Takes the most recently fitted generator back out. The buffer keeps what still fits the smaller rack. */
    public ItemStack remove() {
        if (empty()) return ItemStack.EMPTY;
        var result = fitted.removeLast();
        if (empty()) energy = lastOutput = 0;
        else energy = Math.min(energy, buffer());
        changed();
        return result;
    }

    private void changed() { host.powerChanged(); }

    void tick(ServerLevel level) {
        if (empty() || host.portable()) return;
        int made = 0;
        for (var stack : fitted) { var b = block(stack); if (b != null) made += b.output(level, host.getBlockPos()); }
        energy = Math.min(buffer(), energy + made);
        if ((level.getGameTime() + host.getBlockPos().asLong()) % FeNetwork.STEP == 0 && energy > 0) {
            energy -= FeNetwork.push(level, host.getBlockPos(), energy, false);
            // What the line did not take tops up the refinery's own batteries.
            if (energy > 0) energy -= host.batteries.receive(energy, false);
        }
        if (made != lastOutput) { lastOutput = made; host.setChanged(); }
    }

    /** The buffer is drawn first by anything that pulls FE from the refinery. */
    int extract(int max, boolean simulate) {
        int n = Math.min(Math.max(0, max), energy);
        if (!simulate && n > 0) { energy -= n; host.setChanged(); }
        return n;
    }
    int capacity() { return empty() ? 0 : buffer(); }

    void write(CompoundTag tag, HolderLookup.Provider regs) {
        if (empty()) return;
        var data = new CompoundTag();
        var items = new ListTag();
        for (var stack : fitted) items.add(stack.save(regs));
        data.put("Items", items);
        if (energy > 0) data.putInt("Energy", energy);
        tag.put("InstalledGenerator", data);
    }

    void read(CompoundTag tag, HolderLookup.Provider regs) {
        fitted.clear();
        var data = tag.getCompound("InstalledGenerator");
        // Saves from before the rack held one generator under "Item".
        if (data.contains("Item", Tag.TAG_COMPOUND)) add(ItemStack.parseOptional(regs, data.getCompound("Item")));
        for (var entry : data.getList("Items", Tag.TAG_COMPOUND)) add(ItemStack.parseOptional(regs, (CompoundTag) entry));
        energy = fitted.isEmpty() ? 0 : Math.clamp(data.getInt("Energy"), 0, buffer());
        lastOutput = 0;
    }
    private void add(ItemStack item) {
        if (fitted.size() < LIMIT && PowerContent.isGenerator(item)) fitted.add(item.copyWithCount(1));
    }
}
