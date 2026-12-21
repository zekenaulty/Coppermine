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
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

/** A paid batch is independent of travel, combat, recipe edits, and the refinery's production lanes. */
final class CompanionProduction {
    private final CompanionWorkshop kit;
    private ItemStack target=ItemStack.EMPTY, paidTarget=ItemStack.EMPTY;
    private ResourceLocation selected;
    private ProductionMastery.Credit paidCredit;
    private boolean recipePinned;
    private ProductionSettings settings=ProductionSettings.ALWAYS_WORK;
    private long remaining=ProductionSettings.ALWAYS_WORK.quantity(), revision, paidRevision;
    private final List<ItemStack> products=new ArrayList<>();
    private float work;
    private boolean paid, mainBatch, paysDividend, outputBlocked;
    private Job requested;
    private java.util.Collection<net.minecraft.world.item.crafting.RecipeHolder<?>> catalog;
    private boolean protect(ItemStack stack, Job job) {
        if (job == null) return false;
        if (thermal(job) && (stack.is(Items.COAL) || stack.is(Items.CHARCOAL) || stack.is(Items.COAL_BLOCK))) return true;
        if (!job.fluids().isEmpty() && (stack.is(Items.LAVA_BUCKET) || stack.is(Items.WATER_BUCKET))) return true;
        return job.inputs().stream().anyMatch(input -> input.test(stack)) || job.held().stream().anyMatch(input -> input.test(stack));
    }

    /** Keep the active order's materials and stock floor on the worker during unloading and compression. */
    boolean protectedForWork(ItemStack stack) {
        if (stack.isEmpty() || target.isEmpty() || !(kit.golem().level() instanceof ServerLevel level)) return false;
        if (settings.policy() == ProductionPolicy.CRAFT_COUNT && remaining == 0) return false;
        if (settings.policy() == ProductionPolicy.KEEP_STOCK && stack.is(target.getItem())) return true;
        var current = level.getRecipeManager().getRecipes();
        if (requested == null || catalog != current || selected != null && !selected.equals(requested.producer().id())) {
            catalog = current;
            var id = selected;
            if (id == null) {
                var choices = recipes(level);
                if (choices.isEmpty()) return false;
                id = choices.getFirst();
            }
            requested = job(level, id);
        }
        return protect(stack, requested);
    }
    boolean outputBlocked() { return outputBlocked; }
    private GolemSkills.Discipline discipline=GolemSkills.Discipline.CRAFTING;
    private int units=1, knowledge;
    private int storedWater,storedLava;
    private String status="Choose a recipe";

    CompanionProduction(CompanionWorkshop kit){this.kit=kit;}
    ItemStack target(){return target.copy();}
    ResourceLocation selectedRecipe(){return selected;}
    boolean recipePinned(){return recipePinned;}
    ProductionSettings settings(){return settings;}
    long remaining(){return remaining;}
    String status(){return status;}
    void pause(String reason){status=reason;}
    boolean paid(){return paid;}
    void configure(ProductionSettings value){settings=value;remaining=value.quantity();revision++;}
    void select(ServerPlayer owner,ItemStack sample,ResourceLocation recipe){
        target=sample.copyWithCount(1);selected=recipe;requested=null;remaining=settings.quantity();revision++;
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
        if (p.outputs().stream().anyMatch(stack -> stack.is(CompanionContent.COMPANION.get())))
            return "Craft companion bodies at a workstation";
        if (p.kind() == WorkshopPlanner.Kind.CRAFT && kit.golem().level().getGameRules().getBoolean(GameRules.RULE_LIMITED_CRAFTING))
            return "Automatic crafting is disabled by the limited crafting rule";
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
            if(steps>WorkshopPlanner.MAX_DEMAND)return null;
            for(int step=0;step<steps;step++){
                var spec=SequencedAssemblyHelper.describeStep(assembly,step);
                if(spec.kind()==SequencedAssemblyHelper.StepKind.OTHER)return null;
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
        int index = choices.indexOf(selected);
        if (index < 0 && delta < 0) index = 0;
        selected=choices.get(Math.floorMod(index+delta,choices.size()));revision++;remaining=settings.quantity();
        recipePinned=true;
    }
    /** One snapshot covers all assembly steps. The same mB cannot pay two positions. */
    private record LiquidPayment(int basin, List<FluidStack> pool, int water, int lava, List<Ingredient> buckets) {}

    private LiquidPayment fluids(List<SizedFluidIngredient> requirements) {
        if (requirements.isEmpty()) return new LiquidPayment(0, List.of(), storedWater, storedLava, List.of());
        var pool = kit.table() == null ? null : kit.table().fluidPool();
        var stock = pool == null || !pool.expanded() ? List.<FluidStack>of() : pool.storedFluids();
        var draw = new ArrayList<FluidStack>();
        var buckets = new ArrayList<Ingredient>();
        int basin = 0, water = storedWater, lava = storedLava;
        for (var fluid : requirements) {
            int need = fluid.amount();
            if (need <= 0) return null;
            boolean usesWater = fluid.ingredient().test(new FluidStack(Fluids.WATER, need));
            boolean usesLava = fluid.ingredient().test(new FluidStack(Fluids.LAVA, need));
            if (usesWater) {
                int used = Math.min(water, need);
                water -= used;
                need -= used;
            } else if (usesLava) {
                int used = Math.min(lava, need);
                lava -= used;
                need -= used;
            }
            if (need > 0 && !kit.basin.isEmpty() && fluid.ingredient().test(kit.basin.getFluid())) {
                int amount = Math.min(kit.basin.getFluidAmount() - basin, need);
                basin += amount;
                need -= amount;
            }
            for (var stored : stock) {
                if (need <= 0) break;
                if (stored.isEmpty() || !fluid.ingredient().test(stored)) continue;
                boolean reservoir = pool.hasReservoirs() && stored.isComponentsPatchEmpty()
                        && (stored.getFluid() == Fluids.WATER || stored.getFluid() == Fluids.LAVA);
                int available = stored.getAmount() - (reservoir ? AdvancedRefineryEntity.OPERATING : 0);
                if (available <= 0) continue;
                int amount = Math.min(available, need);
                draw.add(stored.copyWithAmount(amount));
                stored.shrink(amount);
                need -= amount;
            }
            if (need <= 0) continue;
            if (!usesWater && !usesLava) return null;
            while (need > 0) {
                if (buckets.size() >= ProjectTableEntity.MAX_ORDER) return null;
                buckets.add(Ingredient.of(usesWater ? Items.WATER_BUCKET : Items.LAVA_BUCKET));
                need -= 1000;
            }
            if (usesWater) water -= need;
            else lava -= need;
        }
        return new LiquidPayment(basin, draw, water, lava, buckets);
    }

    private void drain(LiquidPayment payment) {
        if (payment.basin() > 0) kit.basin.drain(payment.basin(), FluidAction.EXECUTE);
        for (var stack : payment.pool()) kit.table().fluidPool().drain(stack, FluidAction.EXECUTE);
        storedWater = payment.water();
        storedLava = payment.lava();
    }
    private record Batch(Job job, LiquidPayment liquids, List<Ingredient> needs) {}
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
                var payment = fluids(p.fluids());
                return payment == null ? null : payment.buckets();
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
            var payment = fluids(job.fluids());
            if (payment == null) {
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
            needs.addAll(payment.buckets());
            if (needs.size() > ProjectTableEntity.MAX_ORDER) return null;
            return new Batch(job, payment, needs);
        }

        boolean payable(Batch batch) {
            var holder = batch.job().producer().holder();
            if (holder != null && holder.value() instanceof IntegrationPlan plan) {
                var result = fabricate(level, plan, true);
                if (!result.blocker().isEmpty()) intervention = result.blocker();
                return !result.product().isEmpty();
            }
            if (!view.missingIngredients(batch.needs()).isEmpty()) return false;
            if (thermal(batch.job()) && !kit.canSpendHeat(100)) {
                intervention = "Heat bank empty · add fuel to cargo or fit solar heat";
                return false;
            }
            if (kit.process(batch.needs(), List.of(), thermal(batch.job()) ? 100 : 0, true)) return true;
            intervention = "Clear room for returned containers or add fuel";
            return false;
        }

        Batch find() {
            var eligible = new ArrayList<Job>();
            String unsupported = "No supported recipe";
            int best = Integer.MAX_VALUE;
            for (var id : recipePinned ? List.of(selected) : recipes(level)) {
                var candidate = job(level, id);
                if (candidate == null || !recipePinned && WorkshopRecipePolicy.consumesGoal(candidate.producer(), target)) continue;
                if (candidate.producer().outputs().stream().noneMatch(out -> out.is(target.getItem()))) continue;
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
            if (outputBlocked && kit.golem().tickCount % 10 != 0) return;
            outputBlocked = !kit.deposit(products, false);
            if(outputBlocked){status="Output full · clear cargo or drawer";return;}
            if(mainBatch&&revision==paidRevision&&settings.policy()==ProductionPolicy.CRAFT_COUNT)
                remaining=Math.max(0,remaining-products.stream().filter(s->!paidTarget.isEmpty()&&s.is(paidTarget.getItem())).mapToLong(ItemStack::getCount).sum());
            if(paidCredit!=null){
                paidCredit.delivered(level,products,1);
                paidCredit=null;
            }
            kit.skills.award(discipline, units);
            if (paysDividend && CopperlineConfig.golemCraftDividends()
                    && BuilderSkill.golemDividend(level, kit.skills, level.random, gift -> kit.store(List.of(gift))))
                Copperline.ring(level, kit.golem().blockPosition(), 1.3f);
            products.clear();
            paid = paysDividend = false;
            status = "Batch delivered";
            return;
        }
        if(target.isEmpty()){status="Choose a recipe";return;}
        if(settings.policy()==ProductionPolicy.CRAFT_COUNT&&remaining<=0){status="Craft complete";return;}
        if(kit.golem().tickCount%10!=0)return;
        if (settings.policy() == ProductionPolicy.KEEP_STOCK) {
            long current = physical();
            if (current >= settings.quantity()) { status = "Stock satisfied · " + current + "/" + settings.quantity(); return; }
        }
        var batch = new BatchSearch(level).find();
        if (batch == null) return;
        var job = batch.job();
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
            if(!kit.process(needs,List.of(),thermal(job) ? 100 : 0,false)){status="Supply ingredients or clear container return space";return;}
            output=job.producer().holder()!=null&&job.producer().holder().value() instanceof SequencedAssemblyRecipe assembly
                ?List.of(SequencedAssemblyHelper.rollResultPool(assembly,level.random)):job.producer().roll(level);
        }
        drain(batch.liquids());
        kit.drive(); // The paid batch has acquired every item and fluid on this server tick.
        paidCredit = ProductionMastery.paid(level,kit.golem().operator(),job.producer());
        paysDividend = BuilderSkill.golemCraftCounts(level, job.producer());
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
        tag.putBoolean("Paid",paid);tag.putBoolean("Dividend",paysDividend);tag.putBoolean("Main",mainBatch);tag.putLong("PaidRevision",paidRevision);tag.putFloat("Work",work);
        if(!paidTarget.isEmpty())tag.put("PaidTarget",paidTarget.save(regs));
        if(paidCredit!=null)tag.put("PaidProduction",paidCredit.save());
        tag.putString("Discipline",discipline.id());tag.putInt("Units",units);tag.putInt("StoredWater",storedWater);tag.putInt("StoredLava",storedLava);
        var outputs=new ListTag();for(var item:products)if(!item.isEmpty())outputs.add(item.save(regs));tag.put("Products",outputs);
        return tag;
    }
    void load(CompoundTag tag){
        var regs=kit.golem().registryAccess();settings=tag.contains("StockQuantity")?ProductionSettings.read(tag):ProductionSettings.ALWAYS_WORK;
        target=ItemStack.parseOptional(regs,tag.getCompound("Target"));selected=ResourceLocation.tryParse(tag.getString("Recipe"));
        recipePinned=selected!=null&&(!tag.contains("RecipePinned")||tag.getBoolean("RecipePinned"));
        remaining=tag.contains("Remaining")?Math.max(0,tag.getLong("Remaining")):settings.quantity();revision=tag.getLong("Revision");knowledge=tag.getInt("Knowledge");
        requested=null;outputBlocked=false;paysDividend=tag.getBoolean("Dividend");
        paid=tag.getBoolean("Paid");mainBatch=tag.getBoolean("Main");paidRevision=tag.getLong("PaidRevision");work=Math.max(0,tag.getFloat("Work"));
        paidCredit=paid?ProductionMastery.Credit.read(tag.getCompound("PaidProduction")):null;
        paidTarget=ItemStack.parseOptional(regs,tag.getCompound("PaidTarget"));discipline=GolemSkills.Discipline.read(tag.getString("Discipline"),GolemSkills.Discipline.CRAFTING);
        storedWater=Math.clamp(tag.getInt("StoredWater"),0,999);storedLava=Math.clamp(tag.getInt("StoredLava"),0,999);
        units=Math.max(1,tag.getInt("Units"));products.clear();for(var output:tag.getList("Products",10))products.add(ItemStack.parseOptional(regs,(CompoundTag)output));
    }
}
