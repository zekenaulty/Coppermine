package dev.zythis.coppermine.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.Optional;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.ICraftingGridHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.library.focus.FocusGroup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/** JEI 19.76.1.484 can build an empty firework card and then index its missing slots (#705). */
@Pseudo
@Mixin(targets = "mezz.jei.library.plugins.vanilla.crafting.FireworkStarRecipeCategoryExtension", remap = false)
abstract class JeiFireworkLayoutMixin {
    @Shadow abstract Optional<?> getRecipe(RecipeHolder<CraftingRecipe> holder, IFocusGroup focus);

    @WrapMethod(method = "setRecipe(Lnet/minecraft/world/item/crafting/RecipeHolder;Lmezz/jei/api/gui/builder/IRecipeLayoutBuilder;Lmezz/jei/api/gui/ingredient/ICraftingGridHelper;Lmezz/jei/api/recipe/IFocusGroup;)V")
    private void coppermine$showFireworkExample(RecipeHolder<CraftingRecipe> holder, IRecipeLayoutBuilder layout,
            ICraftingGridHelper grid, IFocusGroup focus, Operation<Void> original) {
        // Only relax the display focus if JEI has no example. Let JEI build every slot,
        // including rotating inputs. Recipe lookup and transfer still use the original data.
        if (coppermine$singleLookup(focus) && getRecipe(holder, focus).isEmpty()) focus = FocusGroup.EMPTY;
        original.call(holder, layout, grid, focus);
    }

    @Unique
    private static boolean coppermine$singleLookup(IFocusGroup focus) {
        // Star Recipes can select both making and fading when only one can produce that exact star.
        int size = focus.getAllFocuses().size();
        if (size == 1) {
            return focus.getItemStackFocuses(RecipeIngredientRole.OUTPUT)
                .anyMatch(f -> f.getTypedValue().getIngredient().is(Items.FIREWORK_STAR));
        }
        // Uses supplies one stack as both input and catalyst. Preserve compound lookups.
        if (size != 2) return false;
        var input = focus.getItemStackFocuses(RecipeIngredientRole.INPUT).findFirst();
        var catalyst = focus.getItemStackFocuses(RecipeIngredientRole.CATALYST).findFirst();
        return input.isPresent() && catalyst.isPresent() && ItemStack.isSameItemSameComponents(
            input.get().getTypedValue().getIngredient(), catalyst.get().getTypedValue().getIngredient());
    }
}
