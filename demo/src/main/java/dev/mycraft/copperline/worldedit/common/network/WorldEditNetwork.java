package dev.mycraft.copperline.worldedit.common.network;

import dev.mycraft.copperline.worldedit.client.WorldEditClientNetwork;
import dev.mycraft.copperline.worldedit.common.selection.SelectionState;
import dev.mycraft.copperline.worldedit.server.preview.WorldEditPreviewControlHandler;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class WorldEditNetwork {
    private static final String NETWORK_VERSION = "1";

    private WorldEditNetwork() {
    }

    public static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar(NETWORK_VERSION)
                // Client handlers live in the client package; these lambdas only run on a physical client.
                .playToClient(WorldEditSelectionSyncPayload.TYPE, WorldEditSelectionSyncPayload.STREAM_CODEC,
                        (payload, context) -> WorldEditClientNetwork.selection(payload))
                .playToClient(WorldEditRenderTogglePayload.TYPE, WorldEditRenderTogglePayload.STREAM_CODEC,
                        (payload, context) -> WorldEditClientNetwork.render(payload))
                .playToClient(WorldEditLookTogglePayload.TYPE, WorldEditLookTogglePayload.STREAM_CODEC,
                        (payload, context) -> WorldEditClientNetwork.look(payload))
                .playToClient(WorldEditGridTogglePayload.TYPE, WorldEditGridTogglePayload.STREAM_CODEC,
                        (payload, context) -> WorldEditClientNetwork.grid(payload))
                .playToClient(WorldEditPastePreviewPayload.TYPE, WorldEditPastePreviewPayload.STREAM_CODEC,
                        (payload, context) -> WorldEditClientNetwork.preview(payload))
                .playToServer(WorldEditPreviewControlPayload.TYPE, WorldEditPreviewControlPayload.STREAM_CODEC,
                        WorldEditPreviewControlHandler.handlePreviewControl());
    }

    /** Only to a client that negotiated WorldEdit's channels; command-only and fake players have none. */
    private static void send(ServerPlayer player, CustomPacketPayload payload) {
        if (player.connection != null && player.connection.getConnection().channel() != null
                && player.connection.hasChannel(payload)) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }

    public static void sendSelection(ServerPlayer player, SelectionState selection) {
        send(player, WorldEditSelectionSyncPayload.fromSelection(selection));
    }

    public static void sendRenderEnabled(ServerPlayer player, boolean enabled) {
        send(player, new WorldEditRenderTogglePayload(enabled));
    }

    public static void sendLookEnabled(ServerPlayer player, boolean enabled) {
        send(player, new WorldEditLookTogglePayload(enabled));
    }

    public static void sendGridEnabled(ServerPlayer player, boolean enabled) {
        send(player, new WorldEditGridTogglePayload(enabled));
    }

    public static void sendPastePreview(ServerPlayer player, WorldEditPastePreviewPayload payload) {
        send(player, payload);
    }
}
