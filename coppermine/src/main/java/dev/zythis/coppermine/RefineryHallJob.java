package dev.zythis.coppermine;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/** The paid lot travels with the original plant, including when packed or carried in a belt. */
final class RefineryHallJob {
    static final int TURN = 20 * 60;
    static final int LENGTH = TURN * 4;
    private ItemStack lot = ItemStack.EMPTY;
    private float travel;
    @Nullable private CompoundTag invalid;

    boolean fault() { return invalid != null; }
    boolean empty() { return lot.isEmpty() && !fault(); }
    boolean ready() { return !lot.isEmpty() && travel == LENGTH; }
    int progress() { return (int) (100 * travel / LENGTH); }

    int start(ProjectTableEntity table, List<ItemStack> bill) {
        if (!empty()) throw new IllegalStateException("Hall is occupied");
        var missing = RefineryHallBill.pay(table, bill);
        if (!missing.isEmpty()) return bill.indexOf(missing);
        lot = RefineryHallBill.output();
        travel = 0;
        return -1;
    }

    void turn(float speed) {
        if (!lot.isEmpty() && Float.isFinite(speed)) travel = Math.min(LENGTH, travel + Math.min(256, Math.abs(speed)));
    }

    boolean deliver(ProjectTableEntity table) {
        if (!ready() || !table.tryDepositOutputsAtomically(List.of(lot))) return false;
        lot = ItemStack.EMPTY;
        travel = 0;
        return true;
    }

    void save(CompoundTag module, HolderLookup.Provider regs) {
        if (empty()) return;
        if (invalid != null) {
            module.put("HallDraw", invalid.copy());
            return;
        }
        var tag = new CompoundTag();
        tag.putFloat("Travel", travel);
        tag.put("Lot", lot.save(regs));
        module.put("HallDraw", tag);
    }

    void load(CompoundTag module, HolderLookup.Provider regs) {
        lot = ItemStack.EMPTY;
        travel = 0;
        invalid = null;
        if (!module.contains("HallDraw")) return;
        var tag = module.getCompound("HallDraw");
        var stack = ItemStack.parseOptional(regs, tag.getCompound("Lot"));
        float done = tag.getFloat("Travel");
        if (!tag.contains("Travel", Tag.TAG_FLOAT) || !Float.isFinite(done) || done < 0 || done > LENGTH
                || !ItemStack.matches(stack, RefineryHallBill.output())) {
            invalid = tag.copy();
            return;
        }
        lot = stack;
        travel = done;
    }
}
