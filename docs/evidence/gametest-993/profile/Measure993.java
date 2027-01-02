package dev.zythis.coppermine.testmixin;
import dev.ftb.mods.ftbteams.data.ClientTeamManagerImpl;
import dev.zythis.coppermine.LoginProfile993;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(value=ClientTeamManagerImpl.class,remap=false)
public abstract class Measure993 {
    @Inject(method="forSyncing",at=@At("HEAD"))
    private static void before(CallbackInfoReturnable<ClientTeamManagerImpl> result){LoginProfile993.begin();}
    @Inject(method="forSyncing",at=@At("RETURN"))
    private static void after(CallbackInfoReturnable<ClientTeamManagerImpl> result){LoginProfile993.end(result.getReturnValue());}
}
