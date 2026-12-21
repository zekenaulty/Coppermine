package dev.mycraft.copperline.mixin;

import com.simibubi.create.content.kinetics.deployer.ManualApplicationRecipe;
import dev.mycraft.copperline.ProductionMastery;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Create 6.0.10 changes the log first and consumes one ingot or alloy on the paid survival path. */
@Mixin(value = ManualApplicationRecipe.class, remap = false)
public abstract class CasingMasteryMixin {
    @Inject(method = "manualApplicationRecipesApplyInWorld", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;shrink(I)V", shift = At.Shift.AFTER), require = 1)
    private static void copperline$paidApplication(PlayerInteractEvent.RightClickBlock event, CallbackInfo callback) {
        if (event.getEntity() instanceof ServerPlayer player)
            ProductionMastery.applied(player, event.getLevel().getBlockState(event.getPos()));
    }
}
