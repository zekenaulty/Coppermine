package dev.mycraft.copperline.client;

import dev.mycraft.copperline.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The Gardener: its chosen crop and sapling (ghost slots: click with a seed or sapling, or drag one from JEI;
 * right-click clears), what it is doing, and its tallies.
 */
public final class GardenerGolemScreen extends AbstractContainerScreen<GardenerGolemMenu> {
    public GardenerGolemScreen(GardenerGolemMenu m,Inventory inv,Component title){super(m,inv,title);imageWidth=186;imageHeight=220;inventoryLabelY=125;}
    public void accept(int slot,ItemStack s){PacketDistributor.sendToServer(new GardenGhostPayload(menu.pos(),slot,s.isEmpty()?ItemStack.EMPTY:s.copyWithCount(1)));}
    /** 0 for the crop choice, 1 for the sapling, -1 for neither. */
    public int choiceAt(double x,double y){
        if(y<topPos+GardenerGolemMenu.CHOICE_Y-1||y>=topPos+GardenerGolemMenu.CHOICE_Y+17)return -1;
        if(x>=leftPos+GardenerGolemMenu.CROP_X-1&&x<leftPos+GardenerGolemMenu.CROP_X+17)return 0;
        if(x>=leftPos+GardenerGolemMenu.TREE_X-1&&x<leftPos+GardenerGolemMenu.TREE_X+17)return 1;
        return -1;
    }
    @Override public boolean mouseClicked(double x,double y,int button){
        int c=choiceAt(x,y);if(c>=0){accept(c,button==1?ItemStack.EMPTY:menu.getCarried());return true;}
        return super.mouseClicked(x,y,button);
    }
    @Override protected void renderBg(GuiGraphics g,float dt,int mx,int my){
        StationUi.frame(g,leftPos,topPos,imageWidth,imageHeight);g.fill(leftPos+5,topPos+12,leftPos+181,topPos+122,0xff3d5236);
        var e=menu.golem();
        for(int c=0;c<2;c++){
            int x=leftPos+(c==0?GardenerGolemMenu.CROP_X:GardenerGolemMenu.TREE_X)-1,y=topPos+GardenerGolemMenu.CHOICE_Y-1;
            StationUi.ghostSlot(g,x+1,y+1);
            var pick=e==null?ItemStack.EMPTY:c==0?e.crop():e.sapling();
            if(!pick.isEmpty())g.renderItem(pick,x+1,y+1);
        }
        for(var slot:menu.slots)StationUi.slot(g,leftPos+slot.x,topPos+slot.y);
        if(e==null)return;
        int x=leftPos+11;
        StationUi.status(g,font,Component.literal(e.status()),x,topPos+50,164,2,StationUi.PANEL_TEXT);
        StationUi.learningLine(g,font,e,x,topPos+76,164);
        StationUi.line(g,font,Component.literal(e.harvests()+" harvests · "+e.plantings()+" planted"),x,topPos+88,164,StationUi.PANEL_TEXT);
        StationUi.line(g,font,Component.literal(e.waterings()+" watered · "+e.boosts()+" boosted · "+e.dirtMade()+" dirt"),x,topPos+100,164,StationUi.PANEL_TEXT);
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        super.renderLabels(g,mx,my);
        g.drawString(font,"Crop",GardenerGolemMenu.CROP_X+20,GardenerGolemMenu.CHOICE_Y+4,0xffeee2c5,false);
        g.drawString(font,"Sapling",GardenerGolemMenu.TREE_X+20,GardenerGolemMenu.CHOICE_Y+4,0xffeee2c5,false);
        g.drawString(font,Component.translatable("gui.mycraft.gardener.tools"),GardenerGolemMenu.HOE_X,GardenerGolemMenu.CHOICE_Y-10,0xffeee2c5,false);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float dt){
        super.render(g,mx,my,dt);renderTooltip(g,mx,my);
        StationUi.learningTooltip(g,font,menu.golem(),leftPos+11,topPos+76,164,mx,my);
        if(menu.golem()!=null&&mx>=leftPos+11&&mx<leftPos+175&&my>=topPos+49&&my<topPos+72)
            g.renderTooltip(font,Component.literal(menu.golem().status()),mx,my);
        if(menu.golem()!=null&&mx>=leftPos+11&&mx<leftPos+175&&my>=topPos+87&&my<topPos+111) {
            var e=menu.golem();
            g.renderComponentTooltip(font,java.util.List.of(
                    Component.literal(e.harvests()+" harvests · "+e.plantings()+" plantings"),
                    Component.literal(e.waterings()+" waterings · "+e.boosts()+" bone meal used"),
                    Component.literal(e.dirtMade()+" dirt made")),mx,my);
        }
        if(hoveredSlot!=null&&hoveredSlot.index>=GardenerGolemMenu.TOOLS_FIRST&&!hoveredSlot.hasItem())
            g.renderTooltip(font,Component.literal(hoveredSlot.index==GardenerGolemMenu.TOOLS_FIRST?"Hoe: one more of each crop harvest":"Shears: two leaf blocks with each tree harvest"),mx,my);
        int c=choiceAt(mx,my);
        if(c>=0&&menu.getCarried().isEmpty()&&menu.golem()!=null){
            var pick=c==0?menu.golem().crop():menu.golem().sapling();
            String kind=c==0?"Crop Pots":"Tree Pots";
            g.renderTooltip(font,Component.literal(pick.isEmpty()?kind+": first seed in the drawer that fits · click with one to choose":kind+": "+pick.getHoverName().getString()+" · right-click to clear"),mx,my);
        }
    }
}
