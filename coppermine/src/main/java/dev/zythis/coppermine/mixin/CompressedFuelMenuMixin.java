package dev.zythis.coppermine.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.zythis.coppermine.CompressedFuel;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** The furnace screen's fuel slot and shift-click take compressed fuel whose base burns here (#379). */
@Mixin(AbstractFurnaceMenu.class)
abstract class CompressedFuelMenuMixin {
    @Shadow @Final private RecipeType<? extends AbstractCookingRecipe> recipeType;

    @ModifyReturnValue(method = "isFuel", at = @At("RETURN"))
    private boolean copperline$compressedFuel(boolean fuel, ItemStack stack) {
        return fuel || CompressedFuel.burns(stack, recipeType);
    }
}
