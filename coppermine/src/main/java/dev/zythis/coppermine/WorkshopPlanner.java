package dev.zythis.coppermine;

import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import java.util.*;
import java.util.function.Predicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

/**
 * Finds one sub-step that moves a golem's order forward using only the workshop's own stock.
 *
 * <p>A <em>producer</em> is anything that turns stock into a part: an ordinary crafting-table recipe, a native
 * Create recipe, a firing request to the refinery kiln, stripping a log with a fitted axe or saw, or charging the
 * Stone Crucible for a bucket of lava. The search is a bounded depth-first walk over "what makes this missing
 * ingredient". It never recurses deeper than {@link #MAX_DEPTH}, evaluates at most {@link #BUDGET} producers per
 * plan, refuses any producer that consumes an item already on the current path (so ingot/block/nugget loops are
 * impossible), and accepts a step only if it lets strictly more of the chain's whole demand be filled.
 */
final class WorkshopPlanner {
    private WorkshopPlanner(){}
    static final int MAX_DEPTH=6, BUDGET=160, OPTIONS=6, PRODUCERS=6;
    /** Work for one crafting-table sub-craft: the same as one assembly step. */
    static final float CRAFT_WORK=2048;
    /** Largest demand list a plan reasons about; deeper chains simply stop. */
    static final int MAX_DEMAND=2*ProjectTableEntity.MAX_ORDER;

    /**
     * CRAFT: a crafting-table recipe. PROCESS: a native Create recipe. SMELT: fired in the refinery kiln. STRIP: a log
     * under an axe or saw. LAVA: the Stone Crucible. ASSEMBLY: a whole Sequenced Assembly as one batch.
     * GRID: a Create mechanical crafting recipe, on a refinery whose crafting grid is large enough.
     */
    enum Kind{CRAFT,PROCESS,SMELT,STRIP,LAVA,ASSEMBLY,GRID,FABRICATE}
    /** Certain outputs only: chance products are a bonus, never something a plan relies on. */
    record Producer(ResourceLocation id,Kind kind,RecipeHolder<?> holder,List<Ingredient> inputs,List<ItemStack> outputs,
                    List<SizedFluidIngredient> fluids,float work){
        List<ItemStack> roll(ServerLevel level){
            // Roll each output directly: Create's rollResults may defer to a "forced result" hook meant for a real
            // deployer, which yields nothing for item application done at the bench.
            if(holder!=null&&holder.value() instanceof ProcessingRecipe<?,?> p){
                var out=new ArrayList<ItemStack>();
                for(var o:p.getRollableResults()){var s=o.rollOutput(level.random);if(!s.isEmpty())out.add(s.copy());}
                return out;
            }
            return outputs.stream().map(ItemStack::copy).toList();
        }
    }
    record Step(Producer producer,ItemStack product,Ingredient need,List<Ingredient> demand,List<Ingredient> extra){
        Kind kind(){return producer.kind();}
        ResourceLocation recipe(){return producer.id();}
        List<Ingredient> inputs(){return producer.inputs();}
    }

    /** Where a golem's materials are. A plain golem uses its workstation's drawer; an Artisan adds its own buffer. */
    interface Stock{
        /** A table holding everything this golem may draw on. Read and simulate only. */
        ProjectTableEntity view();
        /** Consume {@code ins} and keep {@code outs}, all or nothing. */
        boolean transform(List<Ingredient> ins,List<ItemStack> outs,boolean simulate);
    }
    static Stock tableStock(ProjectTableEntity table){
        return new Stock(){
            public ProjectTableEntity view(){return table;}
            public boolean transform(List<Ingredient> ins,List<ItemStack> outs,boolean simulate){return table.transformSupply(ins,outs,simulate);}
        };
    }

    /** What the asking golem can do itself. */
    interface Abilities{
        /** The final product must never be spent to manufacture its own missing inputs. */
        default ItemStack goal(){return ItemStack.EMPTY;}
        /** A station can delegate a payable leaf to a different specialist while searching through the full tree. */
        default boolean mayDispatch(Producer producer){return true;}
        /** A construction bill has already set aside every installed part and other commitment. */
        default boolean preferOnHand(){return false;}
        /** CRAFT is open to every golem; this decides PROCESS, STRIP and LAVA producers. */
        boolean runs(Producer producer);
        /** Intervention that would enable an otherwise supported native operation. */
        default String blocker(Producer producer){return "";}
        default String fabricationBlocker(Producer producer){return "";}
        /** The workshop can fire requested ingredients (an Advanced Refinery). */
        boolean fires();
        /** The side of the crafting grid the workshop offers now (0 for none): GRID producers need theirs to fit. */
        default int grid(){return 0;}
        /** Extra stock (filled buckets) the golem would draw to cover a producer's fluids. Empty when its tank has enough. */
        default List<Ingredient> fluidNeeds(Producer producer){return producer.fluids().isEmpty()?List.of():null;}
    }

    // ---- producer index, rebuilt when the recipe catalog changes (a datapack reload replaces it) ----
    private record Index(Collection<RecipeHolder<?>> catalog,Map<Item,List<Producer>> byOutput,Map<ResourceLocation,Producer> byId){}
    private static Index index;
    private static synchronized Index index(ServerLevel level){
        var catalog=level.getRecipeManager().getRecipes();
        if(index!=null&&index.catalog()==catalog)return index;
        var all=new ArrayList<Producer>();
        for(var holder:catalog){var p=fromRecipe(level,holder);if(p!=null)all.add(p);}
        all.addAll(stripping());
        all.add(lava());
        all.addAll(assemblies(level));
        var byOutput=new HashMap<Item,List<Producer>>();var byId=new HashMap<ResourceLocation,Producer>();
        for(var p:all){
            byId.put(p.id(),p);
            for(var out:p.outputs())if(!out.isEmpty())byOutput.computeIfAbsent(out.getItem(),k->new ArrayList<>()).add(p);
        }
        // Stable, predictable choice: simplest producers first, then by id.
        for(var entry:byOutput.entrySet())entry.getValue().sort(
                Comparator.<Producer>comparingInt(p->WorkshopRecipePolicy.priority(level,p.id(),entry.getKey().getDefaultInstance()))
                .thenComparingInt(p->p.inputs().size()+p.fluids().size())
                .thenComparing(p->p.kind()!=Kind.STRIP).thenComparing(p->p.id().toString()));
        index=new Index(catalog,byOutput,byId);
        return index;
    }
    static Producer producer(ServerLevel level,ResourceLocation id){return index(level).byId().get(id);}
    static List<Producer> producersFor(ServerLevel level,Item item){return index(level).byOutput().getOrDefault(item,List.of());}
    static Kind kindOf(RecipeHolder<?> holder){
        var r=holder.value();
        if(r instanceof IntegrationPlan)return Kind.FABRICATE;
        if(r instanceof com.simibubi.create.content.kinetics.crafter.MechanicalCraftingRecipe)return AllRecipeTypes.CAN_BE_AUTOMATED.test(holder)?Kind.GRID:null;
        if(r instanceof CraftingRecipe c&&!c.isSpecial()&&(r.getClass()==ShapedRecipe.class||r.getClass()==ShapelessRecipe.class))return Kind.CRAFT;
        if(r instanceof ProcessingRecipe<?,?> p&&p.getFluidResults().isEmpty()&&AllRecipeTypes.CAN_BE_AUTOMATED.test(holder))return Kind.PROCESS;
        if(r instanceof AbstractCookingRecipe&&(r.getType()==RecipeType.SMELTING||r.getType()==RecipeType.BLASTING)){
            var serializer=BuiltInRegistries.RECIPE_SERIALIZER.getKey(r.getSerializer());
            if(serializer!=null&&serializer.getNamespace().equals("minecraft"))return Kind.SMELT;
        }
        return null;
    }
    static List<Ingredient> inputsOf(RecipeHolder<?> holder){
        var list=new ArrayList<Ingredient>();for(var in:holder.value().getIngredients())if(!in.isEmpty())list.add(in);return list;
    }
    static List<ItemStack> outputsOf(ServerLevel level,RecipeHolder<?> holder){
        var kind=kindOf(holder);if(kind==null)return List.of();
        if(holder.value() instanceof ProcessingRecipe<?,?> p){
            var list=new ArrayList<ItemStack>();for(var o:p.getRollableResults())if(o.getChance()>=1)list.add(o.getStack().copy());return list;
        }
        var out=holder.value().getResultItem(level.registryAccess());
        return out.isEmpty()?List.of():List.of(out.copy());
    }
    static Producer fromRecipe(ServerLevel level,RecipeHolder<?> holder){
        var kind=kindOf(holder);if(kind==null)return null;
        var ins=inputsOf(holder);var outs=outputsOf(level,holder);
        // Some basin recipes compact fluids alone (honey, chocolate, obsidian).
        boolean fluidInput=holder.value() instanceof ProcessingRecipe<?,?> r&&!r.getFluidIngredients().isEmpty();
        if(ins.isEmpty()&&!fluidInput||outs.isEmpty()||ins.size()>ProjectTableEntity.MAX_ORDER)return null;
        List<SizedFluidIngredient> fluids=List.of();float work=CRAFT_WORK;
        if(holder.value() instanceof ProcessingRecipe<?,?> p){fluids=List.copyOf(p.getFluidIngredients());work=Math.max(2048,Math.max(1,p.getProcessingDuration())*32f);}
        if(kind==Kind.SMELT)work=0;
        if(kind==Kind.GRID)work=GridCrafting.work(ins.size());
        return new Producer(holder.id(),kind,holder,ins,outs,fluids,work);
    }
    /** Vanilla's log-stripping table. A fitted axe or saw strips one log per step. */
    private static List<Producer> stripping(){
        var out=new ArrayList<Producer>();
        for(var e:StripTable.map().entrySet()){
            Item log=e.getKey().asItem(),bare=e.getValue().asItem();
            if(log==Items.AIR||bare==Items.AIR||log==bare)continue;
            var id=BuiltInRegistries.ITEM.getKey(bare);
            out.add(new Producer(Copperline.id("strip/"+id.getNamespace()+"/"+id.getPath()),Kind.STRIP,null,
                List.of(Ingredient.of(log)),List.of(new ItemStack(bare)),List.of(),CRAFT_WORK));
        }
        return out;
    }
    /** The Stone Crucible: eight cobblestone and four burnable logs fire one bucket of lava. */
    private static Producer lava(){
        var ins=new ArrayList<Ingredient>();
        for(int i=0;i<StoneCrucibleEntity.STONE;i++)ins.add(Ingredient.of(Items.COBBLESTONE));
        for(int i=0;i<StoneCrucibleEntity.LOGS;i++)ins.add(Ingredient.of(ItemTags.LOGS_THAT_BURN));
        ins.add(Ingredient.of(Items.BUCKET));
        return new Producer(Copperline.id("crucible/lava"),Kind.LAVA,null,ins,List.of(new ItemStack(Items.LAVA_BUCKET)),List.of(),StoneCrucibleEntity.TIME*32f);
    }
    /**
     * Sequenced Assembly recipes an Artisan can run as one batch: a single certain result, every step's item consumed
     * (a deployer that keeps its held item cannot be paid up front), no unknown step kinds.
     */
    private static List<Producer> assemblies(ServerLevel level){
        var out=new ArrayList<Producer>();
        for(var holder:SequencedAssemblyHelper.allRecipes(level)){
            if(!SequencedAssemblyHelper.isSupported(holder))continue;
            var r=holder.value();if(r.resultPool.size()!=1)continue;
            var result=r.resultPool.getFirst().getStack().copy();if(result.isEmpty())continue;
            var ins=new ArrayList<Ingredient>();ins.add(r.getIngredient());
            var fluids=new ArrayList<SizedFluidIngredient>();boolean ok=true;
            int steps=SequencedAssemblyHelper.totalSteps(r);
            for(int k=0;k<steps&&ok;k++){
                var spec=SequencedAssemblyHelper.describeStep(r,k);
                if(spec.kind()==SequencedAssemblyHelper.StepKind.OTHER||spec.keepHeldItem())ok=false;
                if(spec.requiresItem())ins.add(spec.itemIngredient());
                if(spec.requiresFluid())fluids.add(spec.fluidIngredient());
            }
            if(!ok||ins.size()>16)continue;
            out.add(new Producer(holder.id(),Kind.ASSEMBLY,holder,ins,List.of(result),fluids,steps*(float)AssemblyGolemEntity.WORK_PER_STEP));
        }
        return out;
    }
    /** Reads AxeItem's protected stripping table without an access transformer. */
    private static final class StripTable extends AxeItem{
        private StripTable(){super(null,null);}
        static Map<Block,Block> map(){return STRIPPABLES;}
    }

    // ---- search ----
    private static final class Search{
        final ServerLevel level;final Stock stock;final ProjectTableEntity view;final Abilities can;
        final Set<Item> path=new HashSet<>();int budget=BUDGET;
        final Map<Ingredient,Integer> available=new IdentityHashMap<>();
        String blocker="";
        Search(ServerLevel level,Stock stock,Abilities can){
            this.level=level;this.stock=stock;this.view=stock.view();this.can=can;
            if(!can.goal().isEmpty())path.add(can.goal().getItem());
        }
        /**
         * Make one unit toward {@code need}, one position of {@code demand}. The demand is everything the chain
         * still needs at this level: the order, minus parts being made, plus inputs of the producers making them.
         * A step must let strictly more of that demand be filled, so it can never trade away a part the order
         * (or a producer above it) is already counting on.
         */
        Step find(Ingredient need,List<Ingredient> demand,int depth){
            if(depth>MAX_DEPTH||budget<=0)return null;
            var seen=new HashSet<Item>();int options=0;
            for(var option:ranked(need)){
                var item=option.getItem();
                if(!seen.add(item)||path.contains(item))continue;
                if(++options>OPTIONS)break;
                path.add(item);
                try{
                    int tried=0;
                    for(var p:candidates(item)){
                        if(budget--<=0)return null;
                        if(++tried>PRODUCERS)break;
                        var step=tryProducer(p,need,demand,depth);
                        if(step!=null)return step;
                    }
                }finally{path.remove(item);}
            }
            return null;
        }
        /** Common ingots have more than six firing/processing recipes. Give on-hand feed a chance before trimming. */
        private List<Producer> candidates(Item item){
            var choices=index(level).byOutput().getOrDefault(item,List.of());
            var policy=WorkshopRecipePolicy.of(item.getDefaultInstance());
            if(policy.waitForPreferred()){
                int best=choices.stream().filter(this::supported)
                        .filter(p->p.inputs().stream().noneMatch(in->path.stream().anyMatch(i->in.test(i.getDefaultInstance()))))
                        .mapToInt(p->WorkshopRecipePolicy.priority(level,p.id(),item.getDefaultInstance())).min().orElse(Integer.MAX_VALUE);
                choices=choices.stream().filter(p->WorkshopRecipePolicy.priority(level,p.id(),item.getDefaultInstance())<=best).toList();
            }
            // Before recursing into an alternative (e.g. stripping waxed copper back to ingots),
            // try the recipes the drawing can already pay. One stack must cover every occurrence.
            boolean building=can.preferOnHand();
            if(choices.size()<=PRODUCERS&&(!building||choices.size()<2))return choices;
            var payable=new ArrayList<Producer>();
            var other=new ArrayList<Producer>();
            for(var p:choices){
                if(p.kind()==Kind.SMELT&&!can.fires())continue;
                boolean stocked=p.inputs().stream().allMatch(in->available.computeIfAbsent(in,view::countAvailableIngredient)>0);
                if(stocked&&(!building||view.missingIngredients(p.inputs()).isEmpty()))payable.add(p);
                else other.add(p);
            }
            payable.addAll(other);
            return payable;
        }
        private boolean supported(Producer p){
            return switch(p.kind()){
                case CRAFT -> !level.getGameRules().getBoolean(GameRules.RULE_LIMITED_CRAFTING);
                case GRID -> GridCrafting.size(p.holder().value())<=can.grid();
                case SMELT -> can.fires();
                default -> can.runs(p);
            };
        }
        /**
         * A tag can name dozens of items (every stripped log). Try first those whose producers' inputs the stock
         * already holds, so the {@link #OPTIONS} cut-off drops unlikely variants, not the one in the drawer.
         */
        private List<ItemStack> ranked(Ingredient need){
            var items=need.getItems();if(items.length<=1)return Arrays.asList(items);
            var scored=new ArrayList<Map.Entry<ItemStack,Double>>();
            for(int i=0;i<items.length&&i<64;i++){
                double best=0;
                for(var p:index(level).byOutput().getOrDefault(items[i].getItem(),List.of())){
                    int have=0;for(var in:p.inputs())if(view.countAvailableIngredient(in)>0)have++;
                    best=Math.max(best,p.inputs().isEmpty()?0:have/(double)p.inputs().size());
                }
                scored.add(Map.entry(items[i],best));
            }
            scored.sort((a,b)->Double.compare(b.getValue(),a.getValue())); // stable: ties keep tag order
            return scored.stream().map(Map.Entry::getKey).toList();
        }
        private Step tryProducer(Producer p,Ingredient need,List<Ingredient> demand,int depth){
            String intervention="";
            switch(p.kind()){
                case CRAFT->{if(level.getGameRules().getBoolean(GameRules.RULE_LIMITED_CRAFTING))return null;} // no player recipe book here
                case SMELT->{if(!can.fires())return null;}
                case GRID->{if(GridCrafting.size(p.holder().value())>can.grid())return null;}
                default->{
                    if(!can.runs(p)){
                        if(!blocker.isEmpty())return null;
                        intervention=can.blocker(p);
                        if(intervention.isEmpty())return null;
                    }
                }
            }
            var extra=can.fluidNeeds(p);if(extra==null)return null; // a fluid this golem cannot hold
            var ins=new ArrayList<>(p.inputs());ins.addAll(extra);
            // A producer that eats something we are already trying to make would loop (ingot -> block -> ingot).
            for(var in:ins)for(var item:path)if(in.test(new ItemStack(item)))return null;
            var outs=p.outputs();
            var product=outs.stream().filter(need::test).findFirst().orElse(null);
            if(product==null)return null;
            if(!intervention.isEmpty()){
                // Report a tool only when stock could perform this exact useful step if the player fitted it.
                if(view.transformSupply(ins,outs,true)&&improves(view,demand,ins,outs))
                    blocker=product.getHoverName().getString()+" · "+intervention;
                return null;
            }
            if(view.transformSupply(ins,outs,true)&&improves(view,demand,ins,outs)&&can.mayDispatch(p)){
                if(p.kind()==Kind.FABRICATE){
                    var reason=can.fabricationBlocker(p);
                    if(!reason.isEmpty()){
                        if(blocker.isEmpty())blocker=product.getHoverName().getString()+" · "+reason;
                        return null;
                    }
                }
                return new Step(p,product,need,demand,extra);
            }
            // Not possible (or not helpful) yet: make more of whichever of its inputs the chain is short of.
            var child=new ArrayList<>(demand);child.remove(need);child.addAll(ins);
            if(child.size()>MAX_DEMAND)return null;
            for(var missing:shortOf(view,child)){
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
    /**
     * How many runs of {@code ins -> outs} to make in one batch, at least one: the fewest runs that let the stock finish
     * the most complete copies of {@code demand}, capped at {@code cap} and one stack of each product. Counting whole
     * copies is what keeps a batch from eating stock the order needs as it is (planks into sticks for a hook that also
     * needs a plank) or making more than the rest of the order can use. When no number of runs finishes a copy (the
     * order still waits on other parts), the step runs once, as before.
     */
    static int batch(ProjectTableEntity view,List<Ingredient> ins,List<ItemStack> outs,List<Ingredient> demand,int cap){
        for(var out:outs)if(!out.isEmpty())cap=Math.min(cap,out.getMaxStackSize()/Math.max(1,out.getCount()));
        var wanted=demand.stream().filter(in->!in.isEmpty()).toList();
        if(cap<=1||wanted.isEmpty()||ins.isEmpty())return 1;
        int most=Math.max(1,MAX_DEMAND/wanted.size());
        var scratch=view.scratch();
        int copies=0,best=1,bestCopies=0;
        for(int runs=1;runs<=cap;runs++){
            if(!scratch.transformSupply(ins,outs,false))break;
            // Whole copies can fall as a run eats raw stock, or rise as it makes parts: walk to the new count.
            while(copies>0&&!finishes(scratch,wanted,copies))copies--;
            while(copies<most&&finishes(scratch,wanted,copies+1))copies++;
            if(copies>bestCopies){bestCopies=copies;best=runs;}
            if(copies==most)break;
        }
        return best;
    }
    /** The stock fills every position of {@code copies} copies of {@code demand} at once. */
    private static boolean finishes(ProjectTableEntity stock,List<Ingredient> demand,int copies){
        var many=new ArrayList<Ingredient>(demand.size()*copies);
        for(int i=0;i<copies;i++)many.addAll(demand);
        return stock.satisfiedAfter(many,List.of(),List.of())==many.size();
    }
    /** As many whole copies of {@code demand} as a plan can reason about at once. */
    static List<Ingredient> repeated(List<Ingredient> demand){
        var many=new ArrayList<Ingredient>();int copies=Math.max(1,MAX_DEMAND/Math.max(1,demand.size()));
        for(int i=0;i<copies;i++)many.addAll(demand);
        return many.size()>MAX_DEMAND?demand:many;
    }
    /** Ingredients whose required multiplicity exceeds what the stock holds. */
    static List<Ingredient> shortOf(ProjectTableEntity table,List<Ingredient> needs){
        return List.copyOf(new LinkedHashSet<>(table.missingIngredients(needs)));
    }

    /** One step toward {@code order}, or null when nothing in stock can help. Never touches stock. */
    record SearchResult(Step step,String blocker){}
    static SearchResult planWithBlocker(ServerLevel level,Stock stock,List<Ingredient> order,Abilities can){
        if(stock==null||order.isEmpty()||order.size()>ProjectTableEntity.MAX_ORDER)return new SearchResult(null,"");
        var root=order.stream().filter(in->!in.isEmpty()).toList();
        var search=new Search(level,stock,can);
        for(var missing:shortOf(search.view,root)){
            var step=search.find(missing,root,0);
            if(step!=null)return new SearchResult(step,"");
            if(search.budget<=0)break;
        }
        return new SearchResult(null,search.blocker);
    }
    static Step plan(ServerLevel level,Stock stock,List<Ingredient> order,Abilities can){
        return planWithBlocker(level,stock,order,can).step();
    }
    static Step plan(ServerLevel level,ProjectTableEntity table,List<Ingredient> order,Abilities can){
        return table==null?null:plan(level,tableStock(table),order,can);
    }

    /** Re-check and pay a finished item-only step in one transaction. False leaves stock untouched. */
    static boolean commit(ServerLevel level,Stock stock,Producer p,List<Ingredient> demand){
        if(p==null||p.kind()==Kind.SMELT||p.kind()==Kind.FABRICATE||!p.fluids().isEmpty())return false;
        // Stock may have moved while the golem worked; the step must still help, or it is dropped unpaid.
        if(!improves(stock.view(),demand,p.inputs(),p.outputs()))return false;
        return stock.transform(p.inputs(),p.roll(level),false);
    }
}
