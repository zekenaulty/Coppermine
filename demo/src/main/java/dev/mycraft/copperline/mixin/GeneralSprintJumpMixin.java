package dev.mycraft.copperline.mixin;

import dev.mycraft.copperline.GeneralSkills;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Only the first call is the sprint-jump expense; an ordinary jump keeps its native hunger cost. */
@Mixin(Player.class)
abstract class GeneralSprintJumpMixin {
    @ModifyArg(method = "jumpFromGround", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/player/Player;causeFoodExhaustion(F)V", ordinal = 0), index = 0)
    private float copperline$conditionedSprintJump(float amount) {
        return GeneralSkills.movementExhaustion((Player)(Object)this, amount);
    }
}
