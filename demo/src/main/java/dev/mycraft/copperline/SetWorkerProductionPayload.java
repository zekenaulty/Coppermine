package dev.mycraft.copperline;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record SetWorkerProductionPayload(int menuId, ProductionPolicy policy, int quantity) implements CustomPacketPayload {
    public static final Type<SetWorkerProductionPayload> TYPE=new Type<>(Copperline.id("worker_production"));
    public static final StreamCodec<RegistryFriendlyByteBuf,SetWorkerProductionPayload> CODEC=StreamCodec.of(
        (buf,msg)->{buf.writeVarInt(msg.menuId);buf.writeEnum(msg.policy);buf.writeVarInt(msg.quantity);},
        buf->new SetWorkerProductionPayload(buf.readVarInt(),buf.readEnum(ProductionPolicy.class),buf.readVarInt()));
    @Override public Type<SetWorkerProductionPayload> type(){return TYPE;}
    public static void handle(SetWorkerProductionPayload msg,IPayloadContext ctx){
        ctx.enqueueWork(()->{
            if(msg.quantity<1||!(ctx.player() instanceof ServerPlayer player)
                ||!(player.containerMenu instanceof WorkerProductionMenu menu)||menu.containerId!=msg.menuId)return;
            menu.apply(player,new ProductionSettings(msg.policy,msg.quantity));
        });
    }
}
