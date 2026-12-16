package dev.mycraft.copperline;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Syncs the client's held Ctrl modifier for Omni-Tool force/absolute wrench right-clicks. */
public record OmniModifierPayload(boolean ctrl) implements CustomPacketPayload {
    public static final Type<OmniModifierPayload> TYPE = new Type<>(Copperline.id("omni_modifier"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OmniModifierPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.BOOL, OmniModifierPayload::ctrl, OmniModifierPayload::new);

    @Override public Type<OmniModifierPayload> type() { return TYPE; }

    public static void handle(OmniModifierPayload packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) packet.apply(player);
        });
    }

    public void apply(ServerPlayer player) {
        OmniWrench.setCtrl(player, ctrl && player.isAlive() && !player.isSpectator());
    }
}
