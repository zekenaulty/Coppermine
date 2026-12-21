package dev.zythis.coppermine;

import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Menu identity starts a return session; its opaque ticket can only revisit that exact server-side table. */
public record ProjectTableReturnPayload(int action, int menuId, UUID ticket) implements CustomPacketPayload {
    public static final int REMEMBER = 0, RETURN = 1, CANCEL = 2;
    public static final Type<ProjectTableReturnPayload> TYPE = new Type<>(Copperline.id("project_table_return"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ProjectTableReturnPayload> CODEC = StreamCodec.of(
        (buffer, packet) -> { buffer.writeVarInt(packet.action); buffer.writeVarInt(packet.menuId); buffer.writeUUID(packet.ticket); },
        buffer -> new ProjectTableReturnPayload(buffer.readVarInt(), buffer.readVarInt(), buffer.readUUID()));

    @Override public Type<ProjectTableReturnPayload> type() { return TYPE; }

    static void handle(ProjectTableReturnPayload packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            if (packet.action == CANCEL) { ProjectTableInventoryReturn.cancel(player, packet.ticket); return; }
            var result = switch (packet.action) {
                case REMEMBER -> ProjectTableInventoryReturn.remember(player, packet.menuId, packet.ticket);
                case RETURN -> ProjectTableInventoryReturn.open(player, packet.ticket);
                default -> ProjectTableInventoryReturn.Result.INVALID;
            };
            if (result == ProjectTableInventoryReturn.Result.INVALID || result == ProjectTableInventoryReturn.Result.OPENED) {
                PacketDistributor.sendToPlayer(player, new ProjectTableReturnClosedPayload(packet.ticket));
                if (result == ProjectTableInventoryReturn.Result.INVALID && packet.action == RETURN)
                    player.displayClientMessage(Component.translatableWithFallback(
                    "message.coppermine.project_table.return_unavailable", "That Project Table is no longer available. Reopen it when you are nearby."), true);
            }
        });
    }
}
