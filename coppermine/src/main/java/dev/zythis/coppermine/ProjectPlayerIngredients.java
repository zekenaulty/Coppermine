package dev.zythis.coppermine;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Detached personal stock for a pinned workbench recipe or an authorized workshop fitting. */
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
    ProjectPlayerIngredients(ServerPlayer player){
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
    /** Stage a legal result after payment. Discard this entire plan if any part will not fit. */
    boolean give(ItemStack result){
        var left=result.copy();
        for(int pass=0;pass<2;pass++)for(int i=0;i<INVENTORY&&!left.isEmpty();i++){
            if(i==player.getInventory().selected)continue;
            var at=after[i];
            if(at.isEmpty()!=(pass==1)||!at.isEmpty()&&!ItemStack.isSameItemSameComponents(at,left))continue;
            int add=Math.min(left.getCount(),left.getMaxStackSize()-at.getCount());
            if(add<=0)continue;
            after[i]=left.copyWithCount(at.getCount()+add);left.shrink(add);inventoryChanged=true;
        }
        if(left.isEmpty())return true;
        if(!BeltContent.insert(stock,left).isEmpty())return false;
        beltChanged=true;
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
