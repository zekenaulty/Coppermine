package dev.mycraft.copperline.client;

import dev.mycraft.copperline.ChopperContent;
import dev.mycraft.copperline.ClockworkChopper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid="mycraft", value=Dist.CLIENT)
public final class ChopperClient {
    private static final KeyMapping DESCEND=new KeyMapping("key.mycraft.descend",GLFW.GLFW_KEY_X,"key.categories.mycraft.flight");
    private static final KeyMapping GOVERNOR=new KeyMapping("key.mycraft.governor",GLFW.GLFW_KEY_V,"key.categories.mycraft.flight");
    private static int vehicle=-1, lastKeys=-1;
    @EventBusSubscriber(modid="mycraft", value=Dist.CLIENT, bus=EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        @SubscribeEvent public static void keys(RegisterKeyMappingsEvent e){e.register(DESCEND);e.register(GOVERNOR);}
        @SubscribeEvent public static void layers(EntityRenderersEvent.RegisterLayerDefinitions e){
            e.registerLayerDefinition(ChopperRenderer.RIG,ChopperRenderer::geometry);
        }
        @SubscribeEvent public static void renderer(EntityRenderersEvent.RegisterRenderers e){
            e.registerEntityRenderer(ChopperContent.TYPE.get(),ChopperRenderer::new);
        }
    }
    @SubscribeEvent public static void input(ClientTickEvent.Post event){
        var mc=Minecraft.getInstance();
        if (mc.player==null || !(mc.player.getVehicle() instanceof ClockworkChopper chopper)){
            vehicle=-1; lastKeys=-1; return;
        }
        if (vehicle!=chopper.getId()){
            vehicle=chopper.getId(); lastKeys=-1;
            mc.player.displayClientMessage(Component.translatable("chopper.mycraft.pilot",mc.options.keyJump.getTranslatedKeyMessage(),
                DESCEND.getTranslatedKeyMessage(),GOVERNOR.getTranslatedKeyMessage()),true);
        }
        int keys=0;
        if (mc.screen==null && mc.isWindowActive()){
            if (mc.options.keyUp.isDown()) keys|=ClockworkChopper.FORWARD;
            if (mc.options.keyDown.isDown()) keys|=ClockworkChopper.BACK;
            if (mc.options.keyLeft.isDown()) keys|=ClockworkChopper.LEFT;
            if (mc.options.keyRight.isDown()) keys|=ClockworkChopper.RIGHT;
            if (mc.options.keyJump.isDown()) keys|=ClockworkChopper.RISE;
            if (DESCEND.isDown()) keys|=ClockworkChopper.DESCEND;
            if (GOVERNOR.isDown()) keys|=ClockworkChopper.SHIFT_GEAR;
        }
        if (keys!=lastKeys || mc.player.tickCount%5==0){
            PacketDistributor.sendToServer(new ChopperContent.Controls(vehicle,(byte)keys));
            lastKeys=keys;
        }
    }
    private ChopperClient(){}
}
