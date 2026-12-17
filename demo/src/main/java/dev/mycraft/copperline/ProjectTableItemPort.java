package dev.mycraft.copperline;

import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import static dev.mycraft.copperline.ProjectTableEntity.PortMode.*;

/** A world-face view. Even previously obtained handles obey the table's current facing and settings. */
final class ProjectTableItemPort implements IItemHandler {
    private final ProjectTableEntity table;
    private final Direction side;
    private final boolean automated;
    ProjectTableItemPort(ProjectTableEntity table,Direction side) {
        this(table,side,false);
    }
    /** An automated view is the station's own direct transfer (#159): it spends only stock above the drawer reserves. */
    ProjectTableItemPort(ProjectTableEntity table,Direction side,boolean automated) {
        this.table=table; this.side=side; this.automated=automated;
    }
    private ProjectTableEntity.PortMode mode() {
        return table.isRemoved()?DISABLED:table.sideMode(side);
    }
    @Override public int getSlots() {
        return switch(mode()) { case CRAFTED_OUTPUT -> 1; case DISABLED, PRODUCTS -> 0; default -> table.drawerSlots(); };
    }
    private boolean drawerSlot(int slot) { return slot>=0 && slot<table.drawerSlots(); }
    @Override public ItemStack getStackInSlot(int slot) {
        return switch(mode()) {
            case STORAGE, INPUT -> drawerSlot(slot)?table.drawerPreview(ProjectTableEntity.GRID+slot):ItemStack.EMPTY;
            case CRAFTED_OUTPUT -> slot==0?ProjectAutoCraft.peek(table):ItemStack.EMPTY;
            case DISABLED, PRODUCTS -> ItemStack.EMPTY;
        };
    }
    @Override public ItemStack insertItem(int slot,ItemStack stack,boolean simulate) {
        var mode=mode();
        return (mode==INPUT || mode==STORAGE) && drawerSlot(slot)?table.depositDrawer(ProjectTableEntity.GRID+slot,stack,simulate):stack;
    }
    @Override public ItemStack extractItem(int slot,int amount,boolean simulate) {
        if(amount<=0) return ItemStack.EMPTY;
        return switch(mode()) {
            case STORAGE -> !drawerSlot(slot)?ItemStack.EMPTY:automated?table.withdrawAutomated(ProjectTableEntity.GRID+slot,amount,simulate)
                    :table.withdrawDrawer(ProjectTableEntity.GRID+slot,amount,simulate);
            case CRAFTED_OUTPUT -> slot==0?ProjectAutoCraft.extract(table,amount,simulate):ItemStack.EMPTY;
            default -> ItemStack.EMPTY;
        };
    }
    @Override public boolean isItemValid(int slot,ItemStack stack) {
        var mode=mode();
        return (mode==INPUT || mode==STORAGE) && drawerSlot(slot) && !stack.isEmpty();
    }
    @Override public int getSlotLimit(int slot) {
        return switch(mode()) {
            case STORAGE, INPUT -> {
                if(!drawerSlot(slot)) yield 0;
                var held=table.drawerPreview(ProjectTableEntity.GRID+slot);
                yield ProjectTableEntity.capacity(table.stacksPerSlot(),held.isEmpty()?new ItemStack(net.minecraft.world.item.Items.STONE):held);
            }
            case CRAFTED_OUTPUT -> slot==0?net.minecraft.world.item.Item.ABSOLUTE_MAX_STACK_SIZE:0;
            case DISABLED, PRODUCTS -> 0;
        };
    }
}
