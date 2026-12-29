package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;

/** The tower moves a stack through each of its two actual drop hoppers per turn.
 * No inventory search, capability callback, skipped slot, or borrowed neighbor. */
final class WorkshopTower {
    private WorkshopTower() {}

    private static HopperBlockEntity drop(ServerLevel level, BlockPos pos) {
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
        if (hopper == null || !(level.getBlockEntity(pos.below()) instanceof BarrelBlockEntity barrel)
                || barrel.getLootTable() != null) return;
        for (int i = 0; i < kiln.capacity(); i++) {
            int slot = IntegratedKilnEntity.baySlot(IntegratedKilnEntity.OUTPUT, i);
            var product = kiln.getItem(slot);
            if (product.isEmpty() || !kiln.canTakeItemThroughFace(slot, product, Direction.DOWN)) continue;
            if (WorkshopSpecialists.metal(product) && move(kiln, slot, hopper)) {
                if (drop(level, pos) != hopper || level.getBlockEntity(pos.below()) != barrel
                        || barrel.getLootTable() != null || !WorkshopSpecialists.active(kiln)) return;
                break;
            }
        }
        for (int i = 0; i < hopper.getContainerSize(); i++) {
            if (WorkshopSpecialists.metal(hopper.getItem(i)) && move(hopper, i, barrel)) break;
        }
    }

    private static int space(net.minecraft.world.Container target, ItemStack sample) {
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

    private static boolean move(net.minecraft.world.Container from, int slot, net.minecraft.world.Container to) {
        var sample = from.getItem(slot);
        int dest = space(to, sample);
        if (dest < 0) return false;
        int count = to.getItem(dest).getCount();
        // These native containers expose their live stack. Defer notifications until both sides agree.
        var paid = sample.split(to.getMaxStackSize(sample) - count);
        if (paid.isEmpty()) return false;
        to.setItem(dest, paid.copyWithCount(count + paid.getCount()));
        from.setChanged();
        to.setChanged();
        return true;
    }
}
