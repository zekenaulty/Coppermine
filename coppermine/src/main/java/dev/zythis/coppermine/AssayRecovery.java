package dev.zythis.coppermine;

import java.util.Deque;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;

/** Optional lid-up catches beside the Assay Works. The washer's saved FIFO is the only buffer.
 * The caller supplies the registered Tier V wash socket, even while the site is stopped. */
final class AssayRecovery {
    private AssayRecovery() {}

    private enum Catch {
        TAILS(1, 7), METAL(2, 6);

        final int right, depth;

        Catch(int right, int depth) {
            this.right = right;
            this.depth = depth;
        }

        BlockPos at(WorkshopLot lot) {
            return lot.local(right, 5, depth);
        }
    }

    private static Catch route(ItemStack head) {
        if (head == null || head.isEmpty() || !head.isComponentsPatchEmpty()) return null;
        if (head.is(Items.FLINT) || head.is(Items.CLAY_BALL)) return Catch.TAILS;
        if (head.is(Items.IRON_NUGGET)) return Catch.METAL;
        var id = BuiltInRegistries.ITEM.getKey(head.getItem());
        return id.equals(Copperline.id("gold_fines")) || id.equals(Copperline.id("tin_fines")) ? Catch.METAL : null;
    }

    private static boolean upright(ServerLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        return state.is(Blocks.BARREL) && state.getValue(BarrelBlock.FACING) == Direction.UP;
    }

    private static boolean completeRack(ServerLevel level, WorkshopLot lot) {
        for (var side : Catch.values()) {
            var bin = side.at(lot);
            if (!level.hasChunkAt(bin) || !upright(level, bin)
                    || !(level.getBlockEntity(bin) instanceof BarrelBlockEntity barrel) || barrel.getLootTable() != null) return false;
        }
        return true;
    }

    /** A complete sorting rack draws one charge through the original top hopper.
     * The first occupied slot determines the material. Never reach past a blocked head. */
    static void feed(HydraulicWashingChamberEntity washer, WorkshopLot lot) {
        if (lot == null || !(washer.getLevel() instanceof ServerLevel level)) return;
        var pos = washer.getBlockPos().above();
        var feeder = WorkshopTower.drop(level, pos);
        if (feeder == null || !(level.getBlockEntity(pos.above()) instanceof BarrelBlockEntity supply)
                || supply.getLootTable() != null || feeder.isEmpty() && supply.isEmpty()) return;
        if (!completeRack(level, lot) || !WorkshopSpecialists.active(washer)) return;
        int slot = first(feeder);
        int source = first(supply);
        if (source >= 0) {
            var stack = supply.getItem(source);
            if ((slot < 0 || ItemStack.isSameItemSameComponents(feeder.getItem(slot), stack))
                    && eligible(stack) && washer.itemPort(Direction.UP).isItemValid(0, stack)
                    && WorkshopTower.move(supply, source, feeder)) {
                // The debit can notify neighbors. The two optional bins are outside the tier survey.
                if (WorkshopTower.drop(level, pos) != feeder || !completeRack(level, lot)
                        || !WorkshopSpecialists.active(washer)) return;
                slot = first(feeder);
            }
        }
        if (slot >= 0 && eligible(feeder.getItem(slot))) washer.drawCharge(feeder, slot);
    }

    private static int first(net.minecraft.world.Container from) {
        for (int i = 0; i < from.getContainerSize(); i++) if (!from.getItem(i).isEmpty()) return i;
        return -1;
    }

    private static boolean eligible(ItemStack stack) {
        return WorkshopSpecialists.fines(stack)
            || stack.isComponentsPatchEmpty() && (stack.is(Items.GRAVEL) || stack.is(Items.SAND));
    }

    /** Pure guard for both inspection and extraction below. Losing power or one bin must
     * not turn a recoverable fine into furnace feed. The player's hand remains available. */
    static boolean holds(HydraulicWashingChamberEntity washer, WorkshopLot lot, ItemStack head) {
        if (lot == null || route(head) == null || !(washer.getLevel() instanceof ServerLevel level)
                || !washer.getBlockPos().equals(lot.local(1, 5, 6))) return false;
        var tails = Catch.TAILS.at(lot);
        var metal = Catch.METAL.at(lot);
        return !level.hasChunkAt(tails) || !level.hasChunkAt(metal) || upright(level, tails) || upright(level, metal);
    }

    /** Called once at the start of a server tick. Move at most one head to one vanilla
     * barrel slot. Report a real change so the chamber saves even a partial withdrawal. */
    static boolean collect(HydraulicWashingChamberEntity washer, WorkshopLot lot, Deque<ItemStack> discharge) {
        var head = discharge.peekFirst();
        if (!holds(washer, lot, head) || !washer.workingDrive()) return false;
        var level = (ServerLevel) washer.getLevel();
        var pos = route(head).at(lot);
        if (!level.hasChunkAt(Catch.TAILS.at(lot)) || !level.hasChunkAt(Catch.METAL.at(lot)) || !upright(level, pos)
                || !(level.getBlockEntity(pos) instanceof BarrelBlockEntity bin) || bin.getLootTable() != null) return false;
        int empty = -1;
        int slot = -1;
        for (int i = 0; i < bin.getContainerSize(); i++) {
            var old = bin.getItem(i);
            if (old.isEmpty()) {
                if (empty < 0) empty = i;
            } else if (ItemStack.isSameItemSameComponents(head, old) && old.getCount() < bin.getMaxStackSize(head)) {
                slot = i;
                break;
            }
        }
        if (slot < 0) slot = empty;
        if (slot < 0 || !WorkshopSpecialists.active(washer)) return false;
        int stored = bin.getItem(slot).getCount();
        int moved = Math.min(head.getCount(), bin.getMaxStackSize(head) - stored);
        var payment = head.copyWithCount(stored + moved);
        head.shrink(moved);
        if (head.isEmpty()) discharge.removeFirst();
        bin.setItem(slot, payment);
        bin.setChanged();
        return true;
    }
}
