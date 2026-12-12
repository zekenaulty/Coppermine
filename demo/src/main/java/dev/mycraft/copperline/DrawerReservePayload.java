package dev.mycraft.copperline;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record DrawerReservePayload(int menuId,int index,int stacks) implements CustomPacketPayload {
    public static final Type<DrawerReservePayload> TYPE=new Type<>(Copperline.id("drawer_reserve"));
    public static final StreamCodec<RegistryFriendlyByteBuf,DrawerReservePayload> CODEC=StreamCodec.of(
        (b,p)->{b.writeVarInt(p.menuId);b.writeVarInt(p.index);b.writeVarInt(p.stacks);},
        b->new DrawerReservePayload(b.readVarInt(),b.readVarInt(),b.readVarInt()));
    @Override public Type<DrawerReservePayload> type(){return TYPE;}
    public static void handle(DrawerReservePayload p,IPayloadContext ctx){
        ctx.enqueueWork(()->{
            if(ctx.player() instanceof ServerPlayer player && player.containerMenu instanceof DrawerReserveMenu menu
                    && menu.containerId==p.menuId)menu.update(player,p.index,p.stacks);
        });
    }
}
