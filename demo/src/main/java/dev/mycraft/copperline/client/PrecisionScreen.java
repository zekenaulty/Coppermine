package dev.mycraft.copperline.client;
import dev.mycraft.copperline.*;
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
public final class PrecisionScreen extends AbstractContainerScreen<PrecisionMenu> {
    private Button mode,wait,signal,amount,limit;
    private static final String[] MODES={"First match","Slot round robin","Item round robin","Recipe ratio"};
    private static final String[] SIGNALS={"Always","With signal","Without signal","One batch per pulse"};
    public PrecisionScreen(PrecisionMenu m,Inventory i,Component t){super(m,i,t);imageWidth=256;imageHeight=252;inventoryLabelY=158;}
    private Button button(int x,int y,int width,String text,int action){return addRenderableWidget(Button.builder(Component.literal(text),b->send(action)).bounds(leftPos+x,topPos+y,width,18).build());}
    private void send(int id){if(minecraft!=null&&minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);}
    @Override protected void init(){
        super.init();mode=button(8,20,240,"",0);
        wait=button(8,42,118,"",1);amount=button(130,42,118,"",6);
        signal=button(8,64,240,"",2);
        button(8,114,22,"-",4);button(32,114,22,"+",5);button(56,114,38,"Clear",3);button(96,114,46,"Route",8);
        limit=button(144,114,104,"",7);
    }
    public void acceptJei(int slot,ItemStack s){PacketDistributor.sendToServer(new PrecisionGhostPayload(menu.pos,slot,s.copyWithCount(1)));}
    @Override public boolean mouseClicked(double x,double y,int b){
        for(int i=0;i<9;i++)if(x>=leftPos+8+i*26&&x<leftPos+28+i*26&&y>=topPos+90&&y<topPos+110){
            send(100+i);if(b==1)PacketDistributor.sendToServer(new PrecisionGhostPayload(menu.pos,i,ItemStack.EMPTY));return true;
        }
        return super.mouseClicked(x,y,b);
    }
    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my){
        int x=leftPos,y=topPos;g.fill(x,y,x+imageWidth,y+imageHeight,0xff23303a);g.fill(x+1,y+1,x+imageWidth-1,y+imageHeight-1,0xffe0d4ba);
        if(menu.extractor==null)return;var p=menu.extractor.policy;
        mode.setMessage(Component.literal("Extraction · "+MODES[p.mode.ordinal()]));
        wait.setMessage(Component.literal("Full batch · "+(p.waitForBatch?"wait":"stream")));
        signal.setMessage(Component.literal("Redstone · "+SIGNALS[p.redstone.ordinal()]));
        amount.setMessage(Component.literal("Per turn · "+p.amount));
        limit.setMessage(Component.literal("Cap · "+(p.stockLimit==0?"unlimited":p.stockLimit)));
        for(int i=0;i<9;i++){
            int sx=x+8+i*26;g.fill(sx-1,y+89,sx+21,y+111,i==menu.selected?0xffac7131:0xff657176);g.fill(sx,y+90,sx+20,y+110,0xff27343e);
            var s=p.ghosts[i];if(!s.isEmpty()){g.renderItem(s,sx+2,y+92);g.renderItemDecorations(font,s,sx+2,y+92);}
        }
        for(var s:menu.slots){g.fill(x+s.x-1,y+s.y-1,x+s.x+17,y+s.y+17,0xff7f7769);g.fill(x+s.x,y+s.y,x+s.x+16,y+s.y+16,0xffa99e87);}
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        g.drawString(font,title,8,6,0x26333d,false);
        g.drawString(font,"Ghost samples · JEI drag or inventory click",8,137,0x26333d,false);
        if(menu.extractor!=null){
            var s=menu.extractor.status();if(font.width(s)>240)s=font.plainSubstrByWidth(s,230)+"…";
            g.drawString(font,s,8,148,0x26333d,false);
            g.drawString(font,"Reserved · "+menu.extractor.buffered(),174,172,0x26333d,false);
            g.drawWordWrap(font,Component.literal("Inlet behind; outlet ahead. Chute moves down. Paid items finish first."),174,185,75,0x26333d);
        }
    }
    @Override public void render(GuiGraphics g,int mx,int my,float dt){
        super.render(g,mx,my,dt);renderTooltip(g,mx,my);
        if(mx>=leftPos+96&&mx<leftPos+142&&my>=topPos+114&&my<topPos+132)g.renderTooltip(font,Component.literal("Release the saved destination after rebuilding a conduit route."),mx,my);
        if(mx>=leftPos+144&&mx<leftPos+248&&my>=topPos+114&&my<topPos+132)g.renderTooltip(font,Component.literal("Per item type in the direct target. A belt or depot cannot see a later Basin."),mx,my);
        for(int i=0;i<9;i++)if(mx>=leftPos+8+i*26&&mx<leftPos+28+i*26&&my>=topPos+90&&my<topPos+110&&menu.extractor!=null&&!menu.extractor.policy.ghosts[i].isEmpty())g.renderTooltip(font,menu.extractor.policy.ghosts[i],mx,my);
    }
    public int guiLeft(){return leftPos;}public int guiTop(){return topPos;}
}
