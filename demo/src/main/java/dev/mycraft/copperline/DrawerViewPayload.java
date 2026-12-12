package dev.mycraft.copperline;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Localized searches arrange one viewer's existing physical slots. Inventory clicks still carry vanilla slot IDs. */
public record DrawerViewPayload(int menuId, boolean filtered, int[] ordinals) implements CustomPacketPayload {
    public static final Type<DrawerViewPayload> TYPE = new Type<>(Copperline.id("drawer_view"));
    public static final StreamCodec<RegistryFriendlyByteBuf,DrawerViewPayload> CODEC = StreamCodec.of(
        (buf, m) -> {buf.writeVarInt(m.menuId);buf.writeBoolean(m.filtered);buf.writeVarIntArray(m.ordinals);},
        buf -> new DrawerViewPayload(buf.readVarInt(),buf.readBoolean(),buf.readVarIntArray(ProjectTableEntity.PAGE)));

    @Override public Type<DrawerViewPayload> type(){return TYPE;}
    public static void handle(DrawerViewPayload m, IPayloadContext ctx){
        ctx.enqueueWork(()->{
            if(ctx.player() instanceof ServerPlayer player && player.containerMenu instanceof ProjectTableMenu menu
                    && menu.containerId==m.menuId && menu.stillValid(player))
                menu.setDrawerView(m.filtered,m.ordinals);
        });
    }
}
