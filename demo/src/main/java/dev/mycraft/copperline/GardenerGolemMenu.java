package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** The Gardener's screen: its chosen crop and sapling (ghost slots), status and tallies. */
public final class GardenerGolemMenu extends AbstractContainerMenu {
    public static final int CROP_X=16,TREE_X=52,CHOICE_Y=26;
    private final GardenerGolemEntity golem;
    private final BlockPos pos;
    public GardenerGolemMenu(int id,Inventory inv,RegistryFriendlyByteBuf buf){this(id,inv,buf.readBlockPos(),null);}
    public GardenerGolemMenu(int id,Inventory inv,GardenerGolemEntity e){this(id,inv,e.getBlockPos(),e);}
    private GardenerGolemMenu(int id,Inventory inv,BlockPos p,GardenerGolemEntity server){
        super(GardenContent.GARDENER_MENU.get(),id);pos=p;
        golem=server!=null?server:inv.player.level().getBlockEntity(p) instanceof GardenerGolemEntity e?e:null;
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(new Slot(inv,9+row*9+col,12+18*col,137+18*row));
        for(int col=0;col<9;col++)addSlot(new Slot(inv,col,12+18*col,195));
    }
    public GardenerGolemEntity golem(){return golem;}
    public BlockPos pos(){return pos;}
    @Override public boolean stillValid(Player p){return golem!=null&&!golem.isRemoved()&&p.canInteractWithBlock(pos,4);}
    @Override public ItemStack quickMoveStack(Player p,int index){return ItemStack.EMPTY;}
}
