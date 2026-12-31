package dev.zythis.coppermine.mixin;

import com.simibubi.create.content.kinetics.belt.transport.TransportedItemStack;
import com.simibubi.create.content.kinetics.press.MechanicalPressBlockEntity;
import dev.zythis.coppermine.WorksCredit;
import dev.zythis.coppermine.WorksProduction;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = MechanicalPressBlockEntity.class, remap = false)
public abstract class WorksPressMixin {
    @Inject(method = "onItemPressed", at = @At("HEAD"))
    private void coppermine$pressed(ItemStack result, CallbackInfo callback) {
        WorksCredit.pressed((MechanicalPressBlockEntity) (Object) this, result);
    }

    @Inject(method = "tryProcessOnBelt", at = @At("RETURN"))
    private void coppermine$depot(TransportedItemStack input, List<ItemStack> results, boolean simulate,
                                 CallbackInfoReturnable<Boolean> callback) {
        if (!simulate && callback.getReturnValueZ() && results != null && !results.isEmpty())
            WorksProduction.pressed((MechanicalPressBlockEntity) (Object) this, results.getFirst());
    }
}
