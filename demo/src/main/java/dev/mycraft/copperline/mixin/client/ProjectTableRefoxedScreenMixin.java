package dev.mycraft.copperline.mixin.client;

import dev.mycraft.copperline.client.ProjectTableScreen;
import dev.mycraft.copperline.client.KilnScreen;
import invtweaks.events.ClientEvents;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** ReFoxed 1.4.0 has already installed its player controls here and is about to discover external slots. */
@Mixin(value = ClientEvents.class, remap = false)
public abstract class ProjectTableRefoxedScreenMixin {
    @Inject(method = "onScreenEventInit", at = @At(value = "INVOKE",
            target = "Linvtweaks/config/InvTweaksConfig;getPlayerContOverride(Lnet/minecraft/world/entity/player/Player;Ljava/lang/String;Ljava/lang/String;)Linvtweaks/config/ContOverride;"),
            cancellable = true, require = 1)
    private static void copperline$useNativeDrawerControls(ScreenEvent.Init.Post event, CallbackInfo callback) {
        if (event.getScreen() instanceof ProjectTableScreen || event.getScreen() instanceof KilnScreen) callback.cancel();
    }
}
