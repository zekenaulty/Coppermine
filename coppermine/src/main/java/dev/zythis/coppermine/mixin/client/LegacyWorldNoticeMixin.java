package dev.zythis.coppermine.mixin.client;

import com.llamalad7.mixinextras.sugar.Local;
import dev.zythis.coppermine.LegacyWorldGuard;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldOpenFlows;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WorldOpenFlows.class)
abstract class LegacyWorldNoticeMixin {
    // Replace only our own refusal's generic file-access toast. Vanilla still logs the reason.
    @Inject(method = "createWorldAccess", cancellable = true, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/toasts/SystemToast;onWorldAccessFailure(Lnet/minecraft/client/Minecraft;Ljava/lang/String;)V"))
    private void coppermine$explain(String levelId, CallbackInfoReturnable<LevelStorageSource.LevelStorageAccess> result,
                                    @Local IOException failure) {
        if (!(failure instanceof LegacyWorldGuard.Refused)) return;
        var client = Minecraft.getInstance();
        client.setScreen(new AlertScreen(() -> client.setScreen(new SelectWorldScreen(new TitleScreen())),
                Component.literal("Coppermine left this world unchanged"), Component.literal(failure.getMessage())));
        result.setReturnValue(null);
    }
}
