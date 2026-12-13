package dev.mycraft.copperline.client;

import dev.mycraft.copperline.*;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid="mycraft",value=Dist.CLIENT)
public final class EquipmentClient {
    private static final KeyMapping ENGAGE=new KeyMapping("key.mycraft.harness_engage",GLFW.GLFW_KEY_G,"key.categories.mycraft.flight");
    private static final KeyMapping DOWN=new KeyMapping("key.mycraft.harness_down",GLFW.GLFW_KEY_X,"key.categories.mycraft.flight");
    private static final KeyMapping GEAR=new KeyMapping("key.mycraft.harness_gear",GLFW.GLFW_KEY_V,"key.categories.mycraft.flight");
    private static int last=-1;
    @EventBusSubscriber(modid="mycraft",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        @SubscribeEvent static void keys(RegisterKeyMappingsEvent e){e.register(ENGAGE);e.register(DOWN);e.register(GEAR);}
        @SubscribeEvent static void colors(RegisterColorHandlersEvent.Item e){
            e.register((stack,layer)->0xffc99a72,EquipmentContent.HELMET.get(),EquipmentContent.CHEST.get(),EquipmentContent.LEGS.get(),EquipmentContent.BOOTS.get());
        }
        @SubscribeEvent static void layers(EntityRenderersEvent.AddLayers e){
            for(var skin:e.getSkins())if(e.getSkin(skin) instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer renderer)
                renderer.addLayer(new RotorHarnessLayer(renderer));
        }
    }
    @SubscribeEvent static void tick(ClientTickEvent.Post event){
        var mc=Minecraft.getInstance();if(mc.player==null || mc.player.isPassenger()){last=-1;return;}
        boolean active=FlightHarness.VISUALS.containsKey(mc.player.getId());
        int keys=0;
        if(mc.screen==null && mc.isWindowActive()){
            if(mc.options.keyUp.isDown())keys|=ClockworkChopper.FORWARD;
            if(mc.options.keyDown.isDown())keys|=ClockworkChopper.BACK;
            if(mc.options.keyLeft.isDown())keys|=ClockworkChopper.LEFT;
            if(mc.options.keyRight.isDown())keys|=ClockworkChopper.RIGHT;
            if(mc.options.keyJump.isDown())keys|=ClockworkChopper.RISE;
            if(DOWN.isDown())keys|=ClockworkChopper.DESCEND;
            if(GEAR.isDown())keys|=ClockworkChopper.SHIFT_GEAR;
            if(ENGAGE.consumeClick())keys|=FlightHarness.TOGGLE;
        }
        if(!active && (keys&FlightHarness.TOGGLE)==0){last=-1;return;}
        if(keys!=last || mc.player.tickCount%5==0){PacketDistributor.sendToServer(new FlightHarness.Controls(keys));last=keys;}
        if(active){
            var harness=FlightHarness.equipped(mc.player);
            var wanted=FlightHarness.motion(keys,mc.player.getYRot(),mc.player.getXRot(),
                    FlightHarness.VISUALS.get(mc.player.getId()),EquipmentProgress.fitted(harness,"governor"));
            if(mc.player.getY()>=mc.level.getMaxBuildHeight()-mc.player.getBbHeight())
                wanted=new net.minecraft.world.phys.Vec3(wanted.x,Math.min(0,wanted.y),wanted.z);
            mc.player.setDeltaMovement(wanted);
        }
    }
    @SubscribeEvent static void input(MovementInputUpdateEvent event){
        if(!FlightHarness.VISUALS.containsKey(event.getEntity().getId()))return;
        // Switches still come from the key mappings. Vanilla's creative-flight acceleration must
        // not add a second motion to the harness governor's predicted course.
        var input=event.getInput();
        input.forwardImpulse=0;input.leftImpulse=0;input.jumping=false;input.shiftKeyDown=false;
    }
    @SubscribeEvent static void logout(ClientPlayerNetworkEvent.LoggingOut event){FlightHarness.VISUALS.clear();last=-1;}
    @SubscribeEvent static void hud(RenderGuiEvent.Post event){
        var mc=Minecraft.getInstance();if(mc.player==null||!FlightHarness.VISUALS.containsKey(mc.player.getId()))return;
        var stack=FlightHarness.equipped(mc.player);
        String line="Rotor "+new String[]{"Survey","Cruise","Express"}[FlightHarness.VISUALS.get(mc.player.getId())]
                +" · "+(100L*DriveBattery.charge(stack)/DriveBattery.capacity(stack))+"% spring";
        event.getGuiGraphics().drawString(mc.font,line,8,event.getGuiGraphics().guiHeight()-60,0xffe4d7ab,true);
    }
    private EquipmentClient(){}
}
