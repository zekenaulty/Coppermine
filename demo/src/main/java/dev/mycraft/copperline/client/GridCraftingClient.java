package dev.mycraft.copperline.client;

import dev.mycraft.copperline.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid="mycraft",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class GridCraftingClient {
    private GridCraftingClient(){}
    @SubscribeEvent public static void screens(RegisterMenuScreensEvent e){e.register(GridCraftingContent.MENU.get(),GridScreen::new);}

    /** The refinery's Craft tab: the grid the crafters allow, Craft and Craft all, and the plant's other tabs. */
    public static final class GridScreen extends StationInventoryScreen<GridCraftingMenu>{
        public GridScreen(GridCraftingMenu m,Inventory inv,Component title){super(m,inv,title);imageWidth=248;imageHeight=282;titleLabelY=-11;inventoryLabelY=GridCraftingMenu.PLAYER_Y-11;}
        private void send(int button){minecraft.gameMode.handleInventoryButtonClick(menu.containerId,button);}
        @Override protected void init(){
            super.init();
            positionStationInventory(0);initStationInventory();
            addRenderableWidget(StationUi.button(StationUi.text("workbench","Workbench"),w->send(GridCraftingMenu.DRAWER))
                    .bounds(leftPos+4,topPos+2,61,14).build());
            String[] names={"Refine","Kiln","Smelt"};int[] xs={67,109,146},widths={40,35,40};
            for(int i=0;i<3;i++){final int b=GridCraftingMenu.TAB+i;addRenderableWidget(StationUi.button(Component.literal(names[i]),w->send(b)).bounds(leftPos+xs[i],topPos+2,widths[i],14).build());}
            var current=addRenderableWidget(StationUi.button(StationUi.text("grid","Craft grid"),w->{})
                    .bounds(leftPos+188,topPos+2,56,14).build());
            current.active=false;StationUi.select(current,true);
            addRenderableWidget(StationUi.button(Component.literal("Craft"),w->send(Screen.hasShiftDown()?GridCraftingMenu.CRAFT_ALL:GridCraftingMenu.CRAFT)).bounds(leftPos+178,topPos+18,64,16)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("gui.mycraft.crafting_grid.craft_hint"))).primary().build());
            addRenderableWidget(StationUi.button(Component.literal("Craft all"),w->send(GridCraftingMenu.CRAFT_ALL)).bounds(leftPos+178,topPos+36,64,16).build());
            addRenderableWidget(StationUi.button(Component.literal("− Crafter"),w->send(GridCraftingMenu.REMOVE_CRAFTER)).bounds(leftPos+178,topPos+130,64,14)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("gui.mycraft.crafting_grid.remove_hint"))).build());
        }
        private static void well(GuiGraphics g,int x,int y,boolean live){
            StationUi.slot(g,x+1,y+1,live);
        }
        @Override protected void renderBg(GuiGraphics g,float dt,int mx,int my){
            StationUi.frame(g,leftPos,topPos,imageWidth,imageHeight);
            renderStationInventory(g);
            int n=menu.size();
            // The whole nine by nine frame, with the cells the crafters fill lit up.
            g.fill(leftPos+GridCraftingMenu.GRID_X-3,topPos+GridCraftingMenu.GRID_Y-3,leftPos+GridCraftingMenu.GRID_X+18*GridCrafting.MAX+1,topPos+GridCraftingMenu.GRID_Y+18*GridCrafting.MAX+1,0xff334c49);
            for(int r=0;r<GridCrafting.MAX;r++)for(int c=0;c<GridCrafting.MAX;c++)well(g,leftPos+GridCraftingMenu.GRID_X+18*c-1,topPos+GridCraftingMenu.GRID_Y+18*r-1,r<n&&c<n);
            for(int i=0;i<AdvancedRefineryEntity.CRAFT_OUT;i++)well(g,leftPos+GridCraftingMenu.OUT_X+18*(i%2)-1,topPos+GridCraftingMenu.OUT_Y+18*(i/2)-1,true);
            for(var slot:menu.slots)if(slot.isActive()&&slot.index>=GridCraftingMenu.PLAYER_FIRST&&slot.index<GridCraftingMenu.SLOT_COUNT)
                well(g,leftPos+slot.x-1,topPos+slot.y-1,true);
            // Progress: a bar that fills while the crafters work.
            StationUi.progress(g,leftPos+178,topPos+58,64,6,menu.runs()>0?menu.progress()/1000.0:0,StationUi.SUCCESS);
        }
        @Override protected void renderLabels(GuiGraphics g,int mx,int my){
            g.drawString(font,title,titleLabelX,titleLabelY,StationUi.INK,false);
            int n=menu.size(),x=178,ink=0xff3b2a1c;
            g.drawString(font,n+"×"+n+" grid",x,112,ink,false);
            g.drawString(font,menu.crafters()+" crafters",x,121,ink,false);
            String drive=menu.overstressed()?"Overloaded":menu.rpm()==0?"No rotation":menu.runs()>0?"Crafting":"Ready";
            StationUi.line(g,font,Component.literal(drive),x,151,64,ink);
            StationUi.line(g,font,Component.literal(menu.rpm()+" RPM"),x,163,64,StationUi.MUTED);
            if(menu.runs()>0)StationUi.line(g,font,Component.literal(menu.progress()/10+"% / "+menu.runs()+" left"),x,175,64,StationUi.MUTED);
            if(n<menu.maxSize()){
                g.drawString(font,"Next: "+(n+1)+"×"+(n+1),x,195,ink,false);
                g.drawString(font,GridCrafting.crafters(n+1)+" crafters",x,206,StationUi.MUTED,false);
            }
        }
        @Override public void render(GuiGraphics g,int mx,int my,float dt){super.render(g,mx,my,dt);renderTooltip(g,mx,my);}
    }
}
