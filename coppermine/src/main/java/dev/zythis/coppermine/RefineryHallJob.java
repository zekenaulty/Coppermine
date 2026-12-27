package dev.zythis.coppermine;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/** The paid lot travels with the original block. A permanent equipment socket has no draw rail. */
final class RefineryHallJob {
    static final int TURN = 20 * 60;
    static final int LENGTH = TURN * 4;
    private ItemStack lot = ItemStack.EMPTY;
    private float travel;
    @Nullable private Tag invalid;

    boolean fault() { return invalid != null; }
    boolean empty() { return lot.isEmpty() && !fault(); }
    boolean ready() { return !lot.isEmpty() && travel == LENGTH; }
    int progress() { return (int) (100 * travel / LENGTH); }

    int start(ProjectTableEntity table, List<ItemStack> bill) {
        if (!empty()) throw new IllegalStateException("Hall is occupied");
        var scratch = table.scratch();
        int missing = RefineryHallBill.debit(scratch, bill);
        if (missing >= 0) return missing;
        lot = RefineryHallBill.output();
        travel = 0;
        // Publish last. Comparator callbacks must see the paid lot with the debited drawer.
        table.applySupply(scratch);
        return -1;
    }

    void turn(float speed) {
        if (!lot.isEmpty() && Float.isFinite(speed)) travel = Math.min(LENGTH, travel + Math.min(256, Math.abs(speed)));
    }

    boolean deliver(ProjectTableEntity table) {
        if (!ready() || table.isRemoved()) return false;
        var scratch = table.scratch();
        if (!scratch.tryDepositOutputsAtomically(List.of(lot))) return false;
        lot = ItemStack.EMPTY;
        travel = 0;
        table.applySupply(scratch);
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
            invalid = module.get("HallDraw").copy();
            return;
        }
        lot = stack;
        travel = done;
    }

    static boolean packed(ItemStack stack) {
        if (!RefineryUpgrade.isRefinery(stack)) return false;
        var cargo = stack.get(FanModuleContent.CARGO.get());
        var data = stack.get(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA);
        return cargo != null && cargo.copyTag().contains("HallDraw")
                || data != null && data.copyTag().getCompound("CopperlineRefiner").contains("HallDraw");
    }

    static final String PLACE_FIRST = "Place the refinery and finish its Hall lot before fitting it to portable equipment.";
}
