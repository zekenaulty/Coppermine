package dev.zythis.coppermine;

import java.util.function.Predicate;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.kinetics.deployer.ItemApplicationRecipe;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import com.simibubi.create.content.processing.recipe.HeatCondition;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import com.simibubi.create.content.processing.sequenced.SequencedAssemblyRecipe;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * One golem for the whole bench: mixing, pressing and compacting (with item application, deploying and,
 * with a saw, cutting) in Process mode; ordinary crafting-table recipes in Crafting mode; Sequenced Assembly in
 * Assembly mode. Axes, Omni-Tools and Mechanical Saws strip logs. A Mechanical Saw or a Saw Arbor fitted to an
 * Omni-Tool also runs Create cutting recipes. It changes tools as a step needs them and crafts an ordinary
 * one when there is none and the stock can make it. Each batch makes as many as the stock allows, up to a stack (see {@link CopperlineConfig}). Its own
 * Stone Crucible fires lava buckets, its basin holds 4,000 mB, and parts it makes for itself stay in its own
 * buffer: only finished targets go to the workstation.
 *
 * <p>An Omni-Tool in its slot learns woodcutting from the work (the golem earns no player any skill) and speeds the
 * Artisan up with its level; a Keen one more so. The Artisan keeps its own Omni-Tool mended with the tool's core
 * material from its stock. It can stow a worn tool and reclaim it once its core material arrives.
 * At a station with a Toolmaking Module it also works in
 * <b>Tooling</b> mode, mending worn Omni-Tools left in the drawer.
 */
public final class ArtisanGolemEntity extends AbstractMechanicalGolemEntity {
    public enum Mode{PROCESS,CRAFTING,ASSEMBLY,TOOLING;
        public String label(){return switch(this){case PROCESS->"Process";case CRAFTING->"Crafting";case ASSEMBLY->"Assembly";case TOOLING->"Tooling";};}}
    public static final int TANK=4000, ASSEMBLY_STEP=AssemblyGolemEntity.WORK_PER_STEP;

    public final FluidTank tank=new FluidTank(TANK){@Override protected void onContentsChanged(){setChanged();sendData();}};
    public final ItemStackHandler tool=new ItemStackHandler(1){
        @Override public int getSlotLimit(int slot){return 1;}
        @Override public boolean isItemValid(int slot,ItemStack s){return isTool(s)||OmniTool.is(s);}
        @Override public ItemStack insertItem(int slot,ItemStack stack,boolean simulate){return toolSlotLocked()?stack:super.insertItem(slot,stack,simulate);}
        @Override public ItemStack extractItem(int slot,int amount,boolean simulate){return toolSlotLocked()?ItemStack.EMPTY:super.extractItem(slot,amount,simulate);}
        @Override protected void onContentsChanged(int slot){setChanged();sendData();}
    };
    private final ProjectTableEntity buffer;
    private Mode mode=Mode.PROCESS;
    private ItemStack target=ItemStack.EMPTY;
    private ResourceLocation chosen;
    private boolean recipePinned, automaticResolved;
    private Collection<RecipeHolder<?>> automaticCatalog;
    private final List<ItemStack> products=new ArrayList<>();
    private ConstructionJob construction;
    final BuilderTrip builder = new BuilderTrip(this);

    ConstructionJob buildOrder() { return construction; }
    void endBuild() {
        construction = null;
        setChanged();
    }
    private boolean committed;
    private GolemSkills.Discipline committedDiscipline=GolemSkills.Discipline.CRAFTING;
    private long committedExperience;
    private UUID committedToolId;
    private int committedToolUses;
    private float remaining,total;
    private long batches;
    private String state="Choose an output from JEI";

    public ArtisanGolemEntity(BlockPos p,BlockState s){
        super(ArtisanGolemContent.ENTITY.get(),p,s);
        buffer=new ProjectTableEntity(p,ProjectTableContent.BLOCK.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,net.minecraft.core.Direction.NORTH)){
            @Override public boolean isRemoved(){return ArtisanGolemEntity.this.isRemoved();}
            @Override public boolean stillValid(Player player){return beltMounted()?dockValid(player):net.minecraft.world.Container.stillValidBlockEntity(ArtisanGolemEntity.this,player);}
            @Override ArtisanGolemEntity dockedArtisan(){return beltMounted()?ArtisanGolemEntity.this:null;}
            @Override public void setChanged(){super.setChanged();ArtisanGolemEntity.this.setChanged();}
            @Override protected Component getDefaultName(){return Component.translatable("gui.coppermine.artisan.buffer");}
        };
    }
    @Override public void setLevel(Level l){super.setLevel(l);buffer.setLevel(l);}
    public ProjectTableEntity buffer(){return buffer;}
    /** Strips logs: an axe, a working Omni-Tool, or a saw. */
    public static boolean isTool(ItemStack s){return s.getItem() instanceof AxeItem||isSaw(s)||OmniTool.can(s,OmniTool.Function.WOODCUTTING);}
    private static boolean hasSawArbor(ItemStack s){return OmniTool.treatment(s,OmniTreatment.Treatment.SAW_ARBOR)>0;}
    static boolean isSaw(ItemStack s){return AllBlocks.MECHANICAL_SAW.isIn(s)||OmniTool.usable(s)&&hasSawArbor(s);}
    public ItemStack fittedTool(){return tool.getStackInSlot(0);}
    /** Keep an in-flight batch's actual tool present until its earned experience has been applied. */
    public boolean toolSlotLocked(){return committed||mobility.away();}
    @Override public ItemStack activeTool(){
        var work=currentDiscipline();
        return work==GolemSkills.Discipline.WOODCUTTING||work==GolemSkills.Discipline.CUTTING?fittedTool():ItemStack.EMPTY;
    }
    public boolean strips(){return isTool(fittedTool());}
    public Mode mode(){return mode;}
    public ItemStack target(){return target.copy();}
    @Override protected boolean dispatchPaid(){return committed;}
    @Override protected boolean hasPersonalOrder(){return construction!=null||!target.isEmpty()||mode==Mode.TOOLING;}
    @Override String dispatchProcessBlocker(ProcessingRecipe<?,?> r,GolemWorkstation ws){
        if(!r.getRequiredHeat().testBlazeBurner(heatLevel(ws)))return "Needs "+r.getRequiredHeat().getSerializedName()+" heat";
        var buckets=bucketsFor(r.getFluidIngredients());
        if(buckets==null)return "Incompatible basin fluid";
        if(!buckets.isEmpty() && !stock(ws).transform(buckets,List.of(),true)){
            for(var fluid:r.getFluidIngredients()){
                int missing=Math.max(0,fluid.amount()-tank.getFluidAmount());
                if(missing>0 && reach(ws).available(fluid.ingredient()::test,missing)<missing)
                    return "Supply "+fluid.amount()+" mB "+GolemWorkReport.fluid(fluid)+" to the basin";
            }
        }
        return "";
    }
    private Mode executionMode(ServerLevel sl){
        if(stationJob()==null)return mode;
        var id=stationJob().recipe();
        var recipe=sl.getRecipeManager().byKey(id);
        if(recipe.isPresent()&&recipe.get().value() instanceof SequencedAssemblyRecipe)return Mode.ASSEMBLY;
        var p=WorkshopPlanner.producer(sl,id);
        if(p!=null&&(p.kind()==WorkshopPlanner.Kind.CRAFT||p.kind()==WorkshopPlanner.Kind.FABRICATE||p.kind()==WorkshopPlanner.Kind.GRID))return Mode.CRAFTING;
        return Mode.PROCESS;
    }
    @Override protected ItemStack productionTarget(){return target;}
    @Override protected List<ItemStack> paidOutputs(){return products;}
    public String status(){return mobility.away()?mobility.status():beltStatus(state);}
    // Server-only observation for the open Artisan menu. Never pack, save or broadcast it.
    private GolemReach.Pickup pickup;
    private long pickupUntil;

    void recordPickup(GolemReach.Pickup accepted) {
        pickup = accepted;
        pickupUntil = level.getGameTime() + 200;
    }

    GolemReach.Pickup recentPickup() {
        if (level == null || level.getGameTime() >= pickupUntil) pickup = null;
        return pickup;
    }

    @Override public String reportAction(){return status();}
    @Override protected String reportOrder(){
        var product=committed&&!products.isEmpty()?products.getFirst():target;
        if(committed&&committedDiscipline==GolemSkills.Discipline.TOOLMAKING&&!product.isEmpty())
            return "Repairing "+product.getHoverName().getString();
        if(!committed&&mode==Mode.TOOLING)return "Mend a worn Omni-Tool from the workstation drawer";
        return product.isEmpty()?mode.label()+" · "+menuTitle().getString():"Making "+product.getHoverName().getString();
    }
    @Override protected float remainingActionWork(){return committed?remaining:0;}
    public long batches(){return batches;}
    private int lastBatch;
    /** Runs in the batch started last. */
    public int lastBatch(){return lastBatch;}
    public int progress(){return !committed||total<=0?0:Math.clamp(Math.round(1000*(1-remaining/total)),0,1000);}
    @Override public String workerRole(){return "artisan";}
    public Component menuTitle(){return Component.translatable("block.coppermine.artisan_golem");}
    @Override public Component quickStatus(){return Component.literal(menuTitle().getString()+" · "+mode.label()+" · "+state);}
    // The three golems it replaces, in one body.
    @Override public float calculateStressApplied(){
        return lastStressApplied=(float)(BlockStressValues.getImpact(AllBlocks.MECHANICAL_MIXER.get())+BlockStressValues.getImpact(AllBlocks.MECHANICAL_PRESS.get())+GolemContent.ASSEMBLY_GOLEM_STRESS+mobility.stress());
    }

    // ---------------- recipe choice ----------------
    /** Recipe ids for the current target in the current mode. */
    public List<ResourceLocation> recipes(){
        if(!(level instanceof ServerLevel sl)||target.isEmpty())return List.of();
        var out=new ArrayList<ResourceLocation>();
        if(mode==Mode.ASSEMBLY){for(var h:SequencedAssemblyHelper.findRecipesForProduct(sl,target.getItem()))out.add(h.id());return out;}
        for(var p:WorkshopPlanner.producersFor(sl,target.getItem())){
            boolean fits=mode==Mode.CRAFTING?p.kind()==WorkshopPlanner.Kind.CRAFT||p.kind()==WorkshopPlanner.Kind.GRID||p.kind()==WorkshopPlanner.Kind.FABRICATE
                    :mode==Mode.TOOLING?false
                    :(p.kind()==WorkshopPlanner.Kind.PROCESS&&supported(p))||p.kind()==WorkshopPlanner.Kind.STRIP||p.kind()==WorkshopPlanner.Kind.LAVA;
            if(fits)out.add(p.id());
        }
        // Stripping takes an axe or a saw, so it goes before a saw-only cutting recipe for the same log.
        out.sort(Comparator.comparingInt((ResourceLocation id)->WorkshopRecipePolicy.priority(sl,id,target))
                .thenComparing(id->!id.getPath().startsWith("strip/")||!id.getNamespace().equals("coppermine")).thenComparing(ResourceLocation::toString));
        return out;
    }
    // Immutable lists throw on contains(null): a newly placed golem has no target or chosen recipe yet.
    private void chooseAutomaticMode(){
        Mode best=Mode.PROCESS;int priority=Integer.MAX_VALUE;
        for(var candidate:List.of(Mode.PROCESS,Mode.CRAFTING,Mode.ASSEMBLY)){
            mode=candidate;
            for(var id:recipes()){
                int rank=WorkshopRecipePolicy.priority(level,id,target);
                if(rank<priority){priority=rank;best=candidate;}
            }
        }
        mode=best;
    }
    public ResourceLocation selected(){
        if(!recipePinned && level instanceof ServerLevel sl && automaticCatalog!=sl.getRecipeManager().getRecipes()){
            automaticCatalog=sl.getRecipeManager().getRecipes();automaticResolved=false;
        }
        if(!recipePinned && !automaticResolved && !committed && !target.isEmpty() && level instanceof ServerLevel){
            chooseAutomaticMode();chosen=null;automaticResolved=true;
        }
        var list=recipes();if(chosen!=null&&list.contains(chosen))return chosen;return list.isEmpty()?null:list.getFirst();
    }
    public void select(ItemStack sample,ResourceLocation recipe){
        resetSupplyChoice();
        pickup=null;
        clearIngredientPreparation();target=sample.isEmpty()?ItemStack.EMPTY:sample.copyWithCount(1);chosen=recipe;
        recipePinned=recipe!=null;automaticResolved=false;
        if(recipe==null && !target.isEmpty())chooseAutomaticMode();
        // Pick the first mode that can make it, so a JEI drop "just works".
        if(!target.isEmpty()&&(recipes().isEmpty() || recipe!=null&&!recipes().contains(recipe))){
            var previous=mode==Mode.TOOLING?Mode.CRAFTING:mode;
            for(var m:List.of(Mode.PROCESS,Mode.CRAFTING,Mode.ASSEMBLY)){
                mode=m;
                if(recipe==null?!recipes().isEmpty():recipes().contains(recipe))break;
                mode=previous;
            }
        }
        chosen=selected();setChanged();sendData();
    }
    public void cycle(int delta){resetSupplyChoice();var list=recipes();if(list.isEmpty())return;clearIngredientPreparation();int i=Math.max(0,list.indexOf(selected()));chosen=list.get(Math.floorMod(i+delta,list.size()));recipePinned=true;setChanged();sendData();}
    public void nextMode(){resetSupplyChoice();clearIngredientPreparation();recipePinned=true;mode=Mode.values()[(mode.ordinal()+1)%Mode.values().length];chosen=selected();setChanged();sendData();}
    public boolean editable(ServerPlayer p){return construction==null&&!isRemoved()&&p.containerMenu instanceof ArtisanGolemMenu m&&m.golem()==this&&(beltMounted()?dockValid(p):p.canInteractWithBlock(worldPosition,0)&&IntegrationContent.mayModify(p,worldPosition,net.minecraft.world.InteractionHand.MAIN_HAND));}

    // ---------------- abilities ----------------
    private static final Set<String> TYPES=Set.of("mixing","pressing","compacting","item_application","deploying","cutting");
    private boolean supported(WorkshopPlanner.Producer p){
        var holder=p.holder();if(holder==null)return false;
        var key=net.minecraft.core.registries.BuiltInRegistries.RECIPE_TYPE.getKey(holder.value().getType());
        if(key==null||!key.getNamespace().equals("create")||!TYPES.contains(key.getPath()))return false;
        // A deployer that keeps its held item would need the item back; the bench consumes what it applies.
        return !(holder.value() instanceof ItemApplicationRecipe a&&a.shouldKeepHeldItem());
    }
    private HeatLevel heatLevel(GolemWorkstation ws){
        if(ws instanceof AdvancedRefineryEntity refinery&&(beltMounted()||!refinery.hearth.empty()))return refinery.workshopHeat();
        if(beltMounted())return HeatLevel.NONE;
        HeatLevel best=HeatLevel.NONE;
        for(var pos:List.of(worldPosition.below(),ws.workstationPos().below())){
            if(!level.isLoaded(pos))continue;HeatLevel h=level.getBlockEntity(pos) instanceof SolarHeatReceiverEntity solar&&!solar.isPaused()?solar.heatLevel():BasinBlockEntity.getHeatLevelOf(level.getBlockState(pos));
            if(h.ordinal()>best.ordinal())best=h;
        }return best;
    }
    private boolean needsSaw(WorkshopPlanner.Producer p){return p.holder()!=null&&p.holder().value().getType()==AllRecipeTypes.CUTTING.getType();}
    @Override protected String nativeBlocker(WorkshopPlanner.Producer p,GolemWorkstation ws){
        if(p.kind()==WorkshopPlanner.Kind.FABRICATE)return fabricationLesson(p);
        var need=toolFor(p);
        if(need==null||hasTool(ws,need))return "";
        if(p.kind()==WorkshopPlanner.Kind.PROCESS&&(!supported(p)||!(p.holder().value() instanceof ProcessingRecipe<?,?> r)
                ||!r.getRequiredHeat().testBlazeBurner(heatLevel(ws))))return "";
        if(need.canMend(fittedTool()))return repairShortage(ws,fittedTool());
        return need==ToolUse.STRIP?"Fit an axe or Mechanical Saw to strip wood":"Fit a Mechanical Saw or an Omni-Tool with a Saw Arbor to cut stock";
    }
    @Override protected boolean runsNative(WorkshopPlanner.Producer p,GolemWorkstation ws){
        return switch(p.kind()){
            case FABRICATE->knowsPlan(p);
            case STRIP->hasTool(ws,ToolUse.STRIP);
            case LAVA,ASSEMBLY->true;
            case PROCESS->supported(p)&&(!needsSaw(p)||hasTool(ws,ToolUse.CUT))
                    &&p.holder().value() instanceof ProcessingRecipe<?,?> r&&r.getRequiredHeat().testBlazeBurner(heatLevel(ws));
            default->false;
        };
    }
    private static Fluid fluidOf(SizedFluidIngredient need){
        for(var candidate:need.getFluids()){
            var fluid=candidate.getFluid();
            if(fluid!=Fluids.EMPTY&&fluid.getBucket()!=Items.AIR)return fluid;
        }
        return null;
    }
    private record BasinPayment(List<Ingredient> buckets,FluidStack remainder){}
    /** Spend matching basin contents first. Whole buckets can supply a second fluid without mixing tanks.
     * Partial buckets leave their exact remainder in the single basin. */
    private BasinPayment basinPayment(List<SizedFluidIngredient> fluids){
        return basinPayment(fluids, tank.getFluid().copy());
    }
    private BasinPayment basinPayment(List<SizedFluidIngredient> fluids, FluidStack held){
        var buckets=new ArrayList<Ingredient>();
        for(var need:fluids){
            int missing=need.amount();
            if(!held.isEmpty()&&need.ingredient().test(held)){
                int fromTank=Math.min(held.getAmount(),missing);
                held.shrink(fromTank);missing-=fromTank;
            }
            if(missing<=0)continue;
            var fluid=fluidOf(need);
            if(fluid==null)return null;
            var bucket=fluid.getBucket();
            var full=net.neoforged.neoforge.fluids.FluidUtil.getFluidContained(bucket.getDefaultInstance()).orElse(FluidStack.EMPTY);
            if(full.isEmpty()||!need.ingredient().test(full))return null;
            while(missing>0){
                if(buckets.size()>=ProjectTableEntity.MAX_ORDER)return null;
                buckets.add(Ingredient.of(bucket));missing-=full.getAmount();
            }
            if(missing<0){
                if(!held.isEmpty()||-missing>TANK)return null;
                held=full.copyWithAmount(-missing);
            }
        }
        return new BasinPayment(buckets,held);
    }
    private List<Ingredient> bucketsFor(List<SizedFluidIngredient> fluids){
        var plan=basinPayment(fluids);
        return plan==null?null:plan.buckets();
    }
    @Override protected List<Ingredient> fluidNeeds(WorkshopPlanner.Producer p){return p.fluids().isEmpty()?List.of():bucketsFor(p.fluids());}
    /** Reserve ingredients and filled containers together so a failed batch cannot spend either twice. */
    private boolean pay(WorkshopPlanner.Stock stock,List<Ingredient> items,List<SizedFluidIngredient> fluids,
                        List<ItemStack> returns,boolean simulate){
        if(fluids.isEmpty())return stock.transform(items,returns,simulate);
        fillFromReach(fluids);
        var plan=basinPayment(fluids);if(plan==null)return false;
        var inputs=new ArrayList<>(items);inputs.addAll(plan.buckets());
        if(!stock.transform(inputs,returns,simulate))return false;
        if(!simulate)tank.setFluid(plan.remainder());
        return true;
    }
    /** Draw recipe fluids into the basin from a Spring or tank in reach before reaching for filled buckets. */
    private void fillFromReach(List<SizedFluidIngredient> fluids){
        if(fluids.isEmpty()||level==null||level.getGameTime()%10!=0)return;
        GolemReach reach=null;
        for(var f:fluids){
            var fluid=fluidOf(f);if(fluid==null)continue;
            var held=tank.getFluid();if(!held.isEmpty()&&held.getFluid()!=fluid)continue;
            int need=Math.min(f.amount()-held.getAmount(),TANK-tank.getFluidAmount());if(need<=0)continue;
            if(reach==null)reach=reach(null);
            var got=reach.drain(fluid,need);if(!got.isEmpty())tank.fill(got,IFluidHandler.FluidAction.EXECUTE);
        }
    }
    private void wearTool(WorkshopPlanner.Producer p){
        wearTool(p,false);
    }
    private void wearTool(WorkshopPlanner.Producer p,boolean deferLearning){
        if(toolFor(p)==null)return;
        var t=fittedTool();if(t.isEmpty()||AllBlocks.MECHANICAL_SAW.isIn(t))return;
        boolean learns=deferLearning&&OmniTool.can(t,OmniTool.Function.WOODCUTTING);
        var worn=deferLearning?OmniTool.golemWear(t,(ServerLevel)level,OmniTool.Function.WOODCUTTING,1)
                :OmniTool.golemUse(t,(ServerLevel)level,OmniTool.Function.WOODCUTTING,1);
        if(learns){committedToolId=OmniTool.id(worn);committedToolUses++;}
        tool.setStackInSlot(0,worn);
    }
    // ---------------- changing tools ----------------
    private enum ToolUse implements Predicate<ItemStack>{
        STRIP,CUT;
        @Override public boolean test(ItemStack s){return this==STRIP?isTool(s):isSaw(s);}
        boolean canMend(ItemStack s){return OmniTool.broken(s)&&(this==STRIP||hasSawArbor(s));}
        boolean usableOmni(ItemStack s){return OmniTool.usable(s)&&test(s);}
    }
    private ToolUse toolFor(WorkshopPlanner.Producer p){
        if(p==null)return null;
        if(p.kind()==WorkshopPlanner.Kind.STRIP)return ToolUse.STRIP;
        if(p.kind()==WorkshopPlanner.Kind.PROCESS&&needsSaw(p))return ToolUse.CUT;
        return null;
    }
    private static Ingredient stripTools,saws;
    /** Every item that could fill {@code need}, as one ingredient for the planner to make. Built once. */
    private static Ingredient toolIngredient(ToolUse need){
        boolean sawOnly=need==ToolUse.CUT;
        var cached=sawOnly?saws:stripTools;if(cached!=null)return cached;
        // Never an Omni-Tool: a golem does not make itself a fresh one to replace a worn one.
        cached=Ingredient.of(net.minecraft.core.registries.BuiltInRegistries.ITEM.stream().filter(i->!(i instanceof OmniTool)).map(ItemStack::new).filter(need));
        if(sawOnly)saws=cached;else stripTools=cached;
        return cached;
    }
    private List<ProjectTableEntity> toolStores(GolemWorkstation ws){
        var table=ws==null?null:ws.drawer(level);
        return table==null?List.of(buffer):List.of(buffer,table);
    }
    private boolean repairableFor(ItemStack stack,ToolUse need,List<ProjectTableEntity> stores,GolemWorkstation ws){
        if(!need.canMend(stack))return false;
        var metal=OmniTool.repairItem(stack);
        return stores.stream().anyMatch(store->store.countAvailableIngredient(Ingredient.of(metal))>0)||canReachRepairMetal(ws,metal);
    }
    private boolean hasTool(GolemWorkstation ws,ToolUse need){
        if(need.test(fittedTool()))return true;
        var stores=toolStores(ws);
        if(repairableFor(fittedTool(),need,stores,ws))return true;
        for(var store:stores)for(int i=0;i<store.drawerSlots();i++){
            if(store.automationCount(ProjectTableEntity.GRID+i)==0)continue;
            var candidate=store.drawerPreview(ProjectTableEntity.GRID+i);
            if(need.test(candidate)||repairableFor(candidate,need,stores,ws))return true;
        }
        return reachableOmni(ws,need,stores);
    }
    private final long[] reachCheckAt=new long[ToolUse.values().length];
    private final boolean[] omniInReach=new boolean[ToolUse.values().length];
    private long preferCheckAt;
    private boolean reachableOmni(GolemWorkstation ws,ToolUse need,List<ProjectTableEntity> stores){
        long now=level.getGameTime();
        int index=need.ordinal();
        if(now>=reachCheckAt[index]){
            reachCheckAt[index]=now+20;
            omniInReach[index]=reach(ws).canTakeOne(s->need.usableOmni(s)||repairableFor(s,need,stores,ws));
        }
        return omniInReach[index];
    }
    private boolean equip(GolemWorkstation ws,ToolUse need){
        var old=fittedTool();
        boolean fits=need.test(old);
        // A reserved batch must teach the tool that did that work. Another tool may take over next batch.
        if(committedToolUses>0||fits&&OmniTool.is(old))return fits;
        long now=level.getGameTime();
        if(fits&&now<preferCheckAt)return true;
        if(fits)preferCheckAt=now+20;
        var stores=toolStores(ws);
        if(repairableFor(old,need,stores,ws)){mendFitted(ws);return need.test(fittedTool());}

        ProjectTableEntity from=null;int slot=-1,best=-1,bestWear=-1;
        for(var store:stores)for(int i=0;i<store.drawerSlots();i++){
            if(store.automationCount(ProjectTableEntity.GRID+i)==0)continue;
            var candidate=store.drawerPreview(ProjectTableEntity.GRID+i);
            if(candidate.isEmpty())continue;
            int score;
            if(OmniTool.is(candidate)){
                if(need.test(candidate))score=3;
                else if(repairableFor(candidate,need,stores,ws))score=2;
                else continue;
            }else{
                if(fits||!need.test(candidate))continue;
                score=isSaw(candidate)?1:0;
            }
            int remaining=candidate.getMaxDamage()-candidate.getDamageValue();
            if(score>best||score==best&&remaining>bestWear){from=store;slot=i;best=score;bestWear=remaining;}
        }
        if(best<2&&reachableOmni(ws,need,stores)){
            var reach=reach(ws);
            Predicate<ItemStack> repairable=s->repairableFor(s,need,stores,ws);
            boolean fetched=reach.fetchOne(buffer,need::usableOmni)||reach.fetchOne(buffer,repairable);
            omniInReach[need.ordinal()]=false;
            if(fetched)for(int i=0;i<buffer.drawerSlots();i++){
                var candidate=buffer.drawerPreview(ProjectTableEntity.GRID+i);
                if(buffer.automationCount(ProjectTableEntity.GRID+i)>0&&(need.usableOmni(candidate)||repairable.test(candidate))){
                    from=buffer;slot=i;break;
                }
            }
        }
        if(from==null)return fits;
        var fresh=from.withdrawAutomated(ProjectTableEntity.GRID+slot,1,false);if(fresh.isEmpty())return fits;
        if(!old.isEmpty()&&!buffer.tryDepositOutputsAtomically(List.of(old.copy()))&&!from.tryDepositOutputsAtomically(List.of(old.copy()))){
            from.depositDrawer(-1,fresh,false);return fits;
        }
        tool.setStackInSlot(0,fresh);toolChanges++;setChanged();
        if(OmniTool.broken(fresh))mendFitted(ws);
        return need.test(fittedTool());
    }
    private long toolChanges;
    public long toolChanges(){return toolChanges;}
    // ---------------- toolmaking ----------------
    /** The workstation has a Toolmaking Module fitted. */
    boolean toolmaking(GolemWorkstation ws){var t=ws==null?null:ws.drawer(level);return t!=null&&t.hasModule(StationModule.TOOLMAKING);}
    /** Tool practice only assists an operation which uses its edge. */
    @Override protected float workSpeed(float rpm,GolemSkills.Discipline skill){
        float speed=super.workSpeed(rpm,skill);
        boolean edge=skill==GolemSkills.Discipline.WOODCUTTING||skill==GolemSkills.Discipline.CUTTING&&hasSawArbor(fittedTool());
        // Woodland Rhythm is axe work: timber stripping, never a saw arbor's cutting.
        double rhythm=skill==GolemSkills.Discipline.WOODCUTTING?talent("harvest_rhythm"):0;
        return edge?(float)(speed*(1+OmniTool.golemBonus(fittedTool(),OmniTool.Function.WOODCUTTING)+rhythm)):speed;
    }
    private long upkeepTick=-1000;
    /**
     * Keep a fitted Omni-Tool mended from stock with its core material: whenever it is a quarter worn, as much as it
     * needs and the stock holds. A worn-out tool is looked at every second, a working one every five.
     */
    private void upkeep(GolemWorkstation ws){
        var t=fittedTool();if(OmniTool.repairUnits(t)==0)return;
        boolean out=OmniTool.broken(t);
        if(!out&&t.getDamageValue()<t.getMaxDamage()/4)return;
        long now=level.getGameTime();if(now-upkeepTick<(out?20:100))return;upkeepTick=now;
        mendFitted(ws);
    }
    private void mendFitted(GolemWorkstation ws){
        var t=fittedTool();
        var metal=OmniTool.repairItem(t);var stock=stock(ws);if(metal==null||stock==null)return;
        int have=stock.view().countAvailableIngredient(Ingredient.of(metal));
        int units=Math.min(have,OmniTool.repairUnits(t));
        if(units==0){
            if(!canReachRepairMetal(ws,metal)||reach(ws).take(s->s.is(metal),1).isEmpty())return;
            units=1;
        }else{
            var paid=new ArrayList<Ingredient>();for(int n=0;n<units;n++)paid.add(Ingredient.of(metal));
            if(!stock.transform(paid,List.of(),false))return;
        }
        tool.setStackInSlot(0,OmniTool.repair(t,units));repairs++;completedWork(GolemSkills.Discipline.TOOLMAKING,1);setChanged();
    }
    /** While the fitted Omni-Tool is worn out: fetch or make its core material. A status line, or null when it is not. */
    private String mendStatus(GolemWorkstation ws,float rpm){
        var t=fittedTool();if(!OmniTool.broken(t))return null;
        var metal=OmniTool.repairItem(t);
        var making=prepare(ws,List.of(Ingredient.of(metal)),rpm);
        return making!=null?"Mending its tool · "+making+reserveHint(ws,List.of(Ingredient.of(metal))):null;
    }
    private String repairShortage(GolemWorkstation ws,ItemStack tool){
        var metal=OmniTool.repairItem(tool);
        return "Supply "+metal.getDescription().getString()+" to mend "+tool.getHoverName().getString()
            +reserveHint(ws,List.of(Ingredient.of(metal)));
    }
    private long repairs;
    public long repairs(){return repairs;}
    /**
     * In Tooling mode, take one worn Omni-Tool from the drawer with enough of its core material to mend it fully, and start
     * a repair batch that delivers the mended tool. If none can start, report the first worn tool's shortfall.
     */
    private void startRepair(ProjectTableEntity table){
        String blocker=null;
        for(int i=0;i<table.drawerSlots();i++){
            var s=table.drawerPreview(ProjectTableEntity.GRID+i);
            if(!OmniTool.is(s)||!s.isDamaged())continue;
            if(table.automationCount(ProjectTableEntity.GRID+i)==0){
                if(blocker==null)blocker="Waiting to mend "+s.getHoverName().getString()+table.reserveHint(s);
                continue;
            }
            var metal=OmniTool.repairItem(s);int units=OmniTool.repairUnits(s);
            if(metal==null||units<=0)continue;
            int available=table.countAvailableIngredient(Ingredient.of(metal));
            if(available<units){
                if(blocker==null)blocker="Repair "+s.getHoverName().getString()+" · add "+(units-available)+" × "
                    +metal.getDescription().getString()+" to the workstation drawer ("+available+"/"+units+")"+table.reserveHint(List.of(Ingredient.of(metal)));
                continue;
            }
            var worn=table.withdrawAutomated(ProjectTableEntity.GRID+i,1,false);if(worn.isEmpty())continue;
            var paid=new ArrayList<Ingredient>();for(int n=0;n<units;n++)paid.add(Ingredient.of(metal));
            if(!table.transformSupply(paid,List.of(),false)){
                table.depositDrawer(-1,worn,false);
                if(blocker==null)blocker="Clear drawer space for repair returns · "+worn.getHoverName().getString();
                continue;
            }
            products.add(OmniTool.repair(worn,units));repairs++;
            committedDiscipline=GolemSkills.Discipline.TOOLMAKING;committedExperience=1;
            committedToolId=null;committedToolUses=0;lastBatch=1;practicing(committedDiscipline);
            total=remaining=WorkshopPlanner.CRAFT_WORK;committed=true;state="Repairing "+worn.getHoverName().getString();setChanged();sendData();setActiveBlockState(true);
            return;
        }
        idle(blocker==null?"Place a worn Omni-Tool in the workstation drawer to mend it":blocker);
    }

    // ---------------- stock: own buffer first, then the workstation ----------------
    @Override protected List<ProjectTableEntity> fabricationStores(GolemWorkstation ws){return toolStores(ws);}
    @Override protected WorkshopPlanner.Stock stock(GolemWorkstation ws){
        var table=ws.drawer(level);if(table==null)return null;
        return new WorkshopPlanner.Stock(){
            public ProjectTableEntity view(){return ProjectTableEntity.mergedView(buffer,table);}
            public boolean transform(List<Ingredient> ins,List<ItemStack> outs,boolean simulate){
                return GolemSupplies.transform(List.of(buffer,table),ins,outs,simulate);
            }
        };
    }
    @Override protected long stockRevision(){return buffer.supplyRevision()*31;}
    @Override protected boolean commitStep(ServerLevel sl,GolemWorkstation ws,WorkshopPlanner.Stock stock,WorkshopPlanner.Producer p,List<Ingredient> demand){
        if(WorkshopRecipePolicy.consumesGoal(p,stockTarget()))return false;
        if(p.kind()==WorkshopPlanner.Kind.FABRICATE)return super.commitStep(sl,ws,stock,p,demand);
        var need=toolFor(p);
        if(need!=null && !(makeHere ? need.test(fittedTool()) : equip(ws,need)))return false;
        if(!WorkshopPlanner.improves(stock.view(),demand,p.inputs(),p.outputs()))return false;
        if(!pay(stock,p.inputs(),p.fluids(),p.roll(sl),false))return false;
        wearTool(p);return true;
    }
    @Override protected void stageForKiln(GolemWorkstation ws,Ingredient input){
        // The kiln fires whole stacks in one batch, so hand over up to four stacks while the drawer runs low.
        var table=ws.drawer(level);if(table==null)return;
        int stack=input.getItems().length>0?input.getItems()[0].getMaxStackSize():1;
        if(table.countAvailableIngredient(input)>=stack)return;
        for(int moves=0;moves<4;moves++){
            int n=Math.min(stack,buffer.countAvailableIngredient(input));if(n<=0)return;
            var moved=buffer.tryConsumeSupplyIngredient(input,n,false);if(moved.isEmpty())return;
            if(!table.tryDepositOutputsAtomically(List.of(moved))){buffer.tryDepositOutputsAtomically(List.of(moved));return;}
        }
    }

    // ---------------- work ----------------
    // A menu may consent to this particular unpaid personal order only. Never save consent,
    // reuse it for another target or carry it into a station assignment.
    record SupplyChoice(ProjectTableEntity table, BlockPos source, ResourceLocation order, ResourceLocation step) {
        boolean matches(ProjectTableEntity station, WorkshopSupply supply, ResourceLocation id) {
            return table == station && order.equals(id) && Objects.equals(source, supply.source())
                    && Objects.equals(step, supply.recipe() == null ? null : supply.recipe().id());
        }
    }
    private SupplyChoice supplyChoice;
    private boolean makeHere;
    private long nextSupplyCheck;
    private String supplyWait;
    private void resetSupplyChoice() { supplyChoice=null; makeHere=false; supplyWait=null; }
    @Override protected void productionConfigured() { resetSupplyChoice(); }

    SupplyChoice offerPreparation() {
        return supplyChoice!=null && supplyChoice.step!=null && !makeHere && !committed
                && stationJob()==null && remainingCrafts()==1
                && personalProduction().equals(ProductionSettings.NEW_ORDER) ? supplyChoice : null;
    }

    boolean makeHere(SupplyChoice offer) {
        if (offer==null || offer!=offerPreparation() || offer.table.isRemoved()
                || !(level instanceof ServerLevel sl) || !offer.table.getBlockPos().equals(locateCandidateWorkstationPos())
                || !offer.order.equals(selected())) return false;
        var order=order(sl,offer.order);
        if (order==null) return false;
        var supply=WorkshopSupply.find(sl,offer.table,stock(offer.table).view().missingIngredients(order.items()));
        if (supply==null || !offer.matches(offer.table,supply,offer.order) || !spare(supply,order.items())) return false;
        makeHere=true;
        return true;
    }

    // Never borrow a tool or redirect shared stock for a personal substitution. Inputs
    // also needed directly by the final recipe must remain available for that recipe.
    private boolean spare(WorkshopSupply supply,List<Ingredient> inputs) {
        var recipe=supply.recipe();
        var tool=toolFor(recipe);
        if (tool!=null && !tool.test(fittedTool())) return false;
        var raw=recipe.inputs().getFirst();
        int keep=0;
        for (var input:inputs) {
            for (var stack:raw.getItems()) if (input.test(stack)) { keep++; break; }
        }
        return buffer.countAvailableIngredient(raw)>=supply.missing()+keep;
    }

    private boolean waitForSupply(ServerLevel sl, ProjectTableEntity table, WorkshopPlanner.Stock stock,
                                  ResourceLocation id, List<Ingredient> inputs, float rpm) {
        // Cache only a wait. A payable order bypasses it. Every override step, including
        // the tick that would spend a unit, checks the live shortage and supplier again.
        if (!makeHere && supplyWait!=null && supplyChoice.table==table && supplyChoice.order.equals(id)
                && sl.getGameTime()<nextSupplyCheck) {
            idle(supplyWait);
            return true;
        }
        if (!WorkshopSupply.connected(sl,table)) return false;
        var supply=WorkshopSupply.find(sl,table,stock.view().missingIngredients(inputs));
        if (supply==null) return false;
        var recipe=supply.recipe();
        if (supplyChoice==null || !supplyChoice.matches(table,supply,id)) {
            clearIngredientPreparation();
            supplyChoice=new SupplyChoice(table,supply.source(),id,recipe==null?null:recipe.id());
            makeHere=false;
        }
        if (!makeHere || recipe==null) {
            nextSupplyCheck=sl.getGameTime()+10;
            supplyWait=supply.status();
            idle(supplyWait);
            return true;
        }
        var privateStock=WorkshopPlanner.tableStock(buffer);
        if (!spare(supply,inputs) || !runsNative(recipe,table) || !privateStock.transform(recipe.inputs(),recipe.outputs(),true)) {
            clearIngredientPreparation();
            resetSupplyChoice();
            idle("Check fitted tool and Buffer → Supplies");
            return true;
        }
        var need=Ingredient.of(recipe.outputs().getFirst());
        var demand=Collections.nCopies(supply.missing()+buffer.countAvailableIngredient(need),need);
        var step=new WorkshopPlanner.Step(recipe,recipe.outputs().getFirst(),need,demand,List.of());
        state=prepare(table,demand,rpm,false,privateStock,step);
        if (state==null) idle("Check Buffer → Supplies");
        else showPreparation(state);
        return true;
    }

    private void idle(String text){state=text;waitingFor(text);setActiveBlockState(false);}
    private record Order(List<Ingredient> items,List<SizedFluidIngredient> fluids,List<Ingredient> present,float work,HeatCondition heat){}
    private Order order(ServerLevel sl,ResourceLocation id){
        if(executionMode(sl)==Mode.ASSEMBLY){
            var holder=SequencedAssemblyHelper.findById(sl,id);if(holder==null)return null;
            SequencedAssemblyRecipe r=holder.value();int steps=SequencedAssemblyHelper.totalSteps(r);
            var items=new ArrayList<Ingredient>();var fluids=new ArrayList<SizedFluidIngredient>();var present=new ArrayList<Ingredient>();
            items.add(r.getIngredient());
            for(int k=0;k<steps;k++){
                var spec=SequencedAssemblyHelper.describeStep(r,k);
                if(spec.requiresItem()){if(spec.keepHeldItem())present.add(spec.itemIngredient());else items.add(spec.itemIngredient());}
                if(spec.requiresFluid())fluids.add(spec.fluidIngredient());
            }
            return items.size()>ProjectTableEntity.MAX_ORDER?null:new Order(items,fluids,present,steps*(float)ASSEMBLY_STEP,HeatCondition.NONE);
        }
        var p=WorkshopPlanner.producer(sl,id);if(p==null)return null;
        var heat=p.holder()!=null&&p.holder().value() instanceof ProcessingRecipe<?,?> r?r.getRequiredHeat():HeatCondition.NONE;
        return new Order(p.inputs(),p.fluids(),List.of(),Math.max(1,p.work()),heat);
    }
    private List<ItemStack> results(ServerLevel sl,ResourceLocation id){
        if(executionMode(sl)==Mode.ASSEMBLY){var h=SequencedAssemblyHelper.findById(sl,id);return h==null?List.of():List.of(SequencedAssemblyHelper.rollResultPool(h.value(),sl.random));}
        var p=WorkshopPlanner.producer(sl,id);return p==null?List.of():p.roll(sl);
    }
    // A construction quote cannot charge the source. Price the single basin as it would
    // stand after topping up, then recheck this same plan on the authorized payment tick.
    private record ConstructionBasin(BasinPayment payment, FluidStack refill) {}

    private ConstructionBasin constructionBasin(GolemWorkstation ws, List<SizedFluidIngredient> fluids) {
        var held = tank.getFluid();
        GolemReach sources = null;
        for (var need : fluids) {
            if (!held.isEmpty() && !need.ingredient().test(held)) continue;
            for (var sample : need.getFluids()) {
                if (!held.isEmpty() && !FluidStack.isSameFluidSameComponents(held, sample)) continue;
                // Repeated steps share one fill. Count the basin only once across those steps.
                int total = fluids.stream().filter(f -> f.ingredient().test(sample)).mapToInt(SizedFluidIngredient::amount).sum();
                int missing = total - held.getAmount();
                if (missing <= 0 || total > TANK) continue;
                if (sources == null) sources = reach(ws);
                if (sources.available(s -> FluidStack.isSameFluidSameComponents(s, sample), missing) < missing) continue;
                var plan = basinPayment(fluids, sample.copyWithAmount(total));
                if (plan != null) return new ConstructionBasin(plan, sample.copyWithAmount(missing));
            }
        }
        return new ConstructionBasin(basinPayment(fluids), FluidStack.EMPTY);
    }

    List<Ingredient> constructionBuckets(GolemWorkstation ws, WorkshopPlanner.Producer recipe) {
        var plan = constructionBasin(ws, recipe.fluids()).payment();
        return plan == null ? null : plan.buckets();
    }

    // The assigned Artisan cannot claim its own hint. Pay one qualified operation with
    // the exact free drawer units, then use the normal powered work and delivery paths.
    String startConstructionCraft(GolemWorkstation ws, WorkshopPlanner.Producer recipe,
                                  List<Ingredient> payment, WorkshopCoordinator.Job order, int knowledge) {
        var sl = (ServerLevel) level;
        var drawer = ws.drawer(sl);
        var need = toolFor(recipe);
        if (need != null && !equip(ws, need)) return "Check the fitted tool";
        if (recipe.kind() == WorkshopPlanner.Kind.FABRICATE) {
            var result = GolemFabrication.run(sl, (IntegrationPlan) recipe.holder().value(), knowledge,
                List.of(drawer), false, false, payment);
            if (result.product().isEmpty()) return result.needsParts() ? "Check fabrication inputs" : result.blocker();
            beginPaidConstruction(ws, recipe, order, List.of(result.product()));
            return "";
        }
        var plan = constructionBasin(ws, recipe.fluids());
        var basin = plan.payment();
        if (basin == null || payment.size() != recipe.inputs().size() + basin.buckets().size())
            return "Check basin and buckets";
        var tx = GolemSupplies.reservePlain(List.of(drawer), payment);
        if (tx == null || !tx.returnContainers()) return "Check inputs and return space";
        for (int i = 0; i < basin.buckets().size(); i++)
            if (!basin.buckets().get(i).test(tx.paid(recipe.inputs().size() + i))) return "Recheck the filled buckets";
        var refill = plan.refill();
        if (!refill.isEmpty()) {
            // A single source can supply less than the combined quote. Keep the partial
            // fill for the next attempt without spending any of the reserved drawer items.
            var got = reach(ws).drain(s -> FluidStack.isSameFluidSameComponents(s, refill), refill.getAmount());
            if (tank.fill(got, IFluidHandler.FluidAction.EXECUTE) != refill.getAmount()) return "Check the fluid supply";
        }
        var output = recipe.roll(sl);
        if (output.isEmpty() || !tx.commit()) return "Recheck recipe and stock";
        if (!recipe.fluids().isEmpty()) tank.setFluid(basin.remainder());
        committedToolId = null;
        committedToolUses = 0;
        wearTool(recipe, true);
        beginPaidConstruction(ws, recipe, order, output);
        return "";
    }

    void beginPaidConstruction(GolemWorkstation ws, WorkshopPlanner.Producer recipe,
                                WorkshopCoordinator.Job order, List<ItemStack> output) {
        products.addAll(output);
        lastBatch = 1;
        committedDiscipline = GolemSkills.forProducer(recipe);
        committedExperience = GolemSkills.workUnits(recipe);
        total = remaining = recipe.work();
        committed = true;
        paidFor(recipe.id());
        beginConstructionCharge(ws, order);
        practicing(committedDiscipline);
        state = constructionCraftStatus();
        setChanged();
        sendData();
        setActiveBlockState(true);
    }

    private String constructionCraftStatus() {
        return products.isEmpty() ? "Construction · finishing batch"
            : "Construction · making " + products.getFirst().getHoverName().getString() + " → drawer";
    }

    void assignConstruction(ServerPlayer player) {
        if (construction != null) {
            if (!construction.owner().equals(player.getUUID())) {
                Copperline.say(player, "Another builder has assigned this Artisan.");
                return;
            }
            construction.cancel(player);
            builder.cancel();
            construction = null;
            Copperline.say(player, "Construction stopped. Paid work stays in the workshop.");
        } else {
            if (beltMounted() || mobility.away() || mobility.enabled() || mobility.villageAssigned() || committed || stationJob() != null || hasPersonalOrder()
                    || !preparing().isEmpty()) {
                Copperline.say(player, "Use an idle, placed Artisan with mobility off and no other order.");
                return;
            }
            construction = ConstructionJob.assign(player, this, resolveWorkstation());
            if (construction == null) return;
            builder.restart();
            commission(player);
        }
        setChanged();
        sendData();
    }

    private void build(ServerLevel level, GolemWorkstation ws) {
        if (level.getGameTime() % 10 != 0) return;
        var owner = GolemOperator.at(level, construction.owner());
        if (owner == null) {
            idle("Construction · cannot verify builder");
            return;
        }
        var message = construction.advance(owner, this, ws);
        if (message == null) {
            construction = null;
            setChanged();
            idle("Construction ended");
            return;
        }
        if (!committed) idle(message);
        if (level.getGameTime() % 40 == 0) owner.displayClientMessage(Component.literal(message), true);
    }

    @Override public void tick(){
        super.tick();if(level==null||level.isClientSide||isRemoved())return;
        if(mobility.away())return;
        if(level.getGameTime()%10==0)sendData();
        var ws=resolveWorkstation();
        if (construction != null && level.getGameTime() % 10 == 0) {
            var owner = GolemOperator.at((ServerLevel) level, construction.owner());
            if (owner != null && !construction.current(construction.plot(owner))) {
                construction = null;
                setChanged();
            }
        }
        checkStationDispatch(ws);
        if(ws==null){idle(lastLeaseState==GolemWorkstation.LeaseResult.OCCUPIED?"Workshop already claimed":"Place a Project Table or Advanced Refinery in front");return;}
        if (!builder.unload(ws)) { idle("Make room in the drawer for returning supplies"); return; }
        if(isPausedByRedstone()){idle("Paused by redstone");return;}
        float rpm=Math.abs(workRpm());if(rpm==0||isOverStressed()){idle(isOverStressed()?"Dock overstressed · reduce load or add power":"Connect a working shaft");return;}
        var sl=(ServerLevel)level;
        var mode=executionMode(sl);
        if(construction==null)upkeep(ws);
        if(committed){
            practicing(committedDiscipline);
            remaining=Math.max(0,remaining-workSpeed(rpm,committedDiscipline));setChanged();setActiveBlockState(true);
            if(remaining>0){
                state=construction!=null?constructionCraftStatus():
                    committedDiscipline==GolemSkills.Discipline.TOOLMAKING&&!products.isEmpty()
                    ?"Repairing "+products.getFirst().getHoverName().getString()
                    :"Working · "+mode.label()+(lastBatch>1?" · "+lastBatch+" at once":"");
                return;
            }
            if(!deliver(ws,products)){idle("Output full · fit a drawer");return;}
            if(committedDiscipline==GolemSkills.Discipline.CRAFTING&&paidRecipe()!=null)craftDividend(sl,ws,WorkshopPlanner.producer(sl,paidRecipe()));
            deliveredRecipe(lastBatch);
            finishLearning(sl);
            finishStationBatch(ws,products);products.clear();committed=false;publishPaid(ws);batches++;state="Batch deposited";setActiveBlockState(false);setChanged();sendData();return;
        }
        if(construction!=null){build(sl,ws);return;}
        var help = stationJob();
        if (help != null && help.buildingInputs() != null) {
            var recipe = WorkshopPlanner.producer(sl, help.recipe());
            if (recipe == null) { idle("Check Builder recipe"); return; }
            String issue = startConstructionCraft(ws, recipe, help.buildingInputs(), help, help.knowledge());
            if (!issue.isEmpty()) idle(issue);
            return;
        }
        if(mode==Mode.TOOLING){
            var table=ws.drawer(level);
            if(!toolmaking(ws)){idle("Fit a Toolmaking Module to the workstation");return;}
            if(table==null)idle("Missing workstation drawer for repairs");
            else {startRepair(table);if(committed)beginStockCharge(ws);}
            return;
        }
        String waiting=stockWait(ws);if(!waiting.isEmpty()){idle(waiting);return;}
        var id=stationJob()==null?selected():stationJob().recipe();if(id==null){idle(target.isEmpty()?(mode==Mode.TOOLING?"Mends worn Omni-Tools left in the drawer":"Choose an output from JEI"):"No "+mode.label().toLowerCase(Locale.ROOT)+" recipe · try another mode");return;}
        var order=order(sl,id);if(order==null){idle("That recipe is too large for the bench");return;}
        var producer=mode==Mode.ASSEMBLY?null:WorkshopPlanner.producer(sl,id);
        var stock=stock(ws);if(stock==null){idle("Place a Project Table or Advanced Refinery in front");return;}
        if(producer!=null&&producer.holder()!=null&&producer.holder().value() instanceof IntegrationPlan plan){
            var result=fabricate(sl,ws,plan,false);
            if(result.product().isEmpty()){
                if(!result.needsParts()){idle(result.blocker());return;}
                var preparing=prepare(ws,order.items(),rpm);
                if(preparing!=null){state=preparing;showPreparation(state);return;}
                idle(stockShortage(ws,stock,order.items()));return;
            }
            products.add(result.product());
            lastBatch=1;committedDiscipline=GolemSkills.Discipline.CRAFTING;committedExperience=1;
            total=remaining=WorkshopPlanner.CRAFT_WORK;committed=true;paidFor(id);beginStockCharge(ws);practicing(committedDiscipline);
            state="Fabricating "+result.product().getHoverName().getString();setChanged();sendData();setActiveBlockState(true);return;
        }
        var need=toolFor(producer);
        if(need!=null&&!equip(ws,need)){
            var mending=need.canMend(fittedTool())?mendStatus(ws,rpm):null;
            if(mending!=null){state=mending;showPreparation(state);return;}
            if(need.canMend(fittedTool())){idle(repairShortage(ws,fittedTool()));return;}
            // No such tool anywhere: make one when the stock can (an axe from planks and sticks, a saw).
            var making=prepare(ws,List.of(toolIngredient(need)),rpm);
            if(making!=null){state="Tooling up · "+making;showPreparation(state);return;}
            idle(need==ToolUse.STRIP?"Fit an axe or Mechanical Saw in the tool slot to strip wood":"Fit a Mechanical Saw or an Omni-Tool with a Saw Arbor to cut stock");return;
        }
        if(producer!=null&&producer.kind()==WorkshopPlanner.Kind.GRID){
            int side=GridCrafting.size(producer.holder().value());
            if(side>gridAt(ws)){idle("Needs a "+side+"×"+side+" crafting grid at a turning refinery");return;}
        }else if(producer!=null&&producer.kind()!=WorkshopPlanner.Kind.CRAFT&&!runsNative(producer,ws)){
            idle("Needs "+order.heat().getSerializedName()+" heat below workshop or golem");return;
        }
        if(bucketsFor(order.fluids())==null){idle("Empty the basin: it holds another fluid");return;}
        var absent=order.present().stream().filter(in->stock.view().countAvailableIngredient(in)<=0).toList();
        if(!absent.isEmpty()){
            // A deployer step keeps its held item: make that tool part first when the stock can.
            var making=absent.size()<=ProjectTableEntity.MAX_ORDER?prepare(ws,absent,rpm):null;
            if(making!=null){state="Tooling up · "+making;showPreparation(state);return;}
            idle("Supply "+GolemWorkReport.items(absent)+" to workshop stock for the deployer to hold");return;
        }
        boolean ready=pay(stock,order.items(),order.fluids(),List.of(),true);
        if (!ready && ws instanceof ProjectTableEntity table
                && waitForSupply(sl, table, stock, id, order.items(), rpm)) return;
        if (supplyChoice != null) {
            if (makeHere) clearIngredientPreparation();
            resetSupplyChoice();
        }
        if(!ready){
            var needs=new ArrayList<>(order.items());var extra=bucketsFor(order.fluids());if(extra!=null)needs.addAll(extra);needs.addAll(order.present());
            long beforeFetch=fetched();
            var preparing=needs.size()<=ProjectTableEntity.MAX_ORDER?prepare(ws,needs,rpm):null;
            if(preparing!=null){state=preparing;showPreparation(state);return;}
            idle(stockShortage(ws,stock,needs,fetched()!=beforeFetch));return;
        }
        // Roll before paying: a recipe that yields nothing must never eat its inputs.
        var made=results(sl,id);if(made.isEmpty()){idle("That recipe produced nothing here");return;}
        if(!pay(stock,order.items(),order.fluids(),List.of(),false)){idle(stockShortage(ws,stock,order.items()));return;}
        committedToolId=null;committedToolUses=0;
        if(producer!=null)wearTool(producer,true);
        long deficit=stationJob()!=null&&stationJob().once()?stationJob().quantity():productionDeficit(ws);
        products.addAll(made);
        // As many more as the stock allows, up to a stack of the product: each run paid whole, one at a time.
        int runs=1,cap=CopperlineConfig.batchMax();
        for(var s:made)cap=Math.min(cap,s.getMaxStackSize()/Math.max(1,s.getCount()));
        while(runs<cap && pendingUnits(stockTarget())<deficit){
            if(need!=null&&!equip(ws,need))break; // the tool broke and there is no other
            if(!pay(stock,order.items(),order.fluids(),List.of(),true))break;
            var more=results(sl,id);if(more.isEmpty())break;
            if(!pay(stock,order.items(),order.fluids(),List.of(),false))break;
            if(producer!=null)wearTool(producer,true);
            products.addAll(more);runs++;
        }
        lastBatch=runs;
        committedDiscipline=mode==Mode.ASSEMBLY?GolemSkills.Discipline.ASSEMBLY:GolemSkills.forProducer(producer);
        committedExperience=(long)runs*(mode==Mode.ASSEMBLY?Math.max(1,Math.round(order.work()/ASSEMBLY_STEP)):1);
        practicing(committedDiscipline);
        total=remaining=CopperlineConfig.batchWork(order.work(),runs);committed=true;paidFor(id);beginStockCharge(ws);state="Working · "+mode.label()+(runs>1?" · "+runs+" at once":"");setChanged();sendData();setActiveBlockState(true);
    }
    private void finishLearning(ServerLevel sl){
        var actual=fittedTool();
        if(committedToolUses>0&&committedToolId!=null&&OmniTool.is(actual)&&committedToolId.equals(OmniTool.id(actual))){
            var trained=actual.copy();
            // Wear was reserved as each paid run consumed its input. Grant only the earned function XP here.
            OmniTool.grant(trained,OmniTool.Function.WOODCUTTING,committedToolUses,null,sl.random);
            tool.setStackInSlot(0,trained);
        }
        long earned=committedExperience;
        committedToolId=null;committedToolUses=0;committedExperience=0;
        completedWork(committedDiscipline,earned);
    }
    @Override public SequencedAssemblyHelper.StepKind currentStepKind(){return mode==Mode.ASSEMBLY?SequencedAssemblyHelper.StepKind.DEPLOYING:SequencedAssemblyHelper.StepKind.PRESSING;}
    @Override public ItemStack activeWorkpiece(){return committed?target.copy():ItemStack.EMPTY;}
    @Override public int completedSteps(){return (int)(batches%8);}

    // The site authority belongs to this installation, never the portable cargo.
    @Override protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        if (!clientPacket) builder.save(tag);
        if (!clientPacket && construction != null) tag.put("ConstructionJob", construction.save());
    }
    @Override protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        if (!clientPacket) { resetSupplyChoice(); pickup=null; builder.read(tag); }
        if (!clientPacket) construction = ConstructionJob.read(tag.getCompound("ConstructionJob"));
    }

    // ---------------- saving and packing ----------------
    @Override protected boolean hasPackedCargo(){return builder.packed()||!target.isEmpty()||committed||!tank.isEmpty()||batches>0||!fittedTool().isEmpty()||!buffer.isFactoryDefault()||mode!=Mode.PROCESS;}
    @Override protected void writeCargo(CompoundTag t,HolderLookup.Provider r){
        builder.saveCargo(t, r);
        if(!target.isEmpty())t.put("ArtisanTarget",target.save(r));if(chosen!=null)t.putString("ArtisanRecipe",chosen.toString());
        t.putBoolean("RecipePinned",recipePinned);
        t.putString("ArtisanMode",mode.name());
        if(committed)t.putBoolean("ArtisanCommitted",true);t.putFloat("Remaining",remaining);t.putFloat("Total",total);t.putLong("Batches",batches);t.putString("ArtisanState",state);if(repairs>0)t.putLong("Repairs",repairs);if(lastBatch>1)t.putInt("LastBatch",lastBatch);if(toolChanges>0)t.putLong("ToolChanges",toolChanges);
        if(committed){
            t.putString("ArtisanDiscipline",committedDiscipline.id());t.putLong("ArtisanPendingExperience",committedExperience);
            if(committedToolId!=null){t.putUUID("ArtisanTrainingTool",committedToolId);t.putInt("ArtisanTrainingUses",committedToolUses);}
        }
        if(!tank.isEmpty())t.put("Basin",tank.writeToNBT(r,new CompoundTag()));
        if(!fittedTool().isEmpty())t.put("Tool",fittedTool().save(r));
        if(!buffer.isFactoryDefault())t.put("Buffer",buffer.saveCustomOnly(r));
        var items=new ListTag();for(var s:products)if(!s.isEmpty())items.add(s.save(r));if(!items.isEmpty())t.put("ArtisanProducts",items);
    }
    @Override protected void readCargo(CompoundTag t,HolderLookup.Provider r){
        builder.readCargo(t, r);
        target=ItemStack.parseOptional(r,t.getCompound("ArtisanTarget"));chosen=ResourceLocation.tryParse(t.getString("ArtisanRecipe"));
        recipePinned=t.getBoolean("RecipePinned");automaticResolved=false;
        try{mode=Mode.valueOf(t.getString("ArtisanMode"));}catch(IllegalArgumentException e){mode=Mode.PROCESS;}
        committed=t.getBoolean("ArtisanCommitted");remaining=Math.max(0,t.getFloat("Remaining"));total=Math.max(0,t.getFloat("Total"));batches=t.getLong("Batches");state=t.getString("ArtisanState");repairs=t.getLong("Repairs");lastBatch=Math.max(1,t.getInt("LastBatch"));toolChanges=t.getLong("ToolChanges");
        committedDiscipline=GolemSkills.Discipline.read(t.getString("ArtisanDiscipline"),GolemSkills.Discipline.CRAFTING);
        committedExperience=committed?Math.max(0,t.getLong("ArtisanPendingExperience")):0;
        committedToolId=committed&&t.hasUUID("ArtisanTrainingTool")?t.getUUID("ArtisanTrainingTool"):null;
        committedToolUses=committedToolId==null?0:Math.clamp(t.getInt("ArtisanTrainingUses"),0,64);
        tank.readFromNBT(r,t.getCompound("Basin"));
        tool.setStackInSlot(0,t.contains("Tool",10)?ItemStack.parseOptional(r,t.getCompound("Tool")):ItemStack.EMPTY);
        buffer.loadAdditional(t.getCompound("Buffer"),r);
        products.clear();for(var tag:t.getList("ArtisanProducts",Tag.TAG_COMPOUND)){var s=ItemStack.parseOptional(r,(CompoundTag)tag);if(!s.isEmpty())products.add(s);}
    }
    /** Everything inside: buffer stock, the tool, and a finished batch that has not been delivered. */
    public List<ItemStack> contents(){
        var out=new ArrayList<ItemStack>();
        for(int i=0;i<buffer.getContainerSize();i++){var s=buffer.getItem(i);if(!s.isEmpty())out.add(s.copy());}
        if(!fittedTool().isEmpty())out.add(fittedTool().copy());
        for(var s:products)out.add(s.copy());
        return out;
    }
}
