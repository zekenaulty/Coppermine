package dev.mycraft.copperline;

import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.CommonHooks;

/** One finished batch per pull. Preview, payment, and the outstanding portion of a batch are separate. */
final class ProjectAutoCraft {
    private ProjectAutoCraft(){}
    private record Probe(long tick,long revision,boolean limited,Collection<RecipeHolder<?>> catalog,
                         ResourceLocation recipe,boolean fixed,ItemStack result){}
    // A short-lived read optimization for repeated pipe polls; values have no world/player/table reference.
    private static final Map<ProjectTableEntity,Probe> PROBES=Collections.synchronizedMap(new WeakHashMap<>());
    // A nontrivial postprocessor can allocate world data or change components. Its effect cannot be
    // promised to a simulated extractor. ClassValue checks each item's implementation only once.
    private static final ClassValue<Boolean> PREDICTABLE_POST_PROCESS=new ClassValue<>(){
        @Override protected Boolean computeValue(Class<?> item){
            try{
                var owner=item.getMethod("onCraftedPostProcess",ItemStack.class,Level.class).getDeclaringClass();
                return owner==Item.class||owner==MapItem.class;
            }catch(NoSuchMethodException ex){return false;}
        }
    };

    static ItemStack peek(ProjectTableEntity table){return extract(table,Integer.MAX_VALUE,true);}
    static ItemStack extract(ProjectTableEntity table,int amount,boolean simulate){
        if(amount<=0||table.isRemoved()||!(table.getLevel() instanceof ServerLevel level)||!level.getServer().isSameThread()
                ||!table.beginAutoCraft())return ItemStack.EMPTY;
        try {
            ItemStack paid=table.takeBufferedCraft(amount,simulate);
            if(!paid.isEmpty()||!table.isPinned())return paid;

            var manager=level.getRecipeManager();
            var catalog=manager.getRecipes(); // NeoForge 21.1.268 replaces its by-name map at each recipe reload.
            long rev=table.revision(),tick=level.getGameTime();boolean limited=level.getGameRules().getBoolean(GameRules.RULE_LIMITED_CRAFTING);
            Probe prior=PROBES.get(table);
            boolean sameCatalog=prior!=null&&prior.catalog==catalog;
            if(simulate&&sameCatalog&&prior.fixed&&prior.tick==tick&&prior.revision==rev&&prior.limited==limited)
                return portion(prior.result,amount);

            // A neighbouring vanilla/player craft may have a thread-local crafting player. An item port has none.
            var previous=CommonHooks.getCraftingPlayer();
            CommonHooks.setCraftingPlayer(null);
            try {
                var reserved=ProjectCrafting.reserve(table,false,true);
                if(reserved==null){
                    if(simulate)PROBES.put(table,new Probe(tick,rev,limited,catalog,null,true,ItemStack.EMPTY));
                    return ItemStack.EMPTY;
                }
                var recipe=ProjectCrafting.match(level,null,reserved,sameCatalog?prior.recipe:null);
                if(recipe==null)return ItemStack.EMPTY;
                var out=recipe.output();
                // Map scaling/locking requires assigning a new world map ID. A caller could not
                // simulate those final components truthfully without allocating world data.
                if(out.getCount()>out.getMaxStackSize()||out.has(DataComponents.MAP_POST_PROCESSING)
                        ||!PREDICTABLE_POST_PROCESS.get(out.getItem().getClass()))return ItemStack.EMPTY;
                var tx=ProjectCraftPayment.plan(table,recipe,recipe.recipe().value().getRemainingItems(recipe.grid().input()),null);
                if(table.isRemoved()||rev!=table.revision()||tx==null)return ItemStack.EMPTY;
                if(simulate){
                    var type=recipe.recipe().value().getClass();
                    PROBES.put(table,new Probe(tick,rev,limited,catalog,recipe.recipe().id(),
                            type==ShapedRecipe.class||type==ShapelessRecipe.class,out.copy()));
                    return portion(out,amount);
                }
                // Invoke the safe system hook only on a real extraction. There are no player callbacks.
                var batch=out.copy();
                batch.onCraftedBySystem(level);
                if(batch.isEmpty()||!ItemStack.matches(batch,out)||rev!=table.revision()||table.isRemoved())return ItemStack.EMPTY;
                ItemStack delivered=portion(batch,amount);batch.shrink(delivered.getCount());
                tx.commit(batch.isEmpty()?ItemStack.EMPTY:batch,delivered,null);
                return delivered;
            } finally {CommonHooks.setCraftingPlayer(previous);}
        } finally {table.endAutoCraft();}
    }
    private static ItemStack portion(ItemStack s,int count){
        return s.isEmpty()?ItemStack.EMPTY:s.copyWithCount(Math.min(s.getCount(),count));
    }
}
