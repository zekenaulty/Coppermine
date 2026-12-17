package dev.mycraft.copperline;

import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

/** Existing table faces keep their behavior; Products includes every completed process destination. */
final class RefineryItemPort implements IItemHandler {
    private final AdvancedRefineryEntity refinery;
    private final Direction side;
    private final ProjectTableItemPort table;
    private final boolean automated;

    RefineryItemPort(AdvancedRefineryEntity refinery,Direction side){this(refinery,side,false);}
    RefineryItemPort(AdvancedRefineryEntity refinery,Direction side,boolean automated){
        this.refinery=refinery;this.side=side==null?Direction.UP:side;this.automated=automated;
        table=new ProjectTableItemPort(refinery.table(),this.side,automated);
    }
    private boolean live(){
        var level=refinery.getLevel();var pos=refinery.getBlockPos();
        return !refinery.isRemoved()&&level!=null&&level.hasChunkAt(pos)&&level.getBlockEntity(pos)==refinery;
    }
    private boolean products(){return refinery.table().sideMode(side)==ProjectTableEntity.PortMode.PRODUCTS;}
    private boolean valid(int slot){return live()&&slot>=0&&slot<getSlots();}
    @Override public int getSlots(){return !live()?0:products()?refinery.productSlots():table.getSlots();}
    @Override public ItemStack getStackInSlot(int slot){
        return !valid(slot)?ItemStack.EMPTY:products()?refinery.takeProduct(slot,Item.ABSOLUTE_MAX_STACK_SIZE,true):table.getStackInSlot(slot);
    }
    @Override public ItemStack insertItem(int slot,ItemStack stack,boolean simulate){
        return !valid(slot)||products()?stack:table.insertItem(slot,stack,simulate);
    }
    @Override public ItemStack extractItem(int slot,int amount,boolean simulate){
        return !valid(slot)||amount<=0?ItemStack.EMPTY:products()?refinery.takeProduct(slot,amount,simulate,automated):table.extractItem(slot,amount,simulate);
    }
    @Override public int getSlotLimit(int slot){return !valid(slot)?0:products()?Item.ABSOLUTE_MAX_STACK_SIZE:table.getSlotLimit(slot);}
    @Override public boolean isItemValid(int slot,ItemStack stack){return valid(slot)&&!products()&&table.isItemValid(slot,stack);}
}
