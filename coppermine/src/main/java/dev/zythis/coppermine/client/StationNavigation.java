package dev.zythis.coppermine.client;

import java.util.EnumMap;
import dev.zythis.coppermine.StationNavigationState.Destination;
import static dev.zythis.coppermine.StationNavigationState.Destination.*;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import dev.zythis.coppermine.StationNavigationState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;

/** Fixed primary destinations with a short, station-only rail. All actions still use the host menu. */
public final class StationNavigation {
    public static final int WIDTH=66, GAP=4, ROW=18;
    private static final List<Destination> TOP=List.of(RESERVES,FLUIDS,ENGINES,PRODUCTION);
    private static final List<Destination> TASKS=List.of(WORKBENCH,SUPPLIES,BELT_SETTINGS,REFINE,SMELT,GRID,GOLEMS);
    private static final List<Destination> EXTRA=List.of(EQUIPMENT,COMPONENTS,ROUTING,CHANNELS,COMPANION);
    private final EnumMap<Destination,Button> buttons=new EnumMap<>(Destination.class);
    private final StationNavigationState state;
    private final BooleanSupplier mayNavigate;
    private final Button station,more;
    private final int x,preferredY;
    private final boolean compact;
    private int y,height,rows,headerX,portraitBottom,portraitSize;
    private int lastY=-1,lastPitch=-1;
    private Destination refineryTask=REFINE;
    private boolean expanded;
    private int lastMask=-1;
    private Destination lastView;
    private boolean lastEnabled,lastExpanded;
    private static final Component CARRYING=StationUi.text("nav.carrying","Put down the carried item to change view.");

    public static StationNavigation forStation(int x,int y,Consumer<Button> add,BooleanSupplier mayNavigate,
                                               StationNavigationState state,IntConsumer send){
        return new StationNavigation(x,y,add,mayNavigate,state,send);
    }

    private StationNavigation(int x,int top,Consumer<Button> add,BooleanSupplier mayNavigate,
                              StationNavigationState state,IntConsumer send){
        this.x=x;preferredY=y=top;this.state=state;this.mayNavigate=mayNavigate;
        var screen=Minecraft.getInstance().screen;
        compact=top<18||screen!=null&&screen.width<346&&top<69;
        station=StationUi.button(StationUi.text("capabilities","Station"),b->{
            if((state.current()==FLUIDS||state.current()==ENGINES)&&state.available(refineryTask))send.accept(refineryTask.action());
            else if(TOP.contains(state.current()))send.accept(WORKBENCH.action());
            else {expanded=false;sync();}
        }).bounds(x,top,52,16).tooltip(Tooltip.create(Component.literal("Station · show workshop tasks"))).build();
        add.accept(station);
        for(var dest:Destination.values()){
            var label=StationUi.text(dest.key(),dest.label());
            var button=StationUi.button(label,b->send.accept(dest.action())).bounds(x+2,top,WIDTH-4,16)
                .tooltip(Tooltip.create(label.copy().append(" · ").append(StationUi.text(dest.key()+".help",dest.help())))).build();
            buttons.put(dest,button);add.accept(button);
        }
        more=StationUi.button(Component.literal("More…"),b->{expanded=!expanded;sync();})
            .bounds(x+2,top,WIDTH-4,16).tooltip(Tooltip.create(Component.literal("Switch between station tasks and additional controls"))).build();
        add.accept(more);
        // Reserve all five positions even while capabilities are arriving. Short windows use the rail header.
        int[] widths={51,55,44,51,69};
        int offset=headerX=x;
        for(int i=0;i<5;i++){
            var b=i==0?station:buttons.get(TOP.get(i-1));
            if(compact){
                b.setMessage(Component.literal("SRFEP".substring(i,i+1)));
                b.setWidth(13);b.setHeight(15);b.setX(x+i*13);
            }else{
                b.setX(offset);b.setY(top-18);b.setWidth(widths[i]);offset+=widths[i]+1;
            }
        }
        sync();
    }

    public void sync(){
        int mask=state.availableMask();var current=state.current();boolean enabled=mayNavigate.getAsBoolean();
        if(lastView!=current)expanded=EXTRA.contains(current);
        if(current==REFINE||current==SMELT)refineryTask=current;
        if(lastMask==mask&&lastView==current&&lastEnabled==enabled&&lastExpanded==expanded)return;
        lastMask=mask;lastView=current;lastEnabled=enabled;lastExpanded=expanded;
        boolean inside=!TOP.contains(current);
        StationUi.select(station,inside);
        station.active=enabled&&(!inside||expanded)&&mask!=0;
        for(var dest:buttons.keySet()){
            var b=buttons.get(dest);
            b.visible=TOP.contains(dest)||inside&&(expanded?EXTRA:TASKS).contains(dest)&&state.available(dest);
            b.active=b.visible&&enabled&&dest!=current&&state.available(dest);
            StationUi.select(b,dest==current);
            if(b.visible)b.setTooltip(Tooltip.create(help(dest,current,enabled)));
        }
        station.setTooltip(Tooltip.create(enabled||!station.active&&inside?Component.literal("Station · show workshop tasks"):CARRYING));
        more.setTooltip(Tooltip.create(enabled?Component.literal("Switch between station tasks and additional controls"):CARRYING));
        more.visible=inside&&EXTRA.stream().anyMatch(state::available);
        more.active=enabled;
        more.setMessage(Component.literal(expanded?"‹ Tasks":"More…"));
        rows=more.visible?1:0;
        for(var dest:expanded?EXTRA:TASKS)if(buttons.get(dest).visible)rows++;
        lastPitch=-1;
        position();
    }

    /** A grey tab says what would light it (#534), not what it would have opened. */
    private Component help(Destination dest,Destination current,boolean enabled){
        var label=StationUi.text(dest.key(),dest.label()).copy().append(" · ");
        if(dest!=current&&!state.available(dest))return label.append(missing(dest));
        if(dest!=current&&!enabled)return label.append(CARRYING);
        return label.append(StationUi.text(dest.key()+".help",dest.help()));
    }
    private Component missing(Destination dest){
        if(!state.available(RESERVES))return StationUi.text("nav.needs_table","Needs a Project Table.");
        return switch(dest){
            case FLUIDS -> StationUi.text("nav.needs_fluids","Needs an Advanced Refinery, or a Toolmaking Module and a Fluid Tank.");
            // A placed table takes orders with the module alone; a belt's workers dock at its refinery.
            case PRODUCTION -> state.available(REFINE)||state.available(ROUTING)
                ?StationUi.text("nav.needs_coordinator","Needs a Workshop Coordinator.")
                :StationUi.text("nav.needs_refinery_coordinator","Needs an Advanced Refinery and a Workshop Coordinator.");
            default -> StationUi.text("nav.needs_refinery","Needs an Advanced Refinery.");
        };
    }

    /** Leave room for the FTB toolbar and JEI footer even with all six tasks and More fitted.
     * Keep the portrait independent of the selected group, open menu and initial data packets. */
    void position(){
        var screen=Minecraft.getInstance().screen;
        int nextY=preferredY,nextX=x;
        if(screen!=null)for(var child:screen.children()){
            if(!(child instanceof AbstractWidget sidebar)||!sidebar.visible
                    ||!child.getClass().getName().equals("dev.ftb.mods.ftblibrary.sidebar.SidebarGroupGuiButton")
                    ||sidebar.getWidth()<=0||sidebar.getHeight()<=0)continue;
            int right=sidebar.getX()+sidebar.getWidth(),bottom=sidebar.getY()+sidebar.getHeight();
            if(x<right&&x+WIDTH>sidebar.getX()&&preferredY<bottom&&preferredY+150>sidebar.getY())
                nextY=Math.max(nextY,bottom+GAP);
            if(!compact&&x<right&&x+274>sidebar.getX()&&preferredY-18<bottom&&preferredY>sidebar.getY())
                nextX=Math.max(nextX,Math.min(screen.width-274,right+GAP));
        }
        if(headerX!=nextX){
            int dx=nextX-headerX;headerX=nextX;
            station.setX(station.getX()+dx);
            for(var dest:TOP){var b=buttons.get(dest);b.setX(b.getX()+dx);}
        }
        portraitBottom=preferredY+222;
        if(screen!=null)portraitBottom=Math.min(portraitBottom,screen.height-(x<50?30:2));
        int available=portraitBottom-nextY-18-GAP;
        int pitch=Math.clamp((available-WIDTH)/7,13,ROW);
        portraitSize=Math.min(WIDTH,available-7*pitch);
        if(nextY==lastY&&pitch==lastPitch)return;
        y=lastY=nextY;lastPitch=pitch;
        height=18+pitch*rows;
        if(compact){
            station.setY(y);
            for(var dest:TOP)buttons.get(dest).setY(y);
        }
        int row=0;
        for(var dest:expanded?EXTRA:TASKS){
            var b=buttons.get(dest);
            if(b.visible){b.setY(y+16+pitch*row++);b.setHeight(pitch-2);}
        }
        more.setY(y+16+pitch*row);more.setHeight(pitch-2);
    }

    public List<Rect2i> portraitAreas(){
        return portraitSize<32?List.of():List.of(new Rect2i(x+(WIDTH-portraitSize)/2,
            portraitBottom-portraitSize,portraitSize,portraitSize));
    }

    public Rect2i area(){return new Rect2i(x,y,WIDTH,height);}
    public List<Rect2i> areas(){
        return compact?List.of(area()):List.of(area(),new Rect2i(headerX,preferredY-18,274,16));
    }
    public void render(GuiGraphics g,Font font){
        sync();
        if(rows==0)return;
        int header=compact?16:0;
        StationUi.frame(g,x,y+header,WIDTH,height-header,StationArt.NAVIGATION);
        if(!compact)StationUi.line(g,font,Component.literal(expanded?"More":"Station"),x+6,y+5,WIDTH-12,StationUi.INK);
    }
}
