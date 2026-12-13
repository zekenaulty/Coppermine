package dev.mycraft.copperline.worldedit.common.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import dev.mycraft.copperline.worldedit.common.WorldEditConstants;

public record WorldEditRenderTogglePayload(boolean enabled) implements CustomPacketPayload {
    public static final Type<WorldEditRenderTogglePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(WorldEditConstants.MODID, "worldedit_render_toggle"));

    public static final StreamCodec<RegistryFriendlyByteBuf, WorldEditRenderTogglePayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public WorldEditRenderTogglePayload decode(RegistryFriendlyByteBuf buf) {
                    return new WorldEditRenderTogglePayload(buf.readBoolean());
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, WorldEditRenderTogglePayload value) {
                    buf.writeBoolean(value.enabled());
                }
            };

    @Override
    public Type<WorldEditRenderTogglePayload> type() {
        return TYPE;
    }
}
