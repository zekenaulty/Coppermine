package dev.mycraft.copperline.client;

import dev.mycraft.copperline.*;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

public final class BeltDockScreen extends StationInventoryScreen<BeltDockMenu> {
    private StationNavigation rail;
    @Override protected StationNavigation navigation() { return rail; }
    private final Button[] open=new Button[4],pots=new Button[4];
    public BeltDockScreen(BeltDockMenu menu,Inventory inv,Component title){
        super(menu,inv,title);imageWidth=212;imageHeight=230;
    }
    private void send(int b){minecraft.gameMode.handleInventoryButtonClick(menu.containerId,b);}
    private Button button(String text,int x,int y,int w,int action){
        return addRenderableWidget(StationUi.button(Component.literal(text),b->send(action))
            .bounds(leftPos+x,topPos+y,w,16).build());
    }
    @Override protected void init(){
        super.init();positionStationInventory();initStationInventory();
        rail=StationNavigation.forStation(leftPos-StationNavigation.WIDTH-StationNavigation.GAP,topPos,
            this::addRenderableWidget,()->menu.getCarried().isEmpty(),menu.navigation(),this::send);
        for(int i=0;i<4;i++){
            open[i]=button("Open",166,24+i*23,40,1+i);
            pots[i]=button("Pots",128,24+i*23,36,5+i);
        }
        button(menu.garden<0?"Orders":"Golems",149,116,57,0);
        sync();
    }
    public Rect2i targetArea(){return new Rect2i(leftPos+7,topPos+115,18,18);}
    public void acceptTarget(ItemStack stack){
        if(menu.garden<0&&!stack.isEmpty()&&menu.getCarried().isEmpty())
            PacketDistributor.sendToServer(new CoordinatorMenu.Edit(menu.containerId,CoordinatorMenu.Action.INSPECT,0,
                stack.getItem().getDefaultInstance(),null,false,1,true));
    }
    private void sync(){
        rail.sync();
        for(int i=0;i<4;i++){
            var item=menu.getSlot(i).getItem();
            open[i].active=!item.isEmpty()&&menu.getCarried().isEmpty();
            pots[i].visible=item.is(GardenContent.GARDENER_ITEM.get());
        }
    }
    @Override protected void containerTick(){super.containerTick();sync();}
    @Override public List<Rect2i> capabilityAreas(){return withStationInventoryArea(rail==null?List.of():rail.areas());}
    @Override protected void renderBg(GuiGraphics g,float dt,int x,int y){
        sync();stationFrame(g, StationArt.CREW);rail.render(g,font);
        g.fill(leftPos+5,topPos+19,leftPos+207,topPos+113,0xff334c49);
        for(var slot:menu.slots)if(slot.isActive()&&!isStationInventorySlot(slot))StationUi.slot(g,leftPos+slot.x,topPos+slot.y);
        if(menu.garden<0)StationUi.ghostSlot(g,leftPos+8,topPos+116);
        renderStationInventory(g);
    }
    private void text(GuiGraphics g,String text,int x,int y,int width,int color){
        StationUi.line(g,font,Component.literal(text),x,y,width,color);
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        var data=menu.snapshot;
        g.drawString(font,title,7,6,StationUi.INK,false);
        String power=data.getBoolean("Hub")?"Paused in Exchange":!data.getBoolean("Engine")?"Fit an engine":
            !data.getBoolean("Running")?"Start in Fluids":
            data.getInt("RPM")==0?"Check Engines":data.getInt("RPM")+" RPM";
        text(g,power,86,6,119,StationUi.INK);
        for(int i=0;i<4;i++){
            int y=23+23*i;
            var s=menu.getSlot(i).getItem();
            if(s.isEmpty())text(g,menu.garden<0?"Insert a golem":"Crop or Tree Pot",30,y+4,134,StationUi.PANEL_TEXT);
            else{
                int w=pots[i].visible?96:133;
                text(g,s.getHoverName().getString(),30,y,w,StationUi.PANEL_TEXT);
                text(g,data.getString("Row"+i),30,y+10,w,0xffb9e2d3);
            }
        }
        if(menu.garden<0)text(g,"Drag from JEI",29,120,117,StationUi.INK);
        else text(g,"Harvest to supplies",8,120,139,StationUi.INK);
    }
    @Override public void render(GuiGraphics g,int x,int y,float dt){
        super.render(g,x,y,dt);renderTooltip(g,x,y);
        String tip="";
        if(menu.garden<0&&targetArea().contains(x,y))tip="Drag a finished item from JEI to prepare a request. No sample is spent.";
        if(x>=leftPos+149&&x<leftPos+206&&y>=topPos+116&&y<topPos+132&&menu.garden<0)
            tip=menu.snapshot.getBoolean("Coordinator")
                ?"Orders "+menu.snapshot.getInt("Queued")+"/"+menu.snapshot.getInt("Capacity")+". Each Order Ledger fitted in Components adds "
                    +dev.mycraft.copperline.WorkshopCoordinator.PER_LEDGER+", up to "+dev.mycraft.copperline.WorkshopCoordinator.LIMIT+"."
                :"One active order. Fit a Workshop Coordinator for a queue of "+dev.mycraft.copperline.WorkshopCoordinator.BASE+".";
        int i=Math.floorDiv(y-topPos-21,23);
        if(i>=0&&i<4&&x>=leftPos+27&&x<leftPos+(pots[i].visible?127:165)){
            tip=menu.snapshot.getString("Row"+i);
            if(menu.snapshot.contains("Removal"+i))tip+="\n"+menu.snapshot.getString("Removal"+i);
        }
        if(!tip.isEmpty())g.renderTooltip(font,font.split(Component.literal(tip),Math.min(228,width-20)),x,y);
    }
}
