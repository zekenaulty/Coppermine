package dev.mycraft.copperline.client;

import dev.mycraft.copperline.ProductionPolicy;
import dev.mycraft.copperline.SetWorkerProductionPayload;
import dev.mycraft.copperline.WorkerProductionMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

/** The recipe screen owns target selection. This screen changes only the worker's personal production policy. */
public final class WorkerProductionScreen extends AbstractContainerScreen<WorkerProductionMenu>{
    private boolean keep;
    private EditBox quantity;
    private Button policy,apply;
    public WorkerProductionScreen(WorkerProductionMenu menu,Inventory inv,Component title){
        super(menu,inv,title);imageWidth=208;imageHeight=166;keep=menu.initialSettings.policy()==ProductionPolicy.KEEP_STOCK;
    }
    @Override protected void init(){
        String prior=quantity==null?Integer.toString(menu.initialSettings.quantity()):quantity.getValue();
        super.init();
        policy=addRenderableWidget(StationUi.button(Component.empty(),b->{keep=!keep;refresh();})
            .bounds(leftPos+10,topPos+45,101,18).build());
        quantity=addRenderableWidget(new EditBox(font,leftPos+116,topPos+47,80,14,Component.literal("Target item count")));
        quantity.setMaxLength(10);quantity.setFilter(s->s.matches("[0-9]*"));quantity.setValue(prior);
        addRenderableWidget(StationUi.button(Component.literal("Back"),b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,0))
            .bounds(leftPos+10,topPos+115,70,18).build());
        apply=addRenderableWidget(StationUi.button(Component.literal("Apply"),b->{
            int count=keep?number():Math.max(1,number());
            if(count>0)PacketDistributor.sendToServer(new SetWorkerProductionPayload(menu.containerId,keep,count));
        }).bounds(leftPos+126,topPos+115,72,18).build());
        quantity.setResponder(s->refresh());refresh();
        if(!menu.onBelt)addRenderableWidget(StationUi.button(Component.literal("Power and routes"),b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,dev.mycraft.copperline.GolemMobilityMenu.OPEN)).bounds(leftPos+10,topPos+140,188,18).build());
    }
    private int number(){try{return Integer.parseInt(quantity.getValue());}catch(NumberFormatException e){return 0;}}
    private void refresh(){
        policy.setMessage(Component.literal(keep?"Keep in stock":"Continuous"));
        quantity.setEditable(keep);quantity.visible=keep;apply.active=!keep||number()>0;
    }
    @Override protected void renderBg(GuiGraphics g,float dt,int mx,int my){
        StationUi.frame(g,leftPos,topPos,imageWidth,imageHeight);
        StationUi.panel(g,leftPos+6,topPos+20,196,88);
        if(!menu.target.isEmpty())g.renderItem(menu.target,leftPos+12,topPos+24);
        StationUi.line(g,font,menu.target.isEmpty()?Component.literal("Choose a target on the worker"):menu.target.getHoverName(),
            leftPos+34,topPos+28,158,StationUi.PANEL_TEXT);
        g.drawString(font,"Workshop drawer",leftPos+12,topPos+73,StationUi.PANEL_TEXT,false);
        g.drawString(font,Long.toString(menu.units(false)),leftPos+116,topPos+73,StationUi.PANEL_TEXT,false);
        g.drawString(font,"Work in flight",leftPos+12,topPos+88,StationUi.SUCCESS,false);
        g.drawString(font,Long.toString(menu.units(true)),leftPos+116,topPos+88,StationUi.SUCCESS,false);
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){g.drawString(font,title,9,7,StationUi.INK,false);}
    @Override public void render(GuiGraphics g,int mx,int my,float dt){super.render(g,mx,my,dt);renderTooltip(g,mx,my);}
    @Override public boolean keyPressed(int key,int scan,int mods){
        if(quantity.visible&&quantity.isFocused()&&key!=256){
            if(key==257||key==335){if(apply.active)apply.onPress();return true;}
            return quantity.keyPressed(key,scan,mods)||super.keyPressed(key,scan,mods);
        }
        return super.keyPressed(key,scan,mods);
    }
}
