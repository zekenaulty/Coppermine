package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;

/**
 * A pot's screen: its locked plant (a ghost slot), seed, soil and bone meal, its output tray, water and growth.
 * The client reads the pot itself, which the server keeps in sync.
 */
public final class GardenPotMenu extends AbstractContainerMenu {
    public static final int LOCK_X=8,LOCK_Y=20, SEED_X=36, SOIL_X=58, FEED_X=80, ROW_Y=20, OUT_X=116, OUT_Y=20;
    private final GardenPotEntity pot;
    private final BlockPos pos;
    /** Water, growth and growth needed, synced every tick while the screen is open. */
    private final net.minecraft.world.inventory.ContainerData data;
    public GardenPotMenu(int id,Inventory inv,RegistryFriendlyByteBuf buf){this(id,inv,buf.readBlockPos(),null);}
    public GardenPotMenu(int id,Inventory inv,GardenPotEntity pot){this(id,inv,pot.getBlockPos(),pot);}
    private GardenPotMenu(int id,Inventory inv,BlockPos p,GardenPotEntity server){
        super(GardenContent.POT_MENU.get(),id);pos=p;
        pot=server!=null?server:inv.player.level().getBlockEntity(p) instanceof GardenPotEntity e?e:null;
        data=server==null?new net.minecraft.world.inventory.SimpleContainerData(3):new net.minecraft.world.inventory.ContainerData(){
            public int get(int i){return switch(i){case 0->server.water();case 1->server.growth();default->server.required();};}
            public void set(int i,int v){}
            public int getCount(){return 3;}
        };
        addDataSlots(data);
        var items=pot!=null?pot.inventory():new net.neoforged.neoforge.items.ItemStackHandler(GardenPotEntity.SLOTS);
        addSlot(new SlotItemHandler(items,GardenPotEntity.SEED,SEED_X,ROW_Y));
        addSlot(new SlotItemHandler(items,GardenPotEntity.SOIL,SOIL_X,ROW_Y));
        addSlot(new SlotItemHandler(items,GardenPotEntity.FERTILIZER,FEED_X,ROW_Y));
        for(int i=0;i<GardenPotEntity.OUTS;i++)addSlot(new SlotItemHandler(items,GardenPotEntity.OUT+i,OUT_X+18*(i%3),OUT_Y+18*(i/3)){
            @Override public boolean mayPlace(ItemStack s){return false;}
        });
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(new Slot(inv,9+row*9+col,8+18*col,104+18*row));
        for(int col=0;col<9;col++)addSlot(new Slot(inv,col,8+18*col,162));
    }
    public GardenPotEntity pot(){return pot;}
    public BlockPos pos(){return pos;}
    public int water(){return data.get(0);}
    public float progress(){int need=data.get(2);return need<=0||pot==null||!pot.planted()?0:Math.min(1f,data.get(1)/(float)need);}
    @Override public boolean stillValid(Player p){return pot!=null&&!pot.isRemoved()&&p.canInteractWithBlock(pos,4);}
    private static final int POT_SLOTS=3+GardenPotEntity.OUTS;
    @Override public ItemStack quickMoveStack(Player p,int index){
        var slot=slots.get(index);if(!slot.hasItem())return ItemStack.EMPTY;
        var stack=slot.getItem();var before=stack.copy();
        if(index<POT_SLOTS){if(!moveItemStackTo(stack,POT_SLOTS,slots.size(),true))return ItemStack.EMPTY;}
        else if(!moveItemStackTo(stack,0,3,false))return ItemStack.EMPTY;
        if(stack.isEmpty())slot.setByPlayer(ItemStack.EMPTY);else slot.setChanged();
        return before;
    }
}
