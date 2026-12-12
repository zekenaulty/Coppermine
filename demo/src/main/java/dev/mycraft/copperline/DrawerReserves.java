package dev.mycraft.copperline;

import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/** One remembered policy per exact drawer item, including its components. */
final class DrawerReserves {
    private record Key(ItemStack item) {
        @Override public boolean equals(Object other) {
            return other instanceof Key key && ItemStack.isSameItemSameComponents(item,key.item);
        }
        @Override public int hashCode(){return ItemStack.hashItemAndComponents(item);}
    }

    private final LinkedHashMap<Key,Integer> floors=new LinkedHashMap<>();
    boolean empty(){return floors.isEmpty();}
    int stacks(ItemStack s){return floors.isEmpty()||s.isEmpty()?0:floors.getOrDefault(new Key(s),0);}
    boolean set(ItemStack s,int stacks){
        if(stacks==stacks(s))return false;
        if(stacks==0)floors.remove(new Key(s));
        else floors.put(new Key(s.copyWithCount(1)),stacks);
        return true;
    }
    void clear(){floors.clear();}
    void copyFrom(DrawerReserves other){floors.putAll(other.floors);}
    List<ItemStack> subjects(){return floors.keySet().stream().map(k->k.item.copy()).toList();}
    void write(CompoundTag tag,HolderLookup.Provider registries){
        if(empty())return;
        var list=new ListTag();
        floors.forEach((key,stacks)->{
            var entry=new CompoundTag();
            entry.put("Item",key.item.save(registries));
            entry.putInt("Stacks",stacks);
            list.add(entry);
        });
        tag.put("SupplyReserves",list);
    }
    void read(CompoundTag tag,HolderLookup.Provider registries){
        clear();
        for(var raw:tag.getList("SupplyReserves",Tag.TAG_COMPOUND)){
            var entry=(CompoundTag)raw;
            var item=ItemStack.parseOptional(registries,entry.getCompound("Item"));
            int stacks=entry.getInt("Stacks");
            if(!item.isEmpty()&&stacks>0)set(item,stacks);
        }
    }
}
