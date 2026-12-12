package dev.mycraft.copperline.client;

import dev.mycraft.copperline.QuarryOrderMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid="mycraft",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class QuarryOrderScreen extends AbstractContainerScreen<QuarryOrderMenu>{
    private static final int W=218,H=135;
    private static final String[] NAMES={"Sand","Gravel","Full line"};
    private static final String[] NOTES={"One millstone","Two millstones","Two mills, then rolls"};
    private final Button[] buttons=new Button[3];
    public QuarryOrderScreen(QuarryOrderMenu menu,Inventory inv,Component title){super(menu,inv,title);imageWidth=W;imageHeight=H;}
    @SubscribeEvent public static void screens(RegisterMenuScreensEvent e){e.register(QuarryOrderMenu.TYPE,QuarryOrderScreen::new);}
    @Override protected void init(){
        super.init();for(int i=0;i<3;i++){int id=i+1;buttons[i]=addRenderableWidget(StationUi.button(Component.literal(NAMES[i]),b->{
            if(minecraft!=null&&minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);
        }).bounds(leftPos+9,topPos+27+23*i,59,18).build());}
        sync();
    }
    private void sync(){for(int i=0;i<3;i++){buttons[i].active=menu.mayEdit()&&menu.order()!=i+1;StationUi.select(buttons[i],menu.order()==i+1);}}
    @Override protected void containerTick(){super.containerTick();sync();}
    @Override protected void renderBg(GuiGraphics g,float dt,int mx,int my){
        int x=leftPos,y=topPos;
        StationUi.frame(g,x,y,W,H);
        g.fill(x+4,y+4,x+W-4,y+20,0xff354f48);g.fill(x+5,y+98,x+W-5,y+H-5,0xffe1d6b9);
        if(menu.order()>=1&&menu.order()<=3)g.fill(x+6,y+28+23*(menu.order()-1),x+8,y+44+23*(menu.order()-1),0xff28734f);
    }
    @Override protected void renderLabels(GuiGraphics g,int x,int y){
        g.drawString(font,title,9,8,0xffffefd0,false);
        for(int i=0;i<3;i++)g.drawString(font,NOTES[i],76,32+23*i,menu.order()==i+1?0xff21523d:0xff3f443a,false);
        String label=menu.order()==1?"sand only":menu.order()==2?"gravel only":"all finished products";
        g.drawString(font,"Bottom outlet · "+label,9,102,0xff263f34,false);
        g.drawString(font,menu.order()==3?"Rear closed":"Rear outlet · previous products",9,116,0xff464a3d,false);
    }
}
