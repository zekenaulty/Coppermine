package dev.mycraft.copperline;

import java.util.ArrayList;
import java.util.Comparator;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

final class ProjectDrawerSort {
    private ProjectDrawerSort() {}
    static final java.util.Comparator<ItemStack> BY_ID=Comparator.comparing(s->BuiltInRegistries.ITEM.getKey(s.getItem()).toString());
    static final java.util.Comparator<ItemStack> BY_NAME=Comparator.comparing((ItemStack s)->s.getHoverName().getString(),String.CASE_INSENSITIVE_ORDER).thenComparing(BY_ID);
    private record Group(ItemStack sample,int total){}
    static boolean sort(ProjectTableEntity table){return sort(table,1);}
    static boolean sort(ProjectTableEntity table,int button) {
        if(table.isRemoved())return false;
        int start=ProjectTableEntity.GRID,size=start+table.drawerSlots();
        var groups=new ArrayList<Group>(table.drawerSlots());
        for(int slot=start;slot<size;slot++){
            var sample=table.getItem(slot);int total=table.drawerCount(slot);
            if(total>0){if(sample.isEmpty())return false;groups.add(new Group(sample.copyWithCount(1),total));}
        }
        // Stable sorting keeps the first-seen order of separate component variants of one item.
        Comparator<Group> id=Comparator.comparing(g->BuiltInRegistries.ITEM.getKey(g.sample().getItem()).toString());
        Comparator<Group> order=switch(button){
            case ProjectTableMenu.SORT_BY_NAME -> Comparator.comparing((Group g)->g.sample().getHoverName().getString(),String.CASE_INSENSITIVE_ORDER).thenComparing(id);
            case ProjectTableMenu.SORT_BY_COUNT -> Comparator.comparingInt(Group::total).reversed().thenComparing(id);
            default -> id;
        };
        groups.sort(order);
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
