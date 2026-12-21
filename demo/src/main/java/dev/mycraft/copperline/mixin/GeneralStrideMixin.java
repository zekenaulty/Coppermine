package dev.mycraft.copperline.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.mycraft.copperline.GeneralSkills;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Keep native collision checks and native climbing. Apply the same rules on both sides. */
@Mixin(LivingEntity.class)
abstract class GeneralStrideMixin {
    @Shadow protected boolean jumping;

    @ModifyReturnValue(method = "maxUpStep", at = @At("RETURN"))
    private float copperline$stepHeight(float height) {
        return (Object)this instanceof Player player ? GeneralSkills.stepHeight(player, height) : height;
    }

    @ModifyExpressionValue(method = "handleRelativeFrictionAndCalculateMovement",
        at = @At(value = "CONSTANT", args = "doubleValue=0.2"))
    private double copperline$ladderImpulse(double impulse) {
        return jumping && (Object)this instanceof Player player ? GeneralSkills.ladderImpulse(player, impulse) : impulse;
    }
}
