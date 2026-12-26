package dev.zythis.coppermine.client;

import dev.zythis.coppermine.IntegratedKilnMenu;
import dev.zythis.coppermine.MachineItemSides.Mode;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class KilnScreen extends StationScreen<IntegratedKilnMenu> {
    private static final String[] NAMES={"Intake","Fuel","Output"};
    private final Button[] tabs=new Button[5];
    private Button heat;
    private MachineItemSidePanel<Mode> sideEditor;
    private int lastState=Integer.MIN_VALUE;
    private Component lastTip;
    public KilnScreen(IntegratedKilnMenu m,Inventory inv,Component title){
        super(m,inv,title);imageWidth=176;imageHeight=234;inventoryLabelY=141;
    }
    @Override protected void init(){
        super.init();
        int[] x={6,42,70,106,139},w={35,27,35,32,32};
        for(int i=0;i<tabs.length;i++){
            final int id=i;
            tabs[i]=addRenderableWidget(StationUi.button(i<3?Component.literal(NAMES[i]):key(i==3?"sides":"page"),
                    b->send(id<3?id:id==3?IntegratedKilnMenu.SIDES:menu.showingSides()?IntegratedKilnMenu.RESET_SIDES:3))
                    .bounds(leftPos+x[i],topPos+52,w[i],17).build());
        }
        heat=addRenderableWidget(StationUi.button(key("heat.0"),b->send(IntegratedKilnMenu.HEAT_BASE+(menu.heatMode()+1)%3))
                .bounds(leftPos+92,topPos+4,78,12).build());
        sideEditor=new MachineItemSidePanel<>(leftPos+7,topPos+70,this::addRenderableWidget,menu::front,menu::mode,
                (face,mode)->send(IntegratedKilnMenu.sideButton(face,mode)),
                MachineItemSidePanel.itemRoles(java.util.List.of(Mode.values()),mode->key("help."+mode.key())));
        lastState=Integer.MIN_VALUE;lastTip=null;sync();
    }
    private void send(int id){if(minecraft!=null&&minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);}
    private static Component key(String path,Object...args){return Component.translatable("gui.coppermine.kiln."+path,args);}
    private Component heatTip(){
        var next=key("heat."+(menu.heatMode()+1)%3);
        return menu.electric()?key("electric_tip",key("electric."+menu.electricStatus()),menu.charge(),
                menu.stepCost(),menu.cycleCost(),next):key("heat_tip",key("heat_status."+menu.heatState()),next);
    }
    private void sync(){
        if(tabs[0]==null)return;
        boolean side=menu.showingSides();
        sideEditor.sync(side);
        int state=(side?1:0)+2*(menu.bank()+3*(menu.page()+3*menu.pages()));
        state=state*32+menu.heatMode()*8+menu.heatState();
        var tip=heatTip();
        if(!tip.equals(lastTip)){heat.setTooltip(Tooltip.create(tip));lastTip=tip;}
        if(state==lastState)return;
        lastState=state;
        heat.setMessage(key("heat."+menu.heatMode()));
        for(int i=0;i<3;i++){tabs[i].active=side||menu.bank()!=i;StationUi.select(tabs[i],!side&&menu.bank()==i);}
        StationUi.select(tabs[3],side);
        tabs[3].active=!side;tabs[3].setTooltip(Tooltip.create(key("sides_tip")));
        tabs[4].active=side||menu.pages()>1;
        tabs[4].setMessage(side?key("reset"):Component.literal((menu.page()+1)+"/"+menu.pages()));
        tabs[4].setTooltip(Tooltip.create(key(side?"reset_tip":"page_tip")));
    }
    @Override protected void containerTick(){super.containerTick();sync();}
    private static void well(GuiGraphics g,int x,int y){
        StationUi.slot(g,x,y);
    }
    @Override protected void renderBg(GuiGraphics g,float partial,int mouseX,int mouseY){
        int x=leftPos,y=topPos;
        stationFrame(g, menu.showingSides() ? StationArt.PORTS : StationArt.KILN);
        g.fill(x+4,y+4,x+172,y+49,0xe055453c);
        for(int sx:new int[]{12,55,144})well(g,x+sx,y+28);
        int supply=menu.electric()?menu.chargeFraction():menu.flame();
        g.fill(x+77,y+27,x+132,y+30,0xff332b27);
        g.fill(x+78,y+28,x+78+53*supply/1000,y+29,menu.electric()?0xff73dbee:0xffffa244);
        g.fill(x+77,y+43,x+132,y+46,0xff332b27);g.fill(x+78,y+44,x+78+53*menu.progress()/1000,y+45,0xff9bd7bc);
        for(int i=0;i<27;i++)if(menu.onPage(i)){
            int sx=x+8+i%9*18,sy=y+86+i/9*18;well(g,sx,sy);
            // Stock in the fan batch glows, with the shared cycle's progress along its foot.
            if(menu.cooking(i)){g.fill(sx,sy,sx+16,sy+16,0xffc9824a);g.fill(sx,sy+15,sx+16*menu.progress()/1000,sy+16,0xffffd27a);}
        }
        sideEditor.renderStrips(g,x+7,y+70);
        for(int i=0;i<27;i++)well(g,x+8+i%9*18,y+153+i/9*18);
        for(int i=0;i<9;i++)well(g,x+8+i*18,y+211);
    }
    @Override protected void renderLabels(GuiGraphics g,int mouseX,int mouseY){
        g.drawString(font,title,8,6,0xfffbe8bc,false);
        g.drawString(font,"Charge",8,17,0xffe5cbbb,false);g.drawString(font,"Fuel",52,17,0xffe5cbbb,false);
        g.drawString(font,"Result",137,17,0xffe5cbbb,false);
        g.drawString(font,menu.electric()?key("fe",menu.charge()):menu.heatState()==3||menu.heatState()==6?key("driven"):Component.literal("Fire "+menu.flame()/10+"%"),77,17,0xffffc773,false);
        g.drawString(font,menu.batchStacks()>0?Component.literal("Batch "+menu.progress()/10+"%"):Component.literal("Cook "+menu.progress()/10+"%"),77,33,0xffbce5cc,false);
        if(menu.showingSides())sideEditor.renderLabels(g,font,7,70,0xff44392e);
        else if(menu.electric()&&menu.bank()==0)
            g.drawString(font,menu.batchStacks()==0?key("cycle",menu.cycleCost()):key("electric_batch",menu.batchItems(),menu.cycleCost()),8,74,0xff7a3d16,false);
        else if(menu.bank()==0&&menu.batchStacks()>0)
            g.drawString(font,key("batch",menu.batchStacks(),menu.batchItems()),8,74,0xff7a3d16,false);
        else g.drawString(font,NAMES[menu.bank()]+" bay   "+menu.capacity()+" slots",8,74,0xff44392e,false);
        g.drawString(font,playerInventoryTitle,8,141,0xff44392e,false);
    }
    @Override public boolean mouseScrolled(double mx,double my,double horizontal,double vertical){
        if(!menu.showingSides()&&vertical!=0&&menu.pages()>1&&mx>=leftPos+7&&mx<leftPos+169&&my>=topPos+84&&my<topPos+140){
            send(vertical>0?IntegratedKilnMenu.PREV_PAGE:3);return true;
        }
        return super.mouseScrolled(mx,my,horizontal,vertical);
    }
    @Override public void render(GuiGraphics g,int mouseX,int mouseY,float partial){
        super.render(g,mouseX,mouseY,partial);renderTooltip(g,mouseX,mouseY);
        if(mouseX>=leftPos+76&&mouseX<leftPos+133&&mouseY>=topPos+17&&mouseY<topPos+45){
            String tip=mouseY<topPos+37?"Fire remaining "+menu.flame()/10+"%":"Current smelt "+menu.progress()/10+"%";
            g.renderTooltip(font,menu.electric()?heatTip():Component.literal(tip),mouseX,mouseY);
        }
    }
}
