package dev.zythis.coppermine.mixin;

import dev.zythis.coppermine.FoldGallery;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A reconnect can restore coordinates in a reallocated room before the recovery tick. */
@Mixin(ServerPlayer.class)
abstract class GalleryTrackingMixin {
    @Inject(method = "broadcastToPlayer", at = @At("HEAD"), cancellable = true)
    private void coppermine$privateVisit(ServerPlayer observer, CallbackInfoReturnable<Boolean> cir) {
        if (FoldGallery.inside((ServerPlayer)(Object)this)) cir.setReturnValue(false);
    }
}
