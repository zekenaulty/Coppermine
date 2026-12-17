package dev.mycraft.copperline.client;

import dev.mycraft.copperline.*;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

public final class ProcessGolemScreen extends StationScreen<ProcessGolemMenu>{

    /** The golem's own practice on the artwork plate (#140). */
    @Override protected StationProgress progress(){return StationProgress.worker(menu.golem());}
    public ProcessGolemScreen(ProcessGolemMenu m,Inventory inv,Component title){super(m,inv,title);imageWidth=186;imageHeight=220;inventoryLabelY=125;}
    protected void init(){super.init();
        if(menu.mounted()){
            addRenderableWidget(StationUi.button(Component.literal("Golems"),b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,DockedWorkerMenu.BACK))
                .bounds(leftPos+119,topPos+1,60,14).build());
            addRenderableWidget(StationUi.button(Component.literal("Bucket"),b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,DockedWorkerMenu.BUCKET))
                .bounds(leftPos+63,topPos+122,58,14)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal("Hold one filled or empty bucket on the cursor."))).build());
        }
        for(int i=0;i<3;i++){final int b=i;addRenderableWidget(StationUi.button(Component.literal(new String[]{"Clear","<",">"}[i]),w->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,b)).bounds(leftPos+64+36*i,topPos+26,34,16).build());}
        addRenderableWidget(StationUi.button(Component.literal("Stock"),b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,WorkerProductionMenu.OPEN)).bounds(leftPos+124,topPos+122,52,14).build());}
    public void acceptJeiTarget(ItemStack s){PacketDistributor.sendToServer(new SelectGolemTargetPayload(menu.containerId,menu.pos(),s.isEmpty()?ItemStack.EMPTY:s.copyWithCount(1),Optional.empty()));}
    @Override public boolean mouseClicked(double x,double y,int button){if(x>=leftPos+16&&x<leftPos+34&&y>=topPos+25&&y<topPos+43){acceptJeiTarget(menu.getCarried());return true;}return super.mouseClicked(x,y,button);}
    protected void renderBg(GuiGraphics g,float dt,int mx,int my){
        stationFrame(g, menu.golem() != null && menu.golem().mixer() ? StationArt.MIXER : StationArt.PRESS);
        g.fill(leftPos+5,topPos+17,leftPos+181,topPos+122,0xe0334c49);g.fill(leftPos+15,topPos+24,leftPos+35,topPos+44,0xff8b806b);
        var e=menu.golem();if(e!=null){g.renderItem(e.target(),leftPos+17,topPos+26);StationUi.status(g,font,Component.literal(e.status()),leftPos+11,topPos+50,164,2,StationUi.PANEL_TEXT);
            StationUi.learningLine(g,font,e,leftPos+11,topPos+78,164);
            StationUi.progress(g,leftPos+11,topPos+91,163,5,e.progress()/1000.0,StationUi.SUCCESS);
            g.drawString(font,"Basin fluid "+e.tank.getFluidAmount()+" / 2000 mB",leftPos+11,topPos+102,0xffeee2c5,false);
        }
        for(var slot:menu.slots)StationUi.slot(g,leftPos+slot.x,topPos+slot.y);
    }
    public void render(GuiGraphics g,int mx,int my,float dt){
        super.render(g,mx,my,dt);renderTooltip(g,mx,my);
        StationUi.learningTooltip(g,font,menu.golem(),leftPos+11,topPos+78,164,mx,my);
        if(menu.golem()!=null&&mx>=leftPos+11&&mx<leftPos+175&&my>=topPos+49&&my<topPos+72)
            g.renderComponentTooltip(font,menu.golem().workReport(),mx,my);
    }
}
