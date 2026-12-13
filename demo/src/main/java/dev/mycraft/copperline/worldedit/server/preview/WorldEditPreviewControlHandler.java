package dev.mycraft.copperline.worldedit.server.preview;

import dev.mycraft.copperline.worldedit.common.network.WorldEditPreviewControlPayload;
import dev.mycraft.copperline.worldedit.server.undo.EditOperation;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadHandler;

public final class WorldEditPreviewControlHandler {
    private WorldEditPreviewControlHandler() {
    }

    public static IPayloadHandler<WorldEditPreviewControlPayload> handlePreviewControl() {
        return (payload, context) -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            context.enqueueWork(() -> handleOnServer(player, payload));
        };
    }

    private static void handleOnServer(ServerPlayer player, WorldEditPreviewControlPayload payload) {
        // A client can send this packet without typing a command, so it needs the same access as the commands.
        if (!dev.mycraft.copperline.worldedit.server.WorldEditAccess.canUse(player)) {
            dev.mycraft.copperline.worldedit.server.preview.WorldEditPreviewManager.cancelPreview(player);
            return;
        }
        switch (payload.action()) {
            case NUDGE -> WorldEditPreviewManager.nudgePreview(player, payload.axis(), payload.amount());
            case ROTATE -> WorldEditPreviewManager.rotatePreview(player, payload.axis(), payload.amount());
            case CONFIRM -> {
                EditOperation operation = WorldEditPreviewManager.confirmPreview(player, player.serverLevel());
                if (operation != null && !operation.isEmpty()) {
                    player.displayClientMessage(
                            net.minecraft.network.chat.Component.literal("Preview confirmed."), true);
                }
            }
            case CANCEL -> WorldEditPreviewManager.cancelPreview(player);
        }
    }
}
