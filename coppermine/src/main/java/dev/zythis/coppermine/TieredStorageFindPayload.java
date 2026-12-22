package dev.zythis.coppermine;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** The Find box of a tiered chest or barrel (#392): the server searches the whole storage and marks matching rows. */
public record TieredStorageFindPayload(int menuId, String query) implements CustomPacketPayload {
    public static final int MAX_LENGTH = 50;
    public static final Type<TieredStorageFindPayload> TYPE = new Type<>(Copperline.id("tiered_storage_find"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TieredStorageFindPayload> CODEC = StreamCodec.of(
            (b, p) -> { b.writeVarInt(p.menuId); b.writeUtf(p.query, MAX_LENGTH); },
            b -> new TieredStorageFindPayload(b.readVarInt(), b.readUtf(MAX_LENGTH)));

    @Override public Type<TieredStorageFindPayload> type() { return TYPE; }

    public static void handle(TieredStorageFindPayload p, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player && player.containerMenu instanceof TieredStorageMenu menu
                    && menu.containerId == p.menuId) menu.find(player, p.query);
        });
    }
}
