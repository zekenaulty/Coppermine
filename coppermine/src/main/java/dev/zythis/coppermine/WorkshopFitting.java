package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Personal exchange after the builder confirms the offer at a working template. */
final class WorkshopFitting {
    static final String BILL = "2 Brass Funnels, 2 Brass Sheets and 2 Comparators";

    private WorkshopFitting() {}

    static boolean pay(ServerPlayer player) {
        var plan = new ProjectPlayerIngredients(player);
        if (!take(plan, AllBlocks.BRASS_FUNNEL.get().asItem(), 2) || !take(plan, AllItems.BRASS_SHEET.get(), 2)
                || !take(plan, Items.COMPARATOR, 2)) {
            Copperline.say(player, "Bring " + BILL + " in your inventory or worn Work Belt. Use plain parts.");
            return false;
        }
        if (!plan.give(new ItemStack(PrecisionContent.FUNNEL_ITEM.get(), 2))) {
            Copperline.say(player, "Make room for two Precision Funnels in your inventory or worn Work Belt.");
            return false;
        }
        if (!plan.matches()) {
            Copperline.say(player, "Your supplies changed. Check them and try again.");
            return false;
        }
        plan.commit();
        return true;
    }

    private static boolean take(ProjectPlayerIngredients plan, Item item, int needed) {
        var plain = new ItemStack(item);
        // Empty small stacks first so a full pack can reuse the slots it just paid from.
        for (int pass = 0; pass < 2; pass++) {
            for (int slot = 0; slot < plan.size(); slot++) {
                int count = plan.count(slot);
                if (count == 0 || pass == 0 && count > needed) continue;
                if (!plan.item(slot).isComponentsPatchEmpty()) continue;
                while (plan.take(slot, plain)) if (--needed == 0) return true;
            }
        }
        return false;
    }
}
