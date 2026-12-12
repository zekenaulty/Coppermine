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
    public static final class PlantScreen extends AbstractContainerScreen<AdvancedRefineryMenu>{
        private final Button[] toggles=new Button[4];
        private final Button[] tabs=new Button[3];
        private Button craftTab;
        public PlantScreen(AdvancedRefineryMenu m,Inventory inv,Component title){super(m,inv,title);imageWidth=186;imageHeight=224;inventoryLabelY=130;titleLabelY=-11;}
        protected void init(){super.init();addRenderableWidget(Button.builder(Component.literal("Reset"),b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,4)).bounds(leftPos+143,topPos+3,39,13).build());for(int i=0;i<4;i++){final int b=i<3?i+1:5;toggles[i]=addRenderableWidget(Button.builder(Component.empty(),w->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,b)).bounds(leftPos+7+43*i,topPos+91,42,16).build());}addRenderableWidget(Button.builder(Component.literal("Drawer & crafting"),b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,0)).bounds(leftPos+29,topPos+111,128,17).build());
            String[] names={"Plant","Kiln","Smelt"};
            for(int i=0;i<3;i++){final int v=i;tabs[i]=addRenderableWidget(Button.builder(Component.literal(names[i]),b->menu.view=v).bounds(leftPos+4+35*i,topPos+3,34,13).build());}
            craftTab=addRenderableWidget(Button.builder(Component.literal("Craft"),b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,AdvancedRefineryMenu.OPEN_GRID)).bounds(leftPos+4+35*3,topPos+3,34,13).build());}
        protected void renderBg(GuiGraphics g,float dt,int mx,int my){
            g.fill(leftPos,topPos,leftPos+imageWidth,topPos+imageHeight,0xffc9b88f);g.fill(leftPos+4,topPos+17,leftPos+182,topPos+89,0xff334c49);
            for(int i=0;i<3;i++)tabs[i].active=menu.view!=i;
            if(menu.view==AdvancedRefineryMenu.KILN){kilnBay(g);playerWells(g);return;}
            if(menu.view==AdvancedRefineryMenu.SMELT){tray(g);playerWells(g);return;}
            for(int i=0;i<AdvancedRefineryMenu.MESHES;i++){int x=leftPos+AdvancedRefineryMenu.meshX(i)-1,y=topPos+31;g.fill(x,y,x+18,y+18,0xff887c67);var label=RefineryMesh.forSlot(i).label();g.drawString(font,label,x+9-font.width(label)/2,y-11,0xffeee2c5,false);}
            for(int i=0;i<3;i++)toggles[i].setMessage(Component.literal(new String[]{"Cobble","Deep","Refine"}[i]+(menu.value(i+3)==1?" +":" -")));
            toggles[3].setMessage(Component.literal("Andes."+(menu.value(13)==1?" +":" -")));
            String drive=menu.value(9)!=0?"Paused by redstone":menu.value(8)!=0?"Overstressed":menu.value(2)==0?"Shaft stopped":menu.value(2)+" RPM · "+menu.value(6)+" ticks / kiln batch";
            g.drawString(font,"Water "+menu.value(0)+" / Lava "+menu.value(1)+" mB",leftPos+11,topPos+56,0xffeee2c5,false);g.drawString(font,drive,leftPos+11,topPos+68,0xffeee2c5,false);g.drawString(font,menu.value(7)+" shared drawer slots",leftPos+11,topPos+79,0xffc1d9d5,false);
            playerWells(g);
        }
        private void well(GuiGraphics g,int x,int y){g.fill(x,y,x+18,y+18,0xff655e4d);g.fill(x+1,y+1,x+17,y+17,0xffa8997c);g.fill(x+1,y+1,x+17,y+2,0xff766d5b);g.fill(x+1,y+16,x+17,y+17,0xffe1d0ab);}
        private void playerWells(GuiGraphics g){
            for(var slot:menu.slots)if(slot.index>=AdvancedRefineryMenu.PLAYER_FIRST&&slot.index<AdvancedRefineryMenu.BAY_FIRST)well(g,leftPos+slot.x-1,topPos+slot.y-1);
        }
        private void kilnBay(GuiGraphics g){
            // Every stack in the bay is cooking together; the bar shows the shared cycle.
            boolean cooking=menu.value(10)>0;
            for(var slot:menu.slots)if(slot.index>=AdvancedRefineryMenu.BAY_FIRST&&slot.index<AdvancedRefineryMenu.TRAY_IN_FIRST){
                int x=leftPos+slot.x-1,y=topPos+slot.y-1;g.fill(x,y,x+18,y+18,0xff2a3634);
                g.fill(x+1,y+1,x+17,y+17,cooking&&slot.hasItem()?0xffc9824a:0xff4f605c);
                if(cooking&&slot.hasItem())g.fill(x+1,y+16,x+1+16*menu.value(12)/1000,y+17,0xffffd27a);
            }
            String line=cooking?"Kiln: "+menu.value(10)+" stacks, "+menu.value(11)+" items · "+menu.value(12)/10+"%":"Kiln bay idle · waiting for washed piles";
            g.drawString(font,line,leftPos+11,topPos+93,0xff3b2a1c,false);
        }
        /** The player's own smelting: in on the left, out on the right, fired with the refinery's next kiln batch. */
        private void tray(GuiGraphics g){
            for(var slot:menu.slots)if(slot.index>=AdvancedRefineryMenu.TRAY_IN_FIRST)well(g,leftPos+slot.x-1,topPos+slot.y-1);
            g.drawString(font,"In",leftPos+22,topPos+80,0xffeee2c5,false);g.drawString(font,"Out",leftPos+112,topPos+80,0xffeee2c5,false);
            int cooking=menu.value(14);
            // An arrow that fills with the shared batch.
            int ax=leftPos+80,ay=topPos+46;g.fill(ax,ay,ax+24,ay+6,0xff4f605c);
            if(cooking>0)g.fill(ax,ay,ax+24*menu.value(12)/1000,ay+6,0xffffd27a);
            g.fill(ax+24,ay-3,ax+27,ay+9,cooking>0?0xffffd27a:0xff4f605c);
            String line=cooking>0?"Firing "+cooking+" of your stacks · "+menu.value(12)/10+"%":menu.value(9)!=0?"Paused by redstone":menu.value(2)==0?"Needs rotation, water and lava":"Anything a furnace cooks · joins the next batch";
            g.drawString(font,line,leftPos+11,topPos+93,0xff3b2a1c,false);
        }
        @Override protected void containerTick(){super.containerTick();for(var b:toggles)b.visible=menu.view==AdvancedRefineryMenu.PLANT;craftTab.visible=menu.gridFitted();}
        public void render(GuiGraphics g,int mx,int my,float dt){super.render(g,mx,my,dt);renderTooltip(g,mx,my);}
    }
}
