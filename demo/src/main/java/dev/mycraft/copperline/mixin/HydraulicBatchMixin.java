package dev.mycraft.copperline.mixin;

import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import dev.mycraft.copperline.HydraulicCommission;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=MillstoneBlockEntity.class,remap=false)
public abstract class HydraulicBatchMixin {
    @Unique private int copperline$sandBefore;
    @Unique private boolean copperline$watchSand;
    @Unique private static int copperline$sand(MillstoneBlockEntity mill){
        int n=0;
        for(int i=0;i<mill.outputInv.getSlots();i++){
            var stack=mill.outputInv.getStackInSlot(i);
            if(stack.is(Items.SAND))n+=stack.getCount();
        }
        return n;
    }
    @Inject(method="process",at=@At("HEAD"))
    private void copperline$before(CallbackInfo ci){
        var mill=(MillstoneBlockEntity)(Object)this;
        copperline$watchSand=mill.getLevel() instanceof ServerLevel && !HydraulicCommission.hasSample(mill)
            && mill.inputInv.getStackInSlot(0).is(Items.COBBLESTONE);
        if(copperline$watchSand)copperline$sandBefore=copperline$sand(mill);
    }
    @Inject(method="process",at=@At("RETURN"))
    private void copperline$after(CallbackInfo ci){
        if(!copperline$watchSand)return;
        copperline$watchSand=false;
        var mill=(MillstoneBlockEntity)(Object)this;
        if(copperline$sand(mill)>copperline$sandBefore)HydraulicCommission.finishSand(mill);
    }
}
