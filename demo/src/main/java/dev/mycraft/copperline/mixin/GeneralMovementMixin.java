package dev.mycraft.copperline.mixin;

import dev.mycraft.copperline.GeneralSkills;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** The native statistic path charges swimming and sprinting here, independently of other exhaustion causes. */
@Mixin(ServerPlayer.class)
abstract class GeneralMovementMixin {
    @ModifyArg(method = "checkMovementStatistics", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/server/level/ServerPlayer;causeFoodExhaustion(F)V"), index = 0)
    private float copperline$conditionedMovement(float amount) {
        return GeneralSkills.movementExhaustion((ServerPlayer)(Object)this, amount);
    }
}
