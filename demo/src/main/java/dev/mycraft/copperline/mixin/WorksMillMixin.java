package dev.mycraft.copperline.mixin;

import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import dev.mycraft.copperline.WorksProduction;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Stamps each millstone pass, so a works ore mill can prove fresh production. */
@Mixin(value = MillstoneBlockEntity.class, remap = false)
public abstract class WorksMillMixin {
    @Unique private int copperline$input = -1;

    @Inject(method = "process", at = @At("HEAD"))
    private void copperline$before(CallbackInfo ci) {
        var mill = (MillstoneBlockEntity) (Object) this;
        copperline$input = mill.getLevel() instanceof ServerLevel ? mill.inputInv.getStackInSlot(0).getCount() : -1;
    }

    @Inject(method = "process", at = @At("RETURN"))
    private void copperline$after(CallbackInfo ci) {
        var mill = (MillstoneBlockEntity) (Object) this;
        if (copperline$input >= 0) WorksProduction.ground(mill, copperline$input, mill.inputInv.getStackInSlot(0).getCount());
        copperline$input = -1;
    }
}
