package dev.mycraft.copperline;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** The inventory key, pressed in the world while a Work Belt is worn. */
public record OpenBeltPayload() implements CustomPacketPayload {
    public static final OpenBeltPayload INSTANCE = new OpenBeltPayload();
    public static final Type<OpenBeltPayload> TYPE = new Type<>(Copperline.id("open_belt"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OpenBeltPayload> CODEC = StreamCodec.unit(INSTANCE);

    @Override public Type<OpenBeltPayload> type() { return TYPE; }

    static void handle(OpenBeltPayload ignored, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) BeltContent.openFromInventoryKey(player);
        });
    }
}
