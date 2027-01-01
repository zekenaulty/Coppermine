package dev.zythis.coppermine.client;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ScreenEvent;
@EventBusSubscriber(modid="coppermine", value=Dist.CLIENT)
public class DispatchVoice971 {
    static String last="";
    @SubscribeEvent static void render(ScreenEvent.Render.Post e){
        if(!(e.getScreen() instanceof WorkshopServiceScreen s)){last="";return;}
        String text=s.getNarrationMessage().getString();
        if(!text.equals(last)){
            com.mojang.logging.LogUtils.getLogger().info("VOICE971 {} {}x{} {}", net.minecraft.client.Minecraft.getInstance().level.getGameTime(),s.width,s.height,text.replace("\n"," | "));
            last=text;
        }
    }
}
