package dev.mycraft.copperline;

import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.crafting.DifferenceIngredient;

/** Golems keep a workshop's stored metal blocks intact when producing an ingot of that same metal. */
final class WorkshopMetalStock {
    private record MetalPair(Item block,Item ingot){}
    private record Policy(Collection<RecipeHolder<?>> catalog, Set<MetalPair> packed,
                          Map<ResourceLocation,List<Ingredient>> restrictions){}
    private static Policy cached;

    private static boolean ingot(ItemStack s){
        return s.getTags().anyMatch(t->t.location().getNamespace().equals("c")&&
            (t.location().getPath().equals("ingots")||t.location().getPath().startsWith("ingots/")))
            ||BuiltInRegistries.ITEM.getKey(s.getItem()).getPath().endsWith("_ingot");
    }
    private static boolean storage(ItemStack raw,ItemStack out,Set<MetalPair> packed){
        if(!(raw.getItem() instanceof BlockItem)||!ingot(out))return false;
        if(packed.contains(new MetalPair(raw.getItem(),out.getItem())))return true;
        var families=new HashSet<String>();
        out.getTags().map(t->t.location()).filter(id->id.getNamespace().equals("c")&&id.getPath().startsWith("ingots/"))
            .forEach(id->families.add(id.getPath().substring("ingots/".length())));
        var ingotId=BuiltInRegistries.ITEM.getKey(out.getItem());
        if(ingotId.getPath().endsWith("_ingot"))families.add(ingotId.getPath().substring(0,ingotId.getPath().length()-6));
        return raw.getTags().map(t->t.location()).anyMatch(id->id.getNamespace().equals("c")
            &&id.getPath().startsWith("storage_blocks/")&&families.contains(id.getPath().substring("storage_blocks/".length())));
    }
    /** Rebuild once with the server's recipes. A reciprocal solid-metal packing recipe also covers untagged mods. */
    private static synchronized Policy policy(Level level){
        var catalog=level.getRecipeManager().getRecipes();
        if(cached!=null&&cached.catalog()==catalog)return cached;
        var packed=new HashSet<MetalPair>();
        for(var holder:catalog){
            var r=holder.value();
            if(!(r instanceof CraftingRecipe)||r.isSpecial())continue;
            var result=r.getResultItem(level.registryAccess());
            if(!(result.getItem() instanceof BlockItem)||result.getCount()!=1)continue;
            var inputs=WorkshopPlanner.inputsOf(holder);
            if(inputs.size()<2)continue;
            for(var sample:inputs.getFirst().getItems())if(ingot(sample)&&inputs.stream().allMatch(in->in.test(sample)))
                packed.add(new MetalPair(result.getItem(),sample.getItem()));
        }
        var restrictions=new HashMap<ResourceLocation,List<Ingredient>>();
        for(var holder:catalog){
            var r=holder.value();
            if(WorkshopPlanner.kindOf(holder)==null)continue;
            List<ItemStack> metals=r instanceof ProcessingRecipe<?,?> process
                ?process.getRollableResults().stream().map(roll->roll.getStack()).filter(WorkshopMetalStock::ingot).toList()
                :List.of(r.getResultItem(level.registryAccess()));
            if(metals.isEmpty()||metals.stream().noneMatch(WorkshopMetalStock::ingot))continue;
            var inputs=WorkshopPlanner.inputsOf(holder);
            if(inputs.size()!=1)continue;
            var ingredient=inputs.getFirst();
            var options=ingredient.getItems();
            var blocked=Arrays.stream(options).filter(raw->metals.stream().anyMatch(out->storage(raw,out,packed))).toList();
            if(blocked.isEmpty())continue;
            restrictions.put(holder.id(),blocked.size()==options.length?List.of():
                List.of(DifferenceIngredient.of(ingredient,Ingredient.of(blocked.stream()))));
        }
        return cached=new Policy(catalog,packed,restrictions);
    }
    static boolean allows(Level level,RecipeHolder<?> holder){
        var restriction=policy(level).restrictions().get(holder.id());
        return restriction==null||!restriction.isEmpty();
    }
    static List<Ingredient> inputs(Level level,RecipeHolder<?> holder,List<Ingredient> ordinary){
        return policy(level).restrictions().getOrDefault(holder.id(),ordinary);
    }
    static boolean unpacking(Level level,ItemStack in,ItemStack out){
        return in.getItem() instanceof BlockItem&&ingot(out)&&storage(in,out,policy(level).packed());
    }
    static String reserveHint(Level level,ProjectTableEntity drawer,List<Ingredient> missing){
        var metals=missing.stream().flatMap(in->Arrays.stream(in.getItems())).filter(WorkshopMetalStock::ingot)
            .map(ItemStack::getItem).distinct().map(Item::getDefaultInstance).toList();
        if(metals.isEmpty())return "";
        var reserves=policy(level).packed();
        for(int i=0;i<drawer.drawerSlots();i++){
            var stock=drawer.drawerPreview(ProjectTableEntity.GRID+i);
            if(stock.isEmpty()||!(stock.getItem() instanceof BlockItem))continue;
            for(var metal:metals)if(storage(stock,metal,reserves))
                return " · Unpack "+stock.getHoverName().getString()+" by hand to use the reserve";
        }
        return "";
    }
}
