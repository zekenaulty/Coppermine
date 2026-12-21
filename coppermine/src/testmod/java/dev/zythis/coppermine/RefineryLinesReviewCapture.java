package dev.zythis.coppermine;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.util.ArrayDeque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import org.lwjgl.glfw.GLFW;

/** View/viewport fixtures and compact native evidence. Never dispatches route or side menu actions. */
@EventBusSubscriber(modid="coppermine",value=Dist.CLIENT)
public final class RefineryLinesReviewCapture {
    private static String last="",pending="",action="";
    private static int settle,ticks;
    private static final ArrayDeque<JsonObject> INPUT=new ArrayDeque<>();
    private RefineryLinesReviewCapture() {}
    private static boolean inReview(Minecraft mc){
        var server=mc.getSingleplayerServer();return Boolean.getBoolean("copperline.omniReview")&&mc.player!=null&&server!=null
            &&server.isSingleplayer()&&!server.isDedicatedServer()&&server.isSingleplayerOwner(mc.player.getGameProfile())
            &&OmniToolPlayReview.WORLD_NAME.equals(server.getWorldData().getLevelName())
            &&OmniToolPlayReview.WORLD_NAME.equals(server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString())
            &&mc.player.level().dimension()==net.minecraft.world.level.Level.OVERWORLD;
    }
    @SubscribeEvent static void tick(ClientTickEvent.Post event){
        var mc=Minecraft.getInstance();if(!inReview(mc))return;ticks++;
        try{
            var request=mc.gameDirectory.toPath().resolve("refinery-lines-review.request");
            if(Files.isRegularFile(request)&&Files.size(request)<128){
                String text=Files.readString(request).strip();
                if(!text.equals(last)&&text.matches("[a-zA-Z0-9_-]{1,48} (setup|plant|workbench|table|compact|normal|state|capture)")){
                    last=text;var parts=text.split(" ");pending=parts[0];action=parts[1];settle=40;
                    if(action.equals("setup")){INPUT.clear();mc.player.connection.sendCommand("refinery_lines_review setup");}
                    else if(action.equals("plant")||action.equals("workbench")||action.equals("table"))mc.player.connection.sendCommand("refinery_lines_review "+action);
                    else if(action.equals("compact")||action.equals("normal")){
                        // This changes only the disposable review viewport, never a production control.
                        mc.options.guiScale().set(3);
                        GLFW.glfwSetWindowSize(mc.getWindow().getWindow(),action.equals("compact")?960:1280,action.equals("compact")?720:800);
                        mc.resizeDisplay();
                    }
                }
            }
            if(!pending.isEmpty()&&--settle<=0){
                mc.player.connection.sendCommand("refinery_lines_review state "+pending);write(mc,pending,action.equals("capture"));pending="";
            }
        }catch(java.io.IOException|RuntimeException error){
            if(!pending.isEmpty())try{
                var out=new JsonObject();out.addProperty("error",error.toString());
                Files.writeString(mc.gameDirectory.toPath().resolve("refinery-lines-review."+pending+".json"),out.toString());
            }catch(java.io.IOException ignored){}
            pending="";
        }
    }
    @SubscribeEvent static void mouse(InputEvent.MouseButton.Post event){record("mouse",event.getButton(),event.getAction());}
    @SubscribeEvent static void key(InputEvent.Key event){record("key",event.getKey(),event.getAction());}
    private static void record(String kind,int code,int pressed){
        var mc=Minecraft.getInstance();if(!inReview(mc))return;
        var out=new JsonObject();out.addProperty("tick",ticks);out.addProperty("kind",kind);out.addProperty("code",code);out.addProperty("action",pressed);
        out.addProperty("screen",mc.screen==null?"world":mc.screen.getClass().getSimpleName());
        if(kind.equals("mouse")){out.addProperty("nativeX",mc.mouseHandler.xpos());out.addProperty("nativeY",mc.mouseHandler.ypos());}
        INPUT.addLast(out);while(INPUT.size()>32)INPUT.removeFirst();
    }
    private static void write(Minecraft mc,String nonce,boolean capture) throws java.io.IOException {
        var out=new JsonObject();out.addProperty("status","ready");out.addProperty("action",action);out.addProperty("tick",ticks);
        out.addProperty("screen",mc.screen==null?"world":mc.screen.getClass().getSimpleName());
        out.addProperty("guiWidth",mc.getWindow().getGuiScaledWidth());out.addProperty("guiHeight",mc.getWindow().getGuiScaledHeight());
        out.addProperty("windowWidth",mc.getWindow().getScreenWidth());out.addProperty("windowHeight",mc.getWindow().getScreenHeight());out.addProperty("guiScale",mc.getWindow().getGuiScale());
        if(mc.screen instanceof AbstractContainerScreen<?> container){out.addProperty("menuLeft",container.getGuiLeft());out.addProperty("menuTop",container.getGuiTop());}
        if(mc.player.containerMenu instanceof AdvancedRefineryMenu menu){out.addProperty("route",menu.cobbleRoute().key());out.addProperty("plantView",menu.view);}
        if(mc.player.containerMenu instanceof ProjectTableMenu menu){
            out.addProperty("supportsProducts",menu.supportsProducts());out.addProperty("showingSides",menu.showingSides());
            var faces=new JsonObject();for(var face:MachineItemSides.Face.values())faces.addProperty(face.key(),menu.mode(face).key());out.add("faces",faces);
        }
        out.addProperty("cursorCount",mc.player.containerMenu.getCarried().getCount());
        var input=new JsonArray();INPUT.forEach(item->input.add(item.deepCopy()));out.add("nativeInputs",input);
        var widgets=new JsonArray();if(mc.screen!=null)for(var child:mc.screen.children())if(child instanceof AbstractWidget widget&&widget.visible){
            var item=new JsonObject();item.addProperty("label",widget.getMessage().getString());item.addProperty("x",widget.getX());item.addProperty("y",widget.getY());
            item.addProperty("w",widget.getWidth());item.addProperty("h",widget.getHeight());item.addProperty("active",widget.active);widgets.add(item);
        }out.add("widgets",widgets);
        if(capture){String name="refinery-lines-"+nonce+".png";out.addProperty("screenshot","screenshots/"+name);Screenshot.grab(mc.gameDirectory,name,mc.getMainRenderTarget(),component->{});}
        Files.writeString(mc.gameDirectory.toPath().resolve("refinery-lines-review."+nonce+".json"),new GsonBuilder().setPrettyPrinting().create().toJson(out));
    }
}
