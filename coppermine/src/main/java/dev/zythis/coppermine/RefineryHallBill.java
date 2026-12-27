package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.ShapedRecipe;

/** Four standard orders share one long jacket. Two end trims are saved on the continuous draw. */
public final class RefineryHallBill {
    private RefineryHallBill() {}

    public static ItemStack output() {
        return new ItemStack(SolarThermalContent.CONDUIT.get(), 32);
    }

    private static ItemStack part(String name) {
        return new ItemStack(BuiltInRegistries.ITEM.get(Copperline.id(name)), 4);
    }

    public static List<ItemStack> inputs(IndustrialProfile profile) {
        var bill = new ArrayList<ItemStack>();
        bill.add(new ItemStack(AllItems.COPPER_SHEET.get(), profile == IndustrialProfile.NORMAL ? 14 : 6));
        bill.add(new ItemStack(AllItems.ANDESITE_ALLOY.get(), 8));
        bill.add(new ItemStack(Items.REDSTONE, 4));
        bill.add(new ItemStack(AllBlocks.SHAFT.get(), 4));
        bill.add(new ItemStack(AllBlocks.FLUID_PIPE.get(), 4));
        switch (profile) {
            case EXPERT -> {
                bill.add(part("pressure_frame"));
                bill.add(part("ceramic_seal"));
            }
            case EXTREME -> {
                bill.add(part("frame_bank"));
                bill.add(part("thermal_regulator"));
            }
        }
        return List.copyOf(bill);
    }

    /** A removed or changed standard recipe must not quietly leave a cheaper industrial route. */
    static boolean matchesRecipe(ServerLevel level, List<ItemStack> bill) {
        var holder = level.getRecipeManager().byKey(Copperline.id("copperline_conduit")).orElse(null);
        if (holder == null || !(holder.value() instanceof ShapedRecipe recipe)
                || !ItemStack.matches(recipe.getResultItem(level.registryAccess()), output().copyWithCount(8))) return false;
        var required = new HashMap<Item, Integer>();
        for (var ingredient : recipe.getIngredients()) {
            if (ingredient.isEmpty()) continue;
            var choices = ingredient.getItems();
            if (choices.length != 1 || !choices[0].isComponentsPatchEmpty() || choices[0].hasCraftingRemainingItem())
                return false;
            required.merge(choices[0].getItem(), 4, Integer::sum);
        }
        required.merge(AllItems.COPPER_SHEET.get(), -2, Integer::sum);
        for (var stack : bill) if (stack.isEmpty() || !required.remove(stack.getItem(), stack.getCount())) return false;
        return required.isEmpty();
    }

    /** Only the drawer changes. The plant, grid, reserves, upgrades and pending crafts stay put. */
    static ItemStack pay(ProjectTableEntity table, List<ItemStack> bill) {
        var scratch = table.scratch();
        for (var want : bill) {
            var taken = scratch.tryWithdrawMatching(s -> ItemStack.isSameItemSameComponents(s, want), want.getCount());
            if (taken.isEmpty()) return want;
        }
        table.applySupply(scratch);
        return ItemStack.EMPTY;
    }
}
