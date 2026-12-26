package dev.zythis.coppermine.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.zythis.coppermine.FoldGallery;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The aisle neither charges movement hunger nor supplies a safe place to regenerate. */
@Mixin(Player.class)
abstract class GalleryHungerMixin {
    @Inject(method = "causeFoodExhaustion", at = @At("HEAD"), cancellable = true)
    private void coppermine$walk(float amount, CallbackInfo ci) {
        if (FoldGallery.inside((Player)(Object)this)) ci.cancel();
    }

    @WrapWithCondition(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/food/FoodData;tick(Lnet/minecraft/world/entity/player/Player;)V"))
    private boolean coppermine$metabolism(FoodData data, Player p) {
        return !FoldGallery.inside(p);
    }

    // Peaceful has its own recovery outside FoodData.tick.
    @ModifyExpressionValue(method = "aiStep", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/world/level/GameRules;getBoolean(Lnet/minecraft/world/level/GameRules$Key;)Z"))
    private boolean coppermine$peacefulRecovery(boolean enabled) {
        return enabled && !FoldGallery.inside((Player)(Object)this);
    }
}
