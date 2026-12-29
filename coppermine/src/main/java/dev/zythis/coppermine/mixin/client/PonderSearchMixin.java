package dev.zythis.coppermine.mixin.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.createmod.ponder.foundation.PonderTooltipHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ponder 1.0.82 updates hover state and measures its hold-key bar even when a search worker requests a tooltip. */
@Mixin(value = PonderTooltipHandler.class, remap = false)
abstract class PonderSearchMixin {
    @Inject(method = "addToTooltip(Ljava/util/List;Lnet/minecraft/world/item/ItemStack;)V", at = @At("HEAD"),
            cancellable = true, require = 1)
    private static void copperline$onlyDrawHoverHintsOnRenderThread(CallbackInfo callback) {
        // Language reload starts asynchronous search indexing before the render thread replaces its fonts.
        // Skip only the transient Ponder decoration. Other tooltip listeners still contribute searchable text.
        if (!RenderSystem.isOnRenderThread()) callback.cancel();
    }
}
