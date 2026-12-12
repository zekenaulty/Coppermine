package dev.mycraft.copperline.client;

import dev.mycraft.copperline.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** The toolmaking bench screen, and part colours: one grey texture per shape, tinted by the part's material. */
@EventBusSubscriber(modid="mycraft",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class ToolmakingClient {
    private ToolmakingClient(){}
    @SubscribeEvent public static void screens(RegisterMenuScreensEvent e){e.register(ToolmakingContent.MENU.get(),Bench::new);}
    private static int color(Item part){var p=ToolPart.of(part);return p==null?-1:0xff000000|p.color();}
    @SubscribeEvent public static void colors(RegisterColorHandlersEvent.Item e){
        // Tools: layer 0 handle (its own colours), 1 head, 2 binding.
        e.register((stack,layer)->{
            var parts=ModularTools.parts(stack);if(parts==null)return layer==1?0xffd8d8d8:layer==2?0xffb87333:-1;
            return switch(layer){case 1->color(parts.head());case 2->color(parts.binding());default->-1;};
        },ToolmakingContent.PICKAXE.get(),ToolmakingContent.AXE.get(),ToolmakingContent.HOE.get());
        var parts=new java.util.ArrayList<Item>();
        for(var l:java.util.List.of(ToolmakingContent.HEADS,ToolmakingContent.BINDINGS))for(var h:l)parts.add(h.get());
        e.register((stack,layer)->layer==0?color(stack.getItem()):-1,parts.toArray(Item[]::new));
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
            // Arrow from the bench to the result.
            int ax=leftPos+102,ay=topPos+38;
            g.fill(ax,ay+4,ax+22,ay+8,menu.preview().isEmpty()?0xff8b8b8b:0xffb87333);
            g.fill(ax+22,ay+1,ax+25,ay+11,menu.preview().isEmpty()?0xff8b8b8b:0xffb87333);
        }
        @Override protected void renderLabels(GuiGraphics g,int mx,int my){
            super.renderLabels(g,mx,my);
            g.drawString(font,Component.translatable("gui.mycraft.toolmaking.tool"),12,57,0xff404040,false);
            g.drawString(font,Component.translatable("gui.mycraft.toolmaking.metal"),92,44,0xff404040,false);
        }
        @Override protected void renderTooltip(GuiGraphics g,int x,int y){
            super.renderTooltip(g,x,y);
            if(hoveredSlot!=null&&!hoveredSlot.hasItem()&&hoveredSlot.index<ToolmakingMenu.RESULT)
                g.renderTooltip(font,Component.translatable("gui.mycraft.toolmaking.slot."+hoveredSlot.index),x,y);
        }
        @Override public void render(GuiGraphics g,int mx,int my,float dt){super.render(g,mx,my,dt);renderTooltip(g,mx,my);}
    }
}
