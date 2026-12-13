package dev.mycraft.copperline.worldedit.client;

import dev.mycraft.copperline.worldedit.common.WorldEditConstants;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ViewportEvent;

@EventBusSubscriber(modid = WorldEditConstants.MODID, value = net.neoforged.api.distmarker.Dist.CLIENT)
public final class WorldEditPreviewCameraController {
    private WorldEditPreviewCameraController() {
    }

    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (!WorldEditClientState.hasPreview()) {
            return;
        }
        float yaw = event.getYaw() + WorldEditClientState.getPreviewYawOffset();
        float pitch = event.getPitch() + WorldEditClientState.getPreviewPitchOffset();
        event.setYaw(yaw);
        event.setPitch(pitch);
    }
}
