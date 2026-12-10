package dev.mycraft.copperline.client;

import dev.mycraft.copperline.MillingOutletMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid="mycraft",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class MillingOutletScreen extends AbstractContainerScreen<MillingOutletMenu> {
    private static final int W=240,H=191;
    private final Button[] orders=new Button[6];
    private Button clear;
    public MillingOutletScreen(MillingOutletMenu menu,Inventory inv,Component title){super(menu,inv,title);imageWidth=W;imageHeight=H;}
    @SubscribeEvent public static void screens(RegisterMenuScreensEvent event){event.register(MillingOutletMenu.TYPE,MillingOutletScreen::new);}
    private Button control(int id,int x,int y,int w,String label,String tip){
        var b=addRenderableWidget(Button.builder(Component.literal(label),btn->send(id)).bounds(leftPos+x,topPos+y,w,16).build());
        b.setTooltip(Tooltip.create(Component.literal(tip)));return b;
    }
    private void send(int id){if(minecraft!=null&&minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);}
    @Override protected void init(){
        super.init();
        orders[4]=control(4,8,32,44,"Sand","Stop as soon as sand is reached. Only this grade can leave below.");
        orders[5]=control(5,54,32,47,"Gravel","Stop as soon as gravel is reached. Only this grade can leave below.");
        for(int n=1;n<=3;n++)orders[n]=control(n,108+(n-1)*42,32,40,"Pass "+n,n==1?"Only sand can leave below.":n==2?"Only gravel can leave below.":"Run the full milling line. Choose a sample if you want to split the output.");
        clear=control(MillingOutletMenu.CLEAR,178,64,53,"Clear","Remove the sample. All finished items can then leave below.");
        sync();
    }
    private void sync(){
        for(int i=1;i<=5;i++)orders[i].active=menu.mayEdit()&&menu.order()!=i;
        clear.active=menu.mayEdit()&&menu.order()==3&&!menu.sample().isEmpty();
    }
    @Override protected void containerTick(){super.containerTick();sync();}
    @Override public boolean mouseClicked(double x,double y,int button){
        if(button==0&&menu.mayEdit()&&menu.order()==3){
            for(int i=0;i<36;i++){var slot=menu.getSlot(i);if(x>=leftPos+slot.x-1&&x<leftPos+slot.x+17&&y>=topPos+slot.y-1&&y<topPos+slot.y+17){
                if(slot.hasItem())send(MillingOutletMenu.SAMPLE+slot.getContainerSlot());return true;
            }}
        }
        return super.mouseClicked(x,y,button);
    }
    private static void tray(GuiGraphics g,int x,int y){
        g.fill(x-1,y-1,x+17,y+17,0xffefe4c5);g.fill(x-1,y-1,x+16,y+16,0xff4b4c40);g.fill(x,y,x+16,y+16,0xff8b8b77);
    }
    @Override protected void renderBg(GuiGraphics g,float dt,int mx,int my){
        int x=leftPos,y=topPos;
        g.fill(x,y,x+W,y+H,0xff343a34);g.fill(x+2,y+2,x+W-2,y+H-2,0xffc5b89d);
        g.fill(x+4,y+4,x+W-4,y+18,0xff354f48);
        for(int i=1;i<=5;i++)if(menu.order()==i&&orders[i]!=null)
            g.fill(orders[i].getX(),y+48,orders[i].getX()+orders[i].getWidth(),y+50,0xff267054);
        g.fill(x+6,y+53,x+W-6,y+91,0xffe1d6b9);
        g.fill(x+6,y+106,x+175,y+H-5,0xffa69a81);
        for(var slot:menu.slots)tray(g,x+slot.x,y+slot.y);
        tray(g,x+12,y+65);g.renderItem(menu.sample(),x+12,y+65);
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        g.drawString(font,title,9,7,0xffffefd0,false);
        g.drawString(font,"Production order",8,21,0xff363d33,false);
        String job=switch(menu.order()){case 4->"Stop at sand";case 5->"Stop at gravel";case 1->"One pass";case 2->"Two passes";default->"Three passes";};
        g.drawString(font,job,W-9-font.width(job),21,0xff23523f,false);
        g.drawString(font,menu.sample().isEmpty()?"Bottom: all products":"Bottom: "+font.plainSubstrByWidth(menu.sample().getHoverName().getString(),108),35,62,0xff293e31,false);
        g.drawString(font,menu.sample().isEmpty()?"Rear: closed":"Rear: everything else",35,75,0xff484d40,false);
        g.drawString(font,menu.order()!=3?"Grade locks the bottom outlet":menu.mayEdit()?"Choose a sample from your inventory":"Inventory samples (read only)",8,96,0xff343b31,false);
        // Leave room beside the first inventory row for the installed ReFoxed player-sort button.
        int y=135;for(var line:font.split(Component.literal(menu.order()==3?"The sample stays in your pack.":"Collect old stock at the rear."),53)){
            g.drawString(font,line,181,y,0xff3b4639,false);y+=10;
        }
    }
    @Override public void render(GuiGraphics g,int x,int y,float dt){super.render(g,x,y,dt);renderTooltip(g,x,y);}
}
