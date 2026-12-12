package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;

/**
 * The refinery's crafting grid: up to nine by nine cells (only the square the crafters fill takes items), four output
 * slots, and Craft / Craft all. Items left in the grid stay there, as on Create's crafters.
 */
public final class GridCraftingMenu extends AbstractContainerMenu {
    public static final int GRID_X=8,GRID_Y=18,OUT_X=204,OUT_Y=72,PLAYER_Y=200;
    public static final int OUT_FIRST=GridCrafting.CELLS,PLAYER_FIRST=OUT_FIRST+AdvancedRefineryEntity.CRAFT_OUT,SLOT_COUNT=PLAYER_FIRST+36;
    public static final int CRAFT=0,CRAFT_ALL=1,REMOVE_CRAFTER=2,DRAWER=3,TAB=10;
    private final AdvancedRefineryEntity refinery;
    private final BlockPos pos;
    private final ContainerData data;
    public GridCraftingMenu(int id,Inventory inv,RegistryFriendlyByteBuf buf){this(id,inv,buf.readBlockPos(),null);}
    public GridCraftingMenu(int id,Inventory inv,AdvancedRefineryEntity e){this(id,inv,e.getBlockPos(),e);}
    private GridCraftingMenu(int id,Inventory inv,BlockPos at,AdvancedRefineryEntity e){
        super(GridCraftingContent.MENU.get(),id);refinery=e;pos=at;
        data=e==null?new SimpleContainerData(7):new ContainerData(){
            public int get(int i){return switch(i){case 0->e.gridSize();case 1->e.crafters();case 2->e.craftProgress();case 3->e.craftRuns();
                case 4->Math.round(Math.abs(e.getSpeed()));case 5->e.isOverStressed()?1:0;default->CopperlineConfig.gridMax();};}
            public void set(int i,int v){}public int getCount(){return 7;}
        };
        var grid=e==null?new ItemStackHandler(GridCrafting.CELLS):e.craftGrid;
        for(int i=0;i<GridCrafting.CELLS;i++){final int row=i/GridCrafting.MAX,col=i%GridCrafting.MAX;
            addSlot(new SlotItemHandler(grid,i,GRID_X+18*col,GRID_Y+18*row){
                @Override public boolean isActive(){return row<size()&&col<size();}
                @Override public boolean mayPlace(ItemStack s){return isActive();}
            });}
        var out=e==null?new ItemStackHandler(AdvancedRefineryEntity.CRAFT_OUT):e.craftOut;
        for(int i=0;i<AdvancedRefineryEntity.CRAFT_OUT;i++)addSlot(new SlotItemHandler(out,i,OUT_X+18*(i%2),OUT_Y+18*(i/2)){
            @Override public boolean mayPlace(ItemStack s){return false;}
        });
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(new Slot(inv,9+row*9+col,GRID_X+18*col,PLAYER_Y+18*row));
        for(int col=0;col<9;col++)addSlot(new Slot(inv,col,GRID_X+18*col,PLAYER_Y+58));
        addDataSlots(data);
    }
    public int size(){return data.get(0);}
    public int crafters(){return data.get(1);}
    public int progress(){return data.get(2);}
    public int runs(){return data.get(3);}
    public int rpm(){return data.get(4);}
    public boolean overstressed(){return data.get(5)!=0;}
    public int maxSize(){return data.get(6);}
    @Override public boolean stillValid(Player p){
        return refinery==null?p.level().isClientSide:!refinery.isRemoved()&&refinery.gridFitted()&&net.minecraft.world.Container.stillValidBlockEntity(refinery,p)&&refinery.table().canOpen(p);
    }
    @Override public boolean clickMenuButton(Player p,int button){
        if(!(p instanceof ServerPlayer sp)||!stillValid(p)||p.containerMenu!=this||!IntegrationContent.mayModify(sp,pos,InteractionHand.MAIN_HAND))return false;
        if(button==CRAFT||button==CRAFT_ALL){var why=refinery.craft(button==CRAFT_ALL);if(why!=null)sp.displayClientMessage(net.minecraft.network.chat.Component.literal(why),true);broadcastChanges();return true;}
        if(button==REMOVE_CRAFTER){
            if(!getCarried().isEmpty())return false;
            if(refinery.removeCrafter())sp.getInventory().placeItemBackInInventory(com.simibubi.create.AllBlocks.MECHANICAL_CRAFTER.asStack());
            else sp.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.mycraft.crafting_grid.clear_edge"),true);
            broadcastChanges();return true;
        }
        if(!getCarried().isEmpty())return false;
        if(button==DRAWER){sp.openMenu(refinery.table(),pos);return true;}
        if(button>=TAB&&button<TAB+3){AdvancedWorksContent.openPlant(sp,refinery,button-TAB);return true;}
        return false;
    }
    @Override public ItemStack quickMoveStack(Player p,int index){
        if(!stillValid(p)||index<0||index>=SLOT_COUNT)return ItemStack.EMPTY;
        var slot=slots.get(index);var s=slot.getItem();if(s.isEmpty())return ItemStack.EMPTY;var copy=s.copy();
        if(index<PLAYER_FIRST){if(!moveItemStackTo(s,PLAYER_FIRST,SLOT_COUNT,true))return ItemStack.EMPTY;}
        else return ItemStack.EMPTY; // placing is by hand: the grid's shape is the recipe
        if(s.isEmpty())slot.set(ItemStack.EMPTY);else slot.setChanged();
        return copy;
    }
}
