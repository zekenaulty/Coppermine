package dev.zythis.coppermine;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayDeque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.Difficulty;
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

/** Opt-in disposable review world, untouched framebuffer and observed native input. No menu clicks are synthesized. */
@EventBusSubscriber(modid="coppermine",value=Dist.CLIENT)
public final class ConduitReviewCapture {
    private record Capture(String nonce,String action) {}
    private static final ArrayDeque<JsonObject> INPUT=new ArrayDeque<>();
    private static final ArrayDeque<Capture> CAPTURES=new ArrayDeque<>();
    private static String last="",pending="",action="";
    private static int ticks,settle,remaining;
    private ConduitReviewCapture() {}

    private static boolean inReview(Minecraft mc) {
        var server=mc.getSingleplayerServer();
        return Boolean.getBoolean("copperline.conduitReview")&&mc.player!=null&&server!=null
            &&server.isSingleplayer()&&!server.isDedicatedServer()&&server.isSingleplayerOwner(mc.player.getGameProfile())
            &&ConduitPlayReview.WORLD.equals(server.getWorldData().getLevelName())
            &&ConduitPlayReview.WORLD.equals(server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString())
            &&mc.player.level().dimension()==Level.OVERWORLD;
    }

    @SubscribeEvent static void tick(ClientTickEvent.Post event) {
        if(!Boolean.getBoolean("copperline.conduitReview"))return;
        var mc=Minecraft.getInstance();ticks++;
        try {
            var request=mc.gameDirectory.toPath().resolve("conduit-review.request");
            if(pending.isEmpty()&&CAPTURES.isEmpty()&&Files.isRegularFile(request)&&Files.size(request)<128) {
                String text=Files.readString(request).strip();
                if(!text.equals(last)&&text.matches("[a-zA-Z0-9_-]{1,40} (bootstrap|state|capture|compact|normal)")) {
                    last=text;var parts=text.split(" ");pending=parts[0];action=parts[1];settle=20;remaining=2400;
                    if(action.equals("bootstrap"))bootstrap(mc);
                    else if(!inReview(mc))throw new IllegalStateException("Exact Conduit Visual Review world required.");
                    else if(action.equals("compact")||action.equals("normal")) {
                        mc.options.guiScale().set(3);
                        GLFW.glfwSetWindowSize(mc.getWindow().getWindow(),action.equals("compact")?960:1280,action.equals("compact")?720:800);
                        mc.resizeDisplay();
                    }
                }
            }
            if(!pending.isEmpty()) {
                if(inReview(mc)&&--settle<=0){CAPTURES.addLast(new Capture(pending,action));pending="";}
                else if(--remaining<=0)throw new IllegalStateException("Timed out waiting for exact review world.");
            }
        } catch(IOException|RuntimeException error){fail(mc,pending,error);pending="";}
    }

    private static void bootstrap(Minecraft mc) throws IOException {
        if(inReview(mc))return;
        if(mc.player!=null||mc.getSingleplayerServer()!=null||!(mc.screen instanceof TitleScreen))
            throw new IllegalStateException("Bootstrap is available only at the title screen.");
        var save=mc.gameDirectory.toPath().resolve("saves").resolve(ConduitPlayReview.WORLD);
        if(Files.isSymbolicLink(save))throw new IOException("Review save must be a local directory.");
        if(Files.exists(save)) {
            var file=save.resolve("level.dat");
            if(!Files.isRegularFile(file)||!ConduitPlayReview.WORLD.equals(
                NbtIo.readCompressed(file,NbtAccounter.create(16*1024*1024)).getCompound("Data").getString("LevelName")))
                throw new IOException("Existing directory is not the exact disposable review world.");
            mc.createWorldOpenFlows().openWorld(ConduitPlayReview.WORLD,()->mc.setScreen(new TitleScreen()));
        } else {
            var settings=new LevelSettings(ConduitPlayReview.WORLD,GameType.SURVIVAL,false,Difficulty.PEACEFUL,
                true,new GameRules(),WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel(ConduitPlayReview.WORLD,settings,new WorldOptions(20261214L,false,false),
                registries->registries.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),mc.screen);
        }
    }

    @SubscribeEvent static void rendered(RenderGuiEvent.Post event){if(Minecraft.getInstance().screen==null)writeNext(event.getGuiGraphics());}
    @SubscribeEvent static void screenRendered(ScreenEvent.Render.Post event){writeNext(event.getGuiGraphics());}
    private static void writeNext(GuiGraphics graphics) {
        var mc=Minecraft.getInstance();if(!inReview(mc)||CAPTURES.isEmpty())return;
        var capture=CAPTURES.removeFirst();
        try{write(mc,capture,graphics);}catch(IOException|RuntimeException error){fail(mc,capture.nonce,error);}
    }
    @SubscribeEvent static void mouse(InputEvent.MouseButton.Post event){input("mouse",event.getButton(),event.getAction());}
    @SubscribeEvent static void key(InputEvent.Key event){input("key",event.getKey(),event.getAction());}
    private static void input(String kind,int code,int pressed) {
        var mc=Minecraft.getInstance();if(!inReview(mc))return;
        var item=new JsonObject();item.addProperty("tick",ticks);item.addProperty("kind",kind);
        item.addProperty("code",code);item.addProperty("action",pressed);
        item.addProperty("screen",mc.screen==null?"world":mc.screen.getClass().getSimpleName());
        if(kind.equals("mouse")){item.addProperty("nativeX",mc.mouseHandler.xpos());item.addProperty("nativeY",mc.mouseHandler.ypos());}
        INPUT.addLast(item);while(INPUT.size()>96)INPUT.removeFirst();
    }

    private static void write(Minecraft mc,Capture capture,GuiGraphics graphics) throws IOException {
        var result=new JsonObject();result.addProperty("status","ready");result.addProperty("action",capture.action);
        result.addProperty("screen",mc.screen==null?"world":mc.screen.getClass().getSimpleName());
        result.addProperty("guiWidth",mc.getWindow().getGuiScaledWidth());result.addProperty("guiHeight",mc.getWindow().getGuiScaledHeight());
        result.addProperty("windowWidth",mc.getWindow().getScreenWidth());result.addProperty("windowHeight",mc.getWindow().getScreenHeight());
        result.addProperty("guiScale",mc.getWindow().getGuiScale());
        if(mc.screen instanceof AbstractContainerScreen<?> screen){result.addProperty("menuLeft",screen.getGuiLeft());result.addProperty("menuTop",screen.getGuiTop());}
        var client=ConduitPlayReview.menuState(mc.player.containerMenu);client.addProperty("tick",ticks);
        client.addProperty("gameTime",mc.level.getGameTime());client.addProperty("position",mc.player.position().toString());
        client.addProperty("yaw",mc.player.getYRot());client.addProperty("pitch",mc.player.getXRot());
        if(mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit) {
            client.addProperty("aimedBlock",hit.getBlockPos().toShortString());client.addProperty("aimedFace",hit.getDirection().getName());
            client.addProperty("aimedLocation",hit.getLocation().toString());
        }
        result.add("client",client);
        result.add("motion",motion(mc));
        var inputs=new JsonArray();INPUT.forEach(item->inputs.add(item.deepCopy()));result.add("nativeInputs",inputs);
        var widgets=new JsonArray();if(mc.screen!=null)for(var child:mc.screen.children())if(child instanceof AbstractWidget widget&&widget.visible) {
            var item=new JsonObject();item.addProperty("type",widget.getClass().getName());item.addProperty("label",widget.getMessage().getString());item.addProperty("x",widget.getX());item.addProperty("y",widget.getY());
            item.addProperty("width",widget.getWidth());item.addProperty("height",widget.getHeight());item.addProperty("active",widget.active);widgets.add(item);
        }result.add("widgets",widgets);
        if(capture.action.equals("capture")) {
            String name="conduit-"+capture.nonce+".png";result.addProperty("screenshot","screenshots/"+name);
            graphics.flush();Screenshot.grab(mc.gameDirectory,name,mc.getMainRenderTarget(),message->{});
        }
        var server=mc.getSingleplayerServer();var id=mc.player.getUUID();var file=mc.gameDirectory.toPath().resolve("conduit-review."+capture.nonce+".json");
        server.execute(()->{
            try {
                var player=server.getPlayerList().getPlayer(id);if(player==null)throw new IllegalStateException("Player left before readback.");
                ConduitPlayReview.review(player);result.add("server",ConduitPlayReview.state(player));
                Files.writeString(file,new GsonBuilder().setPrettyPrinting().create().toJson(result));
            }catch(Exception error){fail(mc,capture.nonce,error);}
        });
    }
    private static void fail(Minecraft mc,String nonce,Exception error) {
        if(nonce==null||!nonce.matches("[a-zA-Z0-9_-]{1,40}"))return;
        try{var result=new JsonObject();result.addProperty("error",error.toString());Files.writeString(mc.gameDirectory.toPath().resolve("conduit-review."+nonce+".json"),result.toString());}
        catch(IOException ignored){/* An explicit later request can retry. */}
    }

    /** Observe bounded client visuals without exposing review controls in the production mod. */
    private static JsonObject motion(Minecraft mc) {
        var out=new JsonObject();var traces=new JsonArray();
        try {
            var type=Class.forName("dev.zythis.coppermine.client.ConduitTrafficClient");
            var field=type.getDeclaredField("TRACES");field.setAccessible(true);
            for(var trace:(java.util.Collection<?>)field.get(null)) {
                var row=new JsonObject();
                for(var key:java.util.List.of("route","entry","exit","started","duration")) {
                    var method=trace.getClass().getDeclaredMethod(key);method.setAccessible(true);
                    row.addProperty(key,String.valueOf(method.invoke(trace)));
                }
                var item=trace.getClass().getDeclaredMethod("item");item.setAccessible(true);
                row.add("item",ConduitPlayReview.stack((net.minecraft.world.item.ItemStack)item.invoke(trace)));traces.add(row);
            }
        } catch(ReflectiveOperationException error) {out.addProperty("observerError",error.toString());}
        out.addProperty("gameTime",mc.level.getGameTime());out.add("traces",traces);return out;
    }
}
