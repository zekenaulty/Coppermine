package dev.mycraft.copperline;

import java.util.ArrayList;
import java.util.Comparator;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

final class ProjectDrawerSort {
    private ProjectDrawerSort() {}
    private record Group(ItemStack sample,int total){}
    static boolean sort(ProjectTableEntity table) {
        if(table.isRemoved())return false;
        int start=ProjectTableEntity.GRID,size=start+table.drawerSlots();
        var groups=new ArrayList<Group>(table.drawerSlots());
        for(int slot=start;slot<size;slot++){
            var sample=table.getItem(slot);int total=table.drawerCount(slot);
            if(total>0){if(sample.isEmpty()||total>ProjectTableEntity.GROUP_LIMIT)return false;groups.add(new Group(sample.copyWithCount(1),total));}
        }
        // Stable sorting keeps the first-seen order of separate component variants of one item.
        groups.sort(Comparator.comparing(g->BuiltInRegistries.ITEM.getKey(g.sample().getItem()).toString()));
        var types=new ItemStack[size];var counts=new int[size];boolean changed=false;
        for(int slot=start;slot<size;slot++){
            var group=slot-start<groups.size()?groups.get(slot-start):null;
            var next=group==null?ItemStack.EMPTY:group.sample();int total=group==null?0:group.total();
            if(table.drawerCount(slot)!=total||!ItemStack.isSameItemSameComponents(table.getItem(slot),next)){
                types[slot]=next;counts[slot]=total;changed=true;
            }
        }
        if(changed)table.commitCounted(types,counts,null);
        return true;
    }
}
