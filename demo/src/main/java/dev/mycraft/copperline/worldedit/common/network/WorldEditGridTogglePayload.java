package dev.mycraft.copperline.worldedit.common.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import dev.mycraft.copperline.worldedit.common.WorldEditConstants;

public record WorldEditGridTogglePayload(boolean enabled) implements CustomPacketPayload {
    public static final Type<WorldEditGridTogglePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(WorldEditConstants.MODID, "worldedit_grid_toggle"));

    public static final StreamCodec<RegistryFriendlyByteBuf, WorldEditGridTogglePayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public WorldEditGridTogglePayload decode(RegistryFriendlyByteBuf buf) {
                    return new WorldEditGridTogglePayload(buf.readBoolean());
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, WorldEditGridTogglePayload value) {
                    buf.writeBoolean(value.enabled());
                }
            };

    @Override
    public Type<WorldEditGridTogglePayload> type() {
        return TYPE;
    }
}
