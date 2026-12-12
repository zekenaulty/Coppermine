package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** The Gardener's screen: its chosen crop and sapling (ghost slots), its hoe and shears, status and tallies. */
public final class GardenerGolemMenu extends AbstractContainerMenu {
    public static final int CROP_X=16,TREE_X=52,CHOICE_Y=26,HOE_X=130,SHEARS_X=156,TOOLS_FIRST=36;
    private final GardenerGolemEntity golem;
    private final BlockPos pos;
    public GardenerGolemMenu(int id,Inventory inv,RegistryFriendlyByteBuf buf){this(id,inv,buf.readBlockPos(),null);}
    public GardenerGolemMenu(int id,Inventory inv,GardenerGolemEntity e){this(id,inv,e.getBlockPos(),e);}
    private GardenerGolemMenu(int id,Inventory inv,BlockPos p,GardenerGolemEntity server){
        super(GardenContent.GARDENER_MENU.get(),id);pos=p;
        golem=server!=null?server:inv.player.level().getBlockEntity(p) instanceof GardenerGolemEntity e?e:null;
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(new Slot(inv,9+row*9+col,12+18*col,137+18*row));
        for(int col=0;col<9;col++)addSlot(new Slot(inv,col,12+18*col,195));
        var tools=golem!=null?golem.tools:new net.neoforged.neoforge.items.ItemStackHandler(2);
        addSlot(new net.neoforged.neoforge.items.SlotItemHandler(tools,GardenerGolemEntity.HOE,HOE_X,CHOICE_Y));
        addSlot(new net.neoforged.neoforge.items.SlotItemHandler(tools,GardenerGolemEntity.SHEARS,SHEARS_X,CHOICE_Y));
    }
    public GardenerGolemEntity golem(){return golem;}
    public BlockPos pos(){return pos;}
    @Override public boolean stillValid(Player p){return golem!=null&&!golem.isRemoved()&&p.canInteractWithBlock(pos,4);}
    @Override public ItemStack quickMoveStack(Player p,int index){
        var slot=slots.get(index);if(!slot.hasItem())return ItemStack.EMPTY;var s=slot.getItem();var copy=s.copy();
        if(index>=TOOLS_FIRST){if(!moveItemStackTo(s,0,TOOLS_FIRST,true))return ItemStack.EMPTY;}
        else if(!moveItemStackTo(s,TOOLS_FIRST,TOOLS_FIRST+2,false))return ItemStack.EMPTY;
        if(s.isEmpty())slot.set(ItemStack.EMPTY);else slot.setChanged();return copy;
    }
}
