package dev.zythis.coppermine.mixin.client;

import dev.zythis.coppermine.client.BeltSwitchClient;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * While the belt covers the bag (#955), its slots are neither drawn nor found. Screen events can't do this: vanilla
 * looks slots up again on hover, drag and release, and a release over a covered slot would drop the cursor into it.
 */
@Mixin(AbstractContainerScreen.class)
abstract class BeltSwitchScreenMixin {
    @Inject(method = "isHovering(Lnet/minecraft/world/inventory/Slot;DD)Z", at = @At("HEAD"), cancellable = true)
    private void coppermine$hideFromPointer(Slot slot, double x, double y, CallbackInfoReturnable<Boolean> cir) {
        if (BeltSwitchClient.covers((AbstractContainerScreen<?>) (Object) this, slot)) cir.setReturnValue(false);
    }
    /** A double-click collects from every slot in the menu, and a Shift one sends to the bag, whatever is showing. */
    @Inject(method = "slotClicked", at = @At("HEAD"), cancellable = true)
    private void coppermine$leaveBagAlone(Slot slot, int index, int button, ClickType type, CallbackInfo ci) {
        if (BeltSwitchClient.searches((AbstractContainerScreen<?>) (Object) this, type)) ci.cancel();
    }
    @Inject(method = "renderSlot", at = @At("HEAD"), cancellable = true)
    private void coppermine$hideFromView(GuiGraphics graphics, Slot slot, CallbackInfo ci) {
        if (BeltSwitchClient.covers((AbstractContainerScreen<?>) (Object) this, slot)) ci.cancel();
    }
}
