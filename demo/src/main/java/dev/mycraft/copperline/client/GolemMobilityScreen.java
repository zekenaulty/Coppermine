package dev.mycraft.copperline.client;

import dev.mycraft.copperline.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class GolemMobilityScreen extends AbstractContainerScreen<GolemMobilityMenu> {
    public GolemMobilityScreen(GolemMobilityMenu menu,Inventory inv,Component title){super(menu,inv,title);imageWidth=186;imageHeight=240;inventoryLabelY=146;}
    private void send(int button){minecraft.gameMode.handleInventoryButtonClick(menu.containerId,button);}
    public int guiLeft(){return leftPos;}
    public int guiTop(){return topPos;}
    public void acceptJei(net.minecraft.world.item.ItemStack item){
        net.neoforged.neoforge.network.PacketDistributor.sendToServer(new SelectGolemTargetPayload(menu.containerId,menu.pos,item.copyWithCount(1),java.util.Optional.empty()));
    }
    @Override public boolean mouseClicked(double x,double y,int button){
        if(x>=leftPos+142&&x<leftPos+161&&y>=topPos+33&&y<topPos+52){acceptJei(button==1?net.minecraft.world.item.ItemStack.EMPTY:menu.getCarried());return true;}
        return super.mouseClicked(x,y,button);
    }
    @Override protected void init(){
        super.init();
        addRenderableWidget(StationUi.button(Component.literal("Back"),b->send(0)).bounds(leftPos+135,topPos+7,40,14).build());
        addRenderableWidget(StationUi.button(Component.literal("On / off"),b->send(1)).bounds(leftPos+10,topPos+65,72,16).build());
        addRenderableWidget(StationUi.button(Component.literal("Next job"),b->send(2)).bounds(leftPos+92,topPos+65,82,16).build());
        addRenderableWidget(StationUi.button(Component.literal("Recall"),b->send(3)).bounds(leftPos+10,topPos+85,72,16).build());
        addRenderableWidget(StationUi.button(Component.literal("Clear ports"),b->send(4)).bounds(leftPos+92,topPos+85,82,16).build());
        addRenderableWidget(StationUi.button(Component.literal("Use held item"),b->send(5)).bounds(leftPos+10,topPos+105,101,16).build());
        addRenderableWidget(StationUi.button(Component.literal("Auto"),b->send(6)).bounds(leftPos+119,topPos+105,55,16).build());
    }
    @Override protected void renderBg(GuiGraphics g,float dt,int mx,int my){
        StationUi.frame(g,leftPos,topPos,imageWidth,imageHeight);StationUi.panel(g,leftPos+6,topPos+23,174,118);
        for(var slot:menu.slots)StationUi.slot(g,leftPos+slot.x,topPos+slot.y);
        g.drawString(font,"Battery",leftPos+12,topPos+25,StationUi.PANEL_TEXT,false);g.drawString(font,"Engine",leftPos+74,topPos+25,StationUi.PANEL_TEXT,false);
        var worker=menu.worker();if(worker==null)return;var drive=worker.mobility;
        StationUi.slot(g,leftPos+143,topPos+34);
        if(!drive.sample().isEmpty())g.renderItem(drive.sample(),leftPos+143,topPos+34);
        StationUi.line(g,font,Component.literal(drive.charge()+" DU · "+drive.mode()+" · "+drive.ports().size()+" ports"),leftPos+12,topPos+54,163,StationUi.SUCCESS);
        StationUi.status(g,font,Component.literal(drive.status()),leftPos+12,topPos+125,163,2,StationUi.PANEL_TEXT);
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){g.drawString(font,"Power and routes",9,8,StationUi.INK,false);g.drawString(font,playerInventoryTitle,12,146,StationUi.INK,false);}
    @Override public void render(GuiGraphics g,int mx,int my,float dt){
        super.render(g,mx,my,dt);renderTooltip(g,mx,my);
        if(menu.worker()!=null&&mx>=leftPos+10&&mx<leftPos+175&&my>=topPos+123&&my<topPos+144)
            g.renderComponentTooltip(font,menu.worker().mobility.report(),mx,my);
    }
}
