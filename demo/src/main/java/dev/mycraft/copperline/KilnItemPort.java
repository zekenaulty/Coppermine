package dev.mycraft.copperline;

import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.wrapper.SidedInvWrapper;

/** Expose only the face's standard operations, never an unrestricted raw slot setter. */
final class KilnItemPort implements IItemHandler {
    private final IntegratedKilnEntity kiln;
    private final Direction face;
    private final SidedInvWrapper sided;
    KilnItemPort(IntegratedKilnEntity kiln,Direction face){this.kiln=kiln;this.face=face;this.sided=new SidedInvWrapper(kiln,face);}
    public int getSlots(){return kiln.isRemoved()?0:sided.getSlots();}
    private boolean valid(int i){return i>=0&&i<getSlots();}
    public ItemStack getStackInSlot(int i){return valid(i)?sided.getStackInSlot(i):ItemStack.EMPTY;}
    public ItemStack insertItem(int i,ItemStack stack,boolean simulate){return valid(i)?sided.insertItem(i,stack,simulate):stack;}
    public ItemStack extractItem(int i,int n,boolean simulate){return n>0&&valid(i)?sided.extractItem(i,n,simulate):ItemStack.EMPTY;}
    public int getSlotLimit(int i){return valid(i)?sided.getSlotLimit(i):0;}
    public boolean isItemValid(int i,ItemStack stack){
        return valid(i)&&kiln.canPlaceItemThroughFace(SidedInvWrapper.getSlot(kiln,i,face),stack,face);
    }
}
