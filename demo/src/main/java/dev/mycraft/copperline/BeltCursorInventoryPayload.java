package dev.mycraft.copperline;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Opens the ordinary inventory after the server has moved a removed host belt's cursor safely. */
public record BeltCursorInventoryPayload(int sourceMenuId) implements CustomPacketPayload {
    public static final Type<BeltCursorInventoryPayload> TYPE = new Type<>(Copperline.id("belt_cursor_inventory"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BeltCursorInventoryPayload> CODEC = StreamCodec.of(
        (buffer, packet) -> buffer.writeVarInt(packet.sourceMenuId),
        buffer -> new BeltCursorInventoryPayload(buffer.readVarInt()));

    @Override public Type<BeltCursorInventoryPayload> type() { return TYPE; }

    static void handle(BeltCursorInventoryPayload packet, IPayloadContext context) {
        context.enqueueWork(() -> dev.mycraft.copperline.client.BeltInventoryKey.openAfterBeltRemoval(packet.sourceMenuId));
    }
}
