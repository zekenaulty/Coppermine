package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

/** Placed generator rack. Only solar and glowstone share the original, disposable buffer. */
public final class RefineryGenerator {
    public static final int LIMIT = 16;
    private final AdvancedRefineryEntity host;
    private final List<Unit> fitted = new ArrayList<>();
    private final int[] dispatched = new int[LIMIT];
    private long window = Long.MIN_VALUE;
    private int passiveEnergy, lastOutput;
    private boolean dispatching;

    /** Keep the actual item, including its name, and one authoritative fuel balance per socket. */
    private record Unit(ItemStack item, PowerGeneratorBlock passive, FuelGeneratorStore fuel) {
        ItemStack packed(HolderLookup.Provider regs) { return fuel == null ? item.copy() : fuel.writeItem(item, regs); }
        int limit() { return fuel == null ? 0 : fuel.rate() * FeNetwork.STEP; }
    }

    RefineryGenerator(AdvancedRefineryEntity host) { this.host = host; }

    public boolean empty() { return fitted.isEmpty(); }
    public int count() { return fitted.size(); }
    boolean dispatching() { return dispatching; }
    boolean hasFuelGenerator() {
        for (var unit : fitted) if (unit.passive == null) return true;
        return false;
    }
    /** The most recently fitted generator: the one Eject returns next. */
    public ItemStack sample() { return empty() ? ItemStack.EMPTY : fitted.getLast().packed(registries()); }
    private HolderLookup.Provider registries() {
        return host.getLevel() == null ? RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY)
                : host.getLevel().registryAccess();
    }
    public int lastOutput() { return lastOutput; }
    public int stored() {
        int total = passiveEnergy;
        for (var unit : fitted) if (unit.fuel != null) total += unit.fuel.energy();
        return total;
    }
    private int passiveRate() {
        int total = 0;
        for (var unit : fitted) if (unit.passive != null) total += unit.passive.fePerTick;
        return total;
    }
    public int rate() {
        int total = passiveRate();
        for (var unit : fitted) if (unit.fuel != null) total += unit.fuel.rate();
        return total;
    }
    private int passiveCapacity() {
        int rate = passiveRate();
        return rate == 0 ? 0 : Math.max(1000, rate * FeNetwork.STEP * 4);
    }
    int capacity() {
        int total = passiveCapacity();
        for (var unit : fitted) if (unit.fuel != null) total += unit.fuel.capacity();
        return total;
    }

    boolean accepts(ItemStack stack) {
        if (dispatching || host.isRemoved() || host.portable() || count() >= LIMIT || !PowerContent.isGenerator(stack)) return false;
        if (FuelGeneratorStore.tier(stack) < 0) return true;
        return host.getLevel() != null && (!stack.has(FanModuleContent.CARGO.get()) || stack.getCount() == 1)
                && FuelGeneratorStore.fromItem(stack, host.getLevel().registryAccess()) != null;
    }

    boolean install(ItemStack stack) {
        if (!accepts(stack)) return false;
        add(stack, registries());
        host.powerChanged();
        return true;
    }

    public ItemStack remove() {
        if (dispatching || empty()) return ItemStack.EMPTY;
        var result = sample();
        fitted.removeLast();
        dispatched[count()] = 0;
        passiveEnergy = Math.min(passiveEnergy, passiveCapacity());
        if (empty()) lastOutput = 0;
        host.powerChanged();
        return result;
    }

    /** The station's regular pause sample can be one tick old when a cable pulls. */
    private boolean fuelEnabled() {
        return hasFuelGenerator() && host.getLevel() instanceof ServerLevel level && !host.table().signals.readPause(level);
    }
    boolean canExtract() { return passiveRate() > 0 || fuelEnabled(); }

    void tick(ServerLevel level) {
        if (empty() || host.portable() || host.isRemoved() || dispatching) return;
        boolean enabled = fuelEnabled();
        int passive = 0, paid = 0;
        for (var unit : fitted) {
            if (unit.passive != null) passive += unit.passive.output(level, host.getBlockPos());
            else if (enabled && unit.fuel != null) paid += unit.fuel.generate();
        }
        int buffered = Math.min(passiveCapacity(), passiveEnergy + passive);
        if (paid > 0 || buffered != passiveEnergy || passive + paid != lastOutput) {
            passiveEnergy = buffered;
            lastOutput = passive + paid;
            host.setChanged();
        }
        if ((level.getGameTime() + host.getBlockPos().asLong()) % FeNetwork.STEP != 0) return;
        int offer = draw(Integer.MAX_VALUE, true, enabled);
        if (offer == 0) return;
        // External receivers can call back into our FE capability. Only debit what they actually accept.
        dispatching = true;
        try {
            int sent = FeNetwork.push(level, host.getBlockPos(), offer, false);
            if (sent < offer) sent += host.batteries.receive(offer - sent, false);
            draw(sent, false, enabled);
        } finally {
            dispatching = false;
        }
    }

    int extract(int max, boolean simulate) {
        if (max <= 0 || dispatching || host.portable() || host.isRemoved()) return 0;
        return draw(max, simulate, fuelEnabled());
    }

    /** Use the shared solar/glowstone buffer first, then the fitted generators in installation order. */
    private int draw(int max, boolean simulate, boolean enabled) {
        int sent = Math.min(max, passiveEnergy);
        if (!simulate) passiveEnergy -= sent;
        if (enabled && sent < max) {
            // Cable pulls and the scheduled push spend the same five-tick allowance per fuel generator.
            long now = Math.floorDiv(host.getLevel().getGameTime(), FeNetwork.STEP);
            for (int i = 0; i < count() && sent < max; i++) {
                var unit = fitted.get(i);
                if (unit.fuel == null) continue;
                int left = unit.limit() - (window == now ? dispatched[i] : 0);
                int taken = unit.fuel.extract(Math.min(max - sent, left), simulate);
                sent += taken;
                if (!simulate && taken > 0) {
                    if (window != now) {
                        Arrays.fill(dispatched, 0);
                        window = now;
                    }
                    dispatched[i] += taken;
                }
            }
        }
        if (!simulate && sent > 0) host.setChanged();
        return sent;
    }

    void write(CompoundTag tag, HolderLookup.Provider regs) {
        if (empty()) return;
        var data = new CompoundTag();
        var items = new ListTag();
        for (var unit : fitted) items.add(unit.packed(regs).save(regs));
        data.put("Items", items);
        if (passiveEnergy > 0) data.putInt("Energy", passiveEnergy);
        if (hasFuelGenerator() && window != Long.MIN_VALUE) {
            data.putLong("LastWindow", window);
            data.putIntArray("Dispatched", Arrays.copyOf(dispatched, count()));
        }
        tag.put("InstalledGenerator", data);
    }

    void read(CompoundTag tag, HolderLookup.Provider regs) {
        fitted.clear();
        var data = tag.getCompound("InstalledGenerator");
        // Saves from before the rack held one generator under "Item".
        if (data.contains("Item", Tag.TAG_COMPOUND)) add(ItemStack.parseOptional(regs, data.getCompound("Item")), regs);
        for (var entry : data.getList("Items", Tag.TAG_COMPOUND)) add(ItemStack.parseOptional(regs, (CompoundTag) entry), regs);
        passiveEnergy = Math.clamp(data.getInt("Energy"), 0, passiveCapacity());
        window = data.contains("LastWindow", Tag.TAG_LONG) ? data.getLong("LastWindow") : Long.MIN_VALUE;
        Arrays.fill(dispatched, 0);
        var amounts = data.getIntArray("Dispatched");
        for (int i = 0; i < Math.min(count(), amounts.length); i++)
            dispatched[i] = Math.clamp(amounts[i], 0, fitted.get(i).limit());
        lastOutput = 0;
    }
    private void add(ItemStack stack, HolderLookup.Provider regs) {
        if (count() >= LIMIT || !PowerContent.isGenerator(stack)) return;
        var item = stack.copyWithCount(1);
        var passive = ((BlockItem) item.getItem()).getBlock() instanceof PowerGeneratorBlock g ? g : null;
        var fuel = passive == null ? FuelGeneratorStore.fromItem(item, regs) : null;
        // A saved fuel item with unknown data stays intact and ejectable, but cannot generate.
        if (fuel != null) item.remove(FanModuleContent.CARGO.get());
        fitted.add(new Unit(item, passive, fuel));
    }
}
