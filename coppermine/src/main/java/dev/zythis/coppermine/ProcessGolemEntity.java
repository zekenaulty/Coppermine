package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.processing.recipe.*;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.*;
import net.neoforged.neoforge.fluids.capability.*;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

/** Native mixing, pressing and compacting orders against shared workshop stock. */
public final class ProcessGolemEntity extends AbstractMechanicalGolemEntity {
    public final FluidTank tank=new FluidTank(2000){@Override protected void onContentsChanged(){setChanged();sendData();}};
    private ItemStack target=ItemStack.EMPTY;
    private ResourceLocation chosen;
    private final List<ItemStack> products=new ArrayList<>();
    private final List<FluidStack> fluidProducts=new ArrayList<>();
    private boolean committed;
    private GolemSkills.Discipline committedDiscipline=GolemSkills.Discipline.CRAFTING;
    private float remaining,total;
    private HeatCondition heat=HeatCondition.NONE;
    private String state="Choose an output from JEI";
    private long batches;
    public ProcessGolemEntity(BlockPos p,BlockState s){super(ProcessGolemContent.ENTITY.get(),p,s);}
    public boolean mixer(){return getBlockState().is(ProcessGolemContent.MIXER.get());}
    @Override public String workerRole(){return mixer()?"mixing":"pressing";}
    public Component menuTitle(){return Component.translatable(mixer()?"block.coppermine.mixer_golem":"block.coppermine.press_golem");}
    public ItemStack target(){return target.copy();}
    @Override protected boolean dispatchPaid(){return committed;}
    @Override protected boolean hasPersonalOrder(){return !target.isEmpty();}
    @Override String dispatchProcessBlocker(com.simibubi.create.content.processing.recipe.ProcessingRecipe<?,?> r,GolemWorkstation ws){
        if(!r.getRequiredHeat().testBlazeBurner(heatLevel(ws)))return "Needs "+WorkshopHeat.requirement(r.getRequiredHeat());
        int total=0;
        for(var f:r.getFluidIngredients()){
            total+=f.amount();
            if(!tank.isEmpty()&&!f.ingredient().test(tank.getFluid()))return "Drain incompatible basin fluid";
            int missing=Math.max(0,total-tank.getFluidAmount());
            if(total>tank.getCapacity() || missing>0 && reach(ws).available(f.ingredient()::test,missing)<missing)
                return "Supply "+total+" mB "+GolemWorkReport.fluid(f)+" to the basin";
        }
        return "";
    }
    @Override protected ItemStack productionTarget(){return target;}
    @Override protected List<ItemStack> paidOutputs(){return products;}
    public String status(){return mobility.away()?mobility.status():beltStatus(state);}
    @Override public String reportAction(){return status();}
    @Override protected String reportOrder(){
        var product=committed&&!products.isEmpty()?products.getFirst():target;
        return product.isEmpty()?menuTitle().getString():"Making "+product.getHoverName().getString();
    }
    @Override protected float remainingActionWork(){return committed?remaining:0;}
    public long batches(){return batches;}
    public int progress(){return !committed||total<=0?0:Math.clamp(Math.round(1000*(1-remaining/total)),0,1000);}
    @Override public float calculateStressApplied(){return lastStressApplied=(float)BlockStressValues.getImpact(mixer()?AllBlocks.MECHANICAL_MIXER.get():AllBlocks.MECHANICAL_PRESS.get())+mobility.stress();}
    public List<RecipeHolder<?>> recipes(){
        if(level==null||target.isEmpty())return List.of();var list=new ArrayList<RecipeHolder<?>>();
        for(var kind:mixer()?List.of(AllRecipeTypes.MIXING):List.of(AllRecipeTypes.PRESSING,AllRecipeTypes.COMPACTING))
            for(var holder:level.getRecipeManager().getAllRecipesFor(kind.getType()))if(holder.value() instanceof StandardProcessingRecipe<?> r&&r.getRollableResults().stream().anyMatch(o->o.getStack().is(target.getItem()))&&AllRecipeTypes.CAN_BE_AUTOMATED.test(holder))list.add(holder);
        list.sort(Comparator.comparing(h->h.id().toString()));
        // The mixer also works ordinary crafting-table recipes, after its native mixing ones.
        if(mixer()){
            var crafting=new ArrayList<RecipeHolder<?>>();
            for(var holder:level.getRecipeManager().getAllRecipesFor(IntegrationContent.PLANS.get()))
                if(holder.value().getResultItem(level.registryAccess()).is(target.getItem()))crafting.add(holder);
            for(var holder:level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING))
                if(WorkshopPlanner.kindOf(holder)==WorkshopPlanner.Kind.CRAFT&&holder.value().getResultItem(level.registryAccess()).is(target.getItem()))crafting.add(holder);
            // Large Create recipes too: they need a refinery whose crafting grid fits them.
            for(var holder:level.getRecipeManager().getAllRecipesFor(AllRecipeTypes.MECHANICAL_CRAFTING.<CraftingInput,com.simibubi.create.content.kinetics.crafter.MechanicalCraftingRecipe>getType()))
                if(WorkshopPlanner.kindOf(holder)==WorkshopPlanner.Kind.GRID&&holder.value().getResultItem(level.registryAccess()).is(target.getItem()))crafting.add(holder);
            crafting.sort(Comparator.comparing(h->h.id().toString()));list.addAll(crafting);
        }
        return List.copyOf(list);
    }
    public RecipeHolder<?> selected(){var list=recipes();for(var r:list)if(r.id().equals(chosen))return r;return list.isEmpty()?null:list.getFirst();}
    public void select(ItemStack sample,ResourceLocation recipe){clearIngredientPreparation();target=sample.isEmpty()?ItemStack.EMPTY:sample.copyWithCount(1);chosen=recipe;var selected=selected();chosen=selected==null?null:selected.id();setChanged();sendData();}
    public void cycle(int delta){clearIngredientPreparation();var list=recipes();if(list.isEmpty())return;int index=0;for(int i=0;i<list.size();i++)if(list.get(i).id().equals(chosen))index=i;chosen=list.get(Math.floorMod(index+delta,list.size())).id();setChanged();sendData();}
    public boolean editable(ServerPlayer p){return !isRemoved()&&p.containerMenu instanceof ProcessGolemMenu m&&m.golem()==this&&(beltMounted()?dockValid(p):p.canInteractWithBlock(worldPosition,0)&&IntegrationContent.mayModify(p,worldPosition,net.minecraft.world.InteractionHand.MAIN_HAND));}
    @Override public Component quickStatus(){return Component.literal(menuTitle().getString()+" · "+state);}
    private HeatLevel heatLevel(GolemWorkstation ws){
        if(ws instanceof AdvancedRefineryEntity refinery&&(beltMounted()||!refinery.hearth.empty()))return refinery.workshopHeat();
        if(beltMounted())return HeatLevel.NONE;
        HeatLevel a=WorkshopHeat.below(level,worldPosition),b=WorkshopHeat.below(level,ws.workstationPos());
        return a.ordinal()>b.ordinal()?a:b;
    }

    private boolean fluidFits(List<FluidStack> output){
        var current=tank.getFluid().copy();
        for(var f:output){if(f.isEmpty())continue;if(!current.isEmpty()&&!FluidStack.isSameFluidSameComponents(current,f))return false;if(current.isEmpty())current=f.copy();else current.grow(f.getAmount());if(current.getAmount()>tank.getCapacity())return false;}return true;
    }
    @Override public void tick(){
        super.tick();if(level==null||level.isClientSide||isRemoved())return;
        if(mobility.away())return;
        if(level.getGameTime()%10==0)sendData();
        var ws=resolveWorkstation();
        checkStationDispatch(ws);
        if(ws==null){idle(lastLeaseState==GolemWorkstation.LeaseResult.OCCUPIED?"Workshop already claimed":"Place a Project Table or Advanced Refinery in front");return;}
        if(isPausedByRedstone()){idle("Paused by redstone");return;}
        float rpm=Math.abs(workRpm());if(rpm==0||isOverStressed()){idle(isOverStressed()?"Dock overstressed · reduce load or add power":"Connect a working shaft");return;}
        if(mixer()&&rpm<32){idle("Mixer needs at least 32 RPM");return;}
        if(committed){
            if(!heat.testBlazeBurner(heatLevel(ws))){idle("Restore "+WorkshopHeat.requirement(heat)+" below workshop or golem");return;}
            practicing(committedDiscipline);
            remaining=Math.max(0,remaining-workSpeed(rpm,committedDiscipline));setChanged();setActiveBlockState(true);
            if(remaining>0){state="Working";return;}
            if(!fluidFits(fluidProducts)||!deliver(ws,products)){idle("Output full · fit a drawer or drain fluid");return;}
            for(var f:fluidProducts)tank.fill(f,IFluidHandler.FluidAction.EXECUTE);
            deliveredRecipe(1);
            completedWork(committedDiscipline,1);
            finishStationBatch(ws,products);products.clear();fluidProducts.clear();committed=false;publishPaid(ws);batches++;state="Batch deposited";setActiveBlockState(false);setChanged();sendData();return;
        }
        String waiting=stockWait(ws);if(!waiting.isEmpty()){idle(waiting);return;}
        var job=stationJob();
        var exact = job == null ? null : job.buildingInputs();
        var holder=job==null?selected():level.getRecipeManager().byKey(job.recipe()).orElse(null);
        if(holder==null){idle(target.isEmpty()?"Choose an output from JEI":"No matching native recipe");return;}
        var r=holder.value() instanceof StandardProcessingRecipe<?> native_?native_:null;
        List<Ingredient> ingredients=r!=null?r.getIngredients():WorkshopPlanner.inputsOf(holder);
        int fluidCost=0;
        if(r!=null){
            if(!r.getRequiredHeat().testBlazeBurner(heatLevel(ws))){idle("Needs "+WorkshopHeat.requirement(r.getRequiredHeat())+" below workshop or golem");return;}
            // This compact basin has one 2,000 mB fluid compartment. Recipes needing different fluids at once wait.
            // A Builder partner gets a fresh, one-tick claim. Its ten-tick poll can always miss
            // the regular refill tick. Draw against that live claim before it expires.
            if (level.getGameTime() % 10 == 0 || exact != null) for (var ingredient : r.getFluidIngredients()) {
                if(!tank.isEmpty()&&!ingredient.ingredient().test(tank.getFluid()))continue;
                int need=Math.min(ingredient.amount()-tank.getFluidAmount(),tank.getSpace());
                if(need>0){var got=reach(ws).drain(ingredient.ingredient()::test,need);if(!got.isEmpty())tank.fill(got,IFluidHandler.FluidAction.EXECUTE);}
            }
            for(var ingredient:r.getFluidIngredients()){
                if(!ingredient.ingredient().test(tank.getFluid())){
                    idle((tank.isEmpty()?"Fill basin with ":"Drain basin and fill with ")+ingredient.amount()+" mB "+GolemWorkReport.fluid(ingredient));return;
                }
                fluidCost+=ingredient.amount();
            }
            if(tank.getFluidAmount()<fluidCost){idle("Basin needs "+(fluidCost-tank.getFluidAmount())+" mB more "+tank.getFluid().getHoverName().getString());return;}
        }
        int grid=r==null?GridCrafting.size(holder.value()):0;
        if(grid>gridAt(ws)){idle("Needs a "+grid+"×"+grid+" crafting grid at a turning refinery");return;}
        var table=ws.drawer(level);
        ItemStack fabrication=ItemStack.EMPTY;
        boolean paid;
        if (exact != null && table == null) { idle("Reconnect the station drawer"); return; }
        if(holder.value() instanceof IntegrationPlan plan){
            var result = exact == null ? fabricate((net.minecraft.server.level.ServerLevel)level,ws,plan,false)
                : GolemFabrication.run((net.minecraft.server.level.ServerLevel)level,plan,job.knowledge(),List.of(table),false,false,exact);
            if(!result.blocker().isEmpty()){idle(result.blocker());return;}
            fabrication=result.product();paid=!fabrication.isEmpty();
        } else if (exact != null) {
            var tx = GolemSupplies.reservePlain(List.of(table), exact);
            paid = tx != null && tx.returnContainers() && tx.commit();
        } else paid=table!=null&&table.transformSupply(ingredients,List.of(),false);
        if(!paid){
            if (exact != null) { idle("Check Builder inputs and return space"); return; }
            // Make what is missing from the workshop's own stock, recursively, before giving up.
            var preparing=table==null?null:prepare(ws,ingredients,rpm);
            if(preparing!=null){state=preparing;showPreparation(state);return;}
            boolean requested=ws.requestIngredientSmelting(workerId(),ingredients);
            idle(table==null?"Missing workshop stock":stockShortage(ws,WorkshopPlanner.tableStock(table),ingredients)+(requested?" · kiln requested":""));return;}
        if(fluidCost>0)tank.drain(fluidCost,IFluidHandler.FluidAction.EXECUTE);
        if(r!=null){
            products.addAll(r.rollResults(level.random));for(var f:r.getFluidResults())if(!f.isEmpty())fluidProducts.add(f.copy());
            total=remaining=Math.max(2048,Math.max(1,r.getProcessingDuration())*32f);heat=r.getRequiredHeat();
        }else{
            if(fabrication.isEmpty())products.addAll(WorkshopPlanner.outputsOf((net.minecraft.server.level.ServerLevel)level,holder));
            else products.add(fabrication);
            total=remaining=grid>0?GridCrafting.work(ingredients.size()):WorkshopPlanner.CRAFT_WORK;heat=HeatCondition.NONE;
        }
        committedDiscipline=GolemSkills.forRecipe(holder);practicing(committedDiscipline);
        committed=true;paidFor(holder.id());beginStockCharge(ws);state="Working";setChanged();sendData();setActiveBlockState(true);
    }
    private void idle(String text){state=text;waitingFor(text);setActiveBlockState(false);}
    @Override protected String nativeBlocker(WorkshopPlanner.Producer p,GolemWorkstation ws){
        return mixer()&&p.kind()==WorkshopPlanner.Kind.FABRICATE?fabricationLesson(p):"";
    }
    @Override protected boolean runsNative(WorkshopPlanner.Producer producer,GolemWorkstation ws){
        if(producer.kind()==WorkshopPlanner.Kind.FABRICATE)return mixer()&&knowsPlan(producer);
        var holder=producer.holder();if(producer.kind()!=WorkshopPlanner.Kind.PROCESS||holder==null||!producer.fluids().isEmpty())return false;
        var type=holder.value().getType();
        boolean mine=mixer()?type==AllRecipeTypes.MIXING.getType():type==AllRecipeTypes.PRESSING.getType()||type==AllRecipeTypes.COMPACTING.getType();
        return mine&&holder.value() instanceof StandardProcessingRecipe<?> r&&r.getRequiredHeat().testBlazeBurner(heatLevel(ws));
    }
    @Override public SequencedAssemblyHelper.StepKind currentStepKind(){return mixer()?SequencedAssemblyHelper.StepKind.DEPLOYING:SequencedAssemblyHelper.StepKind.PRESSING;}
    @Override public ItemStack activeWorkpiece(){return committed?target.copy():ItemStack.EMPTY;}
    @Override public int completedSteps(){return (int)(batches%8);}
    @Override protected boolean hasPackedCargo(){return !target.isEmpty()||committed||!tank.isEmpty()||batches>0;}
    @Override protected void writeCargo(CompoundTag t,HolderLookup.Provider r){
        if(!target.isEmpty())t.put("ProcessTarget",target.save(r));if(chosen!=null)t.putString("ProcessRecipe",chosen.toString());
        if(committed)t.putBoolean("ProcessCommitted",true);t.putFloat("Remaining",remaining);t.putFloat("Total",total);t.putString("ProcessHeat",heat.getSerializedName());t.putLong("Batches",batches);t.putString("ProcessState",state);
        if(committed)t.putString("ProcessDiscipline",committedDiscipline.id());
        if(!tank.isEmpty())t.put("BasinFluid",tank.writeToNBT(r,new CompoundTag()));
        var items=new ListTag();for(var s:products)if(!s.isEmpty())items.add(s.save(r));if(!items.isEmpty())t.put("ProcessProducts",items);
        var fluids=new ListTag();for(var f:fluidProducts)if(!f.isEmpty())fluids.add(f.save(r));if(!fluids.isEmpty())t.put("ProcessFluids",fluids);
    }
    @Override protected void readCargo(CompoundTag t,HolderLookup.Provider r){
        target=ItemStack.parseOptional(r,t.getCompound("ProcessTarget"));chosen=ResourceLocation.tryParse(t.getString("ProcessRecipe"));committed=t.getBoolean("ProcessCommitted");remaining=Math.max(0,t.getFloat("Remaining"));total=Math.max(0,t.getFloat("Total"));batches=t.getLong("Batches");state=t.getString("ProcessState");
        committedDiscipline=GolemSkills.Discipline.read(t.getString("ProcessDiscipline"),mixer()?GolemSkills.Discipline.MIXING:GolemSkills.Discipline.PRESSING);
        heat=HeatCondition.NONE;for(var h:HeatCondition.values())if(h.getSerializedName().equals(t.getString("ProcessHeat")))heat=h;
        tank.readFromNBT(r,t.getCompound("BasinFluid"));products.clear();for(var tag:t.getList("ProcessProducts",Tag.TAG_COMPOUND)){var s=ItemStack.parseOptional(r,(CompoundTag)tag);if(!s.isEmpty())products.add(s);}
        fluidProducts.clear();for(var tag:t.getList("ProcessFluids",Tag.TAG_COMPOUND)){var f=FluidStack.parseOptional(r,(CompoundTag)tag);if(!f.isEmpty())fluidProducts.add(f);}
    }
}
