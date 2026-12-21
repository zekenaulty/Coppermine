package dev.zythis.coppermine;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;

/**
 * Test-source-only review driver. Requires -Dcopperline.omniReview=true and the exact integrated
 * "Omni Tool Review" world. A request is "nonce action" in omni-equipment-review.request; actions
 * are bootstrap, equipment, portable, refinery, table, state and capture. It never synthesizes keys or selector screens:
 * native input must exercise the production controls, and receipts report the resulting live state.
 */
@EventBusSubscriber(modid="coppermine",value=Dist.CLIENT)
public final class OmniEquipmentReviewCapture {
    private static final String REQUEST="omni-equipment-review.request";
    private static final ArrayDeque<JsonObject> INPUTS=new ArrayDeque<>();
    private static String last="",pending="",action="";
    private static int ticks,settle,remaining;
    private OmniEquipmentReviewCapture() {}

    private static boolean enabled() {return Boolean.getBoolean("copperline.omniReview");}
    private static boolean inReview(Minecraft mc) {
        var server=mc.getSingleplayerServer();
        return enabled()&&mc.player!=null&&server!=null&&server.isSingleplayer()&&!server.isDedicatedServer()
            &&OmniToolPlayReview.WORLD_NAME.equals(server.getWorldData().getLevelName())
            &&server.isSingleplayerOwner(mc.player.getGameProfile());
    }

    @SubscribeEvent static void tick(ClientTickEvent.Post event) {
        if(!enabled())return;
        ticks++;
        var mc=Minecraft.getInstance();
        try {
            var request=mc.gameDirectory.toPath().resolve(REQUEST);
            if(Files.isRegularFile(request)&&Files.size(request)<128) {
                String text=Files.readString(request).strip();
                if(!text.equals(last)&&text.matches("[a-zA-Z0-9_-]{1,48} (bootstrap|equipment|portable|refinery|table|state|capture)")) {
                    last=text;
                    String[] parts=text.split(" ");pending=parts[0];action=parts[1];settle=30;remaining=2400;
                    if(action.equals("bootstrap"))bootstrap(mc);
                    else if(!inReview(mc)) {receipt(mc,pending,"rejected: exact integrated review world required",false);pending="";}
                    else if(action.equals("equipment"))mc.player.connection.sendCommand("omni_review equipment");
                    else if(action.equals("portable"))mc.player.connection.sendCommand("omni_review portable");
                    else if(action.equals("refinery"))mc.player.connection.sendCommand("omni_review portable_refinery");
                    else if(action.equals("table"))mc.player.connection.sendCommand("omni_review equipment_table");
                }
            }
            if(!pending.isEmpty()) {
                if(inReview(mc)&&--settle<=0) {
                    receipt(mc,pending,"ready",action.equals("capture"));pending="";
                } else if(--remaining<=0) {
                    receipt(mc,pending,"timed out waiting for review world",false);pending="";
                }
            }
        } catch(IOException|RuntimeException error) {
            if(!pending.isEmpty()) {
                try {receipt(mc,pending,"failed: "+error.getClass().getSimpleName()+": "+error.getMessage(),false);}
                catch(IOException ignored) { /* A later explicit request can retry a transient filesystem failure. */ }
                pending="";
            }
        }
    }

    private static void bootstrap(Minecraft mc) throws IOException {
        if(inReview(mc))return;
        if(mc.player!=null||mc.getSingleplayerServer()!=null||!(mc.screen instanceof TitleScreen))
            throw new IllegalStateException("Bootstrap is available only at the title screen.");
        var save=mc.gameDirectory.toPath().resolve("saves").resolve(OmniToolPlayReview.WORLD_NAME);
        if(Files.isSymbolicLink(save))throw new IOException("Review save must be a local directory, not a symbolic link.");
        if(Files.exists(save)) {
            var levelData=save.resolve("level.dat");
            if(!Files.isRegularFile(levelData)||!OmniToolPlayReview.WORLD_NAME.equals(
                NbtIo.readCompressed(levelData,NbtAccounter.create(16*1024*1024)).getCompound("Data").getString("LevelName")))
                throw new IOException("Existing review directory does not contain the exact disposable review world.");
            mc.createWorldOpenFlows().openWorld(OmniToolPlayReview.WORLD_NAME,()->mc.setScreen(new TitleScreen()));
        } else {
            var settings=new LevelSettings(OmniToolPlayReview.WORLD_NAME,GameType.SURVIVAL,false,Difficulty.PEACEFUL,
                true,new GameRules(),WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel(OmniToolPlayReview.WORLD_NAME,settings,new WorldOptions(20261213L,false,false),
                registries->registries.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),mc.screen);
        }
    }

    @SubscribeEvent static void mouse(InputEvent.MouseButton.Post event) {
        record("mouse",event.getButton(),event.getAction(),event.getModifiers());
    }
    @SubscribeEvent static void key(InputEvent.Key event) {
        record("key",event.getKey(),event.getAction(),event.getModifiers());
    }
    private static void record(String kind,int code,int action,int modifiers) {
        var mc=Minecraft.getInstance();if(!inReview(mc))return;
        var input=new JsonObject();input.addProperty("tick",ticks);input.addProperty("kind",kind);
        input.addProperty("code",code);input.addProperty("action",action);input.addProperty("modifiers",modifiers);
        input.addProperty("screen",screen(mc));INPUTS.addLast(input);
        while(INPUTS.size()>40)INPUTS.removeFirst();
    }

    private static String screen(Minecraft mc) {return mc.screen==null?"world":mc.screen.getClass().getSimpleName();}

    private static void receipt(Minecraft mc,String nonce,String status,boolean capture) throws IOException {
        var result=new JsonObject();result.addProperty("status",status);result.addProperty("action",action);
        result.addProperty("tick",ticks);result.addProperty("screen",screen(mc));
        result.addProperty("screenTitle",mc.screen==null?"":mc.screen.getTitle().getString());
        result.addProperty("guiWidth",mc.getWindow().getGuiScaledWidth());result.addProperty("guiHeight",mc.getWindow().getGuiScaledHeight());
        result.addProperty("windowWidth",mc.getWindow().getScreenWidth());result.addProperty("windowHeight",mc.getWindow().getScreenHeight());
        result.addProperty("guiScale",mc.getWindow().getGuiScale());
        var inputs=new JsonArray();for(var input:INPUTS)inputs.add(input.deepCopy());result.add("nativeInputs",inputs);
        var widgets=new JsonArray();
        if(mc.screen!=null)for(var child:mc.screen.children())if(child instanceof AbstractWidget widget) {
            var item=new JsonObject();item.addProperty("type",widget.getClass().getSimpleName());item.addProperty("label",widget.getMessage().getString());
            item.addProperty("x",widget.getX());item.addProperty("y",widget.getY());item.addProperty("width",widget.getWidth());item.addProperty("height",widget.getHeight());
            item.addProperty("active",widget.active);item.addProperty("visible",widget.visible);
            if(widget instanceof EditBox edit)item.addProperty("value",edit.getValue());widgets.add(item);
        }
        result.add("widgets",widgets);
        if(mc.player!=null) {
            result.addProperty("clientMenu",mc.player.containerMenu.getClass().getSimpleName());result.add("clientHeld",stack(mc.player.getMainHandItem()));
            result.add("clientCarried",stack(mc.player.containerMenu.getCarried()));
            var slots=new JsonArray();
            for(var slot:mc.player.containerMenu.slots) {
                var item=stack(slot.getItem());item.addProperty("slot",slot.index);item.addProperty("x",slot.x);item.addProperty("y",slot.y);slots.add(item);
            }
            result.add("slots",slots);
        }
        if(capture) {
            String image="omni-equipment-"+nonce+".png";result.addProperty("screenshot","screenshots/"+image);
            Screenshot.grab(mc.gameDirectory,image,mc.getMainRenderTarget(),component->{});
        }
        Path destination=mc.gameDirectory.toPath().resolve("omni-equipment-review."+nonce+".json");
        if(inReview(mc)) {
            var server=mc.getSingleplayerServer();var playerId=mc.player.getUUID();
            server.execute(()->{
                var player=server.getPlayerList().getPlayer(playerId);
                if(player!=null)result.add("server",serverState(player));
                try {write(destination,result);}catch(IOException ignored) { /* Do not change gameplay after a capture failure. */ }
            });
        } else write(destination,result);
    }

    private static JsonObject stack(ItemStack stack) {
        var result=new JsonObject();result.addProperty("item",BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        result.addProperty("count",stack.getCount());result.addProperty("name",stack.getHoverName().getString());
        if(OmniTool.is(stack)) {
            result.addProperty("toolId",String.valueOf(OmniTool.id(stack)));result.addProperty("mode",OmniTool.mode(stack).getSerializedName());
            result.addProperty("damage",stack.getDamageValue());result.addProperty("maxDamage",stack.getMaxDamage());
            var settings=OmniMaintenance.settings(stack);result.addProperty("maintenanceMode",settings.mode().name());
            result.addProperty("xpFloor",settings.xpFloor());result.addProperty("xpBudgetRemaining",settings.xpAllowance());result.addProperty("materialReserve",settings.materialReserve());
            var attachments=new JsonArray();for(var type:OmniAttachments.Type.values())if(OmniAttachments.has(stack,type))attachments.add(type.name());
            result.add("attachments",attachments);
        }
        return result;
    }

    private static JsonObject serverState(ServerPlayer player) {
        var result=new JsonObject();result.addProperty("world",player.server.getWorldData().getLevelName());
        result.addProperty("menu",player.containerMenu.getClass().getSimpleName());result.add("held",stack(player.getMainHandItem()));
        result.add("carried",stack(player.containerMenu.getCarried()));
        result.addProperty("xpLevel",player.experienceLevel);result.addProperty("xpProgress",player.experienceProgress);result.addProperty("xpTotalCounter",player.totalExperience);
        var belt=BeltContent.equipped(player);
        if(!belt.isEmpty()) {
            var data=BeltContent.read(belt);var stock=BeltContent.storage(data,player.registryAccess());
            result.addProperty("beltId",data.hasUUID("BeltId")?data.getUUID("BeltId").toString():"");
            result.addProperty("beltLinkedTool",data.hasUUID("Tool")?data.getUUID("Tool").toString():"");
            result.addProperty("beltCopperIngots",stock.typeCount(Items.COPPER_INGOT));result.addProperty("beltCobblestone",stock.typeCount(Items.COBBLESTONE));
            result.addProperty("beltOakPlanks",stock.typeCount(Items.OAK_PLANKS));result.addProperty("beltSticks",stock.typeCount(Items.STICK));
            var workshop=BeltWorkshop.live(player,belt);
            result.addProperty("beltWorkbench",workshop!=null&&workshop.table()!=null);
            result.addProperty("beltRefinery",workshop!=null&&workshop.refinery()!=null);
            if(workshop!=null&&workshop.refinery()!=null) {
                result.addProperty("beltRefineryRpm",workshop.refinery().operatingRpm());
                result.addProperty("beltWater",workshop.refinery().water.getFluidAmount());
                result.addProperty("beltLava",workshop.refinery().lava.getFluidAmount());
            }
        }
        var table=player.serverLevel().getBlockEntity(OmniToolPlayReview.EQUIPMENT_TABLE);
        if(table instanceof ProjectTableEntity projectTable)result.addProperty("tableToolmakingModule",projectTable.hasModule(StationModule.TOOLMAKING));
        return result;
    }

    private static void write(Path destination,JsonObject result) throws IOException {
        Files.writeString(destination,new GsonBuilder().setPrettyPrinting().create().toJson(result));
    }
}
