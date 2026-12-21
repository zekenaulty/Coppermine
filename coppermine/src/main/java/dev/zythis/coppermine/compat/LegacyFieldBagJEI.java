package dev.zythis.coppermine.compat;

import dev.zythis.coppermine.ExpeditionContent;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.resources.ResourceLocation;

/** Retain the old registry ID for saved bundles without advertising a second storage item. */
@JeiPlugin
public final class LegacyFieldBagJEI implements IModPlugin {
    @Override public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath("coppermine", "legacy_field_bag");
    }

    @Override public void onRuntimeAvailable(IJeiRuntime runtime) {
        var ingredients = runtime.getIngredientManager();
        var legacy = ingredients.getAllItemStacks().stream().filter(stack -> stack.is(ExpeditionContent.BAG.get())).toList();
        // JEI normally already omits the retired creative entry. Its removal API rejects an empty list.
        if (!legacy.isEmpty()) ingredients.removeIngredientsAtRuntime(VanillaTypes.ITEM_STACK, legacy);
    }
}
