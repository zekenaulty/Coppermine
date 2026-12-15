package dev.mycraft.copperline;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Personal ingredients for a player's pinned recipe at a placed workbench. */
final class ProjectPlayerIngredients {
    private static final int INVENTORY=36;
    private final ServerPlayer player;
    private final ItemStack[] before=new ItemStack[INVENTORY],after=new ItemStack[INVENTORY];
    private final ItemStack belt,beltBefore;
    private final CountedTableDrawer stock;
    private boolean inventoryChanged,beltChanged;

    static boolean available(ServerPlayer player,ProjectTableEntity table){
        if(player==null||table.isRemoved()||table.portable()||table.getLevel()!=player.level())return false;
        var host=player.level().getBlockEntity(table.getBlockPos());
        return host==table||host instanceof AdvancedRefineryEntity refinery&&refinery.table()==table;
    }
    static ProjectPlayerIngredients capture(ServerPlayer player,ProjectTableEntity table){
        return available(player,table)?new ProjectPlayerIngredients(player):null;
    }
    private ProjectPlayerIngredients(ServerPlayer player){
        this.player=player;
        for(int i=0;i<INVENTORY;i++){
            before[i]=player.getInventory().getItem(i).copy();after[i]=before[i].copy();
        }
        belt=BeltContent.worn(player);beltBefore=belt.copy();
        stock=belt.isEmpty()?new CountedTableDrawer(0):BeltContent.storage(BeltContent.read(belt),player.registryAccess());
    }
    int size(){return INVENTORY+stock.size();}
    ItemStack item(int slot){return slot<INVENTORY?after[slot]:stock.preview(slot-INVENTORY);}
    int count(int slot){return slot<INVENTORY?after[slot].getCount():stock.count(slot-INVENTORY);}
    boolean take(int slot,ItemStack expected){
        if(slot<0||slot>=size()||count(slot)<1||!ItemStack.isSameItemSameComponents(item(slot),expected))return false;
        if(slot<INVENTORY){after[slot].shrink(1);inventoryChanged=true;}
        else{stock.withdraw(slot-INVENTORY,1,false);beltChanged=true;}
        return true;
    }
    boolean matches(){
        if(BeltContent.worn(player)!=belt||!ItemStack.matches(beltBefore,belt))return false;
        for(int i=0;i<INVENTORY;i++)if(!ItemStack.matches(before[i],player.getInventory().getItem(i)))return false;
        return true;
    }
    void commit(){
        // Encode before publishing any deduction; preserve the belt's fittings, filters and identity.
        CompoundTag data=null;
        if(beltChanged){data=BeltContent.read(belt);data.put("Stock",stock.save(player.registryAccess()));}
        if(inventoryChanged)for(int i=0;i<INVENTORY;i++)
            if(!ItemStack.matches(before[i],after[i]))player.getInventory().setItem(i,after[i]);
        if(data!=null)BeltContent.write(belt,data);
        if(inventoryChanged||beltChanged)player.getInventory().setChanged();
    }
}
