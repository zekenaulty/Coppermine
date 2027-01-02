package dev.zythis.coppermine.client;

import dev.zythis.coppermine.*;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import java.io.IOException;
import java.nio.file.Files;

@EventBusSubscriber(modid="coppermine",value=Dist.CLIENT)
public final class EquipmentClient {
    private static final KeyMapping ENGAGE=new KeyMapping("key.coppermine.harness_engage",GLFW.GLFW_KEY_H,"key.categories.coppermine.flight");
    private static final KeyMapping DOWN=new KeyMapping("key.coppermine.harness_down",GLFW.GLFW_KEY_X,"key.categories.coppermine.flight");
    private static final KeyMapping GEAR=new KeyMapping("key.coppermine.harness_gear",GLFW.GLFW_KEY_V,"key.categories.coppermine.flight");
    private static int last=-1;
    private static boolean warned;
    @EventBusSubscriber(modid="coppermine",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        @SubscribeEvent static void keys(RegisterKeyMappingsEvent e){e.register(ENGAGE);e.register(DOWN);e.register(GEAR);}
        @SubscribeEvent static void layers(EntityRenderersEvent.AddLayers e){
            for(var skin:e.getSkins())if(e.getSkin(skin) instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer renderer)
                renderer.addLayer(new RotorHarnessLayer(renderer));
        }
    }
    @SubscribeEvent static void tick(ClientTickEvent.Post event){
        var mc=Minecraft.getInstance();
        boolean shift=tapped(GEAR);if(mc.player==null){last=-1;return;}
        if(mc.player.isPassenger()){
            // Answer the press now. Left queued, it would engage the rotor at the dismount.
            if(ENGAGE.consumeClick() && mc.screen==null)PacketDistributor.sendToServer(new FlightHarness.Controls(FlightHarness.TOGGLE));
            last=-1;return;
        }
        boolean active=FlightHarness.VISUALS.containsKey(mc.player.getId());
        int keys=0;
        if(mc.screen==null && mc.isWindowActive()){
            if(mc.options.keyUp.isDown())keys|=ClockworkChopper.FORWARD;
            if(mc.options.keyDown.isDown())keys|=ClockworkChopper.BACK;
            if(mc.options.keyLeft.isDown())keys|=ClockworkChopper.LEFT;
            if(mc.options.keyRight.isDown())keys|=ClockworkChopper.RIGHT;
            if(mc.options.keyJump.isDown())keys|=ClockworkChopper.RISE;
            if(DOWN.isDown())keys|=ClockworkChopper.DESCEND;
            if(shift||GEAR.isDown())keys|=ClockworkChopper.SHIFT_GEAR;
            if(ENGAGE.consumeClick()){keys|=FlightHarness.TOGGLE;warnShared(mc);}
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
    /** A tap shorter than a tick is over before isDown is read. Call every tick, so an unused tap is dropped rather than saved up. */
    static boolean tapped(KeyMapping key){
        boolean tapped=false;while(key.consumeClick())tapped=true;
        return tapped;
    }
    /**
     * The harness defaulted to G until #535, and saved controls kept it, so Curios opened over the rotor. Zeke asked for H (#997).
     * Move a clashing G once per install. The marker is written first, so a G chosen afterwards is never changed again.
     */
    @SubscribeEvent static void login(ClientPlayerNetworkEvent.LoggingIn event){
        var marker=FMLPaths.CONFIGDIR.get().resolve("coppermine-harness-key.txt");
        if(Files.exists(marker))return;
        try{Files.writeString(marker,"The Rotor Harness key was checked once and moved from G to H if Curios shared it (#997). Keep this file.\n");}
        catch(IOException e){
            com.mojang.logging.LogUtils.getLogger().warn("Could not record the Rotor Harness key check, so the key is unchanged",e);
            return;
        }
        var options=Minecraft.getInstance().options;
        var g=InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_G);
        var h=InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_H);
        if(!ENGAGE.getKey().equals(g) || ENGAGE.getKeyModifier()!=KeyModifier.NONE)return;
        boolean shared=false;
        for(var other:options.keyMappings)if(other!=ENGAGE){
            if(pressed(other,h))return;
            shared|=other.getName().startsWith("key.curios.") && pressed(other,g);
        }
        if(!shared)return;
        ENGAGE.setKeyModifierAndCode(KeyModifier.NONE,h);
        KeyMapping.resetMapping();options.save();
        event.getPlayer().displayClientMessage(Component.translatable("message.coppermine.harness_key_moved",
                ENGAGE.getTranslatedKeyMessage()),false);
    }
    /**
     * Whether pressing this key with the engage key's modifier also presses the other mapping. KeyMapping.same is wider: it
     * counts G against Ctrl+G, though the game presses only one of them.
     */
    private static boolean pressed(KeyMapping other,InputConstants.Key key){
        return other.getKey().equals(key) && other.getKeyModifier()==ENGAGE.getKeyModifier()
                && (other.getKeyConflictContext().conflicts(ENGAGE.getKeyConflictContext())
                || ENGAGE.getKeyConflictContext().conflicts(other.getKeyConflictContext()));
    }
    /** Another mapping on the engage key can open a screen over the rotor and its messages. Say so in chat, once a session. */
    private static void warnShared(Minecraft mc){
        if(warned)return;
        for(var other:mc.options.keyMappings)if(other!=ENGAGE && pressed(other,ENGAGE.getKey())){
            warned=true;
            mc.player.displayClientMessage(Component.translatable("message.coppermine.harness_key_shared",
                    ENGAGE.getTranslatedKeyMessage(),Component.translatable(other.getName())),false);
            return;
        }
    }
    @SubscribeEvent static void input(MovementInputUpdateEvent event){
        if(!FlightHarness.VISUALS.containsKey(event.getEntity().getId()))return;
        // Switches still come from the key mappings. Vanilla's creative-flight acceleration must
        // not add a second motion to the harness governor's predicted course.
        var input=event.getInput();
        input.forwardImpulse=0;input.leftImpulse=0;input.jumping=false;
        // Crouch stays, so a gun's second function works in flight. Vanilla is about to sink a flyer who crouches: cancel exactly that.
        var player=event.getEntity();
        if(input.shiftKeyDown && player.getAbilities().flying && Minecraft.getInstance().getCameraEntity()==player)
            player.setDeltaMovement(player.getDeltaMovement().add(0,player.getAbilities().getFlyingSpeed()*3.0F,0));
    }
    @SubscribeEvent static void logout(ClientPlayerNetworkEvent.LoggingOut event){FlightHarness.VISUALS.clear();last=-1;warned=false;}
    @SubscribeEvent static void hud(RenderGuiEvent.Post event){
        var mc=Minecraft.getInstance();if(mc.player==null||!FlightHarness.VISUALS.containsKey(mc.player.getId()))return;
        var stack=FlightHarness.equipped(mc.player);
        String line="Rotor "+new String[]{"Survey","Cruise","Express"}[FlightHarness.VISUALS.get(mc.player.getId())]
                +" · "+(100L*DriveBattery.charge(stack)/DriveBattery.capacity(stack))+"% spring";
        event.getGuiGraphics().drawString(mc.font,line,8,event.getGuiGraphics().guiHeight()-60,0xffe4d7ab,true);
    }
    private EquipmentClient(){}
}
