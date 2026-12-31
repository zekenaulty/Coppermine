package dev.zythis.coppermine.mixin;

import dev.zythis.coppermine.WorksCredit;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The one call shared by vanilla hoppers and every item handler. Other containers return immediately. */
@Mixin(BaseContainerBlockEntity.class)
abstract class FurnaceExtractionMixin {
    @Inject(method = "removeItem", at = @At("RETURN"))
    private void coppermine$extracted(int slot, int amount, CallbackInfoReturnable<ItemStack> result) {
        if ((Object) this instanceof AbstractFurnaceBlockEntity furnace) WorksCredit.removed(furnace, slot, result.getReturnValue());
    }
}
