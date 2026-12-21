package dev.zythis.coppermine.client;

import dev.zythis.coppermine.QuarryOrderMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid="coppermine",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class QuarryOrderScreen extends TransferDockScreen<QuarryOrderMenu>{
    private static final int W=218,H=231;
    private static final String[] NAMES={"Sand","Gravel","Full line"};
    private static final String[] NOTES={"One millstone","Two millstones","Two mills, then rolls"};
    private boolean showing;
    private OverflowPanel overflow;
    private Button overflowButton,clearLog;
    private int confirmTicks;
    private final Button[] buttons=new Button[3];
    public QuarryOrderScreen(QuarryOrderMenu menu,Inventory inv,Component title){super(menu,inv,title);imageWidth=W;imageHeight=H;inventoryLabelY=137;}
    @SubscribeEvent public static void screens(RegisterMenuScreensEvent e){e.register(QuarryOrderMenu.TYPE,QuarryOrderScreen::new);}
    @Override protected void init(){
        super.init();
        leftPos=Math.min(leftPos,width-W-TransferDockUi.WIDTH-6);
        initTransferDock();
        for(int i=0;i<3;i++){int id=i+1;buttons[i]=addRenderableWidget(StationUi.button(Component.literal(NAMES[i]),b->{
            if(minecraft!=null&&minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);
        }).bounds(leftPos+9,topPos+27+23*i,59,18).build());}
        overflowButton=addRenderableWidget(StationUi.button(Component.empty(),b->{showing=!showing;sync();})
                .bounds(leftPos+140,topPos+5,72,14).build());
        confirmTicks=0;
        clearLog=addRenderableWidget(StationUi.button(Component.literal("Clear log"),b->{
            if(confirmTicks==0)confirmTicks=60;
            else {
                confirmTicks=0;
                if(minecraft!=null&&minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,QuarryOrderMenu.CLEAR_LOG);
            }
            sync();
        }).bounds(leftPos+126,topPos+113,83,16).build());
        clearLog.setTooltip(Tooltip.create(Component.literal("Erase disposal history for Works fabrication. Empty the line, remove the mesh and select Full line and Void Excess first.")));
        overflow=new OverflowPanel(leftPos+21,topPos+26,true,menu.overflow,this::addRenderableWidget,
                action->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,action));
        sync();
    }
    private void sync(){
        clearLog.visible=!showing&&menu.order()==3&&menu.overflow.data().contains("Discarded");
        clearLog.active=clearLog.visible&&menu.mayEdit()&&menu.getCarried().isEmpty()&&menu.overflow.data().getBoolean("CanClearLog");
        if(!clearLog.active)confirmTicks=0;
        clearLog.setMessage(Component.literal(confirmTicks>0?"Confirm?":"Clear log"));
        overflowButton.setMessage(Component.literal(showing?"< Order":menu.overflow.data().contains("Blocked")?"Overflow !":"Overflow"));
        overflow.sync(showing,menu.mayEdit()&&menu.getCarried().isEmpty());
        for(int i=0;i<3;i++){buttons[i].visible=!showing;buttons[i].active=menu.mayEdit()&&menu.order()!=i+1;StationUi.select(buttons[i],menu.order()==i+1);}}
    @Override protected void containerTick(){super.containerTick();if(confirmTicks>0)confirmTicks--;sync();}
    @Override protected void renderBg(GuiGraphics g,float dt,int mx,int my){
        int x=leftPos,y=topPos;
        stationFrame(g, StationArt.QUARRY);
        renderTransferDock(g);
        g.fill(x+4,y+4,x+W-4,y+20,0xff354f48);if(!showing)g.fill(x+5,y+98,x+W-5,y+132,0xffe1d6b9);
        g.fill(x+25,y+203,x+193,y+204,0xffb5ac95);
        for(var slot:menu.slots)if(slot.index!=menu.transferDock().slotIndex())StationUi.slot(g,x+slot.x,y+slot.y);
        if(showing){overflow.render(g,font,mx,my);return;}
        if(menu.order()>=1&&menu.order()<=3)g.fill(x+6,y+28+23*(menu.order()-1),x+8,y+44+23*(menu.order()-1),0xff28734f);
    }
    @Override protected void renderLabels(GuiGraphics g,int x,int y){
        StationUi.line(g,font,Component.literal(showing?"Quarry · Overflow":"Quarry Refinery"),9,8,128,StationUi.PANEL_TEXT);
        g.drawString(font,playerInventoryTitle,28,inventoryLabelY,StationUi.INK,false);
        if(showing)return;
        for(int i=0;i<3;i++)g.drawString(font,NOTES[i],76,32+23*i,menu.order()==i+1?0xff21523d:0xff3f443a,false);
        String label=menu.order()==1?"sand only":menu.order()==2?"gravel only":"all finished products";
        g.drawString(font,"Bottom outlet · "+label,9,102,0xff263f34,false);
        g.drawString(font,menu.order()==3?"Rear closed":"Rear outlet · previous products",9,116,0xff464a3d,false);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float dt){
        super.render(g,mx,my,dt);renderTooltip(g,mx,my);
    }
}
