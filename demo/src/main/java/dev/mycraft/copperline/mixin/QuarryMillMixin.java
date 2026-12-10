package dev.mycraft.copperline.mixin;

import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import dev.mycraft.copperline.RefinerCommission;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=MillstoneBlockEntity.class,remap=false)
public abstract class QuarryMillMixin {
    @Unique private int copperline$previousGravel;
    @Unique private int copperline$gravel(MillstoneBlockEntity mill){
        int n=0;for(int i=0;i<mill.outputInv.getSlots();i++){var s=mill.outputInv.getStackInSlot(i);if(s.is(Items.GRAVEL))n+=s.getCount();}return n;
    }
    @Inject(method="process",at=@At("HEAD"))
    private void copperline$start(CallbackInfo ci){
        var mill=(MillstoneBlockEntity)(Object)this;
        copperline$previousGravel=mill.getLevel() instanceof ServerLevel && mill.inputInv.getStackInSlot(0).is(Items.SAND)
                && !RefinerCommission.marked(mill)?copperline$gravel(mill):-1;
    }
    @Inject(method="process",at=@At("RETURN"))
    private void copperline$finish(CallbackInfo ci){
        var mill=(MillstoneBlockEntity)(Object)this;
        if(copperline$previousGravel>=0 && copperline$gravel(mill)>copperline$previousGravel)RefinerCommission.mark(mill);
    }
}
