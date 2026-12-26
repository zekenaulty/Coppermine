package dev.zythis.coppermine.mixin;

import dev.zythis.coppermine.FoldGallery;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** No remote menu, drops, custom transfers or rewards during a gallery visit. Keep transport acks alive. */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class GalleryInputMixin {
    @Shadow public ServerPlayer player;

    @Inject(method = "shouldHandleMessage", at = @At("HEAD"), cancellable = true)
    private void coppermine$gallery(Packet<?> packet, CallbackInfoReturnable<Boolean> cir) {
        if (player == null || !FoldGallery.inside(player)) return;
        if (packet instanceof ServerboundCustomPayloadPacket
                || packet instanceof ServerboundContainerClickPacket || packet instanceof ServerboundContainerButtonClickPacket
                || packet instanceof ServerboundSetCreativeModeSlotPacket || packet instanceof ServerboundPlaceRecipePacket
                || packet instanceof ServerboundPlayerActionPacket || packet instanceof ServerboundPickItemPacket
                || packet instanceof ServerboundSetCarriedItemPacket || packet instanceof ServerboundUseItemOnPacket
                || packet instanceof ServerboundUseItemPacket || packet instanceof ServerboundInteractPacket
                || packet instanceof ServerboundEditBookPacket || packet instanceof ServerboundTeleportToEntityPacket
                || packet instanceof ServerboundPlayerCommandPacket cmd
                    && cmd.getAction() == ServerboundPlayerCommandPacket.Action.START_FALL_FLYING) cir.setReturnValue(false);
    }
}
