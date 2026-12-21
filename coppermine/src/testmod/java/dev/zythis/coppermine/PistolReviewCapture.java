package dev.zythis.coppermine;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.lwjgl.glfw.GLFW;

/** Native-input observation and rendered-frame evidence; never loads or fires the weapon itself. */
@EventBusSubscriber(modid="coppermine",value=Dist.CLIENT)
public final class PistolReviewCapture {
    private record Capture(String nonce,boolean image) {}
    private static final ArrayDeque<JsonObject> INPUT=new ArrayDeque<>();
    private static final ArrayDeque<Capture> CAPTURES=new ArrayDeque<>();
    private static final Set<String> SAMPLES=new HashSet<>();
    private static final JsonArray TRACE=new JsonArray();
    private static String last="",pending="",action="",watch="";
    private static int settle,ticks,watchRemaining,pendingRemaining;
    private static long initialFire=-1;
    private PistolReviewCapture() {}

    private static boolean inReview(Minecraft mc) {
        var server=mc.getSingleplayerServer();return Boolean.getBoolean("copperline.pistolReview")&&mc.player!=null&&server!=null
            &&server.isSingleplayer()&&!server.isDedicatedServer()&&server.isSingleplayerOwner(mc.player.getGameProfile())
            &&PistolPlayReview.WORLD_NAME.equals(server.getWorldData().getLevelName())
            &&PistolPlayReview.WORLD_NAME.equals(server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString())
            &&mc.player.level().dimension()==Level.OVERWORLD;
    }

    @SubscribeEvent static void tick(ClientTickEvent.Post event) {
        if(!Boolean.getBoolean("copperline.pistolReview"))return;
        var mc=Minecraft.getInstance();ticks++;
        try {
            var request=mc.gameDirectory.toPath().resolve("pistol-review.request");
            if(Files.isRegularFile(request)&&Files.size(request)<128) {
                String text=Files.readString(request).strip();
                if(!text.equals(last)&&text.matches("[a-zA-Z0-9_-]{1,40} (bootstrap|setup|table|state|capture|watch|compact|normal)")) {
                    last=text;var parts=text.split(" ");pending=parts[0];action=parts[1];settle=30;pendingRemaining=2400;
                    if(action.equals("bootstrap"))bootstrap(mc);
                    else if(!inReview(mc))throw new IllegalStateException("Exact integrated Flintlock Pistol Review world required.");
                    else if(action.equals("setup")){INPUT.clear();mc.player.connection.sendCommand("pistol_review setup");}
                    else if(action.equals("table"))mc.player.connection.sendCommand("pistol_review table");
                    else if(action.equals("watch")) {
                        watch=pending;watchRemaining=600;initialFire=FlintlockPistol.lastFiredAt(held(mc));
                        SAMPLES.clear();while(!TRACE.isEmpty())TRACE.remove(TRACE.size()-1);sample("start");
                        pending="";
                    } else if(action.equals("compact")||action.equals("normal")) {
                        mc.options.guiScale().set(3);
                        GLFW.glfwSetWindowSize(mc.getWindow().getWindow(),action.equals("compact")?960:1280,action.equals("compact")?720:800);
                        mc.resizeDisplay();
                    }
                }
            }
            if(!pending.isEmpty()) {
                if(inReview(mc)&&--settle<=0){CAPTURES.addLast(new Capture(pending,action.equals("capture")));pending="";}
                else if(--pendingRemaining<=0)throw new IllegalStateException("Timed out waiting for exact review world.");
            }
            if(inReview(mc)&&!watch.isEmpty())observe(mc);
        } catch(java.io.IOException|RuntimeException error) {
            fail(mc,pending.isEmpty()?watch:pending,error);pending="";watch="";
        }
    }

    private static void bootstrap(Minecraft mc) throws java.io.IOException {
        if(inReview(mc))return;
        if(mc.player!=null||mc.getSingleplayerServer()!=null||!(mc.screen instanceof TitleScreen))
            throw new IllegalStateException("Bootstrap is available only at the title screen.");
        var save=mc.gameDirectory.toPath().resolve("saves").resolve(PistolPlayReview.WORLD_NAME);
        if(Files.isSymbolicLink(save))throw new java.io.IOException("Review save must be a local directory.");
        if(Files.exists(save)) {
            var file=save.resolve("level.dat");
            if(!Files.isRegularFile(file)||!PistolPlayReview.WORLD_NAME.equals(
                NbtIo.readCompressed(file,NbtAccounter.create(16*1024*1024)).getCompound("Data").getString("LevelName")))
                throw new java.io.IOException("Existing review directory is not the exact disposable review world.");
            mc.createWorldOpenFlows().openWorld(PistolPlayReview.WORLD_NAME,()->mc.setScreen(new TitleScreen()));
        } else {
            var settings=new LevelSettings(PistolPlayReview.WORLD_NAME,GameType.SURVIVAL,false,Difficulty.NORMAL,
                true,new GameRules(),WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel(PistolPlayReview.WORLD_NAME,settings,new WorldOptions(20261214L,false,false),
                registries->registries.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),mc.screen);
        }
    }

    private static ItemStack held(Minecraft mc) {
        var main=mc.player.getMainHandItem();return FlintlockPistol.is(main)?main:mc.player.getOffhandItem();
    }
    private static void observe(Minecraft mc) throws java.io.IOException {
        var stack=held(mc);
        if(ticks%2==0&&TRACE.size()<320)TRACE.add(clientState(mc));
        boolean using=mc.player.isUsingItem()&&mc.player.getUseItem()==stack;
        if(using) {
            float progress=(float)mc.player.getTicksUsingItem()/Math.max(1,FlintlockPistol.reloadTicks(stack));
            if(progress>=.2f)sample("load20");
            if(progress>=.6f)sample("load60");
            if(progress>=.98f)sample("seatready");
        }
        if(FlintlockPistol.loaded(stack))sample("loaded");
        long fired=FlintlockPistol.lastFiredAt(stack);
        if(fired>=0&&fired!=initialFire) {
            long age=mc.level.getGameTime()-fired;
            sample("shot");
            if(age>=4)sample("shot4");
            if(age>=FlintlockPistol.SHOT_ANIMATION_TICKS+2){sample("recovered");watchRemaining=1;}
        }
        if(--watchRemaining<=0) {
            var result=new JsonObject();result.addProperty("status","complete");result.addProperty("watch",watch);
            var samples=new JsonArray();SAMPLES.stream().sorted().forEach(samples::add);result.add("samples",samples);
            result.add("trace",TRACE.deepCopy());result.add("nativeInputs",inputs());
            Files.writeString(mc.gameDirectory.toPath().resolve("pistol-review."+watch+".json"),new GsonBuilder().setPrettyPrinting().create().toJson(result));
            watch="";
        }
    }
    private static void sample(String name) {
        if(!watch.isEmpty()&&SAMPLES.add(name))CAPTURES.addLast(new Capture(watch+"-"+name,true));
    }

    /** Capture after the actual held item and GUI render, not during the setup command. */
    @SubscribeEvent static void rendered(RenderGuiEvent.Post event) {
        if(Minecraft.getInstance().screen!=null)return;
        writeNext();
    }
    @SubscribeEvent static void screenRendered(ScreenEvent.Render.Post event) {
        writeNext();
    }
    private static void writeNext() {
        var mc=Minecraft.getInstance();if(!inReview(mc)||CAPTURES.isEmpty())return;
        var capture=CAPTURES.removeFirst();
        try{write(mc,capture);}catch(java.io.IOException|RuntimeException error){fail(mc,capture.nonce,error);}
    }

    @SubscribeEvent static void mouse(InputEvent.MouseButton.Post event){input("mouse",event.getButton(),event.getAction());}
    @SubscribeEvent static void key(InputEvent.Key event){input("key",event.getKey(),event.getAction());}
    private static void input(String kind,int code,int pressed) {
        var mc=Minecraft.getInstance();if(!inReview(mc))return;
        var item=new JsonObject();item.addProperty("tick",ticks);item.addProperty("kind",kind);item.addProperty("code",code);item.addProperty("action",pressed);
        item.addProperty("screen",mc.screen==null?"world":mc.screen.getClass().getSimpleName());
        INPUT.addLast(item);while(INPUT.size()>60)INPUT.removeFirst();
    }
    private static JsonArray inputs(){var result=new JsonArray();INPUT.forEach(item->result.add(item.deepCopy()));return result;}

    private static JsonObject clientState(Minecraft mc) {
        var stack=held(mc);var result=new JsonObject();
        result.addProperty("tick",ticks);result.addProperty("gameTime",mc.level.getGameTime());
        result.addProperty("screen",mc.screen==null?"world":mc.screen.getClass().getSimpleName());
        result.addProperty("usingItem",mc.player.isUsingItem());result.addProperty("useTicks",mc.player.getTicksUsingItem());
        result.add("held",PistolPlayReview.stack(stack));
        boolean using=mc.player.isUsingItem()&&mc.player.getUseItem()==stack;
        float partial=mc.getTimer().getGameTimeDeltaPartialTick(true);
        var appearance=FlintlockAppearance.of(stack,using,mc.player.getTicksUsingItem(),mc.level.getGameTime(),partial);
        var visual=new JsonObject();visual.addProperty("gearFrame",appearance.gearFrame());visual.addProperty("cocked",appearance.cocked());
        visual.addProperty("reloadTilt",appearance.reloadTilt());visual.addProperty("recoil",appearance.recoil());visual.addProperty("partialTick",partial);
        var parts=new JsonArray();appearance.parts().forEach(parts::add);visual.add("parts",parts);result.add("visual",visual);
        return result;
    }

    private static void write(Minecraft mc,Capture capture) throws java.io.IOException {
        var result=new JsonObject();result.addProperty("status","ready");result.addProperty("renderedCapture",capture.image);
        result.add("client",clientState(mc));result.add("nativeInputs",inputs());
        result.addProperty("guiWidth",mc.getWindow().getGuiScaledWidth());result.addProperty("guiHeight",mc.getWindow().getGuiScaledHeight());
        result.addProperty("windowWidth",mc.getWindow().getScreenWidth());result.addProperty("windowHeight",mc.getWindow().getScreenHeight());
        result.addProperty("camera",mc.options.getCameraType().name());
        if(FlintlockPistol.is(held(mc))) {
            var transform=mc.getItemRenderer().getModel(held(mc),mc.level,mc.player,0).getTransforms()
                .getTransform(net.minecraft.world.item.ItemDisplayContext.FIRST_PERSON_RIGHT_HAND);
            var model=new JsonObject();model.addProperty("firstPersonRotation",transform.rotation.toString());
            model.addProperty("firstPersonTranslation",transform.translation.toString());model.addProperty("firstPersonScale",transform.scale.toString());
            var resource=mc.getResourceManager().getResource(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("coppermine","models/item/flintlock_pistol.json"));
            if(resource.isPresent())try(var input=resource.get().open()) {
                model.addProperty("sourcePack",resource.get().sourcePackId());
                model.addProperty("rootJson",new String(input.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8));
            }
            result.add("loadedModel",model);
        }
        var widgets=new JsonArray();if(mc.screen!=null)for(var child:mc.screen.children())if(child instanceof AbstractWidget widget&&widget.visible) {
            var item=new JsonObject();item.addProperty("label",widget.getMessage().getString());item.addProperty("x",widget.getX());item.addProperty("y",widget.getY());
            item.addProperty("width",widget.getWidth());item.addProperty("height",widget.getHeight());item.addProperty("active",widget.active);widgets.add(item);
        }
        result.add("widgets",widgets);
        if(capture.image) {
            String screenshot="pistol-"+capture.nonce+".png";result.addProperty("screenshot","screenshots/"+screenshot);
            Screenshot.grab(mc.gameDirectory,screenshot,mc.getMainRenderTarget(),message->{});
        }
        var server=mc.getSingleplayerServer();var id=mc.player.getUUID();var file=mc.gameDirectory.toPath().resolve("pistol-review."+capture.nonce+".json");
        server.execute(()->{
            var player=server.getPlayerList().getPlayer(id);
            if(player!=null)result.add("server",PistolPlayReview.serverState(player));
            try{Files.writeString(file,new GsonBuilder().setPrettyPrinting().create().toJson(result));}
            catch(java.io.IOException error){fail(mc,capture.nonce,error);}
        });
    }
    private static void fail(Minecraft mc,String nonce,Exception error) {
        if(nonce==null||!nonce.matches("[a-zA-Z0-9_-]{1,56}"))return;
        try {
            var result=new JsonObject();result.addProperty("error",error.toString());
            Files.writeString(mc.gameDirectory.toPath().resolve("pistol-review."+nonce+".json"),result.toString());
        }catch(java.io.IOException ignored){/* A later explicit review request can retry. */}
    }
}
