package dev.mycraft.copperline;

import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Retire an unavailable return affordance while leaving the player's current inventory untouched. */
public record ProjectTableReturnClosedPayload(UUID ticket) implements CustomPacketPayload {
    public static final Type<ProjectTableReturnClosedPayload> TYPE = new Type<>(Copperline.id("project_table_return_closed"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ProjectTableReturnClosedPayload> CODEC = StreamCodec.of(
        (buffer, packet) -> buffer.writeUUID(packet.ticket), buffer -> new ProjectTableReturnClosedPayload(buffer.readUUID()));

    @Override public Type<ProjectTableReturnClosedPayload> type() { return TYPE; }
    static void handle(ProjectTableReturnClosedPayload packet, IPayloadContext context) {
        context.enqueueWork(() -> dev.mycraft.copperline.client.ProjectTableInventoryClient.unavailable(packet.ticket));
    }
}
