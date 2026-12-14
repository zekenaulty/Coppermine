package dev.mycraft.copperline.mixin;

import com.simibubi.create.content.kinetics.saw.SawBlockEntity;
import dev.mycraft.copperline.WorksProduction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Stamps each finished saw cut, so a works lumber mill can prove fresh production. */
@Mixin(value = SawBlockEntity.class, remap = false)
public abstract class WorksSawMixin {
    @Unique private ItemStack copperline$input = ItemStack.EMPTY;

    @Inject(method = "applyRecipe", at = @At("HEAD"))
    private void copperline$before(CallbackInfo ci) {
        var saw = (SawBlockEntity) (Object) this;
        copperline$input = saw.getLevel() instanceof ServerLevel ? saw.inventory.getStackInSlot(0).copy() : ItemStack.EMPTY;
    }

    @Inject(method = "applyRecipe", at = @At("RETURN"))
    private void copperline$after(CallbackInfo ci) {
        var saw = (SawBlockEntity) (Object) this;
        if (!copperline$input.isEmpty()) WorksProduction.sawn(saw, copperline$input, saw.inventory.getStackInSlot(0));
        copperline$input = ItemStack.EMPTY;
    }
}
