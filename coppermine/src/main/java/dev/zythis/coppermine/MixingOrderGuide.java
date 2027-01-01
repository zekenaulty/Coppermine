package dev.zythis.coppermine;

import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import java.util.ArrayList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;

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

    static MixingOrderGuide read(WorkshopSetup setup) {
        var level = setup.level;
        var lot = setup.site.lot();
        var outlet = lot.local(1, 1, 0);
        var bowl = lot.local(1, 1, 2);
        if (!setup.ready() || !level.hasChunkAt(outlet) || !level.hasChunkAt(bowl)
                || !(level.getBlockEntity(outlet) instanceof BarrelBlockEntity barrel)
                || !(level.getBlockEntity(bowl) instanceof BasinBlockEntity basin)) return new MixingOrderGuide("", "");

        var result = MixingHouseJobs.SOURCE.basinProduct().apply(setup.job.key());
        int waiting = 0;
        for (int i = 0; i < basin.getOutputInventory().getSlots(); i++) {
            var stack = basin.getOutputInventory().getStackInSlot(i);
            if (ItemStack.isSameItemSameComponents(stack, result)) waiting += stack.getCount();
        }
        int held = 0;
        boolean room = false;
        for (int i = 0; i < barrel.getContainerSize(); i++) {
            var stack = barrel.getItem(i);
            if (stack.isEmpty()) room = true;
            else if (ItemStack.isSameItemSameComponents(stack, result)) {
                held += stack.getCount();
                if (stack.getCount() < stack.getMaxStackSize()) room = true;
            }
        }
        var label = result.getHoverName().getString();
        String supply = (basin.getInputInventory().isEmpty() ? "" : "Ingredients in Basin.\n")
            + label + " · Basin output " + waiting + " · Street barrel " + held;
        return new MixingOrderGuide(supply, !room && waiting > 0
            ? "Free space in the street barrel for " + label + "." : "");
    }
}
