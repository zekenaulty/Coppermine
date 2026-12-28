package dev.zythis.coppermine.mixin.client;

import dev.zythis.coppermine.client.Arrival740;
import dev.zythis.coppermine.client.ToolmakingClient;
import java.util.List;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetDataPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientPacketListener.class)
abstract class QuotePackets740 {
    @Inject(method="handleContainerSetSlot",at=@At("RETURN"))
    private void arrival740$slot(ClientboundContainerSetSlotPacket packet,CallbackInfo ci) {
        Arrival740.see(packet.getContainerId(),"slot."+packet.getSlot()+"."+packet.getStateId(),null);
    }
    @Inject(method="handleContainerContent",at=@At("RETURN"))
    private void arrival740$content(ClientboundContainerSetContentPacket packet,CallbackInfo ci) {
        Arrival740.see(packet.getContainerId(),"content."+packet.getStateId(),null);
    }
    @Inject(method="handleContainerSetData",at=@At("RETURN"))
    private void arrival740$data(ClientboundContainerSetDataPacket packet,CallbackInfo ci) {
        Arrival740.see(packet.getContainerId(),"data."+packet.getId()+"."+packet.getValue(),null);
    }
}

@Mixin(value=ToolmakingClient.Bench.class,remap=false)
abstract class QuoteClicks740 {
    @Inject(method="statusLine",at=@At("RETURN"))
    private void arrival740$status(CallbackInfoReturnable<Component> ci) {
        if (net.minecraft.client.gui.screens.Screen.hasShiftDown() && ci.getReturnValue().getString().startsWith("Make room"))
            Arrival740.see(-1,"status",List.of(ci.getReturnValue()));
    }
    @Inject(method="send",at=@At("HEAD"))
    private void arrival740$send(int action,CallbackInfo ci) {
        Arrival740.see(-1,"send."+action,null);
    }
    @Inject(method="slotClicked",at=@At("HEAD"))
    private void arrival740$before(Slot slot,int n,int button,ClickType type,CallbackInfo ci) {
        Arrival740.see(-1,"before."+n+"."+button+"."+type,null);
    }
    @Inject(method="slotClicked",at=@At("RETURN"))
    private void arrival740$after(Slot slot,int n,int button,ClickType type,CallbackInfo ci) {
        Arrival740.see(-1,"after."+n+"."+button+"."+type,null);
    }
    @Inject(method="quoteLines",at=@At("HEAD"))
    private void arrival740$read(CallbackInfoReturnable<List<Component>> ci) {
        Arrival740.see(-1,"help",null);
    }
    @Inject(method="quoteLines",at=@At("RETURN"))
    private void arrival740$shown(CallbackInfoReturnable<List<Component>> ci) {
        Arrival740.see(-1,"returned",ci.getReturnValue());
    }
}
