package dev.mycraft.copperline.client;

import dev.mycraft.copperline.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;

@EventBusSubscriber(modid="mycraft",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class AdvancedWorksClient {
    @SubscribeEvent public static void screens(RegisterMenuScreensEvent e){e.register(AdvancedWorksContent.PLANT_MENU.get(),PlantScreen::new);}
    @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers e){e.registerBlockEntityRenderer(AdvancedWorksContent.REFINERY_ENTITY.get(),ctx->new BlockEntityRenderer<AdvancedRefineryEntity>(){
        public void render(AdvancedRefineryEntity be,float dt,com.mojang.blaze3d.vertex.PoseStack pose,net.minecraft.client.renderer.MultiBufferSource buffers,int light,int overlay){
            pose.pushPose();pose.translate(.5,0,.5);pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180-be.getBlockState().getValue(DryRefinerBlock.FACING).toYRot()));pose.translate(-.5,0,-.5);
            float a=net.createmod.catnip.animation.AnimationTickHolder.getRenderTime(be.getLevel())*be.getSpeed()*3/10;
            MachineDetailClient.cog(pose,buffers,light,3.5,4.2,-.1,.23f,a,net.minecraft.core.Direction.Axis.Z);MachineDetailClient.cog(pose,buffers,light,7.5,4.2,-.1,.23f,-a,net.minecraft.core.Direction.Axis.Z);
            pose.popPose();
        }
    });}
    public static final class PlantScreen extends AbstractContainerScreen<AdvancedRefineryMenu> {
        private static final String[] LANE_NAMES={"Cobble","Deep","Refine","Andes."};
        private static final String[] LANE_HELP={"Generate cobblestone.","Generate deepslate.",
                "Process minerals using the installed meshes.","Produce andesite using spare lava above the operating reserve."};
        private final Button[] toggles = new Button[4];
        private final int[] toggleStates={-1,-1,-1,-1};
        private StationNavigation capabilities;
        public PlantScreen(AdvancedRefineryMenu menu, Inventory inventory, Component title) {
            super(menu, inventory, title); imageWidth=186; imageHeight=224; inventoryLabelY=130;
        }
        private void send(int action) {
            if (minecraft!=null && minecraft.gameMode!=null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId,action);
        }
        @Override protected void init() {
            super.init();
            leftPos=Math.max(StationNavigation.WIDTH+StationNavigation.GAP+2,leftPos);
            capabilities=new StationNavigation(leftPos-StationNavigation.WIDTH-StationNavigation.GAP,topPos,
                    this::addRenderableWidget,()->menu.getCarried().isEmpty(),java.util.List.of(
                    StationNavigation.entry("workbench","Workbench","Craft by hand and manage this station's shared supplies.",
                            ()->true,()->false,()->send(0)),
                    StationNavigation.entry("refine","Refine","Install meshes and choose the production lanes that run.",
                            ()->true,()->menu.view==AdvancedRefineryMenu.PLANT,()->menu.view=AdvancedRefineryMenu.PLANT),
                    StationNavigation.entry("kiln","Kiln bay","See the shared kiln batch. Items here are already being processed.",
                            ()->true,()->menu.view==AdvancedRefineryMenu.KILN,()->menu.view=AdvancedRefineryMenu.KILN),
                    StationNavigation.entry("smelt","Smelt","Your furnace input and result trays use the same kiln cycle.",
                            ()->true,()->menu.view==AdvancedRefineryMenu.SMELT,()->menu.view=AdvancedRefineryMenu.SMELT),
                    StationNavigation.entry("grid","Craft grid","Use the fitted mechanical crafters for larger recipes.",
                            menu::gridFitted,()->false,()->send(AdvancedRefineryMenu.OPEN_GRID))));
            for(int i=0;i<toggles.length;i++) {
                final int action=i<3?i+1:5;
                toggles[i]=addRenderableWidget(StationUi.button(Component.literal(LANE_NAMES[i]),button->send(action))
                        .bounds(leftPos+7+43*i,topPos+91,42,16).build());
                toggleStates[i]=-1;
            }
            addRenderableWidget(StationUi.button(StationUi.text("unpack","Unpack"),button->send(4))
                    .bounds(leftPos+133,topPos+111,47,16)
                    .tooltip(net.minecraft.client.gui.components.Tooltip.create(StationUi.text("unpack.help",
                            "Return the fitted machine parts. First empty all supplies and trays, finish pending work, and drain the reservoirs."))).build());
            sync();
        }
        public java.util.List<net.minecraft.client.renderer.Rect2i> capabilityAreas() {
            return capabilities==null?java.util.List.of():java.util.List.of(capabilities.area());
        }
        private void sync() {
            capabilities.sync();
            for(int i=0;i<toggles.length;i++) {
                boolean enabled=menu.value(i<3?i+3:13)==1;
                toggles[i].visible=menu.view==AdvancedRefineryMenu.PLANT;
                toggles[i].active=menu.getCarried().isEmpty();
                StationUi.select(toggles[i],enabled);
                int state=enabled?1:0;
                if(toggleStates[i]!=state) {
                    toggles[i].setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(
                            (enabled?"Enabled. Click to pause. ":"Paused. Click to enable. ")+LANE_HELP[i])));
                    toggleStates[i]=state;
                }
            }
        }
        @Override protected void renderBg(GuiGraphics g,float delta,int mouseX,int mouseY) {
            sync();
            StationUi.frame(g,leftPos,topPos,imageWidth,imageHeight);
            capabilities.render(g,font);
            StationUi.panel(g,leftPos+5,topPos+17,176,72);
            if(menu.view==AdvancedRefineryMenu.KILN) kilnBay(g);
            else if(menu.view==AdvancedRefineryMenu.SMELT) tray(g);
            else {
                for(int i=0;i<AdvancedRefineryMenu.MESHES;i++) {
                    int x=leftPos+AdvancedRefineryMenu.meshX(i);
                    StationUi.slot(g,x,topPos+32);
                    String name=RefineryMesh.forSlot(i).label();
                    g.drawString(font,name,x+8-font.width(name)/2,topPos+20,StationUi.PANEL_TEXT,false);
                }
                String fluids="Water "+menu.value(0)+" / Lava "+menu.value(1)+" mB";
                StationUi.line(g,font,Component.literal(fluids),leftPos+11,topPos+55,164,StationUi.PANEL_TEXT);
                StationUi.line(g,font,Component.literal(drive()),leftPos+11,topPos+68,164,
                        menu.value(8)!=0?StationUi.WARNING:StationUi.PANEL_TEXT);
                if(menu.value(2)>0 && menu.value(8)==0 && menu.value(9)==0)
                    StationUi.line(g,font,Component.literal(menu.value(6)+" ticks per kiln batch"),leftPos+11,topPos+79,164,StationUi.SUCCESS);
            }
            for(var slot:menu.slots)
                if(slot.index>=AdvancedRefineryMenu.PLAYER_FIRST && slot.index<AdvancedRefineryMenu.BAY_FIRST)
                    StationUi.slot(g,leftPos+slot.x,topPos+slot.y);
        }
        private String drive() {
            return menu.value(9)!=0?"Paused by redstone":menu.value(8)!=0?"Overstressed":menu.value(2)==0?"Needs rotation":menu.value(2)+" RPM";
        }
        private void kilnBay(GuiGraphics g) {
            boolean cooking=menu.value(10)>0;
            for(var slot:menu.slots) if(slot.index>=AdvancedRefineryMenu.BAY_FIRST && slot.index<AdvancedRefineryMenu.TRAY_IN_FIRST) {
                int x=leftPos+slot.x,y=topPos+slot.y;
                StationUi.slot(g,x,y);
                if(cooking && slot.hasItem()) StationUi.progress(g,x,y+15,16,1,menu.value(12)/1000.0,StationUi.WARNING);
            }
            String line=cooking?"Firing "+menu.value(10)+" stacks / "+menu.value(11)+" items":"Waiting for a kiln batch";
            StationUi.line(g,font,Component.literal(line),leftPos+11,topPos+93,164,StationUi.INK);
            if(cooking) StationUi.progress(g,leftPos+11,topPos+104,164,3,menu.value(12)/1000.0,StationUi.COPPER);
        }
        private void tray(GuiGraphics g) {
            for(var slot:menu.slots) if(slot.index>=AdvancedRefineryMenu.TRAY_IN_FIRST) StationUi.slot(g,leftPos+slot.x,topPos+slot.y);
            g.drawString(font,StationUi.text("input","Input"),leftPos+22,topPos+80,StationUi.PANEL_TEXT,false);
            g.drawString(font,StationUi.text("result","Result"),leftPos+112,topPos+80,StationUi.PANEL_TEXT,false);
            int cooking=menu.value(14);
            StationUi.progress(g,leftPos+80,topPos+46,24,6,cooking>0?menu.value(12)/1000.0:0,StationUi.WARNING);
            g.fill(leftPos+104,topPos+43,leftPos+107,topPos+55,cooking>0?StationUi.WARNING:0xff617368);
            String line=cooking>0?"Firing "+cooking+" stacks / "+menu.value(12)/10+"%":
                    menu.value(9)!=0?"Paused by redstone":menu.value(8)!=0?"Overstressed":
                    menu.value(2)==0?"Needs rotation":"Inputs join the next kiln batch";
            StationUi.line(g,font,Component.literal(line),leftPos+11,topPos+93,164,StationUi.INK);
        }
        @Override protected void renderLabels(GuiGraphics g,int mouseX,int mouseY) {
            StationUi.line(g,font,title,8,5,170,StationUi.INK);
            g.drawString(font,StationUi.text("shared_slots","%s supply slots",menu.value(7)),11,115,StationUi.MUTED,false);
            g.drawString(font,playerInventoryTitle,12,130,StationUi.INK,false);
        }
        @Override protected void containerTick() {super.containerTick();sync();}
        @Override public void render(GuiGraphics g,int mouseX,int mouseY,float delta) {
            super.render(g,mouseX,mouseY,delta);renderTooltip(g,mouseX,mouseY);
            capabilities.renderTooltip(g,font,mouseX,mouseY);
        }
    }
}
