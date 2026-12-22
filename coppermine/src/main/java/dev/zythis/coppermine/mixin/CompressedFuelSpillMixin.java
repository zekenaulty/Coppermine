package dev.zythis.coppermine.mixin;

import dev.zythis.coppermine.CompressedFuel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A furnace that goes drops its unburned compressed-fuel reserve with its contents (#379). */
@Mixin(AbstractFurnaceBlock.class)
abstract class CompressedFuelSpillMixin {
    @Inject(method = "onRemove", at = @At("HEAD"))
    private void copperline$spillReserve(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved, CallbackInfo ci) {
        if (level instanceof ServerLevel && !state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof AbstractFurnaceBlockEntity furnace)
            CompressedFuel.spill(level, pos, furnace);
    }
}
