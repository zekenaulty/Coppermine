package dev.mycraft.copperline;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** View changes never write reserve policies. */
public record DrawerReserveViewPayload(int menuId, String query, DrawerReserveMenu.Order order) implements CustomPacketPayload {
    public static final int MAX_LENGTH = 64;
    public static final Type<DrawerReserveViewPayload> TYPE = new Type<>(Copperline.id("drawer_reserve_view"));
    public static final StreamCodec<RegistryFriendlyByteBuf,DrawerReserveViewPayload> CODEC = StreamCodec.of(
        (b,p) -> { b.writeVarInt(p.menuId); b.writeUtf(p.query, MAX_LENGTH); b.writeEnum(p.order); },
        b -> new DrawerReserveViewPayload(b.readVarInt(), b.readUtf(MAX_LENGTH), b.readEnum(DrawerReserveMenu.Order.class)));
    @Override public Type<DrawerReserveViewPayload> type(){return TYPE;}
    public static void handle(DrawerReserveViewPayload p, IPayloadContext ctx){
        ctx.enqueueWork(() -> {
            if(ctx.player() instanceof ServerPlayer player && player.containerMenu instanceof DrawerReserveMenu menu
                    && menu.containerId == p.menuId) menu.filter(player, p.query, p.order);
        });
    }
}
