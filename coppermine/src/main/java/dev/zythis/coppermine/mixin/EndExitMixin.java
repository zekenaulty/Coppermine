package dev.zythis.coppermine.mixin;

import dev.zythis.coppermine.EndJourney;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.DimensionTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Repeat End exits call this helper directly, without PlayerList's respawn-position event. */
@Mixin(ServerPlayer.class)
abstract class EndExitMixin {
    @Inject(method="findRespawnPositionAndUseSpawnBlock",at=@At("RETURN"),cancellable=true)
    private void coppermine$repeatEndReturn(boolean fromEnd,DimensionTransition.PostDimensionTransition post,
                                       CallbackInfoReturnable<DimensionTransition> cir){
        var player=(ServerPlayer)(Object)this;
        // Credits and death remove the old player before PlayerList computes its respawn. Its event owns those cases.
        if(player.level().dimension()==Level.END&&!player.isRemoved()&&!player.wonGame)
            cir.setReturnValue(EndJourney.resolveEndExit(player,cir.getReturnValue()));
    }
}
