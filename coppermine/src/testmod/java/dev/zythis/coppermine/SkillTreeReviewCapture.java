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

/** Opt-in setup, native input observation and rendered evidence. Never dispatches a skill menu action. */
@EventBusSubscriber(modid="coppermine",value=Dist.CLIENT)
public final class SkillTreeReviewCapture {
    private record Capture(String nonce,String action) {}
    private static final ArrayDeque<JsonObject> INPUT=new ArrayDeque<>();
    private static final ArrayDeque<Capture> CAPTURES=new ArrayDeque<>();
    private static String last="",pending="",action="";
    private static int ticks,settle,remaining;
    private SkillTreeReviewCapture() {}

    private static boolean inReview(Minecraft mc) {
        var server=mc.getSingleplayerServer();
        return Boolean.getBoolean("copperline.skillTreeReview")&&mc.player!=null&&server!=null
            &&server.isSingleplayer()&&!server.isDedicatedServer()&&server.isSingleplayerOwner(mc.player.getGameProfile())
            &&SkillTreePlayReview.WORLD_NAME.equals(server.getWorldData().getLevelName())
            &&SkillTreePlayReview.WORLD_NAME.equals(server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString())
            &&mc.player.level().dimension()==Level.OVERWORLD;
    }

    @SubscribeEvent static void tick(ClientTickEvent.Post event) {
        if(!Boolean.getBoolean("copperline.skillTreeReview"))return;
        var mc=Minecraft.getInstance();ticks++;
        try {
            var request=mc.gameDirectory.toPath().resolve("skill-tree-review.request");
            if(pending.isEmpty()&&CAPTURES.isEmpty()&&Files.isRegularFile(request)&&Files.size(request)<128) {
                String text=Files.readString(request).strip();
                if(!text.equals(last)&&text.matches("[a-zA-Z0-9_-]{1,40} (bootstrap|setup|general|state|capture|save|compact|normal)")) {
                    last=text;var parts=text.split(" ");pending=parts[0];action=parts[1];settle=30;remaining=2400;
                    if(action.equals("bootstrap"))bootstrap(mc);
                    else if(!inReview(mc))throw new IllegalStateException("Exact integrated Skill Tree Review world required.");
                    else if(action.equals("setup")||action.equals("general"))mc.player.connection.sendCommand("skill_tree_review "+action);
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
        var save=mc.gameDirectory.toPath().resolve("saves").resolve(SkillTreePlayReview.WORLD_NAME);
        if(Files.isSymbolicLink(save))throw new IOException("Review save must be a local directory.");
        if(Files.exists(save)) {
            var file=save.resolve("level.dat");
            if(!Files.isRegularFile(file)||!SkillTreePlayReview.WORLD_NAME.equals(
                NbtIo.readCompressed(file,NbtAccounter.create(16*1024*1024)).getCompound("Data").getString("LevelName")))
                throw new IOException("Existing directory is not the exact disposable Skill Tree Review world.");
            mc.createWorldOpenFlows().openWorld(SkillTreePlayReview.WORLD_NAME,()->mc.setScreen(new TitleScreen()));
        } else {
            var settings=new LevelSettings(SkillTreePlayReview.WORLD_NAME,GameType.SURVIVAL,false,Difficulty.PEACEFUL,
                true,new GameRules(),WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel(SkillTreePlayReview.WORLD_NAME,settings,new WorldOptions(20261214L,false,false),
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
        var client=new JsonObject();client.addProperty("tick",ticks);client.addProperty("menu",mc.player.containerMenu.getClass().getSimpleName());
        client.add("nativeXp",SkillTreePlayReview.nativeXp(mc.player));
        client.addProperty("waterClarity",GeneralSkills.clarity(mc.player));
        client.addProperty("cameraFluid",mc.gameRenderer.getMainCamera().getFluidInCamera().name());
        client.add("inventory",SkillTreePlayReview.inventoryState(mc.player));
        if(mc.player.containerMenu instanceof SkillTreeMenu menu) {
            client.addProperty("selected",menu.selected().id());
            client.addProperty("minecraftXp",menu.minecraftXp());
            var budgets=new JsonObject();for(var skill:SkillTrees.Skill.values()) {
                var budget=new JsonObject();budget.addProperty("earned",menu.earned(skill));
                budget.addProperty("spent",menu.spent(skill));budget.addProperty("available",menu.available(skill));budgets.add(skill.id(),budget);
            }
            client.add("budgets",budgets);
            var ranks=new JsonObject();for(var node:SkillTrees.nodes())ranks.addProperty(node.id(),menu.rank(node));client.add("ranks",ranks);
            var enabled=new JsonObject();for(var node:SkillTrees.nodes(SkillTrees.Skill.GENERAL))enabled.addProperty(node.id(),menu.enabled(node));
            client.add("generalEnabled",enabled);
        }
        result.add("client",client);
        var inputs=new JsonArray();INPUT.forEach(item->inputs.add(item.deepCopy()));result.add("nativeInputs",inputs);
        var widgets=new JsonArray();if(mc.screen!=null)for(var child:mc.screen.children())if(child instanceof AbstractWidget widget&&widget.visible) {
            var item=new JsonObject();item.addProperty("label",widget.getMessage().getString());item.addProperty("x",widget.getX());item.addProperty("y",widget.getY());
            item.addProperty("width",widget.getWidth());item.addProperty("height",widget.getHeight());item.addProperty("active",widget.active);widgets.add(item);
        }
        result.add("widgets",widgets);
        if(capture.action.equals("capture")) {
            String name="skill-tree-"+capture.nonce+".png";result.addProperty("screenshot","screenshots/"+name);
            // Render.Post precedes GameRenderer's final flush, including buffered tooltip text.
            graphics.flush();
            Screenshot.grab(mc.gameDirectory,name,mc.getMainRenderTarget(),message->{});
        }
        var server=mc.getSingleplayerServer();var id=mc.player.getUUID();var file=mc.gameDirectory.toPath().resolve("skill-tree-review."+capture.nonce+".json");
        server.execute(()->{
            try {
                var player=server.getPlayerList().getPlayer(id);
                if(player==null)throw new IllegalStateException("Review player left before server readback.");
                SkillTreePlayReview.review(player);
                if(capture.action.equals("save"))result.add("save",SkillTreePlayReview.saveReceipt(player));
                result.add("server",SkillTreePlayReview.serverState(player));
                Files.writeString(file,new GsonBuilder().setPrettyPrinting().create().toJson(result));
            }catch(Exception error){fail(mc,capture.nonce,error);}
        });
    }

    private static void fail(Minecraft mc,String nonce,Exception error) {
        if(nonce==null||!nonce.matches("[a-zA-Z0-9_-]{1,40}"))return;
        try {
            var result=new JsonObject();result.addProperty("error",error.toString());
            Files.writeString(mc.gameDirectory.toPath().resolve("skill-tree-review."+nonce+".json"),result.toString());
        }catch(IOException ignored){/* A later explicit review request can retry. */}
    }
}
