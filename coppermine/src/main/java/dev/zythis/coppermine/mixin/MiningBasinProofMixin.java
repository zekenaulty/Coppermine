package dev.zythis.coppermine.mixin;

import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.basin.BasinRecipe;
import dev.zythis.coppermine.MiningProof;
import dev.zythis.coppermine.incident.BasinWatch;
import net.minecraft.world.item.crafting.Recipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The two-argument entry point commits a charge. Create's match and simulation paths bypass it. */
@Mixin(value = BasinRecipe.class, remap = false)
abstract class MiningBasinProofMixin {
    @Inject(method = "apply(Lcom/simibubi/create/content/processing/basin/BasinBlockEntity;Lnet/minecraft/world/item/crafting/Recipe;)Z",
            at = @At("HEAD"))
    private static void coppermine$beforePress(BasinBlockEntity basin, Recipe<?> recipe, CallbackInfoReturnable<Boolean> result) {
        BasinWatch.apply(basin, recipe, null);
    }

    @Inject(method = "apply(Lcom/simibubi/create/content/processing/basin/BasinBlockEntity;Lnet/minecraft/world/item/crafting/Recipe;)Z",
            at = @At("RETURN"))
    private static void copperline$pressed(BasinBlockEntity basin, Recipe<?> recipe, CallbackInfoReturnable<Boolean> result) {
        BasinWatch.apply(basin, recipe, result.getReturnValueZ());
        if (result.getReturnValueZ()) {
            MiningProof.pressed(basin, recipe);
            dev.zythis.coppermine.WorksCredit.compacted(basin);
            dev.zythis.coppermine.WorksProduction.mixed(basin, recipe);
        }
    }
}
