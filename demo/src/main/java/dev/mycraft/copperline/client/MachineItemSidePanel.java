package dev.mycraft.copperline.client;

import dev.mycraft.copperline.MachineItemSides.Face;
import dev.mycraft.copperline.MachineItemSides.Mode;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import java.util.*;
import java.util.function.*;

/**
 * Composable face editor. The host supplies synchronized reads and sends changes through its own menu.
 * Mount at the header's screen coordinates. Render its labels using the corresponding local coordinates if the
 * host has translated its graphics pose. Four choices fit on a row; further machine-specific choices wrap.
 */
public final class MachineItemSidePanel<R> {
    public record Role<R>(R id,Component label,Component flow,Component help,int color){}
    private static final Face[] ORDER={Face.LEFT,Face.FRONT,Face.RIGHT,Face.TOP,Face.BACK,Face.BOTTOM};
    private static final int[] ITEM_COLORS={0xff655b53,0xff387459,0xffad622e,0xff426f9a};
    private static Component text(String key,Object... args){return Component.translatable("gui.mycraft.machine_sides."+key,args);}
    private static Component faceName(Face face){return text("face."+face.key());}
    private static Component direction(Direction d){return text("direction."+d.getName());}

    /** Common item-role palette, in the order chosen by the machine. Hints can describe specific valid inputs. */
    public static List<Role<Mode>> itemRoles(List<Mode> allowed,Function<Mode,Component> help){
        return allowed.stream().map(m->new Role<>(m,text("mode."+m.key()),text("flow."+m.key()),help.apply(m),ITEM_COLORS[m.ordinal()])).toList();
    }

    private final Supplier<Direction> front;
    private final Function<Face,R> read;
    private final List<Role<R>> choices;
    private final Map<R,Role<R>> byId=new HashMap<>();
    private final List<Button> roleButtons=new ArrayList<>();
    private final Button[] faceButtons=new Button[ORDER.length];
    private final EnumMap<Face,R> last=new EnumMap<>(Face.class);
    private Direction lastFront;
    private Face selected=Face.FRONT,lastSelection;
    private boolean visible;
    public MachineItemSidePanel(int x,int y,Consumer<Button> add,Supplier<Direction> front,Function<Face,R> read,
                                BiConsumer<Face,R> submit,List<Role<R>> options){
        this.front=front;this.read=read;this.choices=List.copyOf(options);
        if(choices.isEmpty())throw new IllegalArgumentException("A machine needs at least one item side role");
        for(var role:choices)if(byId.put(role.id(),role)!=null)throw new IllegalArgumentException("Repeated item side role");
        for(int i=0;i<ORDER.length;i++){
            Face f=ORDER[i];
            var btn=StationUi.button(faceName(f),b->{selected=f;sync(visible);})
                    .bounds(x+(i%3)*54,y+11+(i/3)*17,52,15).build();
            faceButtons[i]=btn;add.accept(btn);
        }
        for(int i=0;i<choices.size();i++){
            var r=choices.get(i);int row=i/4,col=i%4,n=Math.min(4,choices.size()-row*4),cell=164/n;
            var btn=StationUi.button(r.label(),b->submit.accept(selected,r.id())).bounds(x+col*cell,y+45+row*17,cell-1,16).build();
            btn.setTooltip(Tooltip.create(r.help()));roleButtons.add(btn);add.accept(btn);
        }
        sync(false);
    }
    public void sync(boolean show){
        Direction facing=front.get();boolean dirty=visible!=show||lastFront!=facing||lastSelection!=selected;
        for(Face f:ORDER){R role=read.apply(f);if(!Objects.equals(last.get(f),role)){last.put(f,role);dirty=true;}}
        if(!dirty)return;
        visible=show;lastFront=facing;lastSelection=selected;
        for(int i=0;i<ORDER.length;i++){
            Face f=ORDER[i];Direction d=f.toWorld(facing);Button b=faceButtons[i];
            b.visible=show;b.active=show&&f!=selected;
            StationUi.select(b,f==selected);
            b.setMessage(text("face_label",faceName(f),text("short."+d.getName())));
            b.setTooltip(Tooltip.create(text("face_tip",faceName(f),direction(d),flow(f))));
        }
        for(int i=0;i<choices.size();i++){
            var b=roleButtons.get(i);b.visible=show;b.active=show&&!Objects.equals(last.get(selected),choices.get(i).id());
            StationUi.select(b,Objects.equals(last.get(selected),choices.get(i).id()));
        }
    }
    private Component flow(Face f){var r=byId.get(last.get(f));return r==null?text("unknown"):r.flow();}
    public int height(){return 71+17*((choices.size()-1)/4);}
    public void renderStrips(GuiGraphics g,int x,int y){
        if(!visible)return;
        for(int i=0;i<ORDER.length;i++){
            var r=byId.get(last.get(ORDER[i]));int sx=x+(i%3)*54,sy=y+9+(i/3)*17;
            g.fill(sx,sy,sx+52,sy+2,r==null?0xff655b53:r.color());
        }
    }
    public void renderLabels(GuiGraphics g,Font font,int x,int y,int ink){
        if(!visible)return;
        StationUi.line(g,font,text("front_hint",direction(lastFront)),x+1,y,120,ink);
        StationUi.line(g,font,text("summary",faceName(selected),flow(selected)),x+1,y+height()-9,162,ink);
    }
}
