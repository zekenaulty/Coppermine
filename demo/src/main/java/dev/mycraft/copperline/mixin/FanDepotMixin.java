package dev.mycraft.copperline.mixin;

import com.simibubi.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour;
import com.simibubi.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour.TransportedResult;
import com.simibubi.create.content.kinetics.belt.transport.TransportedItemStack;
import com.simibubi.create.content.kinetics.fan.AirCurrent;
import com.simibubi.create.content.kinetics.fan.processing.FanProcessingType;
import dev.mycraft.copperline.FanCommission;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=AirCurrent.class,remap=false)
public abstract class FanDepotMixin {
    @Inject(method="lambda$tickAffectedHandlers$0",at=@At("RETURN"))
    private void copperline$receipt(Level level,FanProcessingType type,TransportedItemStackHandlerBehaviour handler,
            TransportedItemStack input,CallbackInfoReturnable<TransportedResult> callback){
        FanCommission.completed(level,type,handler,input,callback.getReturnValue());
    }
}
