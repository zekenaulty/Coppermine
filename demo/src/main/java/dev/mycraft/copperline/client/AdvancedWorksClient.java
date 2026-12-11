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
        private Button view;
        public PlantScreen(AdvancedRefineryMenu m,Inventory inv,Component title){super(m,inv,title);imageWidth=186;imageHeight=224;inventoryLabelY=130;}
        protected void init(){super.init();addRenderableWidget(Button.builder(Component.literal("Reset"),b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,4)).bounds(leftPos+143,topPos+3,39,13).build());for(int i=0;i<4;i++){final int b=i<3?i+1:5;toggles[i]=addRenderableWidget(Button.builder(Component.empty(),w->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,b)).bounds(leftPos+7+43*i,topPos+91,42,16).build());}addRenderableWidget(Button.builder(Component.literal("Drawer & crafting"),b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,0)).bounds(leftPos+29,topPos+111,128,17).build());
            view=addRenderableWidget(Button.builder(Component.literal("Kiln"),b->menu.kilnView=!menu.kilnView).bounds(leftPos+100,topPos+3,40,13).build());}
        protected void renderBg(GuiGraphics g,float dt,int mx,int my){
            g.fill(leftPos,topPos,leftPos+imageWidth,topPos+imageHeight,0xffc9b88f);g.fill(leftPos+4,topPos+17,leftPos+182,topPos+89,0xff334c49);
            view.setMessage(Component.literal(menu.kilnView?"Plant":"Kiln"));
            if(menu.kilnView){kilnBay(g);playerWells(g);return;}
            for(int i=0;i<3;i++){int x=leftPos+23+56*i,y=topPos+31;g.fill(x,y,x+18,y+18,0xff887c67);g.drawString(font,new String[]{"Fiber","Copper","Brass"}[i],x-3,y-11,0xffeee2c5,false);toggles[i].setMessage(Component.literal(new String[]{"Cobble","Deep","Refine"}[i]+(menu.value(i+3)==1?" +":" -")));}
            toggles[3].setMessage(Component.literal("Andes."+(menu.value(13)==1?" +":" -")));
            String drive=menu.value(9)!=0?"Paused by redstone":menu.value(8)!=0?"Overstressed":menu.value(2)==0?"Shaft stopped":menu.value(2)+" RPM · "+menu.value(6)+" ticks / kiln batch";
            g.drawString(font,"Water "+menu.value(0)+" / Lava "+menu.value(1)+" mB",leftPos+11,topPos+56,0xffeee2c5,false);g.drawString(font,drive,leftPos+11,topPos+68,0xffeee2c5,false);g.drawString(font,menu.value(7)+" shared drawer slots",leftPos+11,topPos+79,0xffc1d9d5,false);
            playerWells(g);
        }
        private void playerWells(GuiGraphics g){
            for(var slot:menu.slots)if(slot.index>=3&&slot.index<AdvancedRefineryMenu.BAY_FIRST){int x=leftPos+slot.x-1,y=topPos+slot.y-1;g.fill(x,y,x+18,y+18,0xff655e4d);g.fill(x+1,y+1,x+17,y+17,0xffa8997c);g.fill(x+1,y+1,x+17,y+2,0xff766d5b);g.fill(x+1,y+16,x+17,y+17,0xffe1d0ab);}
        }
        private void kilnBay(GuiGraphics g){
            // Every stack in the bay is cooking together; the bar shows the shared cycle.
            boolean cooking=menu.value(10)>0;
            for(var slot:menu.slots)if(slot.index>=AdvancedRefineryMenu.BAY_FIRST){
                int x=leftPos+slot.x-1,y=topPos+slot.y-1;g.fill(x,y,x+18,y+18,0xff2a3634);
                g.fill(x+1,y+1,x+17,y+17,cooking&&slot.hasItem()?0xffc9824a:0xff4f605c);
                if(cooking&&slot.hasItem())g.fill(x+1,y+16,x+1+16*menu.value(12)/1000,y+17,0xffffd27a);
            }
            String line=cooking?"Kiln: "+menu.value(10)+" stacks, "+menu.value(11)+" items · "+menu.value(12)/10+"%":"Kiln bay idle · waiting for washed piles";
            g.drawString(font,line,leftPos+11,topPos+93,0xff3b2a1c,false);
            for(var b:toggles)b.visible=false;
        }
        @Override protected void containerTick(){super.containerTick();for(var b:toggles)b.visible=!menu.kilnView;}
        public void render(GuiGraphics g,int mx,int my,float dt){super.render(g,mx,my,dt);renderTooltip(g,mx,my);}
    }
}
