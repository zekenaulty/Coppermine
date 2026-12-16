package dev.mycraft.copperline;

import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Sparse transaction over the nine real grid stacks and the counted drawer addresses.
 * Reads and simulations never touch the table. Samples always have ordinary, legal stack sizes. */
final class ProjectCraftPayment {
    private final ProjectTableEntity table;
    private final ItemStack[] types; // null = read original; EMPTY = this transaction emptied the slot
    private final int[] totals;

    private ProjectCraftPayment(ProjectTableEntity table){
        this.table=table;types=new ItemStack[ProjectTableEntity.GRID+table.drawerSlots()];totals=new int[types.length];
    }
    private ItemStack type(int slot){return types[slot]==null?table.getItem(slot):types[slot];}
    private int count(int slot){
        if(types[slot]!=null)return totals[slot];
        return slot<ProjectTableEntity.GRID?table.getItem(slot).getCount():table.drawerCount(slot);
    }
    private void set(int slot,ItemStack sample,int count){
        types[slot]=count==0?ItemStack.EMPTY:sample.copyWithCount(1);totals[slot]=count;
    }
    private boolean take(int slot,ItemStack expected){
        var old=type(slot);int n=count(slot);
        if(n<=0||!ItemStack.isSameItemSameComponents(old,expected))return false;
        set(slot,old,n-1);return true;
    }
    private void add(int slot,ItemStack left,int limit){
        var old=type(slot);
        if(!old.isEmpty()&&!ItemStack.isSameItemSameComponents(old,left))return;
        int present=count(slot),moved=(int)Math.min(left.getCount(),(long)limit-present);
        if(moved>0){set(slot,left,present+moved);left.shrink(moved);}
    }
    private void refund(int source,ItemStack left){
        if(source>=0&&source<ProjectTableEntity.GRID)add(source,left,table.getMaxStackSize(left));
        if(left.isEmpty())return;
        // A drawer has exactly one address per component variant. Never split a full type into an empty cell.
        int available=-1;
        for(int i=ProjectTableEntity.GRID;i<types.length;i++){
            var saved=type(i);
            if(saved.isEmpty()){if(available<0||i==source)available=i;}
            else if(ItemStack.isSameItemSameComponents(saved,left)){add(i,left,table.capacity(left));return;}
        }
        if(available>=0)add(available,left,table.capacity(left));
    }
    static ProjectCraftPayment plan(ProjectTableEntity table,ProjectCrafting.Plan recipe,List<ItemStack> remainders,List<ItemStack> playerRefunds){
        var edit=new ProjectCraftPayment(table);
        for(int i=0;i<recipe.source().length;i++){
            int from=recipe.source()[i];
            if(from>=edit.types.length){
                if(playerRefunds==null||recipe.personal()==null||!recipe.personal().take(from-edit.types.length,recipe.fullGrid().get(i)))return null;
                continue;
            }
            if(playerRefunds==null && from>=ProjectTableEntity.GRID && edit.count(from)<=table.protectedUnits(edit.type(from)))return null;
            if(from>=0&&!edit.take(from,recipe.fullGrid().get(i)))return null;
        }
        var grid=recipe.grid();var input=grid.input();if(remainders.size()!=input.size())return null;
        for(int j=0;j<remainders.size();j++){
            var left=remainders.get(j).copy();if(left.isEmpty())continue;
            int logical=(grid.top()+j/input.width())*3+grid.left()+j%input.width();
            edit.refund(recipe.source()[logical],left);
            if(!left.isEmpty()){
                if(playerRefunds==null)return null; // machines must be able to keep every item before charging
                playerRefunds.add(left);
            }
        }
        return edit;
    }
    void commit(ItemStack buffered,ItemStack crafted,ServerPlayer player){
        table.commitCounted(types,totals,buffered,crafted,player);
    }
}
