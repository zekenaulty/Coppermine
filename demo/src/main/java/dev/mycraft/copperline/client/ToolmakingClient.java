package dev.mycraft.copperline.client;

import dev.mycraft.copperline.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/**
 * The Toolmaking bench screen, and the Omni-Tool's looks: its head is drawn in greys and tinted with its core
 * material's colour, and a worn-out tool shows its cracks.
 */
@EventBusSubscriber(modid="mycraft",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class ToolmakingClient {
    private ToolmakingClient(){}
    @SubscribeEvent public static void screens(RegisterMenuScreensEvent e){e.register(ToolmakingContent.MENU.get(),Bench::new);}
    @SubscribeEvent public static void colors(RegisterColorHandlersEvent.Item e){
        // Layer 0 the handle (its own colours), 1 the head.
        e.register((stack,layer)->{
            if(layer!=1)return -1;
            var m=OmniMaterial.of(OmniTool.core(stack));
            return 0xff000000|(m==null?0xe07a4a:m.color());
        },ToolmakingContent.OMNI_TOOL.get());
    }
    @SubscribeEvent public static void setup(FMLClientSetupEvent e){
        e.enqueueWork(()->ItemProperties.register(ToolmakingContent.OMNI_TOOL.get(),net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("mycraft","broken"),(stack,level,entity,seed)->OmniTool.broken(stack)?1:0));
    }
    public static final class Bench extends AbstractContainerScreen<ToolmakingMenu>{
        public Bench(ToolmakingMenu m,Inventory inv,Component title){super(m,inv,title);imageWidth=176;imageHeight=166;inventoryLabelY=72;}
        private void well(GuiGraphics g,int x,int y,int edge){g.fill(x,y,x+18,y+18,edge);g.fill(x+1,y+1,x+17,y+17,0xff8b8b8b);g.fill(x+1,y+1,x+17,y+2,0xff373737);g.fill(x+1,y+16,x+17,y+17,0xffffffff);}
        @Override protected void renderBg(GuiGraphics g,float dt,int mx,int my){
            g.fill(leftPos,topPos,leftPos+imageWidth,topPos+imageHeight,0xffc6c6c6);
            g.fill(leftPos,topPos,leftPos+imageWidth,topPos+1,0xffffffff);g.fill(leftPos,topPos+imageHeight-1,leftPos+imageWidth,topPos+imageHeight,0xff555555);
            for(var slot:menu.slots){
                int x=leftPos+slot.x-1,y=topPos+slot.y-1;
                if(slot.index==ToolmakingMenu.RESULT){g.fill(x-4,y-4,x+22,y+22,0xff7a5a32);well(g,x,y,0xff373737);}
                else well(g,x,y,0xff555555);
            }
            // A plus between tool and material, an arrow to the result.
            int px=leftPos+56,py=topPos+40;
            g.fill(px,py+3,px+8,py+5,0xff6b6b6b);g.fill(px+3,py,px+5,py+8,0xff6b6b6b);
            int ax=leftPos+98,ay=topPos+38,c=menu.preview().isEmpty()?0xff8b8b8b:0xffb87333;
            g.fill(ax,ay+4,ax+22,ay+8,c);g.fill(ax+22,ay+1,ax+25,ay+11,c);
        }
        @Override protected void renderLabels(GuiGraphics g,int mx,int my){
            super.renderLabels(g,mx,my);
            g.drawString(font,Component.translatable("gui.mycraft.toolmaking.tool"),27,56,0xff404040,false);
            g.drawString(font,Component.translatable("gui.mycraft.toolmaking.material"),62,56,0xff404040,false);
            var line=Component.translatable("gui.mycraft.toolmaking.status."+menu.status(),menu.detail());
            g.drawString(font,font.plainSubstrByWidth(line.getString(),imageWidth-16),8,20,menu.preview().isEmpty()?0xff8b3a3a:0xff3f5f2a,false);
        }
        @Override protected void renderTooltip(GuiGraphics g,int x,int y){
            super.renderTooltip(g,x,y);
            if(hoveredSlot!=null&&!hoveredSlot.hasItem()&&hoveredSlot.index<ToolmakingMenu.RESULT)
                g.renderTooltip(font,Component.translatable("gui.mycraft.toolmaking.slot."+hoveredSlot.index),x,y);
        }
        @Override public void render(GuiGraphics g,int mx,int my,float dt){super.render(g,mx,my,dt);renderTooltip(g,mx,my);}
    }
}
