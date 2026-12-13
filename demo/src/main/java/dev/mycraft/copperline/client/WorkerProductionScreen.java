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
    private ProductionPolicy selectedPolicy;
    private EditBox quantity;
    private Button policy,apply;
    public WorkerProductionScreen(WorkerProductionMenu menu,Inventory inv,Component title){
        super(menu,inv,title);imageWidth=208;imageHeight=166;selectedPolicy=menu.initialSettings.policy();
    }
    @Override protected void init(){
        String prior=quantity==null?Integer.toString(menu.initialSettings.quantity()):quantity.getValue();
        super.init();
        policy=addRenderableWidget(StationUi.button(Component.empty(),b->{selectedPolicy=switch(selectedPolicy){case CRAFT_COUNT->ProductionPolicy.KEEP_STOCK;case KEEP_STOCK->ProductionPolicy.UNTIL_DEPLETED;case UNTIL_DEPLETED->menu.selectsTarget?ProductionPolicy.CONTINUOUS:ProductionPolicy.CRAFT_COUNT;case CONTINUOUS->ProductionPolicy.CRAFT_COUNT;};refresh();})
            .bounds(leftPos+10,topPos+43,188,18).build());
        quantity=addRenderableWidget(new EditBox(font,leftPos+116,topPos+66,80,14,Component.literal("Target item count")));
        quantity.setMaxLength(10);quantity.setFilter(s->s.matches("[0-9]*"));quantity.setValue(prior);
        addRenderableWidget(StationUi.button(Component.literal("Back"),b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,0))
            .bounds(leftPos+10,topPos+115,70,18).build());
        apply=addRenderableWidget(StationUi.button(Component.literal("Apply"),b->{
            int count=selectedPolicy.counted()?number():Math.max(1,number());
            if(count>0)PacketDistributor.sendToServer(new SetWorkerProductionPayload(menu.containerId,selectedPolicy,count));
        }).bounds(leftPos+126,topPos+115,72,18).build());
        quantity.setResponder(s->refresh());refresh();
        if(menu.companionId<0)addRenderableWidget(StationUi.button(Component.literal("Power and routes"),b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,dev.mycraft.copperline.GolemMobilityMenu.OPEN)).bounds(leftPos+10,topPos+140,188,18).build());
        else {
            addRenderableWidget(StationUi.button(Component.literal("Prev recipe"),b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,1)).bounds(leftPos+10,topPos+140,66,18).build());
            addRenderableWidget(StationUi.button(Component.literal("Next recipe"),b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,2)).bounds(leftPos+78,topPos+140,66,18).build());
            addRenderableWidget(StationUi.button(Component.literal("Clear"),b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,3)).bounds(leftPos+146,topPos+140,52,18).build());
        }
    }
    private int number(){try{return Integer.parseInt(quantity.getValue());}catch(NumberFormatException e){return 0;}}
    private void refresh(){
        policy.setMessage(Component.literal(selectedPolicy.label()));
        quantity.setEditable(selectedPolicy.counted());quantity.visible=selectedPolicy.counted();apply.active=!selectedPolicy.counted()||number()>0;
    }
    @Override protected void renderBg(GuiGraphics g,float dt,int mx,int my){
        StationUi.frame(g,leftPos,topPos,imageWidth,imageHeight);
        StationUi.panel(g,leftPos+6,topPos+20,196,88);
        if(menu.selectsTarget)StationUi.slot(g,leftPos+12,topPos+24,true);
        if(!menu.target.isEmpty())g.renderItem(menu.target,leftPos+12,topPos+24);
        StationUi.line(g,font,menu.target.isEmpty()?Component.literal("Choose a target on the worker"):menu.target.getHoverName(),
            leftPos+34,topPos+28,158,StationUi.PANEL_TEXT);
        if(selectedPolicy.counted())g.drawString(font,"Item count",leftPos+12,topPos+69,StationUi.PANEL_TEXT,false);
        g.drawString(font,"Workshop drawer",leftPos+12,topPos+86,StationUi.PANEL_TEXT,false);
        g.drawString(font,Long.toString(menu.units(false)),leftPos+116,topPos+86,StationUi.PANEL_TEXT,false);
        g.drawString(font,"Work in flight",leftPos+12,topPos+99,StationUi.SUCCESS,false);
        g.drawString(font,Long.toString(menu.units(true)),leftPos+116,topPos+99,StationUi.SUCCESS,false);
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){g.drawString(font,title,9,7,StationUi.INK,false);}
    public void acceptJeiTarget(net.minecraft.world.item.ItemStack sample){
        if(menu.selectsTarget)PacketDistributor.sendToServer(new dev.mycraft.copperline.SelectGolemTargetPayload(menu.pos,sample.copyWithCount(1),java.util.Optional.empty()));
    }
    @Override public boolean mouseClicked(double x,double y,int button){
        if(menu.selectsTarget&&isHovering(11,23,18,18,x,y)){
            var sample=button==1?net.minecraft.world.item.ItemStack.EMPTY:menu.getCarried().isEmpty()?minecraft.player.getInventory().getSelected():menu.getCarried();
            acceptJeiTarget(sample);return true;
        }
        return super.mouseClicked(x,y,button);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float dt){
        super.render(g,mx,my,dt);renderTooltip(g,mx,my);
        if(isHovering(6,20,196,22,mx,my))g.renderTooltip(font,Component.literal(menu.status(minecraft.player)+" · "+menu.remaining()+" items left. "+(menu.selectsTarget?"Drop a JEI item here, or click with a hotbar sample.":"")),mx,my);
    }
    @Override public boolean keyPressed(int key,int scan,int mods){
        if(quantity.visible&&quantity.isFocused()&&key!=256){
            if(key==257||key==335){if(apply.active)apply.onPress();return true;}
            return quantity.keyPressed(key,scan,mods)||super.keyPressed(key,scan,mods);
        }
        return super.keyPressed(key,scan,mods);
    }
}
