package dev.zythis.coppermine.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.foundation.blockEntity.behaviour.inventory.InvManipulationBehaviour;
import dev.zythis.coppermine.TieredStoragePort;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Create 6.0.10 offers a whole stack. Keep the caller's exact/up-to decision and actual remainder. */
@Mixin(value = InvManipulationBehaviour.class, remap = false)
public abstract class TieredStorageCreateMixin {
    @WrapOperation(method = "insert", at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/items/ItemHandlerHelper;insertItemStacked(Lnet/neoforged/neoforge/items/IItemHandler;Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack coppermine$matrixDeposit(IItemHandler target, ItemStack offered, boolean simulate,
                                              Operation<ItemStack> original) {
        if (target instanceof TieredStoragePort port) return port.insert(offered, simulate);
        return original.call(target, offered, simulate);
    }
}
