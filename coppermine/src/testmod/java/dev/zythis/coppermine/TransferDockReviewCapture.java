package dev.zythis.coppermine;

import java.io.IOException;
import java.nio.file.Files;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Explicit fixture/readback bridge, not an interaction simulator. A request is "nonce action" in
 * transfer-dock-review.request. Native mouse/keyboard input still performs every dock insertion,
 * direction change and transfer; OmniEquipmentReviewCapture records screenshots and input receipts.
 */
@EventBusSubscriber(modid="coppermine",value=Dist.CLIENT)
public final class TransferDockReviewCapture {
    private static String last="",pending="";
    private static int settle;
    private TransferDockReviewCapture() {}

    @SubscribeEvent static void tick(ClientTickEvent.Post event){
        if(!Boolean.getBoolean("copperline.omniReview"))return;
        var mc=Minecraft.getInstance();var server=mc.getSingleplayerServer();
        if(mc.player==null||server==null||server.isDedicatedServer()||!server.isSingleplayer()
            ||!OmniToolPlayReview.WORLD_NAME.equals(server.getWorldData().getLevelName())
            ||!server.isSingleplayerOwner(mc.player.getGameProfile()))return;
        try{
            var file=mc.gameDirectory.toPath().resolve("transfer-dock-review.request");
            if(Files.isRegularFile(file)&&Files.size(file)<128){
                String request=Files.readString(file).strip();
                if(!request.equals(last)&&request.matches("[a-zA-Z0-9_-]{1,48} (setup|table|advanced|quarry|artisan|companion|belt|state)")){
                    last=request;var parts=request.split(" ");pending=parts[0];settle=30;
                    if(!parts[1].equals("state"))mc.player.connection.sendCommand("transfer_review "+parts[1]);
                }
            }
            if(!pending.isEmpty()&&--settle<=0){
                mc.player.connection.sendCommand("transfer_review state "+pending);pending="";
            }
        }catch(IOException ignored){ /* An explicit later nonce can retry a transient request write. */ }
    }
}
