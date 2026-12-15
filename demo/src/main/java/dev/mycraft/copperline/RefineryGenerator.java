package dev.mycraft.copperline;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.energy.IEnergyStorage;

/**
 * A solar or glowstone core generator fitted into the Advanced Refinery, which turns the refinery into a power plant:
 * it sends FE out of its sides and bottom into conduits and machines. A solar generator still needs the sky above
 * the refinery; a glowstone core runs day and night.
 */
public final class RefineryGenerator {
    private final AdvancedRefineryEntity host;
    private ItemStack fitted = ItemStack.EMPTY;
    private int energy, lastOutput;

    RefineryGenerator(AdvancedRefineryEntity host) { this.host = host; }

    public boolean empty() { return fitted.isEmpty(); }
    public ItemStack sample() { return fitted.copy(); }
    public int lastOutput() { return lastOutput; }
    private PowerGeneratorBlock block() { return fitted.getItem() instanceof BlockItem b && b.getBlock() instanceof PowerGeneratorBlock g ? g : null; }
    public int rate() { var b = block(); return b == null ? 0 : b.fePerTick; }
    private int buffer() { return Math.max(1000, rate() * FeNetwork.STEP * 4); }

    boolean install(ItemStack stack) {
        if (!empty() || !PowerContent.isGenerator(stack)) return false;
        fitted = stack.copyWithCount(1);
        changed();
        return true;
    }

    public ItemStack remove() {
        if (empty()) return ItemStack.EMPTY;
        var result = fitted.copy();
        fitted = ItemStack.EMPTY;
        energy = lastOutput = 0;
        changed();
        return result;
    }

    private void changed() {
        host.setChanged();
        if (!host.portable() && host.getLevel() instanceof ServerLevel level) {
            FeNetwork.invalidate(level);
            level.updateNeighborsAt(host.getBlockPos(), host.getBlockState().getBlock());
            host.sendData();
        }
    }

    void tick(ServerLevel level) {
        var b = block();
        if (b == null || host.portable()) return;
        int made = b.output(level, host.getBlockPos());
        energy = Math.min(buffer(), energy + made);
        if ((level.getGameTime() + host.getBlockPos().asLong()) % FeNetwork.STEP == 0 && energy > 0)
            energy -= FeNetwork.push(level, host.getBlockPos(), energy, false);
        if (made != lastOutput) { lastOutput = made; host.setChanged(); }
    }

    public final IEnergyStorage port = new IEnergyStorage() {
        @Override public int receiveEnergy(int max, boolean simulate) { return 0; }
        @Override public int extractEnergy(int max, boolean simulate) {
            int n = Math.min(max, energy);
            if (!simulate && n > 0) { energy -= n; host.setChanged(); }
            return n;
        }
        @Override public int getEnergyStored() { return energy; }
        @Override public int getMaxEnergyStored() { return buffer(); }
        @Override public boolean canExtract() { return true; }
        @Override public boolean canReceive() { return false; }
    };

    void write(CompoundTag tag, HolderLookup.Provider regs) {
        if (empty()) return;
        var data = new CompoundTag();
        data.put("Item", fitted.save(regs));
        if (energy > 0) data.putInt("Energy", energy);
        tag.put("InstalledGenerator", data);
    }

    void read(CompoundTag tag, HolderLookup.Provider regs) {
        var data = tag.getCompound("InstalledGenerator");
        var item = ItemStack.parseOptional(regs, data.getCompound("Item"));
        fitted = PowerContent.isGenerator(item) ? item.copyWithCount(1) : ItemStack.EMPTY;
        energy = fitted.isEmpty() ? 0 : Math.max(0, data.getInt("Energy"));
    }
}
