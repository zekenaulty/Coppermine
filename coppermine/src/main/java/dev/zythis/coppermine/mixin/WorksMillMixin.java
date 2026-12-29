package dev.zythis.coppermine.mixin;

import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import dev.zythis.coppermine.MillTrial;
import dev.zythis.coppermine.WorksProduction;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keep general grinding counts independent of a selected mill's water-power trial. */
@Mixin(value = MillstoneBlockEntity.class, remap = false)
public abstract class WorksMillMixin {
    @Unique private int copperline$timer;
    @Unique private int copperline$input = -1;
    @Unique private int copperline$flour;

    @Inject(method = "tick", at = @At("HEAD"))
    private void copperline$beforeTick(CallbackInfo ci) {
        copperline$timer = ((MillstoneBlockEntity) (Object) this).timer;
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void copperline$afterTick(CallbackInfo ci) {
        var mill = (MillstoneBlockEntity) (Object) this;
        // The last decrement invokes process() inside tick(). A pause leaves the timer unchanged.
        if (mill.timer > 0 && mill.timer != copperline$timer && mill.getLevel() instanceof ServerLevel)
            MillTrial.progress(mill, copperline$timer <= 0);
    }

    @Inject(method = "process", at = @At("HEAD"))
    private void copperline$before(CallbackInfo ci) {
        var mill = (MillstoneBlockEntity) (Object) this;
        copperline$input = mill.getLevel() instanceof ServerLevel ? mill.inputInv.getStackInSlot(0).getCount() : -1;
        if (copperline$input >= 0) copperline$flour = MillTrial.beforeProcess(mill);
    }

    @Inject(method = "process", at = @At("RETURN"))
    private void copperline$after(CallbackInfo ci) {
        var mill = (MillstoneBlockEntity) (Object) this;
        if (copperline$input >= 0) {
            int left = mill.inputInv.getStackInSlot(0).getCount();
            WorksProduction.ground(mill, copperline$input, left, copperline$flour);
            MillTrial.afterProcess(mill, copperline$flour, left < copperline$input);
        }
        copperline$input = -1;
    }
}
