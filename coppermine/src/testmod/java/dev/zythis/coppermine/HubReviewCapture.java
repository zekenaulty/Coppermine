package dev.zythis.coppermine;

import java.nio.file.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Framebuffer evidence in the private review instance; never sends desktop input or enters the player's save. */
@EventBusSubscriber(modid="coppermine",value=Dist.CLIENT)
public final class HubReviewCapture {
    private static String pending="",last="";
    private static int wait;
    @SubscribeEvent static void tick(ClientTickEvent.Post e){
        var mc=Minecraft.getInstance();var server=mc.getCurrentServer();
        if(mc.player==null||server==null||!server.ip.equals("127.0.0.1:25579"))return;
        try{
            var request=mc.gameDirectory.toPath().resolve("hub-review.capture");if(!Files.exists(request))return;
            var next=Files.readString(request).strip();
            if(!next.matches("[a-zA-Z0-9_-]+"))return;
            if(!next.equals(last)){
                last=next;pending=next;wait=80;
                mc.options.hideGui=!next.startsWith("ui-");
                if(next.startsWith("ui-inventory"))mc.setScreen(new InventoryScreen(mc.player));
                else if(next.startsWith("ui-manual"))mc.setScreen(new BookViewScreen(BookViewScreen.BookAccess.fromItem(WorkshopManual.book())));
                else if((next.startsWith("ui-survey-export") || next.startsWith("ui-survey-try")) && mc.screen != null
                    && mc.screen.getTitle().getString().equals("Schematic Table")) {
                    String label = next.startsWith("ui-survey-export") ? "Export" : "Try room";
                    mc.screen.children().stream().filter(child -> child instanceof Button button && button.active
                        && button.getMessage().getString().equals(label)).map(Button.class::cast).findFirst().ifPresent(Button::onPress);
                }
                else if(next.startsWith("ui-survey") && mc.gameMode != null && mc.hitResult instanceof BlockHitResult hit
                    && mc.level.getBlockState(hit.getBlockPos()).is(SurveyContent.TABLE.get()))
                    mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
                else if(!next.startsWith("ui-refinery"))mc.setScreen(null);
            }
            if(!pending.isEmpty()&&--wait==0){
                String name=pending.replaceAll("[^a-zA-Z0-9_-]","_")+".png";
                Screenshot.grab(mc.gameDirectory,name,mc.getMainRenderTarget(),component->{});pending="";
            }
        }catch(java.io.IOException transientWrite){ /* The request file may be atomically replaced; retry on the next tick. */ }
    }
}
