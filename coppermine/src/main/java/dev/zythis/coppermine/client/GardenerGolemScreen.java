package dev.zythis.coppermine.client;

import dev.zythis.coppermine.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class GardenerGolemScreen extends StationScreen<GardenerGolemMenu> {

    /** The golem's own practice on the artwork plate (#140). */
    @Override protected StationProgress progress(){return StationProgress.worker(menu.golem());}
    public GardenerGolemScreen(GardenerGolemMenu m,Inventory inv,Component title){super(m,inv,title);imageWidth=186;imageHeight=220;inventoryLabelY=125;}
    @Override protected void init(){super.init();
        addRenderableWidget(StationUi.button(Component.literal("Order"),b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,WorkerProductionMenu.OPEN))
                .bounds(leftPos+11,topPos+112,68,13).build());
        if(menu.mounted()){
            addRenderableWidget(StationUi.button(Component.literal("Golems"),b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,DockedWorkerMenu.BACK))
                .bounds(leftPos+119,topPos+1,60,14).build());
            addRenderableWidget(StationUi.button(Component.literal("Pots"),b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,DockedWorkerMenu.POTS))
                .bounds(leftPos+84,topPos+112,90,14).build());
        }
        else addRenderableWidget(StationUi.button(Component.literal("Power / routes"),b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,GolemMobilityMenu.OPEN)).bounds(leftPos+84,topPos+112,90,13).build());}
    @Override protected void renderBg(GuiGraphics g,float dt,int mx,int my){
        stationFrame(g, StationArt.GARDENER);g.fill(leftPos+5,topPos+16,leftPos+181,topPos+122,0xe03d5236);
        var e=menu.golem();
        StationUi.status(g,font,Component.translatable("gui.coppermine.gardener.pot_choices"),
                leftPos+11,topPos+21,109,3,StationUi.PANEL_TEXT);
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
        g.drawString(font,Component.translatable("gui.coppermine.gardener.tools"),GardenerGolemMenu.HOE_X,GardenerGolemMenu.TOOLS_Y-10,0xffeee2c5,false);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float dt){
        super.render(g,mx,my,dt);renderTooltip(g,mx,my);
        StationUi.learningTooltip(g,font,menu.golem(),leftPos+11,topPos+76,164,mx,my);
        if(menu.golem()!=null&&mx>=leftPos+11&&mx<leftPos+175&&my>=topPos+49&&my<topPos+72)
            g.renderComponentTooltip(font,menu.golem().workReport(),mx,my);
        if(menu.golem()!=null&&mx>=leftPos+11&&mx<leftPos+175&&my>=topPos+87&&my<topPos+111) {
            var e=menu.golem();
            g.renderComponentTooltip(font,java.util.List.of(
                    Component.literal(e.harvests()+" harvests · "+e.plantings()+" plantings"),
                    Component.literal(e.waterings()+" waterings · "+e.boosts()+" bone meal used"),
                    Component.literal(e.dirtMade()+" dirt made")),mx,my);
        }
        if(hoveredSlot!=null&&hoveredSlot.index>=GardenerGolemMenu.TOOLS_FIRST&&!hoveredSlot.hasItem())
            g.renderTooltip(font,Component.literal(hoveredSlot.index==GardenerGolemMenu.TOOLS_FIRST?"Hoe: one more of each crop harvest":"Shears: two leaf blocks with each tree harvest"),mx,my);
    }
}
