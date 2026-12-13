package dev.mycraft.copperline;

import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.kinetics.deployer.ItemApplicationRecipe;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import com.simibubi.create.content.processing.sequenced.SequencedAssemblyRecipe;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

/** A paid batch is independent of travel, combat, recipe edits, and the refinery's production lanes. */
final class CompanionProduction {
    private final CompanionWorkshop kit;
    private ItemStack target=ItemStack.EMPTY, paidTarget=ItemStack.EMPTY;
    private ResourceLocation selected;
    private boolean recipePinned;
    private ProductionSettings settings=ProductionSettings.ALWAYS_WORK;
    private long remaining=ProductionSettings.ALWAYS_WORK.quantity(), revision, paidRevision;
    private final List<ItemStack> products=new ArrayList<>();
    private float work;
    private boolean paid, mainBatch;
    private GolemSkills.Discipline discipline=GolemSkills.Discipline.CRAFTING;
    private int units=1, knowledge;
    private int storedWater,storedLava;
    private String status="Choose a recipe";

    CompanionProduction(CompanionWorkshop kit){this.kit=kit;}
    ItemStack target(){return target.copy();}
    ProductionSettings settings(){return settings;}
    long remaining(){return remaining;}
    String status(){return status;}
    void pause(String reason){status=reason;}
    boolean paid(){return paid;}
    void configure(ProductionSettings value){settings=value;remaining=value.quantity();revision++;}
    void select(ServerPlayer owner,ItemStack sample,ResourceLocation recipe){
        target=sample.copyWithCount(1);selected=recipe;remaining=settings.quantity();revision++;
        knowledge=IntegrationPlan.Mastery.earned(owner);
        recipePinned=recipe!=null&&recipes(owner.serverLevel()).contains(recipe);
        if(!recipePinned)selected=null;
    }
    long physical(){
        if(target.isEmpty())return 0;
        long n=kit.table()==null?0:kit.table().physicalSupplyType(target.getItem());
        for(int slot=0;slot<kit.cargoSlots();slot++)if(kit.cargo.getStackInSlot(slot).is(target.getItem()))n+=kit.cargo.getStackInSlot(slot).getCount();
        return n;
    }
    long pending(){return target.isEmpty()?0:products.stream().filter(s->s.is(target.getItem())).mapToLong(ItemStack::getCount).sum();}
    private boolean artisan(){return kit.hasProfession(CompanionWorkshop.ARTISAN);}
    private HeatLevel heat(){
        if(kit.refinery()!=null)return kit.refinery().workshopHeat();
        return HeatLevel.NONE;
    }
    private String processHeatBlocker(WorkshopPlanner.Producer p) {
        if (p.holder()!=null && p.holder().value() instanceof ProcessingRecipe<?,?> recipe
                && !recipe.getRequiredHeat().testBlazeBurner(heat()))
            return "Needs "+recipe.getRequiredHeat().getSerializedName()+" refinery heat";
        return "";
    }
    private String capabilityBlocker(WorkshopPlanner.Producer p){
        boolean allowed=switch(p.kind()){
            case CRAFT -> true;
            case GRID -> kit.refinery()!=null&&GridCrafting.size(p.holder().value())<=kit.refinery().gridSize();
            case FABRICATE -> artisan()||kit.hasProfession(CompanionWorkshop.MIXER);
            case ASSEMBLY -> artisan()||kit.hasProfession(CompanionWorkshop.ASSEMBLY);
            case SMELT, LAVA -> artisan()||kit.refinery()!=null;
            case STRIP -> artisan()&&OmniTool.can(kit.tool(),OmniTool.Function.WOODCUTTING);
            case PROCESS -> {
                var type=p.holder().value().getType();
                yield artisan()||type==AllRecipeTypes.MIXING.getType()&&kit.hasProfession(CompanionWorkshop.MIXER)
                    ||(type==AllRecipeTypes.PRESSING.getType()||type==AllRecipeTypes.COMPACTING.getType())&&kit.hasProfession(CompanionWorkshop.PRESS);
            }
        };
        if(!allowed)return "Fit the matching golem in its profession socket";
        if(p.holder()!=null&&p.holder().value() instanceof ProcessingRecipe<?,?> recipe){
            if(recipe.getType()==AllRecipeTypes.CUTTING.getType()&&!ArtisanGolemEntity.isSaw(kit.tool()))return "Fit an Omni-Tool with a Saw Arbor";
        }
        if(p.holder()!=null&&p.holder().value() instanceof IntegrationPlan plan)return GolemFabrication.missingLesson(plan,knowledge);
        return kit.refinery()==null ? processHeatBlocker(p) : "";
    }
    private String blocker(WorkshopPlanner.Producer producer) {
        var capability = capabilityBlocker(producer);
        return capability.isEmpty() ? processHeatBlocker(producer) : capability;
    }
    private record Job(WorkshopPlanner.Producer producer,List<Ingredient> inputs,List<Ingredient> held,List<SizedFluidIngredient> fluids,float work){}
    private Job job(ServerLevel level,ResourceLocation id){
        var holder=level.getRecipeManager().byKey(id).orElse(null);
        if(holder!=null&&holder.value() instanceof SequencedAssemblyRecipe assembly){
            var supported=SequencedAssemblyHelper.findById(level,id);
            if(supported==null||!SequencedAssemblyHelper.isSupported(supported))return null;
            var inputs=new ArrayList<Ingredient>();inputs.add(assembly.getIngredient());
            var held=new ArrayList<Ingredient>();var fluids=new ArrayList<SizedFluidIngredient>();
            int steps=SequencedAssemblyHelper.totalSteps(assembly);
            for(int step=0;step<steps;step++){
                var spec=SequencedAssemblyHelper.describeStep(assembly,step);
                if(spec.requiresItem())(spec.keepHeldItem()?held:inputs).add(spec.itemIngredient());
                if(spec.requiresFluid())fluids.add(spec.fluidIngredient());
            }
            var p=new WorkshopPlanner.Producer(id,WorkshopPlanner.Kind.ASSEMBLY,holder,inputs,
                    List.of(assembly.getResultItem(level.registryAccess()).copy()),fluids,steps*(float)AssemblyGolemEntity.WORK_PER_STEP);
            return new Job(p,inputs,held,fluids,p.work());
        }
        var p=WorkshopPlanner.producer(level,id);
        if(p==null)return null;
        var held=new ArrayList<Ingredient>();var inputs=new ArrayList<>(p.inputs());
        if(p.holder()!=null&&p.holder().value() instanceof ItemApplicationRecipe recipe&&recipe.shouldKeepHeldItem()&&inputs.size()>1)
            held.add(inputs.removeLast());
        return new Job(p,inputs,held,p.fluids(),p.kind()==WorkshopPlanner.Kind.SMELT?6400:Math.max(1,p.work()));
    }
    List<ResourceLocation> recipes(ServerLevel level){
        if(target.isEmpty())return List.of();
        var ids=new ArrayList<ResourceLocation>();
        for(var p:WorkshopPlanner.producersFor(level,target.getItem()))ids.add(p.id());
        for(var r:SequencedAssemblyHelper.findRecipesForProduct(level,target.getItem()))if(!ids.contains(r.id()))ids.add(r.id());
        return ids;
    }
    void cycle(ServerLevel level,int delta){
        var choices=recipes(level);if(choices.isEmpty())return;
        selected=choices.get(Math.floorMod(choices.indexOf(selected)+delta,choices.size()));revision++;remaining=settings.quantity();
        recipePinned=true;
    }
    private int[] fluidAmounts(Job job){
        int water=0,lava=0,other=0;
        for(var fluid:job.fluids()){
            if(fluid.ingredient().test(new FluidStack(Fluids.WATER,fluid.amount())))water+=fluid.amount();
            else if(fluid.ingredient().test(new FluidStack(Fluids.LAVA,fluid.amount())))lava+=fluid.amount();
            else if(fluid.ingredient().test(kit.basin.getFluid()))other+=fluid.amount();
            else return null;
        }
        return new int[]{water,lava,other};
    }
    private List<Ingredient> fluidBuckets(int[] amounts){
        var needs=new ArrayList<Ingredient>();
        for(int type=0;type<2;type++){
            int have=(type==0?storedWater:storedLava)+(kit.refinery()==null?0:(type==0?kit.refinery().water:kit.refinery().lava).getFluidAmount());
            if(kit.basin.getFluid().getFluid()==(type==0?Fluids.WATER:Fluids.LAVA))have+=kit.basin.getFluidAmount();
            for(int n=amounts[type]-have;n>0;n-=1000)needs.add(Ingredient.of(type==0?Items.WATER_BUCKET:Items.LAVA_BUCKET));
        }
        return needs;
    }
    private record Batch(Job job, int[] amounts, List<Ingredient> needs) {}
    private boolean thermal(Job job) {
        return job.producer().kind() == WorkshopPlanner.Kind.SMELT || job.producer().kind() == WorkshopPlanner.Kind.LAVA;
    }
    private GolemFabrication.Result fabricate(ServerLevel level, IntegrationPlan plan, boolean simulate) {
        var result = new GolemFabrication.Result[1];
        boolean fits = kit.transact(stores -> {
            result[0] = GolemFabrication.run(level, plan, knowledge, stores, false, false);
            return !result[0].product().isEmpty();
        }, simulate);
        if (!fits && !result[0].product().isEmpty())
            return GolemFabrication.Result.blocked("Clear cargo space for the returned container");
        return result[0];
    }

    private WorkshopPlanner.Abilities abilities() {
        return new WorkshopPlanner.Abilities() {
            public ItemStack goal(){return target;}
            public boolean runs(WorkshopPlanner.Producer p){return blocker(p).isEmpty();}
            public String blocker(WorkshopPlanner.Producer p){return CompanionProduction.this.blocker(p);}
            public boolean fires(){return artisan() || kit.refinery()!=null;}
            public int grid(){return kit.refinery()==null?0:kit.refinery().gridSize();}
            public List<Ingredient> fluidNeeds(WorkshopPlanner.Producer p){
                var amounts=fluidAmounts(new Job(p,p.inputs(),List.of(),p.fluids(),p.work()));
                return amounts==null || amounts[2]>kit.basin.getFluidAmount()?null:fluidBuckets(amounts);
            }
        };
    }

    /** One search per retry. Report depletion only after all eligible routes have been checked. */
    private final class BatchSearch {
        final ServerLevel level;
        final WorkshopPlanner.Stock stock = kit.stock();
        final ProjectTableEntity view = stock.view();
        String shortage = "Supply ingredients to cargo or drawer";
        String intervention = "";

        BatchSearch(ServerLevel level) { this.level = level; }

        Batch prepare(Job job) {
            var heatProblem = processHeatBlocker(job.producer());
            if (!heatProblem.isEmpty()) { intervention = heatProblem; return null; }
            var amounts = fluidAmounts(job);
            if (amounts == null || amounts[2] > kit.basin.getFluidAmount()) {
                shortage = "Fill the onboard basin with the recipe's fluid";
                return null;
            }
            for (var held : job.held()) {
                if (view.countAvailableIngredient(held) == 0) {
                    intervention = "Supply the deployer's held tool";
                    return null;
                }
            }
            var needs = new ArrayList<>(job.inputs());
            needs.addAll(fluidBuckets(amounts));
            return new Batch(job, amounts, needs);
        }

        boolean payable(Batch batch) {
            var holder = batch.job().producer().holder();
            if (holder != null && holder.value() instanceof IntegrationPlan plan) {
                var result = fabricate(level, plan, true);
                if (!result.blocker().isEmpty()) intervention = result.blocker();
                return !result.product().isEmpty();
            }
            if (!stock.transform(batch.needs(), List.of(), true)) return false;
            if (thermal(batch.job()) && kit.heat() < 100) {
                intervention = "Heat bank empty · add fuel to cargo or fit solar heat";
                return false;
            }
            return true;
        }

        Batch find() {
            var eligible = new ArrayList<Job>();
            String unsupported = "No supported recipe";
            int best = Integer.MAX_VALUE;
            for (var id : recipePinned ? List.of(selected) : recipes(level)) {
                var candidate = job(level, id);
                if (candidate == null || !recipePinned && WorkshopRecipePolicy.consumesGoal(candidate.producer(), target)) continue;
                var reason = capabilityBlocker(candidate.producer());
                if (!reason.isEmpty()) {
                    if (eligible.isEmpty()) unsupported = reason;
                    continue;
                }
                eligible.add(candidate);
                best = Math.min(best, WorkshopRecipePolicy.priority(level, id, target));
            }
            if (eligible.isEmpty()) { status = unsupported; return null; }
            boolean wait = !recipePinned && WorkshopRecipePolicy.of(target).waitForPreferred();
            var missing = new ArrayList<Batch>();
            for (var candidate : eligible) {
                var id = candidate.producer().id();
                if (wait && WorkshopRecipePolicy.priority(level, id, target) > best) continue;
                var batch = prepare(candidate);
                if (batch == null) continue;
                if (payable(batch)) {
                    selected = id;
                    return batch;
                }
                missing.add(batch);
            }
            var can = abilities();
            for (var batch : missing) {
                var plan = WorkshopPlanner.planWithBlocker(level, stock, batch.needs(), can);
                if (plan.step() == null) {
                    if (intervention.isEmpty()) intervention = plan.blocker();
                    continue;
                }
                var prerequisite = job(level, plan.step().recipe());
                if (prerequisite == null || !blocker(prerequisite.producer()).isEmpty()) continue;
                var next = prepare(prerequisite);
                if (next == null || !payable(next)) continue;
                selected = batch.job().producer().id();
                return next;
            }
            if (!intervention.isEmpty()) status = intervention;
            else if (settings.policy() == ProductionPolicy.UNTIL_DEPLETED) {
                target = ItemStack.EMPTY;
                selected = null;
                recipePinned = false;
                status = "Depleted · order cleared";
            } else status = shortage;
            return null;
        }
    }
    void tick(ServerLevel level){
        if(paid){
            if(work>0){
                if(!kit.drive()){status="Waiting for spring or drive";return;}
                work=Math.max(0,work-32*(1+kit.skills.speedBonus(discipline)));status="Working · "+discipline.label();return;
            }
            if(!kit.deposit(products,false)){status="Output full · clear cargo or drawer";return;}
            if(mainBatch&&revision==paidRevision&&settings.policy()==ProductionPolicy.CRAFT_COUNT)
                remaining=Math.max(0,remaining-products.stream().filter(s->!paidTarget.isEmpty()&&s.is(paidTarget.getItem())).mapToLong(ItemStack::getCount).sum());
            kit.skills.award(discipline,units);products.clear();paid=false;status="Batch delivered";return;
        }
        if(target.isEmpty()){status="Choose a recipe";return;}
        if(settings.policy()==ProductionPolicy.CRAFT_COUNT&&remaining<=0){status="Craft complete";return;}
        if(settings.policy()==ProductionPolicy.KEEP_STOCK&&physical()>=settings.quantity()){status="Stock satisfied · "+physical()+"/"+settings.quantity();return;}
        if(kit.golem().tickCount%10!=0)return;
        var batch = new BatchSearch(level).find();
        if (batch == null) return;
        var job = batch.job();
        var amounts = batch.amounts();
        var needs = batch.needs();
        boolean main = job.producer().id().equals(selected);
        if (!kit.hasDrive()) { status = "Waiting for spring or drive"; return; }
        List<ItemStack> output;
        if(job.producer().holder()!=null&&job.producer().holder().value() instanceof IntegrationPlan plan){
            var result = fabricate(level, plan, false);
            if (result.product().isEmpty()) {
                status = result.needsParts() ? "Supply ingredients to cargo or drawer" : result.blocker();
                return;
            }
            output = List.of(result.product());
        }else{
            if(!kit.stock().transform(needs,List.of(),false)){status="Supply ingredients or clear container return space";return;}
            output=job.producer().holder()!=null&&job.producer().holder().value() instanceof SequencedAssemblyRecipe assembly
                ?List.of(SequencedAssemblyHelper.rollResultPool(assembly,level.random)):job.producer().roll(level);
        }
        for(int type=0;type<2;type++){
            int held=type==0?storedWater:storedLava;
            int needed=Math.max(0,amounts[type]-held);
            held=Math.max(0,held-amounts[type]);
            if(kit.basin.getFluid().getFluid()==(type==0?Fluids.WATER:Fluids.LAVA)){
                int drained=Math.min(needed,kit.basin.getFluidAmount());kit.basin.drain(drained,FluidAction.EXECUTE);needed-=drained;
            }
            if(kit.refinery()!=null){var tank=type==0?kit.refinery().water:kit.refinery().lava;int drained=Math.min(needed,tank.getFluidAmount());tank.drain(drained,FluidAction.EXECUTE);needed-=drained;}
            if(needed>0)held+=((needed+999)/1000)*1000-needed;
            if(type==0)storedWater=held;else storedLava=held;
        }
        if(amounts[2]>0)kit.basin.drain(amounts[2],FluidAction.EXECUTE);
        kit.drive(); // The paid batch has acquired every item and fluid on this server tick.
        if(thermal(job))kit.spendHeat(100);
        if(job.producer().kind()==WorkshopPlanner.Kind.STRIP||job.producer().holder()!=null&&job.producer().holder().value().getType()==AllRecipeTypes.CUTTING.getType())
            kit.gear.setStackInSlot(CompanionWorkshop.TOOL,OmniTool.golemUse(kit.tool(),level,OmniTool.Function.WOODCUTTING,1));
        products.addAll(output);paid=true;mainBatch=main;paidRevision=revision;paidTarget=target.copy();work=job.work();
        discipline=GolemSkills.forProducer(job.producer());units=GolemSkills.workUnits(job.producer());status="Ingredients paid";
    }
    CompoundTag save(){
        var tag=new CompoundTag();var regs=kit.golem().registryAccess();settings.write(tag);
        if(!target.isEmpty())tag.put("Target",target.save(regs));if(selected!=null)tag.putString("Recipe",selected.toString());
        tag.putBoolean("RecipePinned",recipePinned);
        tag.putLong("Remaining",remaining);tag.putLong("Revision",revision);tag.putInt("Knowledge",knowledge);
        tag.putBoolean("Paid",paid);tag.putBoolean("Main",mainBatch);tag.putLong("PaidRevision",paidRevision);tag.putFloat("Work",work);
        if(!paidTarget.isEmpty())tag.put("PaidTarget",paidTarget.save(regs));
        tag.putString("Discipline",discipline.id());tag.putInt("Units",units);tag.putInt("StoredWater",storedWater);tag.putInt("StoredLava",storedLava);
        var outputs=new ListTag();for(var item:products)if(!item.isEmpty())outputs.add(item.save(regs));tag.put("Products",outputs);
        return tag;
    }
    void load(CompoundTag tag){
        var regs=kit.golem().registryAccess();settings=tag.contains("StockQuantity")?ProductionSettings.read(tag):ProductionSettings.ALWAYS_WORK;
        target=ItemStack.parseOptional(regs,tag.getCompound("Target"));selected=ResourceLocation.tryParse(tag.getString("Recipe"));
        recipePinned=selected!=null&&(!tag.contains("RecipePinned")||tag.getBoolean("RecipePinned"));
        remaining=tag.contains("Remaining")?Math.max(0,tag.getLong("Remaining")):settings.quantity();revision=tag.getLong("Revision");knowledge=tag.getInt("Knowledge");
        paid=tag.getBoolean("Paid");mainBatch=tag.getBoolean("Main");paidRevision=tag.getLong("PaidRevision");work=Math.max(0,tag.getFloat("Work"));
        paidTarget=ItemStack.parseOptional(regs,tag.getCompound("PaidTarget"));discipline=GolemSkills.Discipline.read(tag.getString("Discipline"),GolemSkills.Discipline.CRAFTING);
        storedWater=Math.clamp(tag.getInt("StoredWater"),0,999);storedLava=Math.clamp(tag.getInt("StoredLava"),0,999);
        units=Math.max(1,tag.getInt("Units"));products.clear();for(var output:tag.getList("Products",10))products.add(ItemStack.parseOptional(regs,(CompoundTag)output));
    }
}
