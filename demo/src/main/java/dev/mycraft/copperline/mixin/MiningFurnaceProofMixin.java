package dev.mycraft.copperline.mixin;

import dev.mycraft.copperline.MiningProof;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Vanilla records the recipe after a successful burn. Stored output alone cannot sign a later profile. */
@Mixin(AbstractFurnaceBlockEntity.class)
abstract class MiningFurnaceProofMixin {
    @Inject(method = "setRecipeUsed", at = @At("TAIL"))
    private void copperline$fired(RecipeHolder<?> recipe, CallbackInfo ci) {
        var furnace = (AbstractFurnaceBlockEntity) (Object) this;
        if (recipe != null) MiningProof.fired(furnace, recipe.id(), furnace.getItem(2));
    }
}
