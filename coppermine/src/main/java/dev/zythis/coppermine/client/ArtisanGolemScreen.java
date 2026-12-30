package dev.zythis.coppermine.client;

import dev.zythis.coppermine.*;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

public final class ArtisanGolemScreen extends TransferDockScreen<ArtisanGolemMenu>{

    /** The golem's own practice on the artwork plate (#140). */
    @Override protected StationProgress progress(){return StationProgress.worker(menu.golem());}
    private Button mode, makeHere;
    public ArtisanGolemScreen(ArtisanGolemMenu m,Inventory inv,Component title){super(m,inv,title);imageWidth=186;imageHeight=220;inventoryLabelY=125;}
    private void send(int id){if(minecraft!=null&&minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);}
    @Override protected void init(){
        super.init();
        if(menu.mounted()){
            addRenderableWidget(StationUi.button(Component.literal("Golems"),b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,DockedWorkerMenu.BACK))
                .bounds(leftPos+119,topPos+1,60,14).build());
            addRenderableWidget(StationUi.button(Component.literal("Bucket"),b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,DockedWorkerMenu.BUCKET))
                .bounds(leftPos+63,topPos+122,58,14)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal("Hold one filled or empty bucket on the cursor."))).build());
        }
        initTransferDock();
        makeHere=addRenderableWidget(StationUi.button(Component.literal("Make here"),b->send(ArtisanGolemMenu.MAKE_HERE))
            .bounds(leftPos+63,topPos+122,58,14)
            .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(
                "Put spare inputs in Buffer → Supplies first. Fit an axe for logs. Make the missing part for this Craft 1. The line runs independently."))).build());
        makeHere.visible=menu.canMakeHere();
        addRenderableWidget(StationUi.button(Component.literal("Order"),b->send(WorkerProductionMenu.OPEN)).bounds(leftPos+124,topPos+122,52,14).build());
        String[] names={"Clear","<",">"};
        for(int i=0;i<3;i++){final int b=i;addRenderableWidget(StationUi.button(Component.literal(names[i]),w->send(b)).bounds(leftPos+(i==0?38:72+28*(i-1)),topPos+26,i==0?32:26,16).build());}
        mode=addRenderableWidget(StationUi.button(Component.empty(),w->send(ArtisanGolemMenu.MODE)).bounds(leftPos+11,topPos+104,89,14).build());
        addRenderableWidget(StationUi.button(Component.translatable("gui.coppermine.artisan.buffer"),w->send(ArtisanGolemMenu.BUFFER)).bounds(leftPos+103,topPos+104,72,14).build());
    }
    @Override protected void containerTick(){
        super.containerTick();
        makeHere.visible=menu.canMakeHere();
    }
    public void acceptJeiTarget(ItemStack s){PacketDistributor.sendToServer(new SelectGolemTargetPayload(menu.containerId,menu.pos(),s.isEmpty()?ItemStack.EMPTY:s.copyWithCount(1),Optional.empty()));}
    @Override public boolean mouseClicked(double x,double y,int button){
        if(x>=leftPos+16&&x<leftPos+34&&y>=topPos+25&&y<topPos+43){acceptJeiTarget(menu.getCarried());return true;}
        return super.mouseClicked(x,y,button);
    }
    @Override protected void renderBg(GuiGraphics g,float dt,int mx,int my){
        stationFrame(g, StationArt.ARTISAN);StationUi.panel(g,leftPos+5,topPos+17,176,105);
        renderTransferDock(g);
        StationUi.well(g,leftPos+15,topPos+24,20,20);
        var e=menu.golem();
        if(e!=null){
            mode.setMessage(Component.literal("Mode: "+e.mode().label()));
            g.renderItem(e.target(),leftPos+17,topPos+26);
            StationUi.status(g,font,Component.literal(e.status()),leftPos+11,topPos+50,164,2,StationUi.PANEL_TEXT);
            StationUi.learningLine(g,font,e,leftPos+11,topPos+74,164);
            StationUi.progress(g,leftPos+11,topPos+85,163,4,e.progress()/1000.0,StationUi.SUCCESS);
            var fluid=e.tank.getFluid();
            StationUi.line(g,font,Component.literal("Basin "+(fluid.isEmpty()?"empty":fluid.getAmount()+" mB "+fluid.getHoverName().getString())+" / "+ArtisanGolemEntity.TANK),leftPos+11,topPos+92,164,StationUi.PANEL_TEXT);
        }
        g.drawString(font,e!=null&&e.toolSlotLocked()?"In use":"Tool",leftPos+148,topPos+16,0xffeee2c5,false);
        for(var slot:menu.slots)if(slot.index!=menu.transferDock().slotIndex())StationUi.slot(g,leftPos+slot.x,topPos+slot.y);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float dt){
        super.render(g,mx,my,dt);renderTooltip(g,mx,my);
        var e=menu.golem();
        StationUi.learningTooltip(g,font,e,leftPos+11,topPos+74,164,mx,my);
        if(e!=null&&mx>=leftPos+11&&mx<leftPos+175&&my>=topPos+49&&my<topPos+72)
            g.renderComponentTooltip(font,menu.workReport(),mx,my);
        if(e!=null&&e.toolSlotLocked()&&mx>=leftPos+151&&mx<leftPos+169&&my>=topPos+25&&my<topPos+44)
            g.renderTooltip(font,StationUi.text("tool_in_use","Tool in use until this batch is delivered."),mx,my);
    }
}
