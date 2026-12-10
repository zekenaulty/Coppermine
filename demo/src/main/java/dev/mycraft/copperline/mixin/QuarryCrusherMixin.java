package dev.mycraft.copperline.mixin;

import com.simibubi.create.content.kinetics.crusher.CrushingWheelControllerBlockEntity;
import dev.mycraft.copperline.RefinerCommission;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=CrushingWheelControllerBlockEntity.class,remap=false)
public abstract class QuarryCrusherMixin {
    @Unique private boolean copperline$gravel;
    @Inject(method="applyRecipe",at=@At("HEAD"))
    private void copperline$start(CallbackInfo ci){
        var gap=(CrushingWheelControllerBlockEntity)(Object)this;
        copperline$gravel=gap.getLevel() instanceof ServerLevel && gap.inventory.getStackInSlot(0).is(Items.GRAVEL);
    }
    @Inject(method="applyRecipe",at=@At("RETURN"))
    private void copperline$finish(CallbackInfo ci){
        if(copperline$gravel)RefinerCommission.crushedGravel((CrushingWheelControllerBlockEntity)(Object)this);
    }
}
