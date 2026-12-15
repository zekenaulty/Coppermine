package dev.mycraft.copperline.mixin;

import dev.mycraft.copperline.EquipmentProgress;
import dev.mycraft.copperline.FlintlockPistol;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RepairItemRecipe;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A two-item repair has no representation for the second equipment identity and investments. */
@Mixin(RepairItemRecipe.class)
abstract class EquipmentRepairMixin {
    @Inject(method="matches(Lnet/minecraft/world/item/crafting/CraftingInput;Lnet/minecraft/world/level/Level;)Z",
            at=@At("HEAD"),cancellable=true)
    private void copperline$oneIdentity(CraftingInput input,Level level,CallbackInfoReturnable<Boolean> result){
        if(input.items().stream().filter(stack->EquipmentProgress.is(stack)||FlintlockPistol.is(stack)).count()>1)result.setReturnValue(false);
    }
}
