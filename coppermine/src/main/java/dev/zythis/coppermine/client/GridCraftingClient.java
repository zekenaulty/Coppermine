package dev.zythis.coppermine.client;

import dev.zythis.coppermine.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid="coppermine",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class GridCraftingClient {
    private GridCraftingClient(){}
    @SubscribeEvent public static void screens(RegisterMenuScreensEvent e){e.register(GridCraftingContent.MENU.get(),GridScreen::new);}

    /** The refinery's Craft tab: the grid the crafters allow, Craft and Craft all, and the plant's other tabs. */
    public static final class GridScreen extends StationInventoryScreen<GridCraftingMenu>{
        private StationNavigation capabilities;
        private Button installCrafter,removeCrafter;
        @Override protected StationNavigation navigation() { return capabilities; }
        public GridScreen(GridCraftingMenu m,Inventory inv,Component title){super(m,inv,title);imageWidth=248;imageHeight=267;titleLabelY=5;inventoryLabelY=GridCraftingMenu.PLAYER_Y-11;}
        private void send(int button){minecraft.gameMode.handleInventoryButtonClick(menu.containerId,button);}
        @Override protected void init(){
            super.init();
            positionStationInventory();initStationInventory();
            capabilities=StationNavigation.forStation(leftPos-StationNavigation.WIDTH-StationNavigation.GAP,topPos,
                this::addRenderableWidget,()->menu.getCarried().isEmpty(),menu.navigation(),this::send);
            addRenderableWidget(StationUi.button(Component.literal("Craft"),w->send(Screen.hasShiftDown()?GridCraftingMenu.CRAFT_ALL:GridCraftingMenu.CRAFT)).bounds(leftPos+178,topPos+18,64,16)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("gui.coppermine.crafting_grid.craft_hint"))).primary().build());
            addRenderableWidget(StationUi.button(Component.literal("Craft all"),w->send(GridCraftingMenu.CRAFT_ALL)).bounds(leftPos+178,topPos+36,64,16).build());
            installCrafter=addRenderableWidget(StationUi.button(Component.literal("Fit"),w->send(Screen.hasShiftDown()?GridCraftingMenu.INSTALL_CRAFTER_BULK:GridCraftingMenu.INSTALL_CRAFTER)).bounds(leftPos+178,topPos+130,31,14)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal("Pick up Mechanical Crafters and click to install (hold Shift to fit stack)."))).build());
            removeCrafter=addRenderableWidget(StationUi.button(Component.literal("Eject"),w->send(GridCraftingMenu.REMOVE_CRAFTER)).bounds(leftPos+211,topPos+130,31,14)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("gui.coppermine.crafting_grid.remove_hint"))).build());
            sync();
        }
        private void sync(){
            capabilities.sync();
            var carried=menu.getCarried();
            installCrafter.active=!carried.isEmpty()&&com.simibubi.create.AllBlocks.MECHANICAL_CRAFTER.isIn(carried)&&menu.crafters()<AdvancedRefineryEntity.crafterCap();
            removeCrafter.active=carried.isEmpty()&&menu.crafters()>0;
        }
        public java.util.List<net.minecraft.client.renderer.Rect2i> capabilityAreas(){
            return withStationInventoryArea(capabilities==null?java.util.List.of():capabilities.areas());
        }
        @Override protected void containerTick(){super.containerTick();sync();}
        private static void well(GuiGraphics g,int x,int y,boolean live){
            StationUi.slot(g,x+1,y+1,live);
        }
        @Override protected void renderBg(GuiGraphics g,float dt,int mx,int my){
            sync();
            stationFrame(g, StationArt.GRID);
            capabilities.render(g,font);renderStationInventory(g);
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
