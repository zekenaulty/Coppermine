package dev.zythis.coppermine;

import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import java.util.ArrayList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.LockCode;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;

/** Read the installed Mixer job only while inspecting the shop. No simulation or delivery claim. */
record MixingOrderGuide(String supply, String exit) {
    static String bill(WorkshopLot lot, WorkshopRoutes.Job job) {
        var parts = new ArrayList<String>();
        var feed = job.targets().getFirst().faces().getFirst().settings();
        for (int i = 0; i < feed.extractFilter.items.length; i++) {
            var sample = feed.extractFilter.items[i];
            if (!sample.isEmpty()) parts.add(feed.precision().count(i) + " × " + sample.getHoverName().getString());
        }
        return "Rear barrel · " + lot.local(1, 1, 4).toShortString() + "\n" + String.join(", ", parts)
            + "\n" + (job.key().equals("brass") ? "Kindled heat under the Basin." : "No heat needed.")
            + "\nStreet barrel · " + lot.local(1, 1, 0).toShortString() + "\n2 × "
            + MixingHouseJobs.SOURCE.basinProduct().apply(job.key()).getHoverName().getString();
    }

    // Use the workshop's loaded, stable, non-loot storage guard before reading any slots.
    private static RandomizableContainerBlockEntity barrel(WorkshopSetup setup, int depth) {
        var bin = WorkshopStorage.bin(setup.level, setup.site.lot().local(1, 1, depth));
        return bin != null && bin.collectComponents().getOrDefault(DataComponents.LOCK, LockCode.NO_LOCK)
            .equals(LockCode.NO_LOCK) ? bin : null;
    }

    static String shortage(WorkshopSetup setup) {
        return barrel(setup, 4) == null ? "Check access to the rear barrel." : setup.line.shortage(setup.job);
    }

    static MixingOrderGuide read(WorkshopSetup setup) {
        var level = setup.level;
        var lot = setup.site.lot();
        var bowl = lot.local(1, 1, 2);
        if (!setup.ready() || !level.hasChunkAt(bowl)
                || !(level.getBlockEntity(bowl) instanceof BasinBlockEntity basin)) return new MixingOrderGuide("", "");
        var barrel = barrel(setup, 0);
        if (barrel == null) return new MixingOrderGuide("", "Check access to the street barrel.");

        var result = MixingHouseJobs.SOURCE.basinProduct().apply(setup.job.key());
        int waiting = 0;
        for (int i = 0; i < basin.getOutputInventory().getSlots(); i++) {
            var stack = basin.getOutputInventory().getStackInSlot(i);
            if (ItemStack.isSameItemSameComponents(stack, result)) waiting += stack.getCount();
        }
        long held = 0;
        boolean room = false;
        if (barrel instanceof TieredStorageEntity tier && tier.protectedStock()) {
            // A fitted cell can hold several stacks. Count the real quantity and only plan one insertion.
            var stock = tier.stock();
            held = stock.total(result);
            room = stock.plan(result, false).accepted() > 0;
        } else {
            for (int i = 0; i < barrel.getContainerSize(); i++) {
                var stack = barrel.getItem(i);
                if (stack.isEmpty()) room = true;
                else if (ItemStack.isSameItemSameComponents(stack, result)) {
                    held += stack.getCount();
                    if (stack.getCount() < stack.getMaxStackSize()) room = true;
                }
            }
        }
        var label = result.getHoverName().getString();
        String supply = (basin.getInputInventory().isEmpty() ? "" : "Ingredients in Basin.\n")
            + label + " · Basin output " + waiting + " · Street barrel " + held;
        return new MixingOrderGuide(supply, !room && waiting > 0
            ? "Free space in the street barrel for " + label + "." : "");
    }
}
