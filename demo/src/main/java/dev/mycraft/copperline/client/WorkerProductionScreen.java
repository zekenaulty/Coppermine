package dev.mycraft.copperline.client;

import dev.mycraft.copperline.GolemMobilityMenu;
import dev.mycraft.copperline.ProductionPolicy;
import dev.mycraft.copperline.SelectGolemTargetPayload;
import dev.mycraft.copperline.SetWorkerProductionPayload;
import dev.mycraft.copperline.WorkerProductionMenu;
import java.util.ArrayList;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** Docked manufacturers choose a product on the recipe screen. A companion or Gardener uses this ghost slot. */
public final class WorkerProductionScreen extends StationScreen<WorkerProductionMenu>{
    private ProductionPolicy selected;
    private EditBox quantity;
    private Button policy,apply;
    public WorkerProductionScreen(WorkerProductionMenu menu,Inventory inv,Component title){
        super(menu,inv,title);imageWidth=208;imageHeight=menu.onBelt?171:194;selected=menu.initialSettings.policy();
    }
    private void click(int action){minecraft.gameMode.handleInventoryButtonClick(menu.containerId,action);}
    @Override protected void init(){
        String prior=quantity==null?Integer.toString(menu.initialSettings.quantity()):quantity.getValue();
        super.init();
        policy=addRenderableWidget(StationUi.button(Component.empty(),b->{selected=selected.next();refresh();})
            .bounds(leftPos+10,topPos+44,188,18).build());
        quantity=addRenderableWidget(new EditBox(font,leftPos+116,topPos+66,80,14,Component.literal("Requested quantity")));
        quantity.setMaxLength(10);quantity.setFilter(s->s.matches("[0-9]*"));quantity.setValue(prior);
        addRenderableWidget(StationUi.button(Component.literal("Back"),b->click(WorkerProductionMenu.BACK))
            .bounds(leftPos+10,topPos+145,70,18).build());
        apply=addRenderableWidget(StationUi.button(Component.literal("Apply"),b->{
            int count=selected.counted()?number():Math.max(1,number());
            if(count>0)PacketDistributor.sendToServer(new SetWorkerProductionPayload(menu.containerId,selected,count));
        }).bounds(leftPos+126,topPos+145,72,18).primary().build());
        quantity.setResponder(s->refresh());refresh();
        if(menu.companion()){
            var auto=addRenderableWidget(StationUi.button(Component.literal("Auto"),b->click(WorkerProductionMenu.AUTO))
                    .bounds(leftPos+82,topPos+145,42,18).build());
            auto.active=menu.recipe.pinned()!=null;
            auto.setTooltip(Tooltip.create(Component.literal("Unpin the recipe and choose automatically from available supplies.")));
            addRenderableWidget(StationUi.button(Component.literal("Prev recipe"),b->click(WorkerProductionMenu.PREVIOUS))
                    .bounds(leftPos+10,topPos+168,66,18).build()).active=menu.recipe.total()>1;
            addRenderableWidget(StationUi.button(Component.literal("Next recipe"),b->click(WorkerProductionMenu.NEXT))
                    .bounds(leftPos+78,topPos+168,66,18).build()).active=menu.recipe.total()>1;
            addRenderableWidget(StationUi.button(Component.literal("Clear"),b->click(WorkerProductionMenu.CLEAR))
                    .bounds(leftPos+146,topPos+168,52,18).build()).active=!menu.target.isEmpty();
        }else if(!menu.onBelt){
            addRenderableWidget(StationUi.button(Component.literal("Power and routes"),b->click(GolemMobilityMenu.OPEN))
                    .bounds(leftPos+10,topPos+168,188,18).build());
        }
    }
    private int number(){try{return Integer.parseInt(quantity.getValue());}catch(NumberFormatException e){return 0;}}
    private boolean allHarvests(){return menu.selectsTarget&&!menu.companion()&&menu.target.isEmpty();}
    private void refresh(){
        policy.setMessage(Component.literal(selected.label()+"  ›"));
        String help=switch(selected){
            case CRAFT_COUNT -> allHarvests()?"Count whole harvests and tray collections.":"Make this many new items, finishing whole recipes.";
            case KEEP_STOCK -> "Replace items as you use them. Choose a target first.";
            case UNTIL_DEPLETED -> "Clear the order when the ingredients run out.";
            case CONTINUOUS -> "Keep the recipe and resume when supplies arrive.";
        };
        policy.setTooltip(Tooltip.create(Component.literal(help+" Click to change mode.")));
        quantity.setEditable(selected.counted());quantity.visible=selected.counted();
        apply.active=(!selected.counted()||number()>0)&&!(allHarvests()&&selected==ProductionPolicy.KEEP_STOCK);
    }
    private String recipeLabel(){
        var recipe=menu.recipe;
        if(recipe.pinned()==null)return switch(recipe.total()){
            case 0 -> "No matching recipe";
            case 1 -> "Auto · 1 recipe";
            default -> "Auto · "+recipe.total()+" recipes";
        };
        String prefix=recipe.index()<0?"Missing":(recipe.index()+1)+"/"+recipe.total();
        return prefix+" · "+recipe.pinned().getPath().replace('_',' ');
    }
    @Override protected void renderBg(GuiGraphics g,float dt,int mx,int my){
        stationFrame(g,selected.counted()?StationArt.ORDERS:StationArt.WATCH);
        StationUi.panel(g,leftPos+6,topPos+20,196,120);
        if(menu.selectsTarget)StationUi.ghostSlot(g,leftPos+12,topPos+24);
        if(!menu.target.isEmpty())g.renderItem(menu.target,leftPos+12,topPos+24);
        String hint=!menu.selectsTarget?"Choose a target on the worker":allHarvests()&&selected!=ProductionPolicy.KEEP_STOCK
                ?"Any harvest · drop to filter":"Drop a JEI item here";
        boolean showRecipe=menu.companion()&&!menu.target.isEmpty();
        StationUi.line(g,font,menu.target.isEmpty()?Component.literal(hint):menu.target.getHoverName(),
            leftPos+34,topPos+(showRecipe?23:28),160,StationUi.PANEL_TEXT);
        if(showRecipe)StationUi.line(g,font,Component.literal(recipeLabel()),leftPos+34,topPos+33,160,
                menu.recipe.total()==0||menu.recipe.pinned()!=null&&menu.recipe.index()<0?StationUi.WARNING:StationUi.SUCCESS);
        String label=switch(selected){
            case CRAFT_COUNT -> allHarvests()?"Harvests":"Items to make";
            case KEEP_STOCK -> "Items to keep";
            case UNTIL_DEPLETED -> "Clear once supplies run out";
            case CONTINUOUS -> "Resume when supplied";
        };
        g.drawString(font,label,leftPos+12,topPos+69,StationUi.PANEL_TEXT,false);
        total(g,menu.companion()?"Cargo + drawer":"Workshop drawer",menu.units(false),85);
        total(g,"Work in flight",menu.units(true),98);
        if(menu.initialSettings.policy()==ProductionPolicy.CRAFT_COUNT)
            total(g,allHarvests()?"Harvests left":"Items left",menu.remaining(),111);
        StationUi.line(g,font,Component.literal(menu.status(minecraft.player)),leftPos+12,topPos+125,184,StationUi.WARNING);
    }
    private void total(GuiGraphics g,String label,long count,int y){
        g.drawString(font,label,leftPos+12,topPos+y,StationUi.PANEL_TEXT,false);
        var value=Long.toString(count);
        g.drawString(font,value,leftPos+196-font.width(value),topPos+y,StationUi.SUCCESS,false);
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){g.drawString(font,title,9,7,StationUi.INK,false);}
    public void acceptJeiTarget(ItemStack sample){
        if(menu.selectsTarget)PacketDistributor.sendToServer(new SelectGolemTargetPayload(menu.containerId,menu.pos,sample.copyWithCount(1),Optional.empty()));
    }
    @Override public boolean mouseClicked(double x,double y,int button){
        if(menu.selectsTarget&&isHovering(11,23,18,18,x,y)){
            if(button==1)click(WorkerProductionMenu.CLEAR);
            else if(button==0){
                var sample=menu.getCarried().isEmpty()?minecraft.player.getInventory().getSelected():menu.getCarried();
                if(!sample.isEmpty())acceptJeiTarget(sample);
            }
            return true;
        }
        return super.mouseClicked(x,y,button);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float dt){
        super.render(g,mx,my,dt);renderTooltip(g,mx,my);
        if(isHovering(6,20,196,22,mx,my)||isHovering(6,123,196,16,mx,my)){
            var lines=new ArrayList<Component>();
            if(!menu.target.isEmpty())lines.add(menu.target.getHoverName());
            if(menu.companion()&&!menu.target.isEmpty()){
                lines.add(Component.literal(menu.recipe.pinned()==null?recipeLabel():"Pinned · "+menu.recipe.pinned()));
                if(menu.recipe.total()>1)lines.add(Component.literal("Prev and Next pin a recipe. Auto releases it."));
            }
            lines.add(Component.literal(menu.status(minecraft.player)));
            if(menu.selectsTarget){
                lines.add(Component.literal("Drop a JEI item or click with a hotbar sample."));
                lines.add(Component.literal("Right-click to clear."));
            }
            g.renderComponentTooltip(font,lines,mx,my);
        }
    }
    @Override public boolean keyPressed(int key,int scan,int mods){
        if(quantity.visible&&quantity.isFocused()&&key!=256){
            if(key==257||key==335){if(apply.active)apply.onPress();return true;}
            return quantity.keyPressed(key,scan,mods)||super.keyPressed(key,scan,mods);
        }
        return super.keyPressed(key,scan,mods);
    }
}
