package dev.mycraft.copperline.client;

import dev.mycraft.copperline.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * A pot: the plant lock (a ghost slot: click it with a seed or sapling, or drag one from JEI; right-click clears it),
 * the seed, soil and bone meal slots, the output tray, and water and growth gauges.
 */
public final class GardenPotScreen extends AbstractContainerScreen<GardenPotMenu> {
    static final int WATER_X=8,WATER_Y=44,GAUGE_W=90;
    public GardenPotScreen(GardenPotMenu m,Inventory inv,Component title){super(m,inv,title);imageWidth=176;imageHeight=186;inventoryLabelY=93;}
    public void acceptJeiTarget(ItemStack s){PacketDistributor.sendToServer(new GardenGhostPayload(menu.pos(),0,s.isEmpty()?ItemStack.EMPTY:s.copyWithCount(1)));}
    boolean overLock(double x,double y){return x>=leftPos+GardenPotMenu.LOCK_X-1&&x<leftPos+GardenPotMenu.LOCK_X+17&&y>=topPos+GardenPotMenu.LOCK_Y-1&&y<topPos+GardenPotMenu.LOCK_Y+17;}
    @Override public boolean mouseClicked(double x,double y,int button){
        if(overLock(x,y)){acceptJeiTarget(button==1?ItemStack.EMPTY:menu.getCarried());return true;}
        return super.mouseClicked(x,y,button);
    }
    @Override protected void renderBg(GuiGraphics g,float dt,int mx,int my){
        g.fill(leftPos,topPos,leftPos+imageWidth,topPos+imageHeight,0xffc9b88f);
        g.fill(leftPos+4,topPos+15,leftPos+imageWidth-4,topPos+90,0xff3d5236);
        // The lock: a dark frame, so it reads as a setting rather than a slot.
        int lx=leftPos+GardenPotMenu.LOCK_X-1,ly=topPos+GardenPotMenu.LOCK_Y-1;
        g.fill(lx-1,ly-1,lx+19,ly+19,0xffe1c25a);g.fill(lx,ly,lx+18,ly+18,0xff2a2418);
        for(var slot:menu.slots){int x=leftPos+slot.x-1,y=topPos+slot.y-1;g.fill(x,y,x+18,y+18,0xff655e4d);g.fill(x+1,y+1,x+17,y+17,0xffa8997c);g.fill(x+1,y+1,x+17,y+2,0xff766d5b);g.fill(x+1,y+16,x+17,y+17,0xffe1d0ab);}
        var pot=menu.pot();if(pot==null)return;
        var lock=pot.lock();
        if(!lock.isEmpty()){g.renderItem(lock,lx+1,ly+1);g.fill(lx+1,ly+1,lx+17,ly+17,0x40000000);}
        int wx=leftPos+WATER_X,wy=topPos+WATER_Y;
        g.fill(wx,wy,wx+GAUGE_W,wy+5,0xff1d2a1a);g.fill(wx,wy,wx+GAUGE_W*menu.water()/GardenPotEntity.WATER_CAPACITY,wy+5,0xff4f7fd6);
        int gy=wy+16;
        g.fill(wx,gy,wx+GAUGE_W,gy+5,0xff1d2a1a);g.fill(wx,gy,wx+Math.round(GAUGE_W*menu.progress()),gy+5,0xff8fc95a);
        g.drawWordWrap(font,Component.literal(pot.status()),wx,gy+12,GAUGE_W+70,0xffeee2c5);
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        super.renderLabels(g,mx,my);
        g.drawString(font,"Water "+menu.water()+" mB",WATER_X,WATER_Y+6,0xffeee2c5,false);
        g.drawString(font,"Growth",WATER_X,WATER_Y+22,0xffeee2c5,false);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float dt){
        super.render(g,mx,my,dt);renderTooltip(g,mx,my);
        if(overLock(mx,my)&&menu.getCarried().isEmpty()){
            var lock=menu.pot()==null?ItemStack.EMPTY:menu.pot().lock();
            g.renderTooltip(font,Component.literal(lock.isEmpty()?"Plant lock: any plant · click with a seed to lock":"Locked to "+lock.getHoverName().getString()+" · right-click to clear"),mx,my);
        }
    }
}
