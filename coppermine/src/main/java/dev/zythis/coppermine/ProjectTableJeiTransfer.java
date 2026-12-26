package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * One synchronous native JEI transfer. Only JEI knows which sources it will actually empty
 * (especially for Shift+). Keep the live pre-payment state until both lists of leftovers fit.
 */
public final class ProjectTableJeiTransfer {
    private final ServerPlayer player;
    private final ProjectTableMenu menu;
    private final ProjectTableEntity table, supplies;
    private final List<ItemStack> grid, bag;
    private final ItemStack offhand, belt, beltBefore;
    private final List<ItemStack> leftovers=new ArrayList<>();

    public static ProjectTableJeiTransfer begin(ServerPlayer player,ProjectTableMenu menu,
                                                List<Slot> grid,List<Slot> inventory){
        var table=menu.inventoryReturnTarget();
        if(table==null||!menu.stillValid(player)||table.isPinned()||menu.showingSides())return null;
        // A stale page or a different kind of slot must never be edited outside this transaction.
        if(grid.size()!=ProjectTableEntity.GRID||!grid.containsAll(menu.slots.subList(1,10))
                ||!new java.util.HashSet<>(menu.transferInventorySlots()).containsAll(inventory))return null;
        return new ProjectTableJeiTransfer(player,menu,table);
    }

    private ProjectTableJeiTransfer(ServerPlayer player,ProjectTableMenu menu,ProjectTableEntity table){
        this.player=player;
        this.menu=menu;
        this.table=table;
        supplies=table.scratch();
        grid=menu.slots.subList(1,10).stream().map(slot->slot.getItem().copy()).toList();
        bag=player.getInventory().items.stream().map(ItemStack::copy).toList();
        offhand=player.getOffhandItem().copy();
        // A portable belt workshop already owns its drawer. Only a placed bench has a second stock.
        belt=menu.portable()?ItemStack.EMPTY:BeltContent.worn(player);
        beltBefore=belt.copy();
    }

    public void defer(List<ItemStack> stacks){leftovers.addAll(stacks);}

    /** Keep both stow passes together. A held workshop must never publish temporary stock as a discovery. */
    public boolean finish(UnaryOperator<ItemStack> stow){
        boolean accepted=menu.beltWorkshop()
                ?BeltWorkshop.live(player,table.portableBelt()).batchChanges(()->tryStowing(stow))
                :tryStowing(stow);
        if(!accepted){
            menu.broadcastChanges();
            if(player.connection!=null)player.displayClientMessage(Component.translatable("gui.coppermine.project_table.jei_no_room"),false);
        }
        return accepted;
    }

    private boolean tryStowing(UnaryOperator<ItemStack> stow){
        for(var stack:leftovers){
            var remaining=stow.apply(stack);
            if(!remaining.isEmpty()&&!addToInventory(remaining)){
                restore();
                return false;
            }
        }
        return true;
    }

    /** Keep vanilla's final chance (including a matching offhand), but never JEI's drop fallback. */
    private boolean addToInventory(ItemStack remaining){
        var inventory=player.getInventory();
        var item=remaining.getItem();
        int expected=inventory.countItem(item)+remaining.getCount();
        inventory.add(remaining);
        // A partial add can return true, and Creative can consume a remainder without storing it.
        return remaining.isEmpty()&&inventory.countItem(item)==expected;
    }

    private void restore(){
        var inventory=player.getInventory();
        // A held workshop has already saved the payment into this exact ItemStack. Its table
        // writes the original grid and counts back in place. Replacing the host would close it.
        var host=table.portableBelt();
        for(int i=0;i<bag.size();i++){
            if(!host.isEmpty()&&inventory.getItem(i)==host)continue;
            if(!ItemStack.matches(inventory.getItem(i),bag.get(i)))inventory.setItem(i,bag.get(i));
        }
        if((host.isEmpty()||player.getOffhandItem()!=host)&&!ItemStack.matches(player.getOffhandItem(),offhand))
            player.setItemSlot(EquipmentSlot.OFFHAND,offhand);
        if(!belt.isEmpty()&&!ItemStack.matches(belt,beltBefore))BeltContent.write(belt,BeltContent.read(beltBefore));
        inventory.setChanged();
        table.applySupply(supplies);
        for(int i=0;i<grid.size();i++)table.setItem(i,grid.get(i));
    }
}
