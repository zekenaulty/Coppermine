package dev.zythis.coppermine.mixin;

import dev.zythis.coppermine.ProjectTableMenu;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** After vanilla validates the open menu, before either the withdrawal or the prediction-cache writes. */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class FilteredDrawerClick {
    @Shadow public ServerPlayer player;

    @Inject(method = "handleContainerClick", cancellable = true, require = 1,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;suppressRemoteUpdates()V"))
    private void coppermine$drawerClick(ServerboundContainerClickPacket click, CallbackInfo ci) {
        if (player.containerMenu instanceof ProjectTableMenu menu && menu.refuseStalePickup(click)) ci.cancel();
    }
}
