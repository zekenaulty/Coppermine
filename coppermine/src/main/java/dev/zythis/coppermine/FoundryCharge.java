package dev.zythis.coppermine;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** A single manual batch. Only the controller persists this record, including the reserved result. */
final class FoundryCharge {
    static final int BLOCKS = 4, WATER = 1000, HEAT_STEPS = 64, QUENCH_RATE = 25;
    static final int TURN = 20 * 60; // RPM-ticks
    enum Phase { IDLE, MELT, TIP, QUENCH, FAULT }

    private Phase phase = Phase.IDLE;
    private int iron, water, heat;
    private float travel;
    private ItemStack mold = ItemStack.EMPTY, casting = ItemStack.EMPTY;
    private CompoundTag rejected;

    Phase phase() { return phase; }
    boolean idle() { return phase == Phase.IDLE; }
    boolean loaded() { return iron > 0 || water > 0 || !mold.isEmpty() || !casting.isEmpty() || !idle(); }
    boolean full() { return idle() && !casting.isEmpty(); }
    boolean fitted() { return !mold.isEmpty(); }
    int iron() { return iron; }
    int water() { return water; }
    int heat() { return heat; }
    float travel() { return travel; }

    boolean fit(ItemStack held) {
        if (!idle() || fitted() || !held.is(FoundryContent.MOLD.get())) return false;
        mold = held.copyWithCount(1);
        return true;
    }

    int addIron(ItemStack held) {
        if (!idle() || !ItemStack.isSameItemSameComponents(held, new ItemStack(Items.IRON_BLOCK))) return 0;
        int accepted = Math.min(BLOCKS - iron, held.getCount());
        iron += accepted;
        return accepted;
    }

    boolean bucket(boolean fill) {
        if (!idle() || water != (fill ? 0 : WATER)) return false;
        water = fill ? WATER : 0;
        return true;
    }

    boolean ready() {
        return idle() && !full() && fitted() && iron == BLOCKS && water == WATER;
    }

    boolean pour() {
        if (!ready()) return false;
        // Metal becomes an inaccessible unfinished casting. The fitted mold and water are locked until cool.
        iron = 0;
        casting = new ItemStack(FoundryContent.BEDPLATE.get());
        phase = Phase.MELT;
        return true;
    }

    /** Called once for each serviced tick. A paid thermal step contributes 4.5 kJ once, irrespective of RPM. */
    void advance(float rpm, boolean paidStep) {
        switch (phase) {
            case MELT -> {
                if (paidStep && ++heat == HEAT_STEPS) phase = Phase.TIP;
            }
            case TIP -> {
                travel = Math.min(2 * TURN, travel + Math.abs(rpm));
                if (travel >= 2 * TURN) phase = Phase.QUENCH;
            }
            case QUENCH -> {
                water -= QUENCH_RATE;
                if (water == 0) {
                    phase = Phase.IDLE;
                    heat = 0;
                    travel = 0;
                }
            }
            default -> {}
        }
    }

    /** Single-item collection never spawns an overflow drop. Unused iron can be recovered from the inlet. */
    ItemStack take(boolean output) {
        if (!idle()) return ItemStack.EMPTY;
        if (output) return casting.split(1);
        int amount = iron;
        iron = 0;
        return amount == 0 ? ItemStack.EMPTY : new ItemStack(Items.IRON_BLOCK, amount);
    }

    ItemStack unfit() { return idle() ? mold.split(1) : ItemStack.EMPTY; }

    CompoundTag save(HolderLookup.Provider regs) {
        if (rejected != null) return rejected.copy();
        var tag = new CompoundTag();
        tag.putString("Phase", phase.name());
        tag.putInt("Iron", iron);
        tag.putInt("Water", water);
        tag.putInt("Heat", heat);
        tag.putFloat("Travel", travel);
        if (fitted()) tag.put("Mold", mold.save(regs));
        if (!casting.isEmpty()) tag.put("Casting", casting.save(regs));
        return tag;
    }

    static FoundryCharge load(CompoundTag tag, HolderLookup.Provider regs) {
        var job = new FoundryCharge();
        if (tag.isEmpty()) return job;
        try {
            job.phase = Phase.valueOf(tag.getString("Phase"));
            job.iron = tag.getInt("Iron");
            job.water = tag.getInt("Water");
            job.heat = tag.getInt("Heat");
            job.travel = tag.getFloat("Travel");
            if (tag.contains("Mold")) job.mold = ItemStack.parse(regs, tag.getCompound("Mold")).orElseThrow();
            if (tag.contains("Casting")) job.casting = ItemStack.parse(regs, tag.getCompound("Casting")).orElseThrow();
            if (job.consistent()) return job;
        } catch (IllegalArgumentException | java.util.NoSuchElementException ignored) {
            // A missing definition or unknown phase must not issue a second product.
        }
        var locked = new FoundryCharge();
        locked.phase = Phase.FAULT;
        locked.rejected = tag.copy();
        return locked;
    }

    private boolean consistent() {
        if (fitted() && (!mold.is(FoundryContent.MOLD.get()) || mold.getCount() != 1)) return false;
        if (!casting.isEmpty() && (!casting.is(FoundryContent.BEDPLATE.get()) || casting.getCount() != 1)) return false;
        if (idle()) return iron >= 0 && iron <= BLOCKS && (water == WATER || water == 0) && heat == 0 && travel == 0;
        if (iron != 0 || !fitted() || casting.isEmpty()) return false;
        return switch (phase) {
            case MELT -> heat >= 0 && heat < HEAT_STEPS && travel == 0 && water == WATER;
            case TIP -> heat == HEAT_STEPS && travel >= 0 && travel < 2 * TURN && water == WATER;
            case QUENCH -> heat == HEAT_STEPS && travel == 2 * TURN && water > 0 && water <= WATER && water % QUENCH_RATE == 0;
            default -> false;
        };
    }
}
