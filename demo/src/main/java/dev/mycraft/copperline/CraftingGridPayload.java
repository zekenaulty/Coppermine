package dev.mycraft.copperline;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record CraftingGridPayload(int menuId, CraftingGridAction action) implements CustomPacketPayload {
    static final Type<CraftingGridPayload> TYPE = new Type<>(Copperline.id("crafting_grid_action"));
    static final StreamCodec<RegistryFriendlyByteBuf, CraftingGridPayload> CODEC = StreamCodec.of(
            (buf, p) -> { buf.writeVarInt(p.menuId); buf.writeEnum(p.action); },
            buf -> new CraftingGridPayload(buf.readVarInt(), buf.readEnum(CraftingGridAction.class)));
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

    static void handle(CraftingGridPayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) payload.action.apply(player, payload.menuId);
        });
    }
}
