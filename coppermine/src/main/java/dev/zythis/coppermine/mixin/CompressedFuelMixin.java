package dev.zythis.coppermine.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.zythis.coppermine.CompressedFuel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Compressed fuel in furnaces, smokers and blast furnaces (#379); see {@link CompressedFuel}. A reserve counts as fuel
 * when the furnace decides whether it can light, supplies the burn when it takes new fuel, and then leaves the fuel slot
 * unspent. Hoppers may put compressed fuel in the fuel slot.
 */
@Mixin(AbstractFurnaceBlockEntity.class)
abstract class CompressedFuelMixin {
    @Shadow @Final private RecipeType<? extends AbstractCookingRecipe> recipeType;

    // serverTick reads the input's emptiness first (ordinal 0), then the fuel slot's (ordinal 1).
    @ModifyExpressionValue(method = "serverTick", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/item/ItemStack;isEmpty()Z", ordinal = 1))
    private static boolean copperline$reserveIsFuel(boolean empty, @Local(argsOnly = true) AbstractFurnaceBlockEntity furnace) {
        return empty && !CompressedFuel.hasReserve(furnace);
    }

    @WrapOperation(method = "serverTick", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/block/entity/AbstractFurnaceBlockEntity;getBurnDuration(Lnet/minecraft/world/item/ItemStack;)I"))
    private static int copperline$takeFuel(AbstractFurnaceBlockEntity furnace, ItemStack fuel, Operation<Integer> original) {
        return CompressedFuel.take(furnace, fuel, stack -> original.call(furnace, stack));
    }

    @ModifyExpressionValue(method = "serverTick", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/item/ItemStack;hasCraftingRemainingItem()Z"))
    private static boolean copperline$keepSlotRemainder(boolean remainder, @Local(argsOnly = true) AbstractFurnaceBlockEntity furnace) {
        return remainder && !CompressedFuel.drewReserve(furnace);
    }

    @WrapWithCondition(method = "serverTick", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/item/ItemStack;shrink(I)V"))
    private static boolean copperline$spendSlot(ItemStack fuel, int amount, @Local(argsOnly = true) AbstractFurnaceBlockEntity furnace) {
        return !CompressedFuel.drewReserve(furnace);
    }

    @ModifyReturnValue(method = "canPlaceItem", at = @At("RETURN"))
    private boolean copperline$acceptCompressedFuel(boolean accepted, int slot, ItemStack stack) {
        return accepted || slot == 1 && CompressedFuel.burns(stack, recipeType);
    }
}
