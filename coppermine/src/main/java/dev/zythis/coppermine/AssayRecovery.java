package dev.zythis.coppermine;

import java.util.Deque;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BarrelBlock;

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

    static BlockPos destination(ServerLevel level, WorkshopLot lot, ItemStack head) {
        var target = route(head);
        if (target == null || !level.hasChunkAt(Catch.TAILS.at(lot)) || !level.hasChunkAt(Catch.METAL.at(lot)))
            return null;
        var pos = target.at(lot);
        return upright(level, pos) ? pos : null;
    }

    static String waiting(HydraulicWashingChamberEntity washer, WorkshopLot lot, ItemStack head) {
        if (!holds(washer, lot, head)) return "";
        var level = (ServerLevel) washer.getLevel();
        var where = route(head) == Catch.TAILS ? "rear catch" : "metal catch";
        String what = head.getHoverName().getString() + " waiting. ";
        var pos = destination(level, lot, head);
        if (pos == null) return what + "Check the " + where + " and turn its lid up.";
        if (WashOrderGuide.open(level, pos) == null) return what + "Check access to the " + where + ".";
        if (!WashOrderGuide.room(level, pos, head)) return what + "Make room in the " + where + ".";
        if (!washer.workingDrive()) return what + "Check Chamber water and drive.";
        return what + "Check the split and the " + where + " connection below the barrel.";
    }

    private static boolean upright(ServerLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        return WorkshopStorage.barrel(state) && state.getValue(BarrelBlock.FACING) == Direction.UP;
    }

    private static boolean completeRack(ServerLevel level, WorkshopLot lot) {
        for (var side : Catch.values()) {
            var bin = side.at(lot);
            if (!level.hasChunkAt(bin) || !upright(level, bin)
                    || WorkshopStorage.bin(level, bin) == null) return false;
        }
        return true;
    }

    /** A complete sorting rack draws one charge through the original top hopper.
     * The first occupied slot determines the material. Never reach past a blocked head. */
    static void feed(HydraulicWashingChamberEntity washer, WorkshopLot lot) {
        if (lot == null || !(washer.getLevel() instanceof ServerLevel level)) return;
        var pos = washer.getBlockPos().above();
        var feeder = WorkshopTower.drop(level, pos);
        var supply = WorkshopStorage.bin(level, pos.above());
        if (feeder == null || supply == null) return;
        int slot = WorkshopTower.first(feeder);
        int source = WorkshopTower.first(supply);
        if (slot < 0 && source < 0) return;
        if (!completeRack(level, lot) || !WorkshopSpecialists.active(washer)) return;
        if (source >= 0) {
            var stack = WorkshopTower.view(supply, source);
            if ((slot < 0 || ItemStack.isSameItemSameComponents(feeder.getItem(slot), stack))
                    && eligible(stack) && washer.itemPort(Direction.UP).isItemValid(0, stack)
                    && WorkshopTower.move(supply, source, feeder)) {
                // The debit can notify neighbors. The two optional bins are outside the tier survey.
                if (WorkshopTower.drop(level, pos) != feeder || !completeRack(level, lot)
                        || !WorkshopSpecialists.active(washer)) return;
                slot = WorkshopTower.first(feeder);
            }
        }
        if (slot >= 0 && eligible(feeder.getItem(slot))) washer.drawCharge(feeder, slot);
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

    /** Called once at the start of a server tick. Move at most one head to one adjacent
     * barrel slot. Report a real change so the chamber saves even a partial withdrawal. */
    static boolean collect(HydraulicWashingChamberEntity washer, WorkshopLot lot, Deque<ItemStack> discharge) {
        var head = discharge.peekFirst();
        if (!holds(washer, lot, head) || !washer.workingDrive()) return false;
        var level = (ServerLevel) washer.getLevel();
        var pos = destination(level, lot, head);
        if (pos == null) return false;
        var bin = WorkshopStorage.bin(level, pos);
        if (bin == null || !WorkshopSpecialists.active(washer) || !WorkshopTower.deposit(head, bin)) return false;
        if (head.isEmpty()) discharge.removeFirst();
        bin.setChanged();
        return true;
    }
}
