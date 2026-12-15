package dev.mycraft.copperline.worldedit.common.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import dev.mycraft.copperline.worldedit.common.WorldEditConstants;

public record WorldEditLookTogglePayload(boolean enabled) implements CustomPacketPayload {
    public static final Type<WorldEditLookTogglePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(WorldEditConstants.MODID, "worldedit_look_toggle"));

    public static final StreamCodec<RegistryFriendlyByteBuf, WorldEditLookTogglePayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public WorldEditLookTogglePayload decode(RegistryFriendlyByteBuf buf) {
                    return new WorldEditLookTogglePayload(buf.readBoolean());
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, WorldEditLookTogglePayload value) {
                    buf.writeBoolean(value.enabled());
                }
            };

    @Override
    public Type<WorldEditLookTogglePayload> type() {
        return TYPE;
    }
}
