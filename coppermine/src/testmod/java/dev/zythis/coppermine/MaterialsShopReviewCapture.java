package dev.zythis.coppermine;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.ftb.mods.ftblibrary.ui.Panel;
import dev.ftb.mods.ftblibrary.ui.ScreenWrapper;
import dev.ftb.mods.ftblibrary.ui.TextField;
import dev.ftb.mods.ftblibrary.ui.Widget;
import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.client.gui.quests.QuestButton;
import dev.ftb.mods.ftbquests.client.gui.quests.QuestScreen;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Style;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;

/** Bounded fixture/view bridge and compact live UI evidence. Never dispatches Buy or synthetic clicks. */
@EventBusSubscriber(modid="coppermine",value=Dist.CLIENT)
public final class MaterialsShopReviewCapture {
    private static String last="",pending="",action="";
    private static int settle,ticks;
    private static final ArrayDeque<String> CHAT=new ArrayDeque<>();
    private static final ArrayDeque<JsonObject> INPUT=new ArrayDeque<>();
    private MaterialsShopReviewCapture() {}
    private static boolean inReview(Minecraft mc){
        var server=mc.getSingleplayerServer();return Boolean.getBoolean("copperline.omniReview")&&mc.player!=null&&server!=null
            &&server.isSingleplayer()&&!server.isDedicatedServer()&&server.isSingleplayerOwner(mc.player.getGameProfile())
            &&OmniToolPlayReview.WORLD_NAME.equals(server.getWorldData().getLevelName());
    }

    @SubscribeEvent static void tick(ClientTickEvent.Post event){
        var mc=Minecraft.getInstance();if(!inReview(mc))return;ticks++;
        try{
            var request=mc.gameDirectory.toPath().resolve("materials-shop-review.request");
            if(Files.isRegularFile(request)&&Files.size(request)<128){
                String text=Files.readString(request).strip();
                if(!text.equals(last)&&text.matches("[a-zA-Z0-9_-]{1,48} (setup|chest|preview|chat|book|book_growing|book_supplies|book_machines|state|capture)")){
                    last=text;var parts=text.split(" ");pending=parts[0];action=parts[1];settle=40;
                    if(action.equals("setup")){CHAT.clear();INPUT.clear();mc.player.connection.sendCommand("materials_review setup");}
                    else if(action.equals("chest")||action.equals("preview"))mc.player.connection.sendCommand("materials_review "+action);
                    else if(action.equals("chat")){
                        mc.player.closeContainer();mc.gui.getChat().clearMessages(false);CHAT.clear();
                        mc.setScreen(new ChatScreen(""));mc.player.connection.sendCommand("coppermine shop");
                    }else if(action.equals("book")||action.startsWith("book_")){
                        mc.player.closeContainer();var file=ClientQuestFile.getInstance();
                        String shelf=action.equals("book")?"materials":action.substring(5);
                        var header=file.getQuest(MaterialsShopPlayReview.stable("quest/supply_shelf."+shelf));
                        if(header==null)throw new IllegalStateException("Generated "+shelf+" header is missing from the client book.");
                        var screen=ClientQuestFile.openGui();screen.selectChapter(header.getChapter());screen.scrollTo(header);
                    }
                }
            }
            if(!pending.isEmpty()&&--settle<=0){
                mc.player.connection.sendCommand("materials_review state "+pending);write(mc,pending,action.equals("capture"));pending="";
            }
        }catch(java.io.IOException|RuntimeException error){
            if(!pending.isEmpty())try{
                var out=new JsonObject();out.addProperty("error",error.toString());
                Files.writeString(mc.gameDirectory.toPath().resolve("materials-shop-review."+pending+".json"),out.toString());
            }catch(java.io.IOException ignored){}
            pending="";
        }
    }

    @SubscribeEvent static void chat(ClientChatReceivedEvent event){
        if(!inReview(Minecraft.getInstance()))return;CHAT.addLast(event.getMessage().getString());while(CHAT.size()>28)CHAT.removeFirst();
    }
    @SubscribeEvent static void mouse(InputEvent.MouseButton.Post event){record("mouse",event.getButton(),event.getAction());}
    @SubscribeEvent static void key(InputEvent.Key event){record("key",event.getKey(),event.getAction());}
    private static void record(String kind,int code,int pressed){
        var mc=Minecraft.getInstance();if(!inReview(mc))return;
        var out=new JsonObject();out.addProperty("tick",ticks);out.addProperty("kind",kind);out.addProperty("code",code);out.addProperty("action",pressed);
        out.addProperty("screen",mc.screen==null?"world":mc.screen.getClass().getSimpleName());
        if(kind.equals("mouse")){out.addProperty("nativeX",mc.mouseHandler.xpos());out.addProperty("nativeY",mc.mouseHandler.ypos());}
        INPUT.addLast(out);while(INPUT.size()>28)INPUT.removeFirst();
    }

    private static void write(Minecraft mc,String nonce,boolean capture) throws java.io.IOException {
        var out=new JsonObject();out.addProperty("status","ready");out.addProperty("action",action);out.addProperty("tick",ticks);
        out.addProperty("screen",mc.screen==null?"world":mc.screen.getClass().getSimpleName());
        out.addProperty("guiWidth",mc.getWindow().getGuiScaledWidth());out.addProperty("guiHeight",mc.getWindow().getGuiScaledHeight());
        out.addProperty("windowWidth",mc.getWindow().getScreenWidth());out.addProperty("windowHeight",mc.getWindow().getScreenHeight());out.addProperty("guiScale",mc.getWindow().getGuiScale());
        var chat=new JsonArray();CHAT.forEach(chat::add);out.add("chat",chat);
        var input=new JsonArray();INPUT.forEach(item->input.add(item.deepCopy()));out.add("nativeInputs",input);
        var widgets=new JsonArray();var links=new LinkedHashMap<String,JsonObject>();
        if(mc.screen instanceof ChatScreen){
            for(int y=2;y<mc.screen.height-14;y+=2)for(int x=2;x<mc.screen.width;x+=2)
                link(links,mc.gui.getChat().getClickedComponentStyleAt(x,y),x,y,"chat");
        }
        if(mc.screen instanceof ScreenWrapper wrapper&&wrapper.getGui() instanceof QuestScreen screen){
            out.addProperty("questChapter",screen.getSelectedChapter().map(q->q.getTitle().getString()).orElse(""));
            out.addProperty("viewedQuest",screen.getViewedQuest()==null?"":screen.getViewedQuest().getTitle().getString());
            walk(screen,widgets,links,screen,0);
        }else if(mc.screen!=null)for(var child:mc.screen.children())if(child instanceof AbstractWidget widget){
            var item=new JsonObject();item.addProperty("label",widget.getMessage().getString());item.addProperty("x",widget.getX());item.addProperty("y",widget.getY());
            item.addProperty("w",widget.getWidth());item.addProperty("h",widget.getHeight());item.addProperty("active",widget.active);widgets.add(item);
        }
        out.add("widgets",widgets);var clickable=new JsonArray();links.values().forEach(clickable::add);out.add("clickable",clickable);
        if(mc.player.containerMenu instanceof net.minecraft.world.inventory.ChestMenu){
            if(mc.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> container){
                out.addProperty("menuLeft",container.getGuiLeft());out.addProperty("menuTop",container.getGuiTop());
            }
            var slots=new JsonArray();for(var slot:mc.player.containerMenu.slots)if(slot.hasItem()){
                var item=new JsonObject();item.addProperty("slot",slot.index);item.addProperty("x",slot.x);item.addProperty("y",slot.y);
                item.addProperty("item",net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(slot.getItem().getItem()).toString());item.addProperty("count",slot.getItem().getCount());slots.add(item);
            }out.add("occupiedChestSlots",slots);
        }
        if(capture){String name="materials-shop-"+nonce+".png";out.addProperty("screenshot","screenshots/"+name);Screenshot.grab(mc.gameDirectory,name,mc.getMainRenderTarget(),component->{});}
        Files.writeString(mc.gameDirectory.toPath().resolve("materials-shop-review."+nonce+".json"),new GsonBuilder().setPrettyPrinting().create().toJson(out));
    }

    private static void walk(Widget widget,JsonArray widgets,Map<String,JsonObject> links,QuestScreen screen,int depth){
        if(depth>10||!widget.shouldDraw())return;
        if(widget instanceof QuestButton||widget instanceof TextField){
            var item=new JsonObject();item.addProperty("type",widget.getClass().getSimpleName());item.addProperty("label",widget.getTitle().getString());
            item.addProperty("x",widget.getX());item.addProperty("y",widget.getY());item.addProperty("w",widget.getWidth());item.addProperty("h",widget.getHeight());
            if(widget instanceof TextField field){
                item.addProperty("text",field.component.getString());
                for(int y=Math.max(0,field.getY());y<Math.min(screen.getHeight(),field.getY()+field.getHeight());y+=2)
                    for(int x=Math.max(0,field.getX());x<Math.min(screen.getWidth(),field.getX()+field.getWidth());x+=2){
                        var style=field.getComponentStyleAt(screen.getTheme(),x,y);if(style.isPresent())link(links,style.get(),x,y,"quest description");
                    }
            }widgets.add(item);
        }
        if(widget instanceof Panel panel)for(var child:panel.getWidgets())walk(child,widgets,links,screen,depth+1);
    }
    private static void link(Map<String,JsonObject> links,Style style,int x,int y,String surface){
        if(style==null||style.getClickEvent()==null||style.getClickEvent().getAction()!=ClickEvent.Action.RUN_COMMAND)return;
        String command=style.getClickEvent().getValue();if(!command.startsWith("/coppermine shop"))return;
        links.computeIfAbsent(command,key->{var out=new JsonObject();out.addProperty("command",key);out.addProperty("x",x);out.addProperty("y",y);out.addProperty("surface",surface);return out;});
    }
}
