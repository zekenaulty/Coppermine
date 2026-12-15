package dev.mycraft.copperline.client;

import dev.mycraft.copperline.RefineryOverflow;
import dev.mycraft.copperline.RefineryOverflow.Mode;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Shared Refine and Quarry controls. Page through blocked lines first, then cumulative disposal totals. */
final class OverflowPanel {
    private final RefineryOverflow.View view;
    private final int x,y;
    private final boolean quarry;
    private final Button[] choices=new Button[3];
    private final Button previous,next;
    private final List<String> rows=new ArrayList<>();
    private CompoundTag displayed;
    private int page;

    OverflowPanel(int x,int y,boolean quarry,RefineryOverflow.View view,Consumer<Button> add,IntConsumer send){
        this.x=x;this.y=y;this.quarry=quarry;this.view=view;
        int left=x-2;
        int[] widths={26,64,88};
        for(var mode:Mode.values()){
            int i=mode.ordinal();
            var help=Component.translatable("gui.mycraft.overflow."+mode.name().toLowerCase(java.util.Locale.ROOT)+".help");
            choices[i]=StationUi.button(mode.label(),b->send.accept(mode.button()))
                    .bounds(left,y,widths[i],16).tooltip(Tooltip.create(help)).build();
            add.accept(choices[i]);left+=widths[i]+1;
        }
        previous=StationUi.button(Component.literal("<"),b->page=Math.max(0,page-1)).bounds(x+159,y+69,16,14).build();
        next=StationUi.button(Component.literal(">"),b->page++).bounds(x+159,y+85,16,14).build();
        add.accept(previous);add.accept(next);
    }

    private static String name(String id){
        var key=ResourceLocation.tryParse(id);
        return key==null?id:BuiltInRegistries.ITEM.getOptional(key).map(i->i.getDescription().getString()).orElse(id);
    }
    void sync(boolean visible,boolean editable){
        for(var mode:Mode.values()){
            var button=choices[mode.ordinal()];
            button.visible=visible;
            button.active=visible&&editable&&view.mode()!=mode;
            StationUi.select(button,view.mode()==mode);
        }
        var data=view.data();
        if(displayed!=data){
            displayed=data;rows.clear();
            for(var entry:data.getList("Blocked",10)){
                var line=(CompoundTag)entry;
                rows.add(line.getString("Line")+" · "+line.getInt("Held")+" × "+name(line.getString("Item")));
                long count=line.getLong("Stored");
                rows.add(count>0?count+" / "+line.getInt("Capacity")+(quarry?" · drain outlet":" · fit Matrix")
                        :line.getInt("Slots")+" slots full"+(quarry?" · drain outlet":" · add drawer"));
            }
            if(data.getLong("LastStored")>0)
                rows.add("At loss · "+data.getLong("LastStored")+" / "+data.getInt("LastCapacity")+(quarry?" in trays":" in group"));
            var lost=data.getCompound("Discarded");
            for(var id:lost.getAllKeys().stream().sorted().toList())rows.add(name(id)+" × "+lost.getLong(id)+" lost");
            if(rows.isEmpty())rows.add("No blocked lines or losses");
        }
        page=Math.min(page,(rows.size()-1)/3);
        previous.visible=next.visible=visible&&rows.size()>3;
        previous.active=page>0;next.active=(page+1)*3<rows.size();
    }

    void render(GuiGraphics g,Font font,int mx,int my){
        var data=view.data();
        StationUi.panel(g,x,y+18,176,84);
        var mode=view.mode();
        String summary=switch(mode){
            case STOP->"No material is discarded";
            case EXCESS->"Keep new drops · void excess";
            case ALL->"Rare drops can be lost!";
        };
        line(g,font,summary,22,mode==Mode.ALL?StationUi.WARNING:StationUi.PANEL_TEXT,168);
        String module=data.getBoolean("Installed")?"Fitted":"Absent";
        String status=data.getBoolean("Active")?"active":"inactive";
        line(g,font,"Reclamation · "+module+" · "+status,34,StationUi.PANEL_TEXT,168);
        line(g,font,"XP credited  "+data.getLong("RecoveredXP"),45,StationUi.SUCCESS,168);
        String last=data.contains("LastDiscard")?data.getInt("LastCount")+" × "+name(data.getString("LastDiscard")):"none";
        line(g,font,"Last loss · "+last,56,StationUi.WARNING,168);
        for(int i=0;i<3&&page*3+i<rows.size();i++)
            line(g,font,rows.get(page*3+i),69+11*i,StationUi.PANEL_TEXT,next.visible?151:168);
        if(mx<x||mx>=x+176||my<y+18||my>=y+102)return;
        var details=new ArrayList<Component>();
        if(my<y+55){
            details.add(Component.literal("Recovery requires a running, powered Work Belt."));
            details.add(Component.literal("1 XP per "+data.getInt("Cost")+" fresh source losses, at most once per "+data.getInt("Ticks")+" ticks."));
            details.add(Component.literal("Held products and paid jobs earn no XP."));
        }else if(mx<x+159){
            int row=page*3+(my-y-69)/11;
            if(my>=y+69&&(row>=rows.size()||font.width(rows.get(row))<=(next.visible?151:168)))return;
            details.add(Component.literal("Last loss · "+last));
            for(int i=page*3;i<Math.min(rows.size(),page*3+3);i++)details.add(Component.literal(rows.get(i)));
            if(!quarry)details.add(Component.literal("Storage Matrices raise capacity. Drawers add groups."));
        }
        if(!details.isEmpty())g.renderComponentTooltip(font,details,mx,my);
    }

    private void line(GuiGraphics g,Font font,String text,int offset,int color,int width){
        StationUi.line(g,font,Component.literal(text),x+4,y+offset,width,color);
    }
}
