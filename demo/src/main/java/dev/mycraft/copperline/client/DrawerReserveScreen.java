package dev.mycraft.copperline.client;

import dev.mycraft.copperline.DrawerReserveMenu;
import dev.mycraft.copperline.DrawerReservePayload;
import dev.mycraft.copperline.DrawerReserveViewPayload;
import dev.mycraft.copperline.DrawerReserveMenu.Order;
import net.minecraft.client.gui.components.Tooltip;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class DrawerReserveScreen extends StationInventoryScreen<DrawerReserveMenu> {
    private static final int LIST_Y=35, PITCH=18;
    private EditBox amount,search;
    private Order order=Order.DEFAULT;
    private Button sort,clear;
    private int selectedIndex=-1,delay;
    private StationNavigation capabilities;
    @Override protected StationNavigation navigation() { return capabilities; }
    private Button apply,prev,next;
    private final Button[] rows=new Button[DrawerReserveMenu.ROWS];
    private int selected=-1,lastPage=-1;
    private int stockX,availableX,floorX,columnWidth;
    public DrawerReserveScreen(DrawerReserveMenu menu,Inventory inv,Component title){
        super(menu,inv,title);imageWidth=288;imageHeight=213;
    }
    @Override protected void init(){
        imageWidth=Math.min(288,Math.max(244,width-StationNavigation.WIDTH-StationNavigation.GAP-4));
        super.init();positionStationInventory();initStationInventory();

        capabilities=StationNavigation.forStation(leftPos-StationNavigation.WIDTH-StationNavigation.GAP,topPos,
            this::addRenderableWidget,()->menu.getCarried().isEmpty(),menu.navigation(),this::act);
        stockX=Math.max(82,imageWidth-182);columnWidth=(imageWidth-stockX-8)/3;
        availableX=stockX+columnWidth;floorX=availableX+columnWidth;
        prev=button(imageWidth-52,5,20,"<",()->act(DrawerReserveMenu.PREVIOUS));
        next=button(imageWidth-30,5,20,">",()->act(DrawerReserveMenu.NEXT));
        for(int r=0;r<rows.length;r++){
            final int row=r;
            rows[r]=button(26,LIST_Y+PITCH*r,stockX-30,"",()->select(row));
        }
        String query=search==null?"":search.getValue();
        search=new EditBox(font,leftPos+9,topPos+166,imageWidth-120,16,Component.literal("Filter reserves"));
        search.setMaxLength(DrawerReserveViewPayload.MAX_LENGTH);
        search.setHint(Component.literal("Find item..."));
        search.setValue(query);
        search.setResponder(value->{select(-1);delay=3;});
        addRenderableWidget(search);
        clear=button(imageWidth-108,166,16,"×",()->{search.setValue("");setFocused(search);});
        clear.setTooltip(Tooltip.create(Component.literal("Clear filter")));
        sort=button(imageWidth-90,166,82,"",()->{
            var orders=Order.values();
            order=orders[(order.ordinal()+1)%orders.length];
            sendView();
        });
        sort.setTooltip(Tooltip.create(Component.literal("Cycle original order, item name and stacks to keep")));
        int editorX=Math.max(94,imageWidth-155);
        amount=new EditBox(font,leftPos+editorX,topPos+188,imageWidth-79-editorX,17,Component.literal("Reserve in stacks"));
        amount.setMaxLength(9);amount.setFilter(s->s.matches("[0-9]*"));
        addRenderableWidget(amount);
        apply=button(imageWidth-72,188,65,"Apply",this::submit);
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
        selectedIndex=row<0?-1:menu.index(row);
        if(amount!=null){
            String tip=selected<0?"Select an item to set its reserve.":"One stack = "+menu.item(selected).getMaxStackSize()+"   ·   Maximum "+display(menu.limit(selected))+" stacks";
            amount.setTooltip(Tooltip.create(Component.literal(tip)));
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
        if(selected>=0&&selectedIndex==menu.index(selected)&&n>=0&&n<=menu.limit(selected))
            PacketDistributor.sendToServer(new DrawerReservePayload(menu.containerId,selectedIndex,n));
    }
    public java.util.List<net.minecraft.client.renderer.Rect2i> capabilityAreas(){return capabilities==null?java.util.List.of():capabilities.areas();}
    private void refresh(){
        capabilities.sync();
        clear.active=!search.getValue().isEmpty();
        sort.setMessage(Component.literal(switch(order){
            case DEFAULT->"Original";case NAME_UP->"Name ↑";case NAME_DOWN->"Name ↓";
            case KEEP_UP->"Keep ↑";case KEEP_DOWN->"Keep ↓";
        }));
        if(selected>=0&&menu.index(selected)!=selectedIndex)select(-1);
        if(lastPage!=menu.page()){lastPage=menu.page();select(-1);}
        for(int i=0;i<rows.length;i++){
            var sample=menu.item(i);
            rows[i].visible=!sample.isEmpty();
            rows[i].setMessage(Component.literal(font.plainSubstrByWidth(sample.getHoverName().getString(),stockX-36)));
            StationUi.select(rows[i],selected==i);
        }
        prev.active=menu.page()>0;next.active=menu.hasNext();
        refreshApply();
    }
    private void refreshApply(){
        int n=entered();apply.active=selected>=0&&n>=0&&n<=menu.limit(selected)&&menu.floor(selected)!=n;
    }
    private void sendView(){
        delay=0;
        select(-1);
        PacketDistributor.sendToServer(new DrawerReserveViewPayload(menu.containerId,search.getValue(),order));
    }
    @Override protected void containerTick(){
        super.containerTick();
        if(delay>0&&--delay==0)sendView();
        refresh();
    }
    @Override public boolean mouseClicked(double mx,double my,int button){
        boolean used=super.mouseClicked(mx,my,button);
        if(button==0&&selected>=0&&rows[selected].visible&&rows[selected].isMouseOver(mx,my)){
            setFocused(amount);amount.setFocused(true);
        }
        return used;
    }
    @Override public boolean keyPressed(int key,int scancode,int mods){
        if(search.isFocused()&&key!=GLFW.GLFW_KEY_ESCAPE){
            if(key==GLFW.GLFW_KEY_ENTER||key==GLFW.GLFW_KEY_KP_ENTER)sendView();
            else if(key!=GLFW.GLFW_KEY_TAB){search.keyPressed(key,scancode,mods);return true;}
            else return super.keyPressed(key,scancode,mods);
            return true;
        }
        if(amount.isFocused()&&(key==GLFW.GLFW_KEY_ENTER||key==GLFW.GLFW_KEY_KP_ENTER)){submit();return true;}
        return super.keyPressed(key,scancode,mods);
    }
    private static String display(int n){return String.format(Locale.ROOT,"%,d",n);}
    @Override protected void renderLabels(GuiGraphics g,int x,int y){}
    @Override protected void renderBg(GuiGraphics g,float tick,int mx,int my){
        stationFrame(g, StationArt.DRAWER);
        capabilities.render(g,font);
        g.drawString(font,title,leftPos+8,topPos+9,StationUi.INK,false);
        if(menu.page()>0||menu.hasNext())g.drawString(font,"p. "+(menu.page()+1),leftPos+imageWidth-116,topPos+9,StationUi.MUTED,false);
        g.drawString(font,"Item",leftPos+10,topPos+24,StationUi.MUTED,false);
        g.drawString(font,"Stored",leftPos+stockX,topPos+24,StationUi.MUTED,false);
        g.drawString(font,"Free",leftPos+availableX,topPos+24,StationUi.MUTED,false);
        g.drawString(font,"Keep",leftPos+floorX,topPos+24,StationUi.MUTED,false);
        for(int r=0;r<rows.length;r++)if(!menu.item(r).isEmpty()){
            int y=topPos+LIST_Y+r*PITCH+4;
            g.renderItem(menu.item(r),leftPos+8,y-4);
            StationUi.line(g,font,Component.literal(display(menu.stock(r))),leftPos+stockX,y,columnWidth-2,StationUi.INK);
            StationUi.line(g,font,Component.literal(display(menu.available(r))),leftPos+availableX,y,columnWidth-2,StationUi.INK);
            StationUi.line(g,font,Component.literal(display(menu.floor(r))),leftPos+floorX,y,columnWidth-2,StationUi.INK);
        }
        if(menu.item(0).isEmpty())g.drawString(font,"No matching items",leftPos+10,topPos+42,StationUi.MUTED,false);
        g.drawString(font,"Keep stacks",leftPos+9,topPos+192,StationUi.INK,false);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float tick){
        super.render(g,mx,my,tick);
        for(int i=0;i<rows.length;i++)if(rows[i].visible){
            if(rows[i].isMouseOver(mx,my))g.renderTooltip(font,menu.item(i),mx,my);
            else if(mx>=leftPos+stockX&&mx<leftPos+imageWidth-5&&my>=topPos+LIST_Y+i*PITCH&&my<topPos+LIST_Y+(i+1)*PITCH)
                g.renderComponentTooltip(font,java.util.List.of(menu.item(i).getHoverName(),
                    Component.literal(display(menu.stock(i))+" stored items"),
                    Component.literal(display(menu.available(i))+" available to automated work"),
                    Component.literal("Keep "+display(menu.floor(i))+" whole stacks")),mx,my);
        }
    }
}
