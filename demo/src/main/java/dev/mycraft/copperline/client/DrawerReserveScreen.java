package dev.mycraft.copperline.client;

import dev.mycraft.copperline.DrawerReserveMenu;
import dev.mycraft.copperline.DrawerReservePayload;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class DrawerReserveScreen extends AbstractContainerScreen<DrawerReserveMenu> {
    private static final int LIST_Y=35, PITCH=18;
    private EditBox amount;
    private Button apply,prev,next;
    private final Button[] rows=new Button[DrawerReserveMenu.ROWS];
    private int selected=-1,lastPage=-1;
    public DrawerReserveScreen(DrawerReserveMenu menu,Inventory inv,Component title){
        super(menu,inv,title);imageWidth=288;imageHeight=213;
    }
    @Override protected void init(){
        super.init();
        prev=button(198,5,20,"<",()->act(DrawerReserveMenu.PREVIOUS));
        next=button(220,5,20,">",()->act(DrawerReserveMenu.NEXT));
        button(242,5,40,"Back",()->act(DrawerReserveMenu.BACK));
        for(int r=0;r<rows.length;r++){
            final int row=r;
            rows[r]=button(26,LIST_Y+PITCH*r,74,"",()->select(row));
        }
        amount=new EditBox(font,leftPos+133,topPos+188,76,17,Component.literal("Reserve in stacks"));
        amount.setMaxLength(9);amount.setFilter(s->s.matches("[0-9]*"));
        addRenderableWidget(amount);
        apply=button(216,188,65,"Apply",this::submit);
        amount.setResponder(v->refreshApply());
        select(-1);refresh();
    }
    private Button button(int x,int y,int w,String name,Runnable click){
        return addRenderableWidget(StationUi.button(Component.literal(name),b->click.run())
                .bounds(leftPos+x,topPos+y,w,16).build());
    }
    private void act(int id){minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);}
    private void select(int row){
        selected=row;
        if(amount!=null){
            amount.setValue(row<0?"":Integer.toString(menu.floor(row)));
            amount.setEditable(row>=0);
            if(row>=0){setFocused(amount);amount.setFocused(true);amount.moveCursorToEnd(false);amount.setHighlightPos(0);}
        }
    }
    private int entered(){
        try{return Integer.parseInt(amount.getValue());}catch(NumberFormatException e){return -1;}
    }
    private void submit(){
        int n=entered();
        if(selected>=0&&n>=0&&n<=menu.limit(selected))
            PacketDistributor.sendToServer(new DrawerReservePayload(menu.containerId,menu.page()*rows.length+selected,n));
    }
    private void refresh(){
        if(lastPage!=menu.page()){lastPage=menu.page();select(-1);}
        for(int i=0;i<rows.length;i++){
            var sample=menu.item(i);
            rows[i].visible=!sample.isEmpty();
            rows[i].setMessage(Component.literal(font.plainSubstrByWidth(sample.getHoverName().getString(),68)));
            StationUi.select(rows[i],selected==i);
        }
        prev.active=menu.page()>0;next.active=menu.hasNext();
        refreshApply();
    }
    private void refreshApply(){
        int n=entered();apply.active=selected>=0&&n>=0&&n<=menu.limit(selected)&&menu.floor(selected)!=n;
    }
    @Override protected void containerTick(){super.containerTick();refresh();}
    @Override public boolean mouseClicked(double mx,double my,int button){
        boolean used=super.mouseClicked(mx,my,button);
        if(button==0&&selected>=0&&rows[selected].visible&&rows[selected].isMouseOver(mx,my)){
            setFocused(amount);amount.setFocused(true);
        }
        return used;
    }
    @Override public boolean keyPressed(int key,int scancode,int mods){
        if(amount.isFocused()&&(key==GLFW.GLFW_KEY_ENTER||key==GLFW.GLFW_KEY_KP_ENTER)){submit();return true;}
        return super.keyPressed(key,scancode,mods);
    }
    private static String display(int n){return String.format(Locale.ROOT,"%,d",n);}
    @Override protected void renderLabels(GuiGraphics g,int x,int y){}
    @Override protected void renderBg(GuiGraphics g,float tick,int mx,int my){
        StationUi.frame(g,leftPos,topPos,imageWidth,imageHeight);
        g.drawString(font,title,leftPos+8,topPos+9,StationUi.INK,false);
        if(menu.page()>0||menu.hasNext())g.drawString(font,"p. "+(menu.page()+1),leftPos+160,topPos+9,StationUi.MUTED,false);
        g.drawString(font,"Item",leftPos+10,topPos+24,StationUi.MUTED,false);
        g.drawString(font,"In drawer",leftPos+106,topPos+24,StationUi.MUTED,false);
        g.drawString(font,"Available",leftPos+168,topPos+24,StationUi.MUTED,false);
        g.drawString(font,"Keep stacks",leftPos+225,topPos+24,StationUi.MUTED,false);
        for(int r=0;r<rows.length;r++)if(!menu.item(r).isEmpty()){
            int y=topPos+LIST_Y+r*PITCH+4;
            g.renderItem(menu.item(r),leftPos+8,y-4);
            g.drawString(font,Integer.toString(menu.stock(r)),leftPos+106,y,StationUi.INK,false);
            g.drawString(font,Integer.toString(menu.available(r)),leftPos+168,y,StationUi.INK,false);
            g.drawString(font,display(menu.floor(r)),leftPos+234,y,StationUi.INK,false);
        }
        String tip=selected<0?"Select an item to set its reserve.":"One stack = "+menu.item(selected).getMaxStackSize()+"   ·   Maximum "+display(menu.limit(selected))+" stacks";
        g.drawString(font,tip,leftPos+8,topPos+169,StationUi.MUTED,false);
        g.drawString(font,"Keep whole stacks",leftPos+9,topPos+192,StationUi.INK,false);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float tick){
        super.render(g,mx,my,tick);
        for(int i=0;i<rows.length;i++)if(rows[i].visible&&rows[i].isMouseOver(mx,my))g.renderTooltip(font,menu.item(i),mx,my);
    }
}
