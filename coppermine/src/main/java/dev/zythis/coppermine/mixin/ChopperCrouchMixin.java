package dev.zythis.coppermine.mixin;

import dev.zythis.coppermine.ClockworkChopper;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lets a Clockwork Chopper pilot crouch with a gun that uses it. Every other vehicle keeps the vanilla answer. */
@Mixin(Player.class)
abstract class ChopperCrouchMixin {
    @Inject(method = "wantsToStopRiding", at = @At("RETURN"), cancellable = true)
    private void coppermine$crouchWithAGun(CallbackInfoReturnable<Boolean> cir) {
        var player = (Player)(Object)this;
        if (player.getVehicle() instanceof ClockworkChopper chopper)
            cir.setReturnValue(chopper.pilotLeaves(player, cir.getReturnValue()));
    }
}
