package dev.mycraft.copperline.client;

import dev.mycraft.copperline.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/**
 * The Toolmaking bench screen and the Omni-Tool's native layered appearance. Core metal keeps its tint;
 * grade, installed fittings and broken condition select matching icon and held parts.
 */
@EventBusSubscriber(modid="mycraft",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class ToolmakingClient {
    private ToolmakingClient(){}
    @SubscribeEvent public static void itemModels(ModelEvent.RegisterGeometryLoaders e){
        e.register(ResourceLocation.fromNamespaceAndPath("mycraft","omni_tool"),OmniToolItemModel.LOADER);
    }
    @SubscribeEvent public static void screens(RegisterMenuScreensEvent e){e.register(ToolmakingContent.MENU.get(),Bench::new);}
    @SubscribeEvent public static void colors(RegisterColorHandlersEvent.Item e){
        // Every icon/geometry part reserves tint index 1 for core metal; fixed materials keep their own colours.
        e.register((stack,layer)->{
            if(layer!=1)return -1;
            var m=OmniMaterial.of(OmniTool.core(stack));
            return 0xff000000|(m==null?0xe07a4a:m.color());
        },ToolmakingContent.OMNI_TOOL.get());
    }
    @SubscribeEvent public static void setup(FMLClientSetupEvent e){
        e.enqueueWork(()->ItemProperties.register(ToolmakingContent.OMNI_TOOL.get(),net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("mycraft","broken"),(stack,level,entity,seed)->OmniTool.broken(stack)?1:0));
    }
    public static final class Bench extends StationInventoryScreen<ToolmakingMenu>{
        private StationNavigation capabilities;
        private net.minecraft.client.gui.components.Button coreWork;
        public Bench(ToolmakingMenu m,Inventory inv,Component title){super(m,inv,title);imageWidth=176;imageHeight=180;inventoryLabelY=85;}
        @Override protected void init(){
            super.init();positionStationInventory();initStationInventory();
            capabilities=new StationNavigation(leftPos-StationNavigation.WIDTH-StationNavigation.GAP,topPos,
                    this::addRenderableWidget,()->menu.getCarried().isEmpty(),java.util.List.of(
                    StationNavigation.entry("workbench","Workbench","Return to crafting and the station's shared supplies. Bench inputs return to your inventory.",
                            ()->true,()->false,()->{if(minecraft!=null&&minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,ToolmakingMenu.BACK_TO_WORKBENCH);}),
                    StationNavigation.entry("equipment","Equipment","Repair tools and armor; fit your Work Belt or packed companion. Add a Toolmaking Module for advanced work.",
                            ()->true,()->true,()->{})));
            coreWork=addRenderableWidget(StationUi.button(Component.empty(),b->{
                if(minecraft!=null&&minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,
                    menu.investingCore()?ToolmakingMenu.CHOOSE_REPAIR:ToolmakingMenu.CHOOSE_INVEST);
            }).bounds(leftPos+84,topPos+66,84,15).build());
            syncChoice();
        }
        public java.util.List<net.minecraft.client.renderer.Rect2i> capabilityAreas(){
            return withStationInventoryArea(capabilities==null?java.util.List.of():java.util.List.of(capabilities.area()));
        }
        private void syncChoice(){
            coreWork.visible=menu.canChooseCoreWork();
            coreWork.active=coreWork.visible&&menu.getCarried().isEmpty();
            coreWork.setMessage(Component.translatable(menu.investingCore()?"gui.mycraft.toolmaking.choose_repair":"gui.mycraft.toolmaking.choose_invest"));
        }
        @Override protected void containerTick(){super.containerTick();capabilities.sync();syncChoice();}
        @Override protected void renderBg(GuiGraphics g,float dt,int mx,int my){
            StationUi.frame(g,leftPos,topPos,imageWidth,imageHeight);capabilities.render(g,font);
            renderStationInventory(g);
            g.fill(leftPos+6,topPos+16,leftPos+170,topPos+65,StationUi.PAPER_LIGHT);
            for(var slot:menu.slots){
                if(!slot.isActive()||isStationInventorySlot(slot))continue;
                int x=leftPos+slot.x-1,y=topPos+slot.y-1;
                if(slot.index==ToolmakingMenu.RESULT)g.fill(x-4,y-4,x+22,y+22,StationUi.COPPER);
                StationUi.slot(g,x+1,y+1);
            }
            // A plus between tool and material, an arrow to the result.
            int px=leftPos+56,py=topPos+40;
            g.fill(px,py+3,px+8,py+5,0xff6b6b6b);g.fill(px+3,py,px+5,py+8,0xff6b6b6b);
            int ax=leftPos+98,ay=topPos+38,c=menu.preview().isEmpty()?0xff8b8b8b:0xffb87333;
            g.fill(ax,ay+4,ax+22,ay+8,c);g.fill(ax+22,ay+1,ax+25,ay+11,c);
        }
        @Override protected void renderLabels(GuiGraphics g,int mx,int my){
            StationUi.line(g,font,title,titleLabelX,titleLabelY,imageWidth-16,StationUi.INK);
            g.drawString(font,Component.translatable("gui.mycraft.toolmaking.tool"),27,56,0xff404040,false);
            g.drawString(font,Component.translatable("gui.mycraft.toolmaking.material"),62,56,0xff404040,false);
            var line=statusLine();
            StationUi.line(g,font,line,8,20,imageWidth-16,menu.preview().isEmpty()?StationUi.MUTED:0xff315f40);
        }
        private Component statusLine(){
            if(menu.status()==ToolmakingMenu.ATTACH){
                var type=OmniAttachments.byOrdinal(menu.detail());
                return Component.literal("Fit ").append(type==null?Component.literal("utility"):OmniAttachments.label(type));
            }
            if(menu.status()==ToolmakingMenu.BELT_FIT)return Component.literal("Fit upgrade to this Work Belt");
            if(menu.status()==ToolmakingMenu.GOLEM_FIT)return Component.translatable("gui.mycraft.toolmaking.status.23");
            if(menu.status()==ToolmakingMenu.GOLEM_DENIED)return Component.translatable("gui.mycraft.toolmaking.status.24");
            if(menu.status()==ToolmakingMenu.SERVICE_FIT)return Component.literal("Fit Maintenance Fitting");
            if(menu.status()==ToolmakingMenu.NEEDS_MODULE)return Component.literal("Needs a Toolmaking Module");
            if(menu.status()==ToolmakingMenu.REPAIR){
                var tool=menu.getSlot(ToolmakingMenu.TOOL).getItem();
                int restored=tool.getDamageValue()-menu.preview().getDamageValue();
                return Component.translatable("gui.mycraft.toolmaking.repair_amount",Math.max(0,restored),menu.detail());
            }
            if(menu.status()==ToolmakingMenu.TREAT){
                var material=menu.getSlot(ToolmakingMenu.MATERIAL).getItem();
                if(material.getItem() instanceof EquipmentContent.Fitting)
                    return Component.translatable("gui.mycraft.toolmaking.fit_equipment",material.getHoverName());
                var treatment=OmniTreatment.of(material);
                if(treatment!=null)return Component.translatable("gui.mycraft.toolmaking.apply_treatment",
                        Component.translatable("treatment.mycraft."+treatment.treatment().getSerializedName()),menu.detail());
            }
            return Component.translatable("gui.mycraft.toolmaking.status."+menu.status(),menu.detail());
        }
        @Override protected void renderTooltip(GuiGraphics g,int x,int y){
            super.renderTooltip(g,x,y);
            if(hoveredSlot!=null&&!hoveredSlot.hasItem()&&hoveredSlot.index<ToolmakingMenu.RESULT){
                var gear=menu.getSlot(ToolmakingMenu.TOOL).getItem();
                if(hoveredSlot.index==ToolmakingMenu.MATERIAL&&EquipmentProgress.is(gear))
                    g.renderComponentTooltip(font,java.util.List.of(
                        Component.translatable("gui.mycraft.toolmaking.slot.1"),EquipmentProgress.fittingHint(gear)),x,y);
                else g.renderTooltip(font,Component.translatable("gui.mycraft.toolmaking.slot."+hoveredSlot.index),x,y);
            }
            if(x>=leftPos+6&&x<leftPos+170&&y>=topPos+17&&y<topPos+30)
                g.renderTooltip(font,statusLine(),x,y);
        }
        @Override public void render(GuiGraphics g,int mx,int my,float dt){super.render(g,mx,my,dt);renderTooltip(g,mx,my);capabilities.renderTooltip(g,font,mx,my);}
    }
}
