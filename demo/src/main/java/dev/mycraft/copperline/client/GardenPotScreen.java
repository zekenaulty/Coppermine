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
    static final int WATER_X=8,WATER_Y=57,GAUGE_W=90;
    public GardenPotScreen(GardenPotMenu m,Inventory inv,Component title){super(m,inv,title);imageWidth=176;imageHeight=206;inventoryLabelY=113;}
    @Override protected void init(){super.init();
        if(menu.mounted()){
            addRenderableWidget(StationUi.button(Component.literal("Pots"),b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,DockedWorkerMenu.BACK))
                .bounds(leftPos+126,topPos+1,44,14).build());
            addRenderableWidget(StationUi.button(Component.literal("Water"),b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,DockedWorkerMenu.BUCKET))
                .bounds(leftPos+113,topPos+109,56,14)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal("Hold one filled or empty bucket on the cursor."))).build());
        }
    }
    public void acceptJeiTarget(ItemStack s){PacketDistributor.sendToServer(new GardenGhostPayload(menu.containerId,menu.pos(),0,s.isEmpty()?ItemStack.EMPTY:s.copyWithCount(1)));}
    boolean overLock(double x,double y){return x>=leftPos+GardenPotMenu.LOCK_X-1&&x<leftPos+GardenPotMenu.LOCK_X+17&&y>=topPos+GardenPotMenu.LOCK_Y-1&&y<topPos+GardenPotMenu.LOCK_Y+17;}
    @Override public boolean mouseClicked(double x,double y,int button){
        if (overLock(x,y)) {
            if (button==1) acceptJeiTarget(ItemStack.EMPTY);
            else if (button==0 && !menu.getCarried().isEmpty()) acceptJeiTarget(menu.getCarried());
            return true;
        }
        return super.mouseClicked(x,y,button);
    }
    @Override protected void renderBg(GuiGraphics g,float dt,int mx,int my){
        StationUi.frame(g,leftPos,topPos,imageWidth,imageHeight);
        g.fill(leftPos+4,topPos+15,leftPos+imageWidth-4,topPos+109,0xff3d5236);
        int lx=leftPos+GardenPotMenu.LOCK_X-1,ly=topPos+GardenPotMenu.LOCK_Y-1;
        StationUi.ghostSlot(g,lx+1,ly+1);
        for(var slot:menu.slots)StationUi.slot(g,leftPos+slot.x,topPos+slot.y);
        var pot=menu.pot();if(pot==null)return;
        var lock=pot.lock();
        if(!lock.isEmpty()){g.renderItem(lock,lx+1,ly+1);g.fill(lx+1,ly+1,lx+17,ly+17,0x40000000);}
        int wx=leftPos+WATER_X,wy=topPos+WATER_Y;
        StationUi.progress(g,wx,wy,GAUGE_W,5,(double)menu.water()/GardenPotEntity.WATER_CAPACITY,0xff6d9bd3);
        int gy=wy+16;
        StationUi.progress(g,wx,gy,GAUGE_W,5,menu.progress(),StationUi.SUCCESS);
        var feedback=menu.plantFeedback();
        var status=switch(feedback){
            case WRONG_PLANT->Component.translatable("gui.mycraft.pot.wrong_plant");
            case TRAY_FULL->Component.translatable("gui.mycraft.pot.tray_full");
            default->Component.literal(pot.status());
        };
        StationUi.status(g,font,status,wx,topPos+84,imageWidth-16,2,
                feedback==GardenPotMenu.PlantFeedback.NONE?StationUi.PANEL_TEXT:0xffffc078);
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        super.renderLabels(g,mx,my);
        slotLabel(g,"grow",GardenPotMenu.LOCK_X);
        slotLabel(g,"seed",GardenPotMenu.SEED_X);
        slotLabel(g,"soil",GardenPotMenu.SOIL_X);
        slotLabel(g,"feed",GardenPotMenu.FEED_X);
        slotLabel(g,"tray",GardenPotMenu.OUT_X);
        g.drawString(font,Component.translatable("gui.mycraft.pot.water",menu.water()),WATER_X,WATER_Y-10,StationUi.PANEL_TEXT,false);
        g.drawString(font,Component.translatable("gui.mycraft.pot.growth"),WATER_X,WATER_Y+6,StationUi.PANEL_TEXT,false);
    }
    private void slotLabel(GuiGraphics g,String key,int x){
        g.drawString(font,Component.translatable("gui.mycraft.pot."+key),x,GardenPotMenu.ROW_Y-10,StationUi.PANEL_TEXT,false);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float dt){
        super.render(g,mx,my,dt);renderTooltip(g,mx,my);
        if(overLock(mx,my)&&menu.getCarried().isEmpty()){
            var lock=menu.pot()==null?ItemStack.EMPTY:menu.pot().lock();
            g.renderComponentTooltip(font,java.util.List.of(
                    lock.isEmpty()?Component.translatable("gui.mycraft.pot.no_request"):Component.translatable("gui.mycraft.pot.request",lock.getHoverName()),
                    Component.translatable("gui.mycraft.pot.choose"),
                    Component.translatable("gui.mycraft.pot.replace"),
                    Component.translatable("gui.mycraft.pot.clear")),mx,my);
        }
    }
}
