package dev.mycraft.copperline;

import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.processing.recipe.StandardProcessingRecipe;
import java.util.*;
import java.util.function.Predicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.GameRules;

/**
 * Finds one sub-step that moves a golem's order forward using only the workshop's own stock: an ordinary
 * crafting-table recipe, one of the golem's native Create recipes, or a firing request to the refinery kiln.
 *
 * <p>The search is a bounded depth-first walk over "what makes this missing ingredient". It never recurses
 * deeper than {@link #MAX_DEPTH}, evaluates at most {@link #BUDGET} recipes per plan, refuses any recipe that
 * consumes an item already on the current path (so ingot/block/nugget loops are impossible), and accepts a
 * step only if it leaves every ingredient position the order can already fill still fillable.
 */
final class WorkshopPlanner {
    private WorkshopPlanner(){}
    static final int MAX_DEPTH=6, BUDGET=160, OPTIONS=6, PRODUCERS=6;
    /** Work for one crafting-table sub-craft: the same as one assembly step. */
    static final float CRAFT_WORK=2048;

    enum Kind{CRAFT,PROCESS,SMELT}
    record Step(Kind kind,ResourceLocation recipe,List<Ingredient> inputs,ItemStack product,Ingredient need,List<Ingredient> demand){}

    /** What the asking golem can do itself. */
    interface Abilities{
        /** Native Create recipe types this golem runs, already filtered for its current heat. */
        boolean runs(RecipeHolder<?> recipe);
        /** The workshop can fire requested ingredients (an Advanced Refinery). */
        boolean fires();
    }

    // ---- producer index, rebuilt when the recipe catalog changes (a datapack reload replaces it) ----
    private record Index(Collection<RecipeHolder<?>> catalog,Map<Item,List<RecipeHolder<?>>> byOutput){}
    private static Index index;
    private static synchronized Map<Item,List<RecipeHolder<?>>> producers(ServerLevel level){
        var catalog=level.getRecipeManager().getRecipes();
        if(index!=null&&index.catalog()==catalog)return index.byOutput();
        var map=new HashMap<Item,List<RecipeHolder<?>>>();
        for(var holder:catalog){
            for(var out:outputsOf(level,holder))if(!out.isEmpty())map.computeIfAbsent(out.getItem(),k->new ArrayList<>()).add(holder);
        }
        // Stable, predictable choice: simplest recipes first, then by id.
        for(var list:map.values())list.sort(Comparator.<RecipeHolder<?>>comparingInt(h->inputsOf(h).size()).thenComparing(h->h.id().toString()));
        index=new Index(catalog,map);
        return map;
    }
    static Kind kindOf(RecipeHolder<?> holder){
        var r=holder.value();
        if(r instanceof CraftingRecipe c&&!c.isSpecial()&&(r.getClass()==ShapedRecipe.class||r.getClass()==ShapelessRecipe.class))return Kind.CRAFT;
        if(r instanceof StandardProcessingRecipe<?> p&&p.getFluidIngredients().isEmpty()&&p.getFluidResults().isEmpty()&&AllRecipeTypes.CAN_BE_AUTOMATED.test(holder))return Kind.PROCESS;
        if(r instanceof AbstractCookingRecipe&&(r.getType()==RecipeType.SMELTING||r.getType()==RecipeType.BLASTING)){
            var serializer=BuiltInRegistries.RECIPE_SERIALIZER.getKey(r.getSerializer());
            if(serializer!=null&&serializer.getNamespace().equals("minecraft"))return Kind.SMELT;
        }
        return null;
    }
    static List<Ingredient> inputsOf(RecipeHolder<?> holder){
        var list=new ArrayList<Ingredient>();for(var in:holder.value().getIngredients())if(!in.isEmpty())list.add(in);return list;
    }
    /** Certain outputs only: chance products are a bonus, never something the plan relies on. */
    static List<ItemStack> outputsOf(ServerLevel level,RecipeHolder<?> holder){
        var kind=kindOf(holder);if(kind==null)return List.of();
        if(holder.value() instanceof StandardProcessingRecipe<?> p){
            var list=new ArrayList<ItemStack>();for(var o:p.getRollableResults())if(o.getChance()>=1)list.add(o.getStack().copy());return list;
        }
        var out=holder.value().getResultItem(level.registryAccess());
        return out.isEmpty()?List.of():List.of(out.copy());
    }

    // ---- search ----
    /** Largest demand list a plan reasons about; deeper chains simply stop. */
    static final int MAX_DEMAND=64;
    private static final class Search{
        final ServerLevel level;final ProjectTableEntity table;final Abilities can;
        final Set<Item> path=new HashSet<>();int budget=BUDGET;
        Search(ServerLevel level,ProjectTableEntity table,Abilities can){this.level=level;this.table=table;this.can=can;}
        /**
         * Make one unit toward {@code need}, one position of {@code demand}. The demand is everything the chain
         * still needs at this level: the order, minus parts being made, plus inputs of the recipes making them.
         * A step must let strictly more of that demand be filled, so it can never trade away a part the order
         * (or a recipe above it) is already counting on.
         */
        Step find(Ingredient need,List<Ingredient> demand,int depth){
            if(depth>MAX_DEPTH||budget<=0)return null;
            var seen=new HashSet<Item>();int options=0;
            for(var option:need.getItems()){
                var item=option.getItem();
                if(!seen.add(item)||path.contains(item))continue;
                if(++options>OPTIONS)break;
                path.add(item);
                try{
                    int tried=0;
                    for(var holder:producers(level).getOrDefault(item,List.of())){
                        if(budget--<=0)return null;
                        if(++tried>PRODUCERS)break;
                        var step=tryProducer(holder,need,demand,depth);
                        if(step!=null)return step;
                    }
                }finally{path.remove(item);}
            }
            return null;
        }
        private Step tryProducer(RecipeHolder<?> holder,Ingredient need,List<Ingredient> demand,int depth){
            var kind=kindOf(holder);if(kind==null)return null;
            if(kind==Kind.CRAFT&&level.getGameRules().getBoolean(GameRules.RULE_LIMITED_CRAFTING))return null; // no player recipe book here
            if(kind==Kind.PROCESS&&!can.runs(holder))return null;
            if(kind==Kind.SMELT&&!can.fires())return null;
            var ins=inputsOf(holder);if(ins.isEmpty()||ins.size()>16)return null;
            // A recipe that eats something we are already trying to make would loop (ingot -> block -> ingot).
            for(var in:ins)for(var item:path)if(in.test(new ItemStack(item)))return null;
            var outs=outputsOf(level,holder);
            var product=outs.stream().filter(need::test).findFirst().orElse(null);
            if(product==null)return null;
            if(table.transformSupply(ins,outs,true)&&improves(table,demand,ins,outs))return new Step(kind,holder.id(),ins,product,need,demand);
            // Not possible (or not helpful) yet: make more of whichever of its inputs the chain is short of.
            var child=new ArrayList<>(demand);child.remove(need);child.addAll(ins);
            if(child.size()>MAX_DEMAND)return null;
            for(var missing:shortOf(table,child)){
                if(ins.stream().noneMatch(missing::equals))continue; // the order's own other gaps are planned at the top
                var step=find(missing,child,depth+1);
                if(step!=null)return step;
            }
            return null;
        }
    }
    static boolean improves(ProjectTableEntity table,List<Ingredient> demand,List<Ingredient> ins,List<ItemStack> outs){
        return table.satisfiedAfter(demand,ins,outs)>table.satisfiedAfter(demand,List.of(),List.of());
    }
    /** Ingredients whose required multiplicity exceeds what the drawer holds. */
    static List<Ingredient> shortOf(ProjectTableEntity table,List<Ingredient> needs){
        var groups=new LinkedHashMap<Ingredient,Integer>();
        for(var in:needs)if(!in.isEmpty())groups.merge(in,1,Integer::sum);
        var out=new ArrayList<Ingredient>();
        groups.forEach((in,n)->{if(table.countAvailableIngredient(in)<n)out.add(in);});
        return out;
    }

    /** One step toward {@code order}, or null when nothing in stock can help. Never touches stock. */
    static Step plan(ServerLevel level,ProjectTableEntity table,List<Ingredient> order,Abilities can){
        if(table==null||order.isEmpty()||order.size()>16)return null;
        var root=order.stream().filter(in->!in.isEmpty()).toList();
        var search=new Search(level,table,can);
        for(var missing:shortOf(table,root)){
            var step=search.find(missing,root,0);
            if(step!=null)return step;
            if(search.budget<=0)break;
        }
        return null;
    }

    /** Re-check and pay a finished CRAFT or PROCESS step in one transaction. False leaves stock untouched. */
    static boolean commit(ServerLevel level,ProjectTableEntity table,ResourceLocation id,List<Ingredient> demand){
        var holder=level.getRecipeManager().byKey(id).orElse(null);if(holder==null)return false;
        var kind=kindOf(holder);if(kind!=Kind.CRAFT&&kind!=Kind.PROCESS)return false;
        var ins=inputsOf(holder);
        List<ItemStack> outs=holder.value() instanceof StandardProcessingRecipe<?> p
                ?p.rollResults(level.random).stream().filter(Predicate.not(ItemStack::isEmpty)).toList()
                :outputsOf(level,holder);
        // Stock may have moved while the golem worked; the step must still help, or it is dropped unpaid.
        if(!improves(table,demand,ins,outputsOf(level,holder)))return false;
        return table.transformSupply(ins,outs,false);
    }
}
