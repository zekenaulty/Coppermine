package dev.mycraft.copperline.mixin;

import com.simibubi.create.content.kinetics.drill.DrillBlockEntity;
import dev.mycraft.copperline.CobbleforgeBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Create normally clears the cell directly, bypassing onDestroyedByPlayer. Keep its timing and crack reset. */
@Mixin(value = DrillBlockEntity.class, remap = false)
abstract class CobbleforgeDrillMixin {
    @Shadow protected abstract BlockPos getBreakingPos();

    @Inject(method = "onBlockBroken", at = @At("HEAD"), cancellable = true)
    private void copperline$drillCobbleforge(BlockState state, CallbackInfo ci) {
        if (!(state.getBlock() instanceof CobbleforgeBlock)) return;
        ci.cancel();
        if (((DrillBlockEntity) (Object) this).getLevel() instanceof ServerLevel server)
            CobbleforgeBlock.drill(server, getBreakingPos(), state);
    }
}
