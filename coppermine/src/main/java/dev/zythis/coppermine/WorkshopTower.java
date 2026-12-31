package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;

/** The tower moves a stack through each of its two actual drop hoppers per turn.
 * No inventory search, capability callback, skipped slot, or borrowed neighbor. */
final class WorkshopTower {
    private WorkshopTower() {}

    static HopperBlockEntity drop(ServerLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        if (!state.is(Blocks.HOPPER) || !state.getValue(HopperBlock.ENABLED)
                || state.getValue(HopperBlock.FACING) != Direction.DOWN) return null;
        return level.getBlockEntity(pos) instanceof HopperBlockEntity h && h.getLootTable() == null ? h : null;
    }

    // The three positions share the kiln's chunk. Avoid a whole-building survey every
    // tick while idle. Revisit stranded output periodically, even after a reload.
    static boolean hasWork(ServerLevel level, IntegratedKilnEntity kiln) {
        var pos = kiln.getBlockPos();
        if (!kiln.getItem(0).isEmpty() || ((level.getGameTime() + pos.asLong()) & 15) == 0) return true;
        if (level.getBlockEntity(pos.above(2)) instanceof HydraulicWashingChamberEntity washer
                && !washer.itemPort(Direction.DOWN).getStackInSlot(0).isEmpty()) return true;
        var feed = drop(level, pos.above());
        if (feed != null && !feed.isEmpty()) return true;
        var out = drop(level, pos.below());
        return out != null && !out.isEmpty();
    }

    /** Only the head discharge and real furnace products can use the extra handling.
     * The hopper remains the buffer if the next container is full. */
    static void charge(ServerLevel level, IntegratedKilnEntity kiln) {
        var pos = kiln.getBlockPos().above();
        var hopper = drop(level, pos);
        if (hopper == null || !(level.getBlockEntity(pos.above()) instanceof HydraulicWashingChamberEntity washer)) return;
        var out = washer.itemPort(Direction.DOWN);
        var sample = out.getStackInSlot(0);
        if (WorkshopSpecialists.washed(sample)) {
            int dest = space(hopper, sample);
            if (dest >= 0 && washer.dischargeInto(hopper, dest)
                    && (drop(level, pos) != hopper || !WorkshopSpecialists.active(kiln))) return;
        }
        var blast = WorkshopSpecialists.blastLot(kiln);
        if (blast != null && (BlastHouse.hold(level, blast) || BlastHouse.pack(level, hopper, kiln))) return;
        for (int i = 0; i < hopper.getContainerSize(); i++) {
            var stack = hopper.getItem(i);
            if (!WorkshopSpecialists.washed(stack) || !kiln.canPlaceItemThroughFace(
                    IntegratedKilnEntity.baySlot(IntegratedKilnEntity.INTAKE, 0), stack, Direction.UP)) continue;
            if (kiln.deposit(IntegratedKilnEntity.INTAKE, stack) > 0) {
                hopper.setChanged();
                break;
            }
        }
    }

    static void collect(ServerLevel level, IntegratedKilnEntity kiln) {
        var pos = kiln.getBlockPos().below();
        var hopper = drop(level, pos);
        var barrel = WorkshopStorage.bin(level, pos.below());
        if (hopper == null || barrel == null) return;
        for (int i = 0; i < kiln.capacity(); i++) {
            int slot = IntegratedKilnEntity.baySlot(IntegratedKilnEntity.OUTPUT, i);
            var product = kiln.getItem(slot);
            if (product.isEmpty() || !kiln.canTakeItemThroughFace(slot, product, Direction.DOWN)) continue;
            if (WorkshopSpecialists.metal(product) && move(kiln, slot, hopper)) {
                WorksCredit.delivered(level, kiln);
                if (drop(level, pos) != hopper || WorkshopStorage.bin(level, pos.below()) != barrel || !WorkshopSpecialists.active(kiln)) return;
                break;
            }
        }
        for (int i = 0; i < hopper.getContainerSize(); i++) {
            if (WorkshopSpecialists.metal(hopper.getItem(i)) && move(hopper, i, barrel)) break;
        }
    }

    private static int space(Container target, ItemStack sample) {
        int first = -1;
        for (int i = 0; i < target.getContainerSize(); i++) {
            var old = target.getItem(i);
            if (!target.canPlaceItem(i, sample)) continue;
            if (old.isEmpty()) {
                if (first < 0) first = i;
            } else if (ItemStack.isSameItemSameComponents(old, sample)
                    && old.getCount() < target.getMaxStackSize(sample)) return i;
        }
        return first;
    }

    // Matrix-backed barrels deliberately expose zero vanilla slots. Use the native counted
    // stock for one ordinary stack, deferring notifications until both sides have settled.
    static int first(Container from) {
        int size = from instanceof TieredStorageEntity t ? t.slots() : from.getContainerSize();
        for (int i = 0; i < size; i++) if (!view(from, i).isEmpty()) return i;
        return -1;
    }

    static ItemStack view(Container from, int slot) {
        return from instanceof TieredStorageEntity t ? t.display(slot) : from.getItem(slot);
    }

    static boolean deposit(ItemStack head, Container to) {
        if (to instanceof TieredStorageEntity t && t.stock() != null) {
            var stock = t.stock();
            for (int i = 0; i < stock.size(); i++) {
                int moved = head.getCount() - stock.insertAt(i, head, false).getCount();
                if (moved == 0) continue;
                head.shrink(moved);
                return true;
            }
            return false;
        }
        int dest = space(to, head);
        if (dest < 0) return false;
        int count = to.getItem(dest).getCount();
        var paid = head.split(to.getMaxStackSize(head) - count);
        if (paid.isEmpty()) return false;
        to.setItem(dest, paid.copyWithCount(count + paid.getCount()));
        return true;
    }

    static boolean move(Container from, int slot, Container to) {
        var sample = view(from, slot);
        if (from instanceof TieredStorageEntity t && t.stock() != null) {
            // Only the upper feed into a real drop hopper uses a counted source.
            if (!(to instanceof HopperBlockEntity)) return false;
            int dest = space(to, sample);
            if (dest < 0) return false;
            int count = to.getItem(dest).getCount();
            var paid = t.stock().take(slot, to.getMaxStackSize(sample) - count, false);
            if (paid.isEmpty()) return false;
            to.setItem(dest, paid.copyWithCount(count + paid.getCount()));
        } else if (!deposit(sample, to)) return false;
        from.setChanged();
        to.setChanged();
        return true;
    }
}
