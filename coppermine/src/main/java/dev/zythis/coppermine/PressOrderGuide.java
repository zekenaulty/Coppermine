package dev.zythis.coppermine;

import com.simibubi.create.AllItems;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.LockCode;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;

/** One inspection of the front press. Stock is neither a reservation nor proof of delivery. */
record PressOrderGuide(String bill, String next, String detail) {
    static boolean applies(WorkshopSetup setup) {
        return setup.site.plan().family() == VillageBlueprint.PRESS_HOUSE && setup.site.plan().stage() >= 3;
    }

    static List<ItemStack> parts(List<ItemStack> pattern) {
        var parts = new ArrayList<ItemStack>();
        for (var sample : pattern) {
            if (sample.isEmpty()) continue;
            var group = parts.stream().filter(s -> ItemStack.isSameItemSameComponents(s, sample)).findFirst();
            if (group.isPresent()) group.get().grow(1);
            else parts.add(sample.copyWithCount(1));
        }
        return parts;
    }

    private static String part(long count, ItemStack item) {
        return count + " × " + item.getHoverName().getString();
    }

    // Keep each count with its ingredient on the six-line service pages.
    private static String lines(List<String> parts) {
        var lines = new ArrayList<String>();
        for (int i = 0; i < parts.size(); i += 2)
            lines.add(String.join(", ", parts.subList(i, Math.min(i + 2, parts.size()))));
        return String.join("\n", lines);
    }

    private static boolean locked(BaseContainerBlockEntity container) {
        return !container.collectComponents().getOrDefault(DataComponents.LOCK, LockCode.NO_LOCK).equals(LockCode.NO_LOCK);
    }

    static PressOrderGuide read(WorkshopSetup setup) {
        var lot = setup.site.lot();
        var stock = lot.local(2, 1, 2);
        var depot = lot.local(1, 1, 2);
        var desk = lot.local(1, 1, 0);
        var high = lot.local(2, 3, 0);
        var parts = parts(WorkshopOrder.installedPattern(setup.level));
        var sheet = AllItems.COPPER_SHEET.asStack();
        var ingot = new ItemStack(Items.COPPER_INGOT);
        int count = parts.stream().filter(s -> s.is(sheet.getItem())).mapToInt(ItemStack::getCount).sum();
        if (count == 0) return new PressOrderGuide("Check the active conduit recipe.", "", "");
        var supplies = parts.stream().filter(s -> !s.is(sheet.getItem())).toList();
        String bill = "8 × " + new ItemStack(SolarThermalContent.CONDUIT_ITEM.get()).getHoverName().getString()
            + "\nCollect at barrel over the door · " + high.toShortString()
            + "\nBarrel by Depot " + stock.toShortString() + " · " + part(count, ingot)
            + "\nFront Project Table " + desk.toShortString() + " · Supplies\n"
            + lines(supplies.stream().map(s -> part(s.getCount(), s)).toList())
            + "\nKeep the grid clear. Only ingots feed from the barrel. Move spare Copper Sheets by hand to Supplies instead of adding ingots.";
        if (!setup.job.key().equals("conduit") || !setup.ready()) return new PressOrderGuide(bill, "", "");
        var level = setup.level;
        var barrel = WorkshopStorage.bin(level, stock);
        if (barrel == null || locked(barrel))
            return new PressOrderGuide(bill, "Check access to the barrel by the Depot.", "");
        if (!level.hasChunkAt(desk) || !level.hasChunkAt(depot)
                || !(level.getBlockEntity(desk) instanceof ProjectTableEntity table)
                || !(level.getBlockEntity(depot) instanceof DepotBlockEntity pad))
            return new PressOrderGuide(bill, "Check the Depot and front Project Table.", "");
        if (locked(table))
            return new PressOrderGuide(bill, "Check access to the front Project Table.", "");

        long ingots = 0, retained = 0;
        if (barrel instanceof TieredStorageEntity tier && tier.protectedStock()) {
            // A fitted barrel exposes counted stock instead of ordinary slots.
            ingots = tier.stock().total(ingot);
            retained = tier.stock().total(sheet);
        } else {
            for (int i = 0; i < barrel.getContainerSize(); i++) {
                var stack = barrel.getItem(i);
                if (ItemStack.isSameItemSameComponents(stack, ingot)) ingots += stack.getCount();
                if (ItemStack.isSameItemSameComponents(stack, sheet)) retained += stack.getCount();
            }
        }
        var held = pad.getHeldItem();
        int working = ItemStack.isSameItemSameComponents(held, ingot) || ItemStack.isSameItemSameComponents(held, sheet)
            ? held.getCount() : 0;
        long sheets = table.availableSupply(sheet);
        long copper = count - sheets - working - ingots;
        var missing = new ArrayList<String>();
        for (var item : supplies) {
            long need = item.getCount() - table.availableSupply(item);
            if (need > 0) missing.add(part(need, item));
        }
        String next = copper > 0 ? "Next 8 need " + copper + (copper == 1 ? " Copper Ingot by Depot" : " Copper Ingots by Depot")
            + (missing.isEmpty() ? "." : " + table parts.") : missing.isEmpty() ? "" : "Next 8 need front table supplies.";
        String detail = "Depot barrel · " + part(ingots, ingot) + (working > 0 ? " · " + working + " on Depot" : "")
            + (retained > 0 ? "\n" + part(retained, sheet) + " left in the barrel" : "")
            + (retained > 0 && copper > 0 ? "\nOr move " + Math.min(copper, retained) + " by hand to Supplies." : "")
            + "\nFront table · " + part(sheets, sheet) + " available"
            + (missing.isEmpty() ? " · Other parts stocked" : "\nMissing from Supplies\n" + lines(missing));
        return new PressOrderGuide(bill, next, detail);
    }
}
