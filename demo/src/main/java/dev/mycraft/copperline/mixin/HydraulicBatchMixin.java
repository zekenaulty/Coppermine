package dev.mycraft.copperline.mixin;

import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import dev.mycraft.copperline.HydraulicCommission;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=MillstoneBlockEntity.class,remap=false)
public abstract class HydraulicBatchMixin {
    @Unique private int copperline$inputBefore;
    @Unique private boolean copperline$watch;
    // Any batch counts: a finished recipe always takes from the input slot.
    @Inject(method="process",at=@At("HEAD"))
    private void copperline$before(CallbackInfo ci){
        var mill=(MillstoneBlockEntity)(Object)this;
        var input=mill.inputInv.getStackInSlot(0);
        copperline$watch=mill.getLevel() instanceof ServerLevel && !HydraulicCommission.hasSample(mill) && !input.isEmpty();
        if(copperline$watch)copperline$inputBefore=input.getCount();
    }
    @Inject(method="process",at=@At("RETURN"))
    private void copperline$after(CallbackInfo ci){
        if(!copperline$watch)return;
        copperline$watch=false;
        var mill=(MillstoneBlockEntity)(Object)this;
        if(mill.inputInv.getStackInSlot(0).getCount()<copperline$inputBefore)HydraulicCommission.finishBatch(mill);
    }
}
