package dev.mycraft.copperline.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import dev.mycraft.copperline.StationNavigationState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;

/**
 * A capability rail, separate from inventory and machine controls. Install one entry per fitted capability;
 * availability is read from the synchronized menu, and opening it still travels through a server action.
 * Selected means "you are here", never "this feature is unavailable". No item slots or menu IDs are owned here.
 */
public final class StationNavigation {
    public static final int WIDTH = 66, GAP = 4, ROW = 20;
    public record Entry(Component label, Component help, BooleanSupplier available,
                        BooleanSupplier selected, Runnable open) {}
    private final int x, preferredY;
    private final List<Entry> entries;
    private final List<Button> buttons = new ArrayList<>();
    private final BooleanSupplier mayNavigate;
    private int y, height = 18;

    public StationNavigation(int x, int y, Consumer<Button> add, BooleanSupplier mayNavigate, List<Entry> entries) {
        this.x = x; this.preferredY = y; this.y = y; this.entries = List.copyOf(entries); this.mayNavigate = mayNavigate;
        for (Entry entry : entries) {
            var button = StationUi.button(entry.label(), b -> entry.open().run()).bounds(x + 2, y + 16, WIDTH - 4, 18)
                    .tooltip(Tooltip.create(entry.help())).build();
            buttons.add(button); add.accept(button);
        }
        sync();
    }

    public static Entry entry(String key, String label, String help, BooleanSupplier available,
                              BooleanSupplier selected, Runnable open) {
        return new Entry(StationUi.text(key, label), StationUi.text(key + ".help", help), available, selected, open);
    }

    /** One ordered capability list for every screen; no screen-specific navigation subsets. */
    public static StationNavigation forStation(int x,int y,Consumer<Button> add,BooleanSupplier mayNavigate,
                                               StationNavigationState state,IntConsumer send){
        var entries=new ArrayList<Entry>();
        for(var destination:StationNavigationState.Destination.values())
            entries.add(entry(destination.key(),destination.label(),destination.help(),
                ()->state.available(destination),()->state.current()==destination,()->send.accept(destination.action())));
        return new StationNavigation(x,y,add,mayNavigate,entries);
    }

    public void sync() {
        int visible = 0;
        for (int i = 0; i < entries.size(); i++) {
            Entry entry = entries.get(i); Button button = buttons.get(i);
            button.visible = entry.available().getAsBoolean();
            boolean selected = entry.selected().getAsBoolean();
            button.active = button.visible && !selected && mayNavigate.getAsBoolean();
            StationUi.select(button, selected);
            if (button.visible) visible++;
        }
        int pitch=layout(visible),row=0;
        for(var button:buttons)if(button.visible){
            button.setY(y+16+pitch*row++);button.setHeight(pitch-2);
        }
    }

    /** Leave the player's FTB controls in place and move only our rail when their live bounds overlap it. */
    private int layout(int rows){
        y=preferredY;height=18+ROW*rows;
        var screen=Minecraft.getInstance().screen;
        if(screen==null)return ROW;
        // At minimum width the last destination shares the left edge with JEI's bottom buttons.
        int bottom=screen.height-(x<50&&net.neoforged.fml.ModList.get().isLoaded("jei")?30:0);
        for(var child:screen.children()){
            // A class-name check keeps this compatibility path safe when the optional sidebar is absent.
            if(!(child instanceof AbstractWidget sidebar)||!sidebar.visible
                    ||!child.getClass().getName().equals("dev.ftb.mods.ftblibrary.sidebar.SidebarGroupGuiButton")
                    ||sidebar.getWidth()<=0||sidebar.getHeight()<=0
                    ||x>=sidebar.getX()+sidebar.getWidth()||x+WIDTH<=sidebar.getX()
                    ||y>=sidebar.getY()+sidebar.getHeight()||y+height<=sidebar.getY())continue;
            for(int pitch=ROW;pitch>=13;pitch--){
                int railHeight=18+pitch*rows;
                int next=clearPosition(railHeight,sidebar,bottom);
                if(next>=0){y=next;height=railHeight;return pitch;}
            }
        }
        if(rows>0&&y+height>bottom){
            int pitch=Math.max(13,(bottom-y-18)/rows);
            height=18+pitch*rows;return pitch;
        }
        return ROW;
    }

    private int clearPosition(int railHeight,AbstractWidget sidebar,int screenHeight){
        int above=sidebar.getY()-GAP-railHeight;
        int below=sidebar.getY()+sidebar.getHeight()+GAP;
        boolean fitsAbove=above>=0, fitsBelow=below+railHeight<=screenHeight;
        if(fitsAbove&&fitsBelow)return Math.abs(preferredY-above)<=Math.abs(preferredY-below)?above:below;
        return fitsAbove?above:fitsBelow?below:-1;
    }

    public Rect2i area() { return new Rect2i(x, y, WIDTH, height); }

    public void render(GuiGraphics g, Font font) {
        // FTB attaches its widget after screen init; measure again before the first frame and after sidebar edits.
        sync();
        StationUi.frame(g, x, y, WIDTH, height, StationArt.NAVIGATION);
        StationUi.line(g, font, StationUi.text("capabilities", "Station"), x + 6, y + 5, WIDTH - 12, StationUi.INK);
    }

    public void renderTooltip(GuiGraphics g, Font font, int mouseX, int mouseY) {
        if (mouseX >= x && mouseX < x + WIDTH && mouseY >= y && mouseY < y + 14)
            g.renderTooltip(font, StationUi.text("capabilities.help",
                    "Views of this workshop. Every view shares the same supplies, fitted capabilities and navigation."), mouseX, mouseY);
    }
}
