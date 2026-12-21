package dev.zythis.coppermine;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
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

/**
 * Native-client review, excluded from release jars. Requires copperline.armorReview and the exact
 * integrated review world. Requests are "nonce bootstrap|display|inspect0..7|equip0..4|fitted|palette|
 * worn|defense|compact|wide|title|state|capture" in armor-review.request. Screenshots come from Minecraft's render target.
 */
@EventBusSubscriber(modid="coppermine",value=Dist.CLIENT)
public final class ArmorReviewCapture {
    private static String last="",pending="",action="";
    private static int ticks,settle,remaining;
    private ArmorReviewCapture() {}

    private static boolean enabled(){return Boolean.getBoolean("copperline.armorReview");}
    private static boolean inReview(Minecraft mc) {
        var server=mc.getSingleplayerServer();
        return enabled()&&mc.player!=null&&server!=null&&server.isSingleplayer()&&!server.isDedicatedServer()
            &&ArmorPlayReview.WORLD_NAME.equals(server.getWorldData().getLevelName())
            &&server.isSingleplayerOwner(mc.player.getGameProfile());
    }

    @SubscribeEvent static void tick(ClientTickEvent.Post event) {
        if(!enabled())return;
        var mc=Minecraft.getInstance();ticks++;
        try {
            var request=mc.gameDirectory.toPath().resolve("armor-review.request");
            if(Files.isRegularFile(request)&&Files.size(request)<128) {
                String text=Files.readString(request).strip();
                if(!text.equals(last)&&text.matches("[a-zA-Z0-9_-]{1,48} (bootstrap|display|inspect[0-7]|equip[0-4]|fitted|palette|worn|defense|compact|wide|title|state|capture)")) {
                    last=text;var parts=text.split(" ");pending=parts[0];action=parts[1];settle=35;remaining=2400;
                    if(action.equals("bootstrap"))bootstrap(mc);
                    else if(!inReview(mc)){receipt(mc,"rejected: exact integrated review world required",false);pending="";}
                    else if(action.equals("compact")||action.equals("wide")){
                        boolean compact=action.equals("compact");
                        mc.getWindow().setWindowed(compact?960:1280,compact?720:800);
                        mc.options.guiScale().set(compact?3:2);mc.resizeDisplay();
                    } else if(action.equals("title")){
                        mc.level.disconnect();mc.disconnect(new TitleScreen());
                    }
                    else if(!action.equals("state")&&!action.equals("capture")) {
                        String command=action.startsWith("inspect")?"inspect "+action.substring(7)
                            :action.startsWith("equip")?"equip "+action.substring(5):action;
                        mc.player.connection.sendCommand("armor_review "+command);
                    }
                }
            }
            if(!pending.isEmpty()) {
                boolean ready=action.equals("title")?mc.player==null&&mc.getSingleplayerServer()==null&&mc.screen instanceof TitleScreen:inReview(mc);
                if(ready&&--settle<=0){receipt(mc,"ready",action.equals("capture"));pending="";}
                else if(--remaining<=0){receipt(mc,"timed out waiting for review world",false);pending="";}
            }
        } catch(IOException|RuntimeException error) {
            if(!pending.isEmpty()) {
                try{receipt(mc,"failed: "+error.getClass().getSimpleName()+": "+error.getMessage(),false);}
                catch(IOException ignored){ /* A new explicit request may retry. No gameplay state is changed here. */ }
                pending="";
            }
        }
    }

    private static void bootstrap(Minecraft mc) throws IOException {
        if(inReview(mc))return;
        if(mc.player!=null||mc.getSingleplayerServer()!=null||!(mc.screen instanceof TitleScreen))
            throw new IllegalStateException("Bootstrap is available only at the title screen.");
        var save=mc.gameDirectory.toPath().resolve("saves").resolve(ArmorPlayReview.WORLD_NAME);
        if(Files.isSymbolicLink(save))throw new IOException("Review save must be local, not a symbolic link.");
        if(Files.exists(save)) {
            var data=save.resolve("level.dat");
            if(!Files.isRegularFile(data)||!ArmorPlayReview.WORLD_NAME.equals(NbtIo.readCompressed(data,NbtAccounter.create(16*1024*1024))
                    .getCompound("Data").getString("LevelName")))
                throw new IOException("Existing review directory does not contain the exact disposable review world.");
            mc.createWorldOpenFlows().openWorld(ArmorPlayReview.WORLD_NAME,()->mc.setScreen(new TitleScreen()));
        } else {
            var settings=new LevelSettings(ArmorPlayReview.WORLD_NAME,GameType.SURVIVAL,false,Difficulty.PEACEFUL,
                true,new GameRules(),WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel(ArmorPlayReview.WORLD_NAME,settings,new WorldOptions(20261214L,false,false),
                registries->registries.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),mc.screen);
        }
    }

    private static void receipt(Minecraft mc,String status,boolean capture) throws IOException {
        var result=new JsonObject();result.addProperty("status",status);result.addProperty("action",action);
        result.addProperty("tick",ticks);result.addProperty("source",System.getProperty("copperline.reviewSource","unspecified"));
        result.addProperty("screen",mc.screen==null?"world":mc.screen.getClass().getSimpleName());
        result.addProperty("screenTitle",mc.screen==null?"":mc.screen.getTitle().getString());
        result.addProperty("guiWidth",mc.getWindow().getGuiScaledWidth());result.addProperty("guiHeight",mc.getWindow().getGuiScaledHeight());
        result.addProperty("windowWidth",mc.getWindow().getScreenWidth());result.addProperty("windowHeight",mc.getWindow().getScreenHeight());
        result.addProperty("guiScale",mc.getWindow().getGuiScale());result.addProperty("camera",mc.options.getCameraType().name());
        var widgets=new JsonArray();
        if(mc.screen!=null)for(var child:mc.screen.children())if(child instanceof AbstractWidget widget){
            var item=new JsonObject();item.addProperty("type",widget.getClass().getSimpleName());item.addProperty("label",widget.getMessage().getString());
            item.addProperty("x",widget.getX());item.addProperty("y",widget.getY());item.addProperty("width",widget.getWidth());item.addProperty("height",widget.getHeight());
            item.addProperty("visible",widget.visible);item.addProperty("active",widget.active);widgets.add(item);
        }
        result.add("widgets",widgets);
        if(mc.player!=null){
            result.addProperty("x",mc.player.getX());result.addProperty("y",mc.player.getY());result.addProperty("z",mc.player.getZ());
            result.addProperty("yaw",mc.player.getYRot());result.addProperty("pitch",mc.player.getXRot());result.addProperty("crouching",mc.player.isCrouching());
            result.addProperty("playerModel",mc.player.getSkin().model().name());
            var armor=new JsonObject();
            for(var slot:new EquipmentSlot[]{EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET})
                armor.add(slot.getName(),stack(mc.player.getItemBySlot(slot)));
            result.add("armor",armor);result.addProperty("beltVisible",BeltContent.shouldRender(mc.player));
            result.add("belt",stack(BeltContent.worn(mc.player)));
            result.addProperty("beltMagnetTier",BeltContent.fittedMagnetTier(BeltContent.worn(mc.player)));
            var slots=new JsonArray();for(var slot:mc.player.containerMenu.slots){
                var item=stack(slot.getItem());item.addProperty("slot",slot.index);item.addProperty("x",slot.x);item.addProperty("y",slot.y);slots.add(item);
            }
            result.add("slots",slots);
        }
        if(capture){String file="armor-review-"+pending+".png";result.addProperty("screenshot","screenshots/"+file);
            Screenshot.grab(mc.gameDirectory,file,mc.getMainRenderTarget(),component->{});}
        Path destination=mc.gameDirectory.toPath().resolve("armor-review."+pending+".json");
        Files.writeString(destination,new GsonBuilder().setPrettyPrinting().create().toJson(result));
    }

    private static JsonObject stack(ItemStack stack) {
        var result=new JsonObject();result.addProperty("item",BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        result.addProperty("count",stack.getCount());result.addProperty("name",stack.getHoverName().getString());
        if(stack.getItem() instanceof EquipmentContent.Armor){
            var state=ArmorAppearance.of(stack);result.addProperty("rank",EquipmentProgress.rank(stack));result.addProperty("tier",state.tier());
            result.addProperty("core",EquipmentProgress.coreMaterial(stack).material());result.addProperty("coreColor",ArmorAppearance.coreColor(stack));
            result.addProperty("texture",ArmorAppearance.texture(stack).toString());result.addProperty("damage",stack.getDamageValue());
            result.addProperty("maxDamage",stack.getMaxDamage());result.addProperty("laminate",state.laminate());
            result.addProperty("lining",state.lining());result.addProperty("damper",state.damper());result.addProperty("worn",state.worn());
        }
        return result;
    }
}
