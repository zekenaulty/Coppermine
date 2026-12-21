package dev.zythis.coppermine.mixin;

import dev.zythis.coppermine.WorldStarts;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Vanilla scatters a new or bed-less player around the world spawn and stands them on the highest block of the
 * column: the roof of a Stone Block world (y 320), a fence post or the generator in the homestead. Copperline starts
 * place the spawn by hand, so players arrive exactly there.
 */
@Mixin(ServerPlayer.class)
abstract class StartSpawnMixin {
    @Inject(method="adjustSpawnLocation",at=@At("HEAD"),cancellable=true)
    private void coppermine$exactStartSpawn(ServerLevel level,BlockPos pos,CallbackInfoReturnable<BlockPos> cir){
        if(WorldStarts.exactSpawn(level))cir.setReturnValue(pos);
    }
}
