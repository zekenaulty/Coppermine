package dev.mycraft.copperline;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * What a packed machine item carries, read from its saved data for the item's tooltip. The walk finds every saved
 * stack (ordinary {@code {id,count}} stacks and counted drawer entries {@code {Type,Quantity}}) and skips the keys our
 * machines use for samples and settings: a golem's target, a pot's lock or a kiln's batch markers are not stock.
 */
public final class PackedContents {
    private PackedContents(){}
    /** Saved keys that hold a sample, filter or marker rather than items the machine holds. */
    static final Set<String> SAMPLES=Set.of("Lock","ArtisanTarget","ProcessTarget","Crop","Sapling","LastType","Policy",
        "KilnItemSides","TableItemSides","PinnedPlan","FanBatch","GolemLeases","Target","Filter","Sample");

    /** Everything {@code packed} carries, merged by item and components, largest first; empty when it carries nothing. */
    public static List<ItemStack> of(ItemStack packed,HolderLookup.Provider regs){
        var out=new ArrayList<ItemStack>();
        if(packed.isEmpty()||regs==null)return out;
        var data=packed.get(DataComponents.BLOCK_ENTITY_DATA);
        if(data!=null)walk(data.copyTag(),regs,out);
        CustomData cargo=packed.get(FanModuleContent.CARGO.get());
        if(cargo!=null)walk(cargo.copyTag(),regs,out);
        out.sort((a,b)->Integer.compare(b.getCount(),a.getCount()));
        return out;
    }
    static void walk(Tag tag,HolderLookup.Provider regs,List<ItemStack> out){
        if(tag instanceof ListTag list){for(var t:list)walk(t,regs,out);return;}
        if(!(tag instanceof CompoundTag c))return;
        if(c.contains("Type",Tag.TAG_COMPOUND)&&c.contains("Quantity",Tag.TAG_ANY_NUMERIC)){
            add(out,stack(c.getCompound("Type"),regs),c.getInt("Quantity"));return;
        }
        if(c.contains("id",Tag.TAG_STRING)&&c.contains("count",Tag.TAG_ANY_NUMERIC)){
            add(out,stack(c,regs),c.getInt("count"));return;
        }
        for(var key:c.getAllKeys())if(!SAMPLES.contains(key))walk(c.get(key),regs,out);
    }
    /** One of the saved stack's item, or empty for an id that is not an item (a fluid, an entity, a removed mod's item). */
    private static ItemStack stack(CompoundTag c,HolderLookup.Provider regs){
        var id=ResourceLocation.tryParse(c.getString("id"));
        if(id==null||!BuiltInRegistries.ITEM.containsKey(id))return ItemStack.EMPTY;
        // Item codecs cap a count at 99; machines and drawers hold more, so parse one and count separately.
        var one=c.copy();one.putInt("count",1);
        return ItemStack.parseOptional(regs,one);
    }
    private static void add(List<ItemStack> out,ItemStack s,int count){
        if(s.isEmpty()||count<=0)return;
        for(var have:out)if(ItemStack.isSameItemSameComponents(have,s)){have.setCount((int)Math.min(Integer.MAX_VALUE,(long)have.getCount()+count));return;}
        s.setCount(count);out.add(s);
    }
}
