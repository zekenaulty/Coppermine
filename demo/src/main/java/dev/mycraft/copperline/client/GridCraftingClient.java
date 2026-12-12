package dev.mycraft.copperline.client;

import dev.mycraft.copperline.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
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
    public static final class GridScreen extends AbstractContainerScreen<GridCraftingMenu>{
        public GridScreen(GridCraftingMenu m,Inventory inv,Component title){super(m,inv,title);imageWidth=248;imageHeight=282;titleLabelY=-11;inventoryLabelY=GridCraftingMenu.PLAYER_Y-11;}
        private void send(int button){minecraft.gameMode.handleInventoryButtonClick(menu.containerId,button);}
        @Override protected void init(){
            super.init();
            String[] names={"Plant","Kiln","Smelt"};
            for(int i=0;i<3;i++){final int b=GridCraftingMenu.TAB+i;addRenderableWidget(Button.builder(Component.literal(names[i]),w->send(b)).bounds(leftPos+4+35*i,topPos+3,34,13).build());}
            addRenderableWidget(Button.builder(Component.literal("Craft"),w->send(Screen.hasShiftDown()?GridCraftingMenu.CRAFT_ALL:GridCraftingMenu.CRAFT)).bounds(leftPos+178,topPos+18,64,16)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("gui.mycraft.crafting_grid.craft_hint"))).build());
            addRenderableWidget(Button.builder(Component.literal("Craft all"),w->send(GridCraftingMenu.CRAFT_ALL)).bounds(leftPos+178,topPos+36,64,16).build());
            addRenderableWidget(Button.builder(Component.literal("− Crafter"),w->send(GridCraftingMenu.REMOVE_CRAFTER)).bounds(leftPos+178,topPos+130,64,14)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("gui.mycraft.crafting_grid.remove_hint"))).build());
            addRenderableWidget(Button.builder(Component.literal("Drawer"),w->send(GridCraftingMenu.DRAWER)).bounds(leftPos+178,topPos+148,64,14).build());
        }
        private static void well(GuiGraphics g,int x,int y,boolean live){
            g.fill(x,y,x+18,y+18,live?0xff655e4d:0xff4a463c);g.fill(x+1,y+1,x+17,y+17,live?0xffa8997c:0xff5d574a);
            if(live){g.fill(x+1,y+1,x+17,y+2,0xff766d5b);g.fill(x+1,y+16,x+17,y+17,0xffe1d0ab);}
        }
        @Override protected void renderBg(GuiGraphics g,float dt,int mx,int my){
            g.fill(leftPos,topPos,leftPos+imageWidth,topPos+imageHeight,0xffc9b88f);
            int n=menu.size();
            // The whole nine by nine frame, with the cells the crafters fill lit up.
            g.fill(leftPos+GridCraftingMenu.GRID_X-3,topPos+GridCraftingMenu.GRID_Y-3,leftPos+GridCraftingMenu.GRID_X+18*GridCrafting.MAX+1,topPos+GridCraftingMenu.GRID_Y+18*GridCrafting.MAX+1,0xff334c49);
            for(int r=0;r<GridCrafting.MAX;r++)for(int c=0;c<GridCrafting.MAX;c++)well(g,leftPos+GridCraftingMenu.GRID_X+18*c-1,topPos+GridCraftingMenu.GRID_Y+18*r-1,r<n&&c<n);
            for(int i=0;i<AdvancedRefineryEntity.CRAFT_OUT;i++)well(g,leftPos+GridCraftingMenu.OUT_X+18*(i%2)-1,topPos+GridCraftingMenu.OUT_Y+18*(i/2)-1,true);
            for(var slot:menu.slots)if(slot.index>=GridCraftingMenu.PLAYER_FIRST)well(g,leftPos+slot.x-1,topPos+slot.y-1,true);
            // Progress: a bar that fills while the crafters work.
            int bx=leftPos+178,by=topPos+58;g.fill(bx,by,bx+64,by+6,0xff4f605c);
            if(menu.runs()>0)g.fill(bx,by,bx+64*menu.progress()/1000,by+6,0xffffd27a);
        }
        @Override protected void renderLabels(GuiGraphics g,int mx,int my){
            super.renderLabels(g,mx,my);
            int n=menu.size(),x=178,ink=0xff3b2a1c;
            g.drawString(font,n+"×"+n+" grid",x,112,ink,false);
            g.drawString(font,menu.crafters()+" crafters",x,121,ink,false);
            String drive=menu.overstressed()?"Overstressed":menu.rpm()==0?"Needs rotation":menu.runs()>0?"Crafting "+menu.runs()+" · "+menu.progress()/10+"%":menu.rpm()+" RPM";
            g.drawString(font,drive,x,166,ink,false);
            if(n<menu.maxSize())g.drawString(font,"Next: "+GridCrafting.crafters(n+1)+" for "+(n+1)+"×"+(n+1),x,178,0xff5a4a36,false);
        }
        @Override public void render(GuiGraphics g,int mx,int my,float dt){super.render(g,mx,my,dt);renderTooltip(g,mx,my);}
    }
}
