package dev.mycraft.copperline.worldedit.client;

import dev.mycraft.copperline.worldedit.client.ui.WorldEditPreviewScreen;
import dev.mycraft.copperline.worldedit.common.WorldEditConstants;
import dev.mycraft.copperline.worldedit.common.network.WorldEditGridTogglePayload;
import dev.mycraft.copperline.worldedit.common.network.WorldEditLookTogglePayload;
import dev.mycraft.copperline.worldedit.common.network.WorldEditPastePreviewPayload;
import dev.mycraft.copperline.worldedit.common.network.WorldEditPreviewControlPayload;
import dev.mycraft.copperline.worldedit.common.network.WorldEditRenderTogglePayload;
import dev.mycraft.copperline.worldedit.common.network.WorldEditSelectionSyncPayload;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Client ends of the WorldEdit payloads; registered from the common network class and run only on a client. */
@EventBusSubscriber(modid = WorldEditConstants.MODID, value = Dist.CLIENT)
public final class WorldEditClientNetwork {
    private WorldEditClientNetwork() {
    }

    public static void selection(WorldEditSelectionSyncPayload payload) {
        WorldEditClientState.applySelection(payload);
    }

    public static void render(WorldEditRenderTogglePayload payload) {
        WorldEditClientState.setRenderEnabled(payload.enabled());
    }

    public static void look(WorldEditLookTogglePayload payload) {
        WorldEditClientState.setLookRenderEnabled(payload.enabled());
    }

    public static void grid(WorldEditGridTogglePayload payload) {
        WorldEditClientState.setGridRenderEnabled(payload.enabled());
    }

    public static void preview(WorldEditPastePreviewPayload payload) {
        WorldEditClientState.applyPreview(payload);
        if (payload.active()) {
            WorldEditPreviewScreen.open();
        } else {
            WorldEditPreviewScreen.closeIfOpen();
        }
    }

    public static void sendPreviewControl(WorldEditPreviewControlPayload payload) {
        PacketDistributor.sendToServer(payload);
    }

    @SubscribeEvent
    public static void loggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        WorldEditClientState.reset();
    }
}
