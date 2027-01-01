package dev.zythis.coppermine;

import static dev.zythis.coppermine.IntegratedKilnEntity.*;

import java.util.List;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.LockCode;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;

/** Read the local installation on inspection only. Never expose the reserved queue through the item capability. */
record WashOrderGuide(String supply, String exit, String waitReason) {
    static RandomizableContainerBlockEntity open(ServerLevel level, BlockPos pos) {
        var bin = WorkshopStorage.bin(level, pos);
        return bin != null && bin.collectComponents().getOrDefault(DataComponents.LOCK, LockCode.NO_LOCK)
            .equals(LockCode.NO_LOCK) ? bin : null;
    }

    static String bill(WorkshopLot lot, WorkshopRoutes.Job job) {
        var order = WashHouseJobs.find(job.key());
        var text = new StringBuilder("Rear barrel · ").append(lot.local(1, 1, 4).toShortString())
            .append("\n").append(names(order.feed())).append("\nStreet barrel · ")
            .append(lot.local(1, 1, 0).toShortString()).append("\n").append(names(order.goods()));
        if (!order.sides().isEmpty()) text.append("\nSide catch · ").append(names(order.sides()));
        if (job.work().size() >= 2) text.append("\nChamber · 1,000 mB water · ")
            .append(order.rewash() ? "use the upright metal catch" : "stock the top barrel");
        if (job.work().size() == 3 && !order.dough()) text.append("\nCharcoal at the side · fired metal below");
        return text.toString();
    }

    private static String names(List<ItemStack> list) {
        return list.stream().map(s -> s.getHoverName().getString()).collect(Collectors.joining(", "));
    }

    static boolean occupied(IntegratedKilnEntity kiln) {
        if (kiln.batchItems() != 0 || !kiln.getItem(0).isEmpty() || !kiln.getItem(2).isEmpty()) return true;
        for (int i = 0; i < kiln.capacity(); i++)
            if (!kiln.getItem(baySlot(INTAKE, i)).isEmpty() || !kiln.getItem(baySlot(OUTPUT, i)).isEmpty()) return true;
        return false;
    }

    static boolean plateBusy(ServerLevel level, BlockPos at, Direction side) {
        var plate = level.getCapability(Capabilities.ItemHandler.BLOCK, at, side);
        if (plate == null) return true;
        for (int i = 0; i < plate.getSlots(); i++) if (!plate.getStackInSlot(i).isEmpty()) return true;
        return false;
    }

    static boolean room(ServerLevel level, BlockPos pos, ItemStack sample) {
        var bin = open(level, pos);
        if (bin == null) return false;
        if (bin instanceof TieredStorageEntity tier && tier.protectedStock())
            return tier.stock().plan(sample.copyWithCount(1), false).accepted() > 0;
        for (int slot = 0; slot < bin.getContainerSize(); slot++) {
            var old = bin.getItem(slot);
            if (old.isEmpty() || ItemStack.isSameItemSameComponents(old, sample)
                    && old.getCount() < bin.getMaxStackSize(sample)) return true;
        }
        return false;
    }

    private static boolean stocked(RandomizableContainerBlockEntity bin, ItemStack sample) {
        if (bin instanceof TieredStorageEntity tier && tier.protectedStock()) return tier.stock().total(sample) > 0;
        for (int i = 0; i < bin.getContainerSize(); i++)
            if (ItemStack.isSameItemSameComponents(bin.getItem(i), sample)) return true;
        return false;
    }

    /** Fan and tower can run independently. A dry optional line must not look like a missing fan ingredient. */
    static WashOrderGuide read(WorkshopSetup setup) {
        var lot = setup.site.lot();
        var level = setup.level;
        var order = WashHouseJobs.find(setup.job.key());
        var rear = lot.local(1, 1, 4);
        var input = open(level, rear);
        String supply = input == null ? "Check access to the rear barrel." : "Stock the rear barrel with " + names(order.feed()) + ".";
        if (input != null && order.feed().stream().anyMatch(s -> stocked(input, s)))
            supply = "Wash stock in rear barrel.";
        String wait = "";
        String exit = "Wet goods at street. Side catch beside the stop.";
        var plate = lot.local(1, 1, 2);
        if (level.hasChunkAt(plate)) {
            var port = level.getCapability(Capabilities.ItemHandler.BLOCK, plate, lot.forward().getOpposite());
            for (int i = 0; port != null && i < port.getSlots(); i++) {
                var stack = port.getStackInSlot(i);
                if (stack.isEmpty()) continue;
                String what = stack.getHoverName().getString();
                if (matches(order.goods(), stack) && !room(level, lot.local(1, 1, 0), stack))
                    wait = what + " waiting. Make room in the street barrel.";
                else if (matches(order.sides(), stack) && !room(level, lot.local(0, 1, 1), stack)
                        && (setup.site.plan().stage() < 3 || !room(level, lot.local(0, 2, 1), stack)))
                    wait = what + " waiting. Check the side catch by the stop.";
                else if (!matches(order.feed(), stack) && !matches(order.discharge(), stack))
                    wait = "Clear " + what + " from the Depot.";
                else continue;
                break;
            }
        }
        if (setup.site.plan().stage() >= 4) {
            var socket = lot.local(1, 5, 6);
            if (level.hasChunkAt(socket) && level.getBlockEntity(socket) instanceof HydraulicWashingChamberEntity chamber) {
                if (wait.isEmpty()) wait = chamber.washWait();
                if (order.rewash() && wait.isEmpty() && (!WashTower.upright(level, lot, false)
                        || open(level, lot.local(2, 5, 6)) == null))
                    wait = "Check access and the upright metal catch beside the Chamber.";
                supply += !chamber.mediumReady() ? "\nFill Chamber with one bucket of water."
                    : order.rewash() ? "\nRewash from upright metal catch." : "\nBulk stock goes on top.";
                exit += setup.site.plan().stage() == 5 && !order.dough()
                    ? "\nCharcoal at side. Fired goods below." : "\nBulk goods below Chamber face.";
            }
        }
        return new WashOrderGuide(supply, exit, wait);
    }

    private static boolean matches(List<ItemStack> samples, ItemStack stack) {
        return samples.stream().anyMatch(s -> ItemStack.isSameItemSameComponents(s, stack));
    }
}
