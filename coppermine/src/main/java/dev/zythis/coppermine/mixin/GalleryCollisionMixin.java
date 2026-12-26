package dev.zythis.coppermine.mixin;

import dev.zythis.coppermine.FoldGallery;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Ignore player-to-player displacement during login recovery. The solid floor stays collidable. */
@Mixin(LivingEntity.class)
abstract class GalleryCollisionMixin {
    @Inject(method = "isPushable", at = @At("HEAD"), cancellable = true)
    private void coppermine$alone(CallbackInfoReturnable<Boolean> cir) {
        if ((Object)this instanceof Player p && FoldGallery.inside(p)) cir.setReturnValue(false);
    }
}
