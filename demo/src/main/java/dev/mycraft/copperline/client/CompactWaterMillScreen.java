package dev.mycraft.copperline.client;

import dev.mycraft.copperline.CompactWaterMillMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import java.text.NumberFormat;
import java.util.Locale;

public final class CompactWaterMillScreen extends AbstractContainerScreen<CompactWaterMillMenu> {
    private static final int[] GEARS={4,8,16,32,64,128,256};
    private static final int WIDTH=248,HEIGHT=207,BUTTON_WIDTH=29,GAP=4,BUTTON_Y=116,REVERSE_WIDTH=64,REVERSE_Y=9;
    private final Button[] gears=new Button[GEARS.length];
    private Button reverse;
    private final NumberFormat digits=NumberFormat.getNumberInstance(Locale.ROOT);
    public CompactWaterMillScreen(CompactWaterMillMenu menu,Inventory inv,Component title){
        super(menu,inv,title);imageWidth=WIDTH;imageHeight=HEIGHT;digits.setMaximumFractionDigits(2);
    }
    private static Component key(String k,Object...args){return Component.translatable("gui.mycraft.water_mill."+k,args);}
    @Override protected void init(){
        super.init();
        for(int i=0;i<GEARS.length;i++){
            final int rpm=GEARS[i];
            gears[i]=addRenderableWidget(StationUi.button(Component.literal(Integer.toString(rpm)),b->{
                if(minecraft!=null&&minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,CompactWaterMillMenu.buttonFor(rpm));
            }).bounds(0,topPos+BUTTON_Y,BUTTON_WIDTH,18).build());
            gears[i].setTooltip(Tooltip.create(key("select_tip",rpm)));
        }
        // Sealed mills have no current to choose a direction, so the reservoir valve does.
        reverse=addRenderableWidget(StationUi.button(key("reverse"),b->{
            if(minecraft!=null&&minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,CompactWaterMillMenu.REVERSE_BUTTON);
        }).bounds(leftPos+WIDTH-7-REVERSE_WIDTH,topPos+REVERSE_Y,REVERSE_WIDTH,14).build());
        reverse.setTooltip(Tooltip.create(key("reverse_tip")));
        sync();
    }
    private void sync(){
        if(gears[0]==null)return;
        int count=0;
        for(int rpm:GEARS)if(rpm>=menu.minimumRpm()&&rpm<=menu.maximumRpm())count++;
        int x=leftPos+(WIDTH-(count*(BUTTON_WIDTH+GAP)-GAP))/2;
        for(int i=0;i<GEARS.length;i++){
            int rpm=GEARS[i];var b=gears[i];
            b.visible=rpm>=menu.minimumRpm()&&rpm<=menu.maximumRpm();
            b.active=b.visible&&menu.mayEdit()&&rpm!=menu.selectedRpm();
            StationUi.select(b,rpm==menu.selectedRpm());
            if(b.visible){b.setX(x);x+=BUTTON_WIDTH+GAP;}
        }
        reverse.visible=menu.sealed();reverse.active=reverse.visible&&menu.mayEdit();
    }
    @Override protected void containerTick(){super.containerTick();sync();}
    @Override protected void renderBg(GuiGraphics g,float dt,int mx,int my){
        int x=leftPos,y=topPos;
        StationUi.frame(g,x,y,WIDTH,HEIGHT);
        g.fill(x+4,y+4,x+WIDTH-4,y+29,0xff3a4e4a);
        for(int i=0;i<3;i++){int a=x+7+78*i;g.fill(a,y+34,a+77,y+64,0xff5a5f54);g.fill(a+1,y+35,a+76,y+63,0xff39413d);}
        g.fill(x+7,y+68,x+WIDTH-7,y+96,0xffd6ccad);
        g.fill(x+7,y+142,x+WIDTH-7,y+164,0xff39413d);
        float cap=menu.networkBudget(),load=menu.networkDemand();
        g.fill(x+11,y+157,x+WIDTH-11,y+160,0xff646c5f);
        int bar=cap>0?(int)(Math.min(1,Math.max(0,load/cap))*(WIDTH-22)):load>0?WIDTH-22:0;
        if(bar>0)g.fill(x+11,y+157,x+11+bar,y+160,load>cap?0xffd88972:0xff8cbea7);
        g.fill(x+7,y+168,x+WIDTH-7,y+HEIGHT-6,0xffd6ccad);
        for(int i=0;i<GEARS.length;i++)if(gears[i]!=null&&gears[i].visible&&GEARS[i]==menu.selectedRpm())
            g.fill(gears[i].getX(),y+BUTTON_Y+19,gears[i].getX()+BUTTON_WIDTH,y+BUTTON_Y+21,0xff355847);
    }
    private void stat(GuiGraphics g,int x,String label,String value){
        g.drawString(font,key(label),x+3,38,0xffc3cbbb,false);
        g.drawString(font,value,x+3,51,0xffffedbc,false);
    }
    private void status(GuiGraphics g,String label,String state,int y,int color){
        g.drawString(font,key(label),12,y,0xff474a3b,false);
        g.drawString(font,key(state),76,y,color,false);
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        g.drawString(font,title,10,8,0xffffecca,false);
        g.drawString(font,key("subtitle"),10,19,0xffbfccbb,false);
        float actual=menu.actualRpm();
        stat(g,7,"target",digits.format(menu.selectedRpm()));
        stat(g,85,"shaft",(actual>0?"+":"")+digits.format(actual));
        stat(g,163,"budget",digits.format(menu.availableBudget()));
        if(menu.sealed())status(g,"water",menu.reversed()?"sealed_reverse":"sealed_forward",73,0xff24503b);
        else status(g,"water",menu.hasDriveWater()?"intake_good":"intake_idle",73,menu.hasDriveWater()?0xff24503b:0xff5e5040);
        String state=menu.stalled()?"overloaded":actual==0?"stopped":!menu.hasDriveWater()?"passive":
            Math.abs(actual)>menu.selectedRpm()+.001f?"backdriven":"running";
        status(g,"drive",state,85,menu.stalled()?0xff862d27:0xff324c41);
        g.drawString(font,key(menu.mayEdit()?"select":"read_only"),9,103,0xff393c32,false);
        Component network=key("network",digits.format(menu.networkDemand()),digits.format(menu.networkBudget()));
        if(font.width(network)>WIDTH-23){
            g.pose().pushPose();g.pose().translate(12,146,0);float scale=(WIDTH-23f)/font.width(network);
            g.pose().scale(scale,scale,1);g.drawString(font,network,0,0,0xffffecca,false);g.pose().popPose();
        }else g.drawString(font,network,12,146,0xffffecca,false);
        int y=173;
        for(FormattedCharSequence line:font.split(key("shared"),WIDTH-26)){
            g.drawString(font,line,12,y,0xff383f35,false);y+=10;
        }
    }
    @Override public void render(GuiGraphics g,int x,int y,float dt){super.render(g,x,y,dt);renderTooltip(g,x,y);}
}
