package dev.mycraft.copperline.mixin;

import com.simibubi.create.content.kinetics.drill.DrillMovementBehaviour;
import dev.mycraft.copperline.CobbleforgeBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A moving drill cannot clear a path through a permanent mining face. Treat it as a solid obstruction. */
@Mixin(value = DrillMovementBehaviour.class, remap = false)
abstract class CobbleforgeMovingDrillMixin {
    @Inject(method = "canBreak", at = @At("HEAD"), cancellable = true)
    private void copperline$stopAtCobbleforge(Level level, BlockPos pos, BlockState state,
                                              CallbackInfoReturnable<Boolean> cir) {
        if (state.getBlock() instanceof CobbleforgeBlock) cir.setReturnValue(false);
    }
}
