package dev.zythis.coppermine;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Nameable;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Base BlockEntity for directional Mechanical Golems operating against a {@link GolemWorkstation}.
 * Handles directional + vertical-offset workstation resolution, exclusive/shared lease ownership,
 * redstone pause, and future universal upgrade slots.
 */
public abstract class AbstractMechanicalGolemEntity extends KineticBlockEntity implements IHaveGoggleInformation, Nameable {
    public static final int UPGRADE_SLOTS = 4;
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
    protected static final int NO_TABLE_DY = -99;

    private UUID workerId = UUID.randomUUID();
    public final GolemMobility mobility = new GolemMobility(this);
    BeltDocks docks;
    int dockSlot=-1;
    public final boolean beltMounted(){return dockSlot>=0;}
    final void bindDock(BeltDocks host,int slot){
        docks=host;dockSlot=slot;workstationDy=0;lastLeaseState=GolemWorkstation.LeaseResult.ACQUIRED;
    }
    final boolean dockValid(net.minecraft.world.entity.player.Player player){
        return docks!=null&&docks.worker(dockSlot)==this&&docks.valid(player);
    }
    private int displayedRpm;
    private boolean displayedJob;
    public final float workRpm(){return docks!=null?docks.rpm:beltMounted()?displayedRpm:getSpeed();}
    @Override public void setChanged(){if(docks!=null)docks.changed();else if(!beltMounted())super.setChanged();}
    @Override public void sendData(){if(!beltMounted())super.sendData();}
    @Override public void tick(){if(beltMounted())return;super.tick();if(level instanceof net.minecraft.server.level.ServerLevel)mobility.tick();}
    private int orderKnowledge;
    private UUID orderIssuer;
    private ProductionMastery.Credit paidCredit;
    final UUID productionIssuer(){return stationJob==null?orderIssuer:stationJob.issuer();}
    private String observedReadiness="";
    protected final void activity(WorkshopActivityEvent.Kind kind,String detail){
        WorkshopActivityEvent.post(this,leasedWorkstationPos,kind,stockTarget(),stationJob==null?null:stationJob.recipe(),detail);
    }
    private WorkshopCoordinator.Job stationJob;
    private long nextDispatch=-1;
    int dispatchCursor = -1;
    public final WorkshopCoordinator.Job stationJob(){return stationJob;}
    protected boolean dispatchPaid(){return false;}
    protected boolean hasPersonalOrder(){return true;}
    /** Keep the recipe visible for a repeat order, but release this worker to the coordinator when done. */
    private boolean reservedForPersonalOrder(){
        return hasPersonalOrder()&&!(personalProduction().policy()==ProductionPolicy.CRAFT_COUNT
                &&remainingCrafts==0&&!productionTarget().isEmpty());
    }
    private static final String BELT_STOPPED="Start the belt and check Engines";
    /** Docked workers only tick while the belt turns, so a stopped belt leaves their last status behind (#551). */
    protected final String beltStatus(String current){
        return beltMounted()&&workRpm()==0&&(hasPersonalOrder()||stationJob!=null||displayedJob||dispatchPaid())?BELT_STOPPED:current;
    }
    String dispatchAvailability() {
        if(mobility.away())return mobility.status();
        if(dispatchPaid() || stationJob!=null)return "Working";
        return dispatchReadiness();
    }
    /** A specialist with an unpaid assignment can still reserve that operation while its ingredients arrive. */
    String dispatchReadiness() {
        if(reservedForPersonalOrder())return "Personal order";
        if(isPausedByRedstone())return "Redstone paused";
        if(isOverStressed())return "Overstressed";
        if(workRpm()==0)return beltMounted()?BELT_STOPPED:"No shaft power";
        if(this instanceof ProcessGolemEntity process && process.mixer() && Math.abs(workRpm())<32)return "Mixer needs 32 RPM";
        return "Ready";
    }
    String dispatchProcessBlocker(com.simibubi.create.content.processing.recipe.ProcessingRecipe<?,?> recipe,GolemWorkstation ws){return "";}
    private int executingKnowledge(){return stationJob==null?orderKnowledge:stationJob.knowledge();}
    /** Called by the three manufacturing ticks. Personal settings stay intact even during a station job. */
    protected final void checkStationDispatch(GolemWorkstation ws) {
        if(!(level instanceof net.minecraft.server.level.ServerLevel sl))return;
        reconcilePreparation(sl);
        var table=ws==null?null:ws.drawer(sl);
        var coordinator=table==null?null:table.coordinator();
        String readiness=dispatchReadiness();
        if(ws!=null && !readiness.equals(observedReadiness)){
            observedReadiness=readiness;
            if(readiness.equals("Ready"))activity(WorkshopActivityEvent.Kind.READY,"Ready for shared work");
        }
        if(coordinator!=null && (dispatchPaid() || !reservedForPersonalOrder()))coordinator.cancelSupply(workerId());
        if(dispatchPaid())return;
        // Revalidate against the station that issued it. A worker that loads before its station's chunk keeps the job
        // until the station can answer; dropping it then would also throw away a saved, unpaid preparation. A station
        // that is gone or refuses the lease, with its chunk loaded, ends the job.
        if(stationJob!=null && (reservedForPersonalOrder() || (ws!=null || stationAreaLoaded()) && (coordinator==null || !coordinator.valid(stationJob)))) {
            stationJob=null;clearIngredientPreparation();setChanged();
        }
        // Give newly loaded neighbours one server tick to acquire their leases before selecting a specialist.
        if(nextDispatch<0){nextDispatch=sl.getGameTime()+1;return;}
        if(sl.getGameTime()<nextDispatch)return;
        nextDispatch=sl.getGameTime()+10;
        var previousJob=stationJob;
        if(stationJob!=null){
            // A job that never paid can yield to another order. Unpaid preparation may carry on with its valid job.
            if(prepRecipe!=null)return;
            stationJob=null;setChanged();
        }
        if(coordinator!=null && !reservedForPersonalOrder()){
            stationJob=coordinator.claim(this,ws,sl);
            if(stationJob!=null && (previousJob==null || previousJob.orderId()!=stationJob.orderId()
                    || !previousJob.recipe().equals(stationJob.recipe())))
                activity(WorkshopActivityEvent.Kind.ASSIGNED,"Shared workstation order");
        }
    }
    protected final void finishStationBatch(GolemWorkstation ws,java.util.List<ItemStack> outputs) {
        if(paidCredit!=null && level instanceof net.minecraft.server.level.ServerLevel server){
            paidCredit.delivered(server,outputs,1);
            paidCredit=null;
        }
        if(stationJob!=null&&stationJob.once())ws.drawer(level).coordinator().delivered(stationJob,outputs);
        if(!beltMounted())VillageSchematics.produced(this, "workshop", 1);
        activity(WorkshopActivityEvent.Kind.COMPLETED,"Paid outputs delivered");
        finishCountedDelivery(outputs,true);
        if(stationJob!=null){stationJob=null;nextDispatch=0;setChanged();}
    }

    /** Only the player issuing this order supplies its fabrication lessons. Old orders start with none. */
    final void commission(net.minecraft.server.level.ServerPlayer player){
        mobility.owner(player);
        orderKnowledge=IntegrationPlan.Mastery.earned(player);
        orderIssuer=ProductionMastery.issuer(player);
        setChanged();
    }
    protected java.util.List<ProjectTableEntity> fabricationStores(GolemWorkstation ws){
        var table=ws.drawer(level);
        return table==null?java.util.List.of():java.util.List.of(table);
    }
    protected final boolean knowsPlan(WorkshopPlanner.Producer p){
        return p.holder()!=null&&p.holder().value() instanceof IntegrationPlan plan&&plan.missing(executingKnowledge())==0;
    }
    protected final GolemFabrication.Result fabricate(net.minecraft.server.level.ServerLevel sl,GolemWorkstation ws,IntegrationPlan plan,boolean deposit){
        return GolemFabrication.run(sl,plan,executingKnowledge(),fabricationStores(ws),deposit,false);
    }
    @Nullable private Component customName;
    @Nullable private DyeColor paintColor;
    private BlockPos leasedWorkstationPos;
    protected GolemWorkstation.LeaseResult lastLeaseState = GolemWorkstation.LeaseResult.INVALID;
    protected int workstationDy = NO_TABLE_DY;
    protected final NonNullList<ItemStack> upgrades = NonNullList.withSize(UPGRADE_SLOTS, ItemStack.EMPTY);
    final RecipePractice recipes=new RecipePractice();
    private ResourceLocation paidRecipe;
    protected final void paidFor(ResourceLocation recipe){paidRecipe=recipe;}
    protected final void deliveredRecipe(int runs){
        recipes.finish(paidRecipe,runs);
        paidRecipe=null;
    }
    private ResourceLocation workingRecipe(){return prepRecipe!=null?prepRecipe:paidRecipe;}
    /** The recipe of the batch in hand, until it is delivered. */
    protected final ResourceLocation paidRecipe(){return paidRecipe;}
    /**
     * After a craft is delivered, one bench dividend roll (#259) when a player's same craft would roll one. A batch rolls
     * once, as a player's shift-click batch does. The gift goes to the workstation drawer, or storage in reach.
     */
    protected final void craftDividend(net.minecraft.server.level.ServerLevel sl,GolemWorkstation ws,WorkshopPlanner.Producer producer){
        if(ws==null||!CopperlineConfig.golemCraftDividends()||!BuilderSkill.golemCraftCounts(sl,producer))return;
        if(BuilderSkill.golemDividend(sl,skills,sl.random,gift->deliver(ws,java.util.List.of(gift))))Copperline.ring(sl,ws.workstationPos(),1.3f);
        setChanged();
    }
    private final GolemSkills skills = new GolemSkills();
    private GolemSkills.Discipline practicedSkill;

    protected AbstractMechanicalGolemEntity(BlockEntityType<?> typeIn, BlockPos pos, BlockState state) {
        super(typeIn, pos, state);
    }

    public final UUID workerId() {
        if (workerId == null) workerId = UUID.randomUUID();
        return workerId;
    }

    public float animPhase(float partialTicks) {
        if (level == null) return 0;
        double turns = (level.getGameTime() + (double) partialTicks) * Math.abs(workRpm()) / 2048.0;
        return (float) (turns - Math.floor(turns));
    }
    public float leanAmount(float dt){return getBlockState().getValue(AbstractMechanicalGolemBlock.ACTIVE)?1:0;}
    public SequencedAssemblyHelper.StepKind currentStepKind(){return SequencedAssemblyHelper.StepKind.DEPLOYING;}
    public ItemStack activeWorkpiece(){return ItemStack.EMPTY;}
    public ItemStack committedStepItem(){return ItemStack.EMPTY;}
    public int completedSteps(){return 0;}
    public abstract String workerRole();

    private ProductionSettings personalProduction;
    private long remainingCrafts=1;
    // Only the order active at payment owns this delivery. Replacing it detaches paid work without losing the goods.
    private boolean countedBatch;
    protected final void finishCountedDelivery(java.util.List<ItemStack> outputs,boolean complete){
        if(!countedBatch)return;
        countPersonalOutput(outputs,complete);
        if(complete)countedBatch=false;
    }
    protected final void countPersonalOutput(java.util.List<ItemStack> outputs,boolean complete){
        if(personalProduction().policy()!=ProductionPolicy.CRAFT_COUNT)return;
        var target=productionTarget();
        // An unfiltered Gardener order counts entire collections, even if a pannier takes several trips to unload.
        long units=target.isEmpty()?(complete?1:0)
                :outputs.stream().filter(s->s.is(target.getItem())).mapToLong(ItemStack::getCount).sum();
        remainingCrafts=Math.max(0,remainingCrafts-units);
    }
    private boolean drawerDelivery;
    private long stockRecheck;
    private String stockWait="";
    protected ProductionSettings defaultProduction(){return ProductionSettings.NEW_ORDER;}
    public final ProductionSettings personalProduction(){return personalProduction==null?defaultProduction():personalProduction;}
    public final long remainingCrafts(){return remainingCrafts;}
    protected final long productionDeficit(GolemWorkstation ws){
        return stationJob==null&&personalProduction().policy()==ProductionPolicy.CRAFT_COUNT?remainingCrafts
                :productionSettings().deficit(ws,level,stockTarget());
    }
    public final ProductionSettings productionSettings(){
        var job=stationJob();
        if(job==null)return personalProduction();
        return new ProductionSettings(job.keepStock()?ProductionPolicy.KEEP_STOCK:ProductionPolicy.CONTINUOUS,job.quantity());
    }
    public final void configureProduction(ProductionSettings settings){
        personalProduction=settings;
        remainingCrafts=settings.quantity();
        countedBatch=false;
        clearIngredientPreparation();
        productionConfigured();
        setChanged();sendData();
    }
    protected void productionConfigured(){}
    final void selectPlayerPolicy(ItemStack selection){
        if(!selection.isEmpty())
            configureProduction(personalProduction());
    }
    private void clearPersonalTarget(){
        if(this instanceof ArtisanGolemEntity artisan)artisan.select(ItemStack.EMPTY,null);
        else if(this instanceof ProcessGolemEntity process)process.select(ItemStack.EMPTY,null);
        else if(this instanceof AssemblyGolemEntity assembly)assembly.applyPlayerTargetSelection(null,ItemStack.EMPTY,null);
    }
    protected final boolean clearDepletedOrder(GolemWorkstation ws, java.util.List<net.minecraft.world.item.crafting.Ingredient> needs){
        if(stationJob!=null || personalProduction().policy()!=ProductionPolicy.UNTIL_DEPLETED || dispatchPaid()||!preparationBlocker.isEmpty())return false;
        var supplies=stock(ws);
        if(supplies==null || supplies.view().missingIngredients(needs).isEmpty())return false;
        clearPersonalTarget();return true;
    }
    protected ItemStack productionTarget(){return ItemStack.EMPTY;}
    public final ItemStack stockTarget(){return stationJob()==null?productionTarget():stationJob().target();}
    protected java.util.List<ItemStack> paidOutputs(){return java.util.List.of();}
    public final long pendingUnits(ItemStack sample){
        long total=0;
        for(var item:paidOutputs())if(item.is(sample.getItem()))total+=item.getCount();
        return total;
    }
    protected final void publishPaid(GolemWorkstation station){
        if(station==null||level==null)return;
        var table=station.drawer(level);
        if(table==null)return;
        var amounts=new java.util.HashMap<net.minecraft.resources.ResourceLocation,Long>();
        for(var item:paidOutputs())if(!item.isEmpty())amounts.merge(
            net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item.getItem()),(long)item.getCount(),Long::sum);
        table.rememberPaidOutput(workerId(),amounts,dispatchPaid()?stationJob:null);
    }
    /** Keep the original row, issuer and version until the paid batch reaches the drawer. */
    final void beginConstructionCharge(GolemWorkstation station, WorkshopCoordinator.Job order) {
        stationJob = order;
        beginStockCharge(station, true);
    }

    protected final void beginStockCharge(GolemWorkstation station){
        beginStockCharge(station, false);
    }
    protected final void beginStockCharge(GolemWorkstation station, boolean siteBatch){
        mobility.request(java.util.List.of());
        var issuer=productionIssuer();
        paidCredit=issuer!=null && paidRecipe!=null && level instanceof net.minecraft.server.level.ServerLevel server
                ? ProductionMastery.paid(server,issuer,WorkshopPlanner.producer(server,paidRecipe)) : null;
        countedBatch=!siteBatch && productionSettings().policy()==ProductionPolicy.CRAFT_COUNT;
        // A paid one-time batch no longer needs kiln inputs, even during the demand renewal grace period.
        if(countedBatch||stationJob!=null&&stationJob.once())station.requestIngredientSmelting(workerId(),java.util.List.of());
        drawerDelivery=siteBatch || productionSettings().policy()==ProductionPolicy.KEEP_STOCK||stationJob!=null&&stationJob.once();
        observedReadiness="Working";
        publishPaid(station);
        activity(WorkshopActivityEvent.Kind.STARTED,"Ingredients paid; "+reportOrder());
    }
    /** Paid work finishes first. Unpaid preparations are dispensable once the promised stock exists. */
    protected final String stockWait(GolemWorkstation station){
        var settings=productionSettings();
        if(settings.policy()==ProductionPolicy.CRAFT_COUNT)
            return remainingCrafts<=0?"Craft complete · "+settings.quantity()+" requested":"";
        if(settings.policy()!=ProductionPolicy.KEEP_STOCK||stockTarget().isEmpty())return "";
        long now=level.getGameTime();
        if(now<stockRecheck)return stockWait;
        var sample=stockTarget();
        long present=ProductionSettings.physical(station,level,sample);
        long pending=ProductionSettings.pending(station,level,sample);
        if(present+pending<settings.quantity())return "";
        mobility.request(java.util.List.of());
        if(prepRecipe!=null)clearIngredientPreparation();
        stockRecheck=now+10;
        stockWait=present>=settings.quantity()?"Stock satisfied · "+present+"/"+settings.quantity()
            :"Replenishing · "+present+"/"+settings.quantity()+" · "+pending+" in flight";
        return stockWait;
    }

    public abstract Component quickStatus();

    private String waitReason = "";
    private long waitStarted = -1;
    private long shortageRevision = Long.MIN_VALUE;
    private java.util.List<net.minecraft.world.item.crafting.Ingredient> shortageOrder = java.util.List.of();
    private String shortage = "";
    protected final String stockShortage(GolemWorkstation ws, WorkshopPlanner.Stock stock,
            java.util.List<net.minecraft.world.item.crafting.Ingredient> needs) {
        return stockShortage(ws,stock,needs,false);
    }
    protected final String stockShortage(GolemWorkstation ws, WorkshopPlanner.Stock stock,
            java.util.List<net.minecraft.world.item.crafting.Ingredient> needs, boolean justFetched) {
        if(clearDepletedOrder(ws,needs))return "Depleted · order cleared";
        if(!preparationBlocker.isEmpty())return preparationBlocker;
        long revision = ws.supplyRevision() + stockRevision();
        if (revision != shortageRevision || !needs.equals(shortageOrder)) {
            var view = stock.view();
            var missing = view.missingIngredients(needs);
            mobility.request(missing);
            shortage = missing.isEmpty() ? "Make room in workshop stock for crafting returns"
                    : "Supply " + GolemWorkReport.items(missing) + " to workshop stock"
;
            var station=ws.drawer(level);
            if(station!=null)shortage+=station.reserveHint(missing);
            shortageRevision = revision;
            shortageOrder = java.util.List.copyOf(needs);
            // Payment was checked before this pickup. Keep the real return warning cached for the next attempt.
            if (justFetched && missing.isEmpty()) return "Collected ingredients";
        }
        return shortage;
    }
    protected final String reserveHint(GolemWorkstation ws,java.util.List<net.minecraft.world.item.crafting.Ingredient> needs){
        var station=ws.drawer(level);
        return station==null?"":station.reserveHint(needs);
    }
    protected abstract String reportOrder();
    public abstract String reportAction();
    protected float remainingActionWork() { return 0; }
    protected int expectedWaitTicks() { return -1; }

    /** A world-time anchor lets clients show elapsed time without per-second status packets. */
    protected final void waitingFor(String reason) {
        if (level == null || reason.equals(waitReason)) return;
        waitReason = reason;
        waitStarted = reason.isEmpty() ? -1 : level.getGameTime();
        if(!reason.isEmpty())activity(WorkshopActivityEvent.Kind.WAITING,reason);
        setChanged();
        sendData();
    }

    public final java.util.List<Component> workReport() {
        var lines = new java.util.ArrayList<Component>();
        lines.add(Component.literal(reportOrder()).withStyle(net.minecraft.ChatFormatting.AQUA));
        lines.addAll(mobility.report());
        var words = new StringBuilder();
        for (String word : reportAction().split(" ")) {
            if (!words.isEmpty() && words.length() + word.length() > 48) {
                lines.add(Component.literal(words.toString()));
                words.setLength(0);
            }
            if (!words.isEmpty()) words.append(' ');
            words.append(word);
        }
        if (!words.isEmpty()) lines.add(Component.literal(words.toString()));
        if (level == null) return lines;
        if(mobility.away())lines.add(Component.literal(mobility.status()));
        var front = worldPosition.relative(facing());
        var station = hasLinkedWorkstation() && locateCandidateWorkstationPos()!=null ? locateCandidateWorkstationPos() : front;
        if(beltMounted())lines.add(Component.literal("Work Belt · Dock "+(dockSlot+1)));
        else lines.add(Component.literal((hasLinkedWorkstation() ? "Workshop " : "Facing ") + station.toShortString()));
        if (waitStarted >= 0) {
            int expected = expectedWaitTicks();
            String timing = expected >= 0 ? " · about "+GolemWorkReport.duration(expected)+" left" : " · awaiting condition";
            lines.add(Component.literal("Waiting " + GolemWorkReport.elapsed(level.getGameTime() - waitStarted)
                    + timing).withStyle(net.minecraft.ChatFormatting.GOLD));
        } else {
            float remaining = prepRecipe != null ? prepRemaining : remainingActionWork();
            if (remaining > 0 && workRpm() != 0 && !isOverStressed()) {
                float rate = workSpeed(Math.abs(workRpm()), currentDiscipline());
                if (rate > 0) lines.add(Component.literal("Current step · about "
                        + GolemWorkReport.duration((long)Math.ceil(remaining / rate)) + " left"));
            }
        }
        return lines;
    }

    @Override
    public final Component getName() {
        return customName != null ? customName : getBlockState().getBlock().getName();
    }

    @Override
    @Nullable
    public final Component getCustomName() { return customName; }

    @Nullable
    public final DyeColor paintColor() { return paintColor; }

    final void rename(Component name) {
        customName = name;
        setChanged();
        sendData();
    }

    final void repaint(@Nullable DyeColor color) {
        paintColor = color;
        setChanged();
        sendData();
    }

    public final long skillExperience(GolemSkills.Discipline skill) { return skills.experience(skill); }
    public final int skillLevel(GolemSkills.Discipline skill) { return skills.level(skill); }
    public final float skillSpeedBonus(GolemSkills.Discipline skill) { return skills.speedBonus(skill); }
    /** A bought player-tree node's active value for this golem (0.05 is five percent). */
    public final double talent(String nodeId) { return skills.talent(nodeId); }
    final GolemSkills skills() { return skills; }
    public GolemSkills.Discipline currentDiscipline() {
        if (practicedSkill != null) return practicedSkill;
        return switch (workerRole()) {
            case "mixing" -> GolemSkills.Discipline.MIXING;
            case "pressing" -> GolemSkills.Discipline.PRESSING;
            case "sequenced_assembly" -> GolemSkills.Discipline.ASSEMBLY;
            case "gardening" -> GolemSkills.Discipline.GARDENING;
            default -> GolemSkills.Discipline.CRAFTING;
        };
    }
    /** A compact, packet-synchronised label; exact counts and all learned disciplines are in the hover detail. */
    public final Component learningSummary() {
        var skill = currentDiscipline();
        return Component.literal(skill.label() + " Lv " + skillLevel(skill));
    }
    public final java.util.List<Component> learningDetails() {
        var lines = new java.util.ArrayList<Component>();
        lines.add(Component.literal("Practice belongs to this golem"));
        for (var skill : GolemSkills.Discipline.values()) {
            long xp = skillExperience(skill);
            if (xp == 0 && skill != currentDiscipline()) continue;
            int rank = skillLevel(skill);
            String next = rank == GolemSkills.MAX_LEVEL ? "mastered" : xp + "/" + GolemSkills.threshold(rank + 1) + " XP";
            lines.add(Component.literal(skill.label() + " " + rank + " · " + next + " · +"
                    + Math.round(skillSpeedBonus(skill) * 100) + "% work speed"));
        }
        var id=workingRecipe()!=null?workingRecipe():recipes.last();
        if(id!=null)lines.add(Component.literal(id+" · "+recipes.count(id)+"/100 runs · +"+recipes.percent(id)+"% before speed cap"));
        for (var line : GolemTalentPolicy.describe(skills)) lines.add(Component.literal(line));
        lines.add(Component.literal("Successful work only. No player skill XP."));
        lines.add(Component.literal("An equipped Omni-Tool learns the function it actually uses."));
        return java.util.List.copyOf(lines);
    }
    protected final void practicing(GolemSkills.Discipline skill) {
        if (practicedSkill != skill) { practicedSkill = skill; setChanged(); sendData(); }
    }
    /** Only completed material transformations/actions may call this. Retry, scanning and idle ticks never do. */
    protected final void completedWork(GolemSkills.Discipline skill, long units) {
        if (!(level instanceof net.minecraft.server.level.ServerLevel) || units <= 0) return;
        practicing(skill);
        if (skills.award(skill, units)) { setChanged(); sendData(); }
    }
    /** Work speed, not generated rotation: skill never bypasses a machine's RPM or stress requirements. */
    protected float workSpeed(float rpm, GolemSkills.Discipline skill) {
        float bonus=skillSpeedBonus(skill)+recipes.percent(workingRecipe())*.01f;
        float rate = rpm*(1+Math.min(CopperlineConfig.golemSkillMaxBonus(),bonus));
        // The two installed workers share jigs. Portable workers and detached docks cannot borrow them.
        return !beltMounted() && docks == null && WorkshopSpecialists.active(this) ? rate * 2 : rate;
    }
    /** A tool visibly doing the current job; no invented equipment for workers without tool slots. */
    public ItemStack activeTool() { return ItemStack.EMPTY; }

    @Override
    public boolean addToGoggleTooltip(java.util.List<Component> tooltip, boolean isPlayerSneaking) {
        super.addToGoggleTooltip(tooltip, isPlayerSneaking);
        if (customName != null) tooltip.add(Component.literal("    ").append(customName));
        for (var line : workReport()) tooltip.add(Component.literal("    ").append(line));
        tooltip.add(Component.literal("    ").append(learningSummary()).withStyle(net.minecraft.ChatFormatting.GOLD));
        if (isPlayerSneaking) for (var line : learningDetails()) tooltip.add(Component.literal("    ").append(line));
        return true;
    }

    public final Direction facing() {
        BlockState s = getBlockState();
        return s.hasProperty(AbstractMechanicalGolemBlock.FACING)
                ? s.getValue(AbstractMechanicalGolemBlock.FACING)
                : Direction.NORTH;
    }

    public final int workstationVerticalOffset() {
        return workstationDy;
    }
    public final boolean rearWorkstation(){var pos=locateCandidateWorkstationPos();return pos!=null&&pos.getX()==worldPosition.relative(facing().getOpposite()).getX()&&pos.getZ()==worldPosition.relative(facing().getOpposite()).getZ();}
    @Override public float calculateStressApplied(){return lastStressApplied=super.calculateStressApplied()+mobility.stress();}

    public final boolean hasLinkedWorkstation() {
        return lastLeaseState == GolemWorkstation.LeaseResult.ACQUIRED && workstationDy != NO_TABLE_DY;
    }

    public final boolean isPausedByRedstone() {
        return !beltMounted() && level != null && level.hasNeighborSignal(worldPosition);
    }

    /**
     * Locates a {@link GolemWorkstation} directly in front of the golem at {@code dy in {0, -1, +1}},
     * checking that the tabletop workspace isn't obstructed when reaching down from a 1-block pedestal.
     */
    public final BlockPos locateCandidateWorkstationPos() {
        if(beltMounted())return null;
        if (level == null) return null;
        // Prefer the rear service coupling. Existing front-facing workshops remain valid.
        for(Direction connection:new Direction[]{facing().getOpposite(),facing()}){
        BlockPos front = worldPosition.relative(connection);
        for (int dy : new int[]{0, -1, 1}) {
            BlockPos candidate = front.offset(0, dy, 0);
            if (!level.isLoaded(candidate)) continue;
            if (level.getBlockEntity(candidate) instanceof GolemWorkstation) {
                if (dy == -1) {
                    BlockPos reachSpace = candidate.above();
                    if (!level.getBlockState(reachSpace).getCollisionShape(level, reachSpace).isEmpty()) {
                        continue;
                    }
                }
                return candidate;
            }
        }
        }
        return null;
    }

    /** Every position a workstation could occupy for this golem is loaded, so a missing one is really absent. */
    private boolean stationAreaLoaded() {
        if (level == null) return false;
        for (Direction connection : new Direction[]{facing().getOpposite(), facing()})
            for (int dy : new int[]{0, -1, 1}) if (!GolemOperator.ticking((net.minecraft.server.level.ServerLevel) level,
                    worldPosition.relative(connection).offset(0, dy, 0))) return false;
        return true;
    }

    protected final GolemWorkstation resolveWorkstation() {
        if(beltMounted())return docks==null?null:docks.host.refinery();
        if (level == null || level.isClientSide) return null;
        BlockPos candidate = locateCandidateWorkstationPos();
        if (candidate != null && !GolemOperator.ticking((net.minecraft.server.level.ServerLevel) level, candidate)) return null;
        if (leasedWorkstationPos != null && !leasedWorkstationPos.equals(candidate)) {
            releaseLeasedPosition(leasedWorkstationPos);
            leasedWorkstationPos = null;
        }
        if (candidate == null || !(level.getBlockEntity(candidate) instanceof GolemWorkstation ws)) {
            setWorkstationLinkState(GolemWorkstation.LeaseResult.INVALID, NO_TABLE_DY);
            return null;
        }
        int dy = candidate.getY() - worldPosition.getY();
        GolemWorkstation.LeaseResult result = ws.acquireWorkerLease(workerId(), worldPosition, workerRole());
        if (result == GolemWorkstation.LeaseResult.ACQUIRED) {
            ws.requestIngredientSmelting(workerId(),java.util.List.of());
            if(!candidate.equals(leasedWorkstationPos))publishPaid(ws);
            leasedWorkstationPos = candidate.immutable();
            setWorkstationLinkState(GolemWorkstation.LeaseResult.ACQUIRED, dy);
            return ws;
        }
        setWorkstationLinkState(result, dy);
        return null;
    }

    private void setWorkstationLinkState(GolemWorkstation.LeaseResult state, int dy) {
        if (this.lastLeaseState != state || this.workstationDy != dy) {
            this.lastLeaseState = state;
            this.workstationDy = dy;
            setChanged();
            sendData();
        }
    }

    // ---- Sub-crafting toward the current order (see WorkshopPlanner). Nothing is paid until a step finishes. ----
    private net.minecraft.resources.ResourceLocation prepRecipe;
    private String prepProfile;
    private java.util.List<net.minecraft.world.item.crafting.Ingredient> prepDemand=java.util.List.of();
    private ItemStack prepProduct=ItemStack.EMPTY;
    private float prepRemaining,prepTotal;
    /** Runs of the step being prepared, decided when it starts (see {@link WorkshopPlanner#batch}). */
    private int prepBatch=1;
    private WorkshopPlanner.Step plannedStep;
    private String preparationBlocker="";
    private long planRevision=Long.MIN_VALUE,planTick=Long.MIN_VALUE;
    private long subCrafts;
    private boolean waitingOnKiln;

    // A saved nested step can still match even when its parent no longer requires that part. Replan
    // from the order before spending any stock. Paid batches and the order book survive unchanged.
    private void reconcilePreparation(net.minecraft.server.level.ServerLevel sl){
        if(prepRecipe==null || IndustrialProfile.active(sl.getServer()).id().equals(prepProfile))return;
        if(!dispatchPaid())stationJob=null;
        clearIngredientPreparation();
        setChanged();
    }

    protected final boolean preparingWork(){return !waitingOnKiln;}
    protected final void showPreparation(String description){
        if(waitingOnKiln)waitingFor(description);
        setActiveBlockState(!waitingOnKiln);
        waitingOnKiln=false;
    }
    public long subCrafts(){return subCrafts;}
    public ItemStack preparing(){return prepRecipe==null?ItemStack.EMPTY:prepProduct.copy();}
    /** PROCESS, STRIP and LAVA producers this golem may run as a sub-step (already checked against its heat and tools). */
    protected boolean runsNative(WorkshopPlanner.Producer producer,GolemWorkstation ws){return false;}
    protected String nativeBlocker(WorkshopPlanner.Producer producer,GolemWorkstation ws){return "";}
    protected final String fabricationLesson(WorkshopPlanner.Producer p){
        return GolemFabrication.missingLesson((IntegrationPlan)p.holder().value(),executingKnowledge());
    }
    /** Filled buckets this golem would draw for a producer's fluids; null when it cannot hold them. */
    protected java.util.List<net.minecraft.world.item.crafting.Ingredient> fluidNeeds(WorkshopPlanner.Producer producer){return producer.fluids().isEmpty()?java.util.List.of():null;}
    /** Materials this golem may draw on: its workstation's drawer, unless it keeps a buffer of its own. */
    protected WorkshopPlanner.Stock stock(GolemWorkstation ws){
        var table=ws.drawer(level);return table==null?null:WorkshopPlanner.tableStock(table);
    }
    /** Pay a finished step. Golems with tools or a basin override this. */
    protected boolean commitStep(net.minecraft.server.level.ServerLevel level,GolemWorkstation ws,WorkshopPlanner.Stock stock,WorkshopPlanner.Producer producer,java.util.List<net.minecraft.world.item.crafting.Ingredient> demand){
        if(WorkshopRecipePolicy.consumesGoal(producer,stockTarget()))return false;
        if(producer.kind()==WorkshopPlanner.Kind.FABRICATE)
            return runsNative(producer,ws)&&WorkshopPlanner.improves(stock.view(),demand,producer.inputs(),producer.outputs())
                &&!fabricate(level,ws,(IntegrationPlan)producer.holder().value(),true).product().isEmpty();
        return WorkshopPlanner.commit(level,stock,producer,demand);
    }
    /** The crafting grid the workstation offers now: an Advanced Refinery's, while it turns; 0 anywhere else. */
    protected static int gridAt(GolemWorkstation ws){return ws instanceof AdvancedRefineryEntity r?r.workingGridSize():0;}
    /** Before asking the kiln to fire {@code input}, make sure it sits in the workstation drawer. */
    protected void stageForKiln(GolemWorkstation ws,net.minecraft.world.item.crafting.Ingredient input){}
    private void clearPrep(){prepDemand=java.util.List.of();prepRecipe=null;prepProduct=ItemStack.EMPTY;prepRemaining=prepTotal=0;prepBatch=1;plannedStep=null;preparationBlocker="";planRevision=Long.MIN_VALUE;planTick=Long.MIN_VALUE;}
    private static String name(ItemStack s){return s.isEmpty()?"parts":s.getHoverName().getString();}
    /**
     * Works one tick toward a missing part of {@code order} from the golem's stock. Returns a status line
     * while busy, or null when nothing in stock can help (the caller then reports its ordinary wait).
     */
    protected final String prepare(GolemWorkstation ws,java.util.List<net.minecraft.world.item.crafting.Ingredient> order,float rpm){return prepare(ws,order,rpm,true);}
    /** As above; {@code fetch} false leaves storage in reach alone (a golem that fetches for itself elsewhere). */
    protected final String prepare(GolemWorkstation ws,java.util.List<net.minecraft.world.item.crafting.Ingredient> order,float rpm,boolean fetch){
        return prepare(ws,order,rpm,fetch,stock(ws),null);
    }

    /** A requested one-step preparation still uses normal time, revalidation, debit and practice. */
    protected final String prepare(GolemWorkstation ws, java.util.List<net.minecraft.world.item.crafting.Ingredient> order,
            float rpm, boolean fetch, WorkshopPlanner.Stock stock, WorkshopPlanner.Step requested) {
        waitingOnKiln=false;
        if(!(level instanceof net.minecraft.server.level.ServerLevel sl)||rpm<=0||stock==null)return null;
        reconcilePreparation(sl);
        if(prepRecipe==null&&fetch)fetchFromReach(ws,order);
        if(prepRecipe!=null){
            var preparingProducer=WorkshopPlanner.producer(sl,prepRecipe);
            var skill=GolemSkills.forProducer(preparingProducer);practicing(skill);
            prepRemaining=Math.max(0,prepRemaining-workSpeed(rpm,skill));setChanged();
            if(prepRemaining>0)return "Preparing "+(prepBatch>1?prepBatch+" × ":"")+name(prepProduct)+" · "+Math.round(100*(1-prepRemaining/Math.max(1,prepTotal)))+"%";
            var made=prepProduct;var producer=WorkshopPlanner.producer(sl,prepRecipe);var demand=prepDemand.isEmpty()?order:prepDemand;
            boolean paid=producer!=null&&commitStep(sl,ws,stock,producer,demand);
            int runs=paid?1:0;
            // The rest of the batch: each run is paid on its own, and only while it still helps the repeated order.
            if(paid&&prepBatch>1){var many=WorkshopPlanner.repeated(demand);while(runs<prepBatch&&commitStep(sl,ws,stock,producer,many))runs++;}
            // Each successful commitStep both paid for and deposited the guaranteed intermediate.
            if(runs>0){
                var credit=ProductionMastery.paid(sl,productionIssuer(),producer);
                if(credit!=null)credit.delivered(sl,producer.outputs(),runs);
            }
            recipes.finish(prepRecipe,runs);
            if(runs>0){completedWork(GolemSkills.forProducer(producer),(long)runs*GolemSkills.workUnits(producer));craftDividend(sl,ws,producer);}
            if(paid)WorkshopActivityEvent.post(this,ws.workstationPos(),WorkshopActivityEvent.Kind.MATERIAL_READY,
                    made,producer.id(),"Prepared "+runs+" recipe runs");
            clearPrep();subCrafts+=runs;setChanged();
            return paid?"Prepared "+(runs>1?runs+" × ":"")+name(made):null;
        }
        long rev=ws.supplyRevision()+stockRevision(),now=level.getGameTime();
        // Plan only when stock changed, or every two seconds; the plan itself is bounded.
        if(requested==null && (rev!=planRevision||now-planTick>=40)){
            var result=WorkshopPlanner.planWithBlocker(sl,stock,order,new WorkshopPlanner.Abilities(){
                public ItemStack goal(){return stockTarget();}
                public boolean runs(WorkshopPlanner.Producer p){return runsNative(p,ws);}
                public String blocker(WorkshopPlanner.Producer p){return nativeBlocker(p,ws);}
                public String fabricationBlocker(WorkshopPlanner.Producer p){
                    var plan=(IntegrationPlan)p.holder().value();
                    return GolemFabrication.run(sl,plan,executingKnowledge(),fabricationStores(ws),true,true).blocker();
                }
                public boolean fires(){return ws instanceof AdvancedRefineryEntity;}
                public int grid(){return gridAt(ws);}
                public java.util.List<net.minecraft.world.item.crafting.Ingredient> fluidNeeds(WorkshopPlanner.Producer p){return AbstractMechanicalGolemEntity.this.fluidNeeds(p);}
            });
            plannedStep=result.step();preparationBlocker=result.blocker();
            planRevision=rev;planTick=now;
        }
        var step=requested==null?plannedStep:requested;
        var table=ws.drawer(level);
        if(table!=null && stationJob()==null){
            if(step==null)table.coordinator().requestSupply(this,stockTarget(),order,executingKnowledge());
            else table.coordinator().cancelSupply(workerId());
        }
        if(step==null)return null;
        if(step.kind()==WorkshopPlanner.Kind.SMELT){
            waitingOnKiln=true;
            stageForKiln(ws,step.inputs().getFirst());
            // The kiln fires only what improves the whole demand, so send all of it. Sending less would let it fire
            // raw stock the order still needs unfired (a raw clay position beside a brick one).
            ws.requestIngredientSmelting(workerId(),step.demand());
            String target = name(step.product());
            if (ws instanceof AdvancedRefineryEntity refinery) {
                if (!beltMounted()&&refinery.redstonePaused()) return "Release the refinery's redstone pause to fire "+target;
                if (refinery.isOverStressed()) return "Relieve the refinery's overstressed drive to fire "+target;
                if (refinery.operatingRpm()==0) return "Connect a working shaft to the refinery to fire "+target;
                if (refinery.water.getFluidAmount()<1000) return "Fill the refinery to 1,000 mB of water to fire "+target;
                if (refinery.lava.getFluidAmount()<1000) return "Fill the refinery to 1,000 mB of lava to fire "+target;
            }
            return "Waiting for the refinery kiln to deliver "+target;
        }
        prepRecipe=step.recipe();prepDemand=step.demand();prepProduct=step.product().copy();
        prepProfile=IndustrialProfile.active(sl.getServer()).id();
        practicing(GolemSkills.forProducer(step.producer()));
        var ins=new java.util.ArrayList<>(step.inputs());ins.addAll(step.extra());
        prepBatch=step.extra().isEmpty()&&(stationJob==null||!stationJob.once())&&productionSettings().policy()==ProductionPolicy.CONTINUOUS
            ? WorkshopPlanner.batch(stock.view(),ins,step.producer().outputs(),step.demand(),CopperlineConfig.batchMax()):1;
        prepTotal=prepRemaining=CopperlineConfig.batchWork(Math.max(1,step.producer().work()),prepBatch);plannedStep=null;setChanged();
        WorkshopActivityEvent.post(this,ws.workstationPos(),WorkshopActivityEvent.Kind.PREPARING,
                prepProduct,prepRecipe,"Preparing "+name(prepProduct));
        return "Preparing "+(prepBatch>1?prepBatch+" × ":"")+name(prepProduct);
    }
    // ---- Intake: a golem is a port into its workstation's drawer ----
    /**
     * Items pushed into a golem (a belt ending at it, a funnel, chute or hopper) go straight into the drawer of the
     * workstation in front of it. With golems on every side of a refinery, this is how belts still feed it. Nothing
     * can be pulled out this way.
     */
    public final net.neoforged.neoforge.items.IItemHandler workstationIntake(){
        return new net.neoforged.neoforge.items.IItemHandler(){
            private ProjectTableEntity table(){
                if(level==null||isRemoved())return null;
                var at=locateCandidateWorkstationPos();return at==null?null:ProjectTableEntity.at(level,at);
            }
            public int getSlots(){return 1;}
            public ItemStack getStackInSlot(int slot){return ItemStack.EMPTY;}
            public ItemStack insertItem(int slot,ItemStack stack,boolean simulate){
                var t=table();if(t==null||stack.isEmpty())return stack;
                return t.depositDrawer(-1,stack,simulate);
            }
            public ItemStack extractItem(int slot,int amount,boolean simulate){return ItemStack.EMPTY;}
            public int getSlotLimit(int slot){return 64;}
            public boolean isItemValid(int slot,ItemStack stack){return table()!=null;}
        };
    }
    // ---- Reach: tagged storage and fluid sources around the golem (see GolemReach) ----
    private long fetchTick=-1000; // never Long.MIN_VALUE: now minus it overflows
    private long fetched;
    /** Items this golem has fetched from storage in reach. */
    public long fetched(){return fetched;}
    /** The storage and fluid sources around this golem, looked up fresh (a cached handler could outlive its block). */
    protected final GolemReach reach(GolemWorkstation ws){
        if(beltMounted())return GolemReach.NONE;
        return GolemReach.around(level,worldPosition,ws==null?null:ws.workstationPos());
    }
    private long repairScanAt=Long.MIN_VALUE;
    private final java.util.Map<net.minecraft.world.item.Item,Boolean> repairStock=new java.util.HashMap<>();
    /** Eligibility checks may inspect many tools in one planner pass. A real extraction still pays for every repair. */
    protected final boolean canReachRepairMetal(GolemWorkstation ws,net.minecraft.world.item.Item metal){
        long window=level.getGameTime()/20;
        if(window!=repairScanAt){repairScanAt=window;repairStock.clear();}
        return repairStock.computeIfAbsent(metal,item->reach(ws).canTakeOne(s->s.is(item)));
    }
    /** Deliver {@code outputs} to the workstation drawer, or, when it is full, all of them to storage in reach. */
    protected final boolean deliver(GolemWorkstation ws,java.util.List<ItemStack> outputs){
        return ws.tryDepositOutputsAtomically(outputs)||!drawerDelivery&&reach(ws).putAll(outputs);
    }
    /**
     * Bring what {@code wanted} still lacks into the workstation drawer from storage in reach: the ingredients
     * themselves, then (a few levels down) what the drawer would need to make them. Filled water and lava buckets
     * are filled from a Spring or tank in reach using an empty bucket in stock. At most one trip a second.
     */
    protected final int fetchFromReach(GolemWorkstation ws,java.util.List<net.minecraft.world.item.crafting.Ingredient> wanted){
        if(!(level instanceof net.minecraft.server.level.ServerLevel sl)||ws==null||wanted.isEmpty())return 0;
        long now=level.getGameTime();if(now-fetchTick<20)return 0;fetchTick=now;
        var reach=reach(ws);if(!reach.hasStorage()&&!reach.hasFluids())return 0;
        var table=ws.drawer(level);
        var stock=stock(ws);var view=stock==null?null:stock.view();
        // Shortfall per ingredient; recipes reuse one Ingredient object for a repeated key.
        var need=new java.util.IdentityHashMap<net.minecraft.world.item.crafting.Ingredient,Integer>();
        for(var in:wanted)if(!in.isEmpty())need.merge(in,1,Integer::sum);
        var seen=new java.util.HashSet<net.minecraft.world.item.Item>();
        var queue=new java.util.ArrayDeque<Object[]>();
        for(var e:need.entrySet())queue.add(new Object[]{e.getKey(),e.getValue(),0});
        int moved=0,looked=0;
        while(!queue.isEmpty()&&looked++<24){
            var job=queue.poll();var in=(net.minecraft.world.item.crafting.Ingredient)job[0];int n=(int)job[1],depth=(int)job[2];
            int have=view==null?ws.countAvailableIngredient(in):view.countAvailableIngredient(in);
            int shortfall=n-have;if(shortfall<=0)continue;
            if(table!=null&&fillBucket(reach,table,in)){moved++;continue;}
            var take=reach.takeWithSource(in::test,Math.min(shortfall,64),
                    (pos,s) -> !(this instanceof ArtisanGolemEntity) || !WorkshopSupplier.protectedInput(sl,pos));
            var got=take.stacks();
            if(!got.isEmpty()){
                if(ws.tryDepositOutputsAtomically(got)){
                    if(this instanceof ArtisanGolemEntity artisan)artisan.recordPickup(take.last());
                    for(var g:got)moved+=g.getCount();
                    continue;
                }
                reach.putAll(got);return moved; // the drawer is full: put it back and stop
            }
            if(depth>=3)continue;
            // Nothing to fetch for it directly: fetch for what makes it.
            for(var option:in.getItems()){
                if(!seen.add(option.getItem()))continue;
                var producers=WorkshopPlanner.producersFor(sl,option.getItem());
                for(int i=0;i<Math.min(4,producers.size());i++){
                    var p=producers.get(i);int out=1;
                    for(var o:p.outputs())if(ItemStack.isSameItem(o,option))out=Math.max(1,o.getCount());
                    int crafts=(shortfall+out-1)/out;
                    var sub=new java.util.IdentityHashMap<net.minecraft.world.item.crafting.Ingredient,Integer>();
                    for(var x:p.inputs())if(!x.isEmpty())sub.merge(x,crafts,Integer::sum);
                    for(var e:sub.entrySet())queue.add(new Object[]{e.getKey(),e.getValue(),depth+1});
                }
                break;
            }
        }
        if(moved>0){fetched+=moved;setChanged();}
        return moved;
    }
    /** Fill an empty bucket in stock with water or lava from a source in reach, when {@code in} wants that bucket. */
    private static boolean fillBucket(GolemReach reach,ProjectTableEntity table,net.minecraft.world.item.crafting.Ingredient in){
        if(!reach.hasFluids())return false;
        for(var fluid:new net.minecraft.world.level.material.Fluid[]{net.minecraft.world.level.material.Fluids.WATER,net.minecraft.world.level.material.Fluids.LAVA}){
            var full=new ItemStack(fluid.getBucket());
            if(!in.test(full)||reach.available(f->f.getFluid().isSame(fluid),1000)<1000)continue;
            var empty=java.util.List.of(net.minecraft.world.item.crafting.Ingredient.of(net.minecraft.world.item.Items.BUCKET));
            if(!table.transformSupply(empty,java.util.List.of(full),true))continue;
            if(reach.drain(fluid,1000).getAmount()<1000)continue;
            return table.transformSupply(empty,java.util.List.of(full),false);
        }
        return false;
    }

    /** Extra revision counter for stock the workstation does not see (an Artisan's buffer). */
    protected long stockRevision(){return 0;}
    protected final void clearIngredientPreparation(){
        mobility.request(java.util.List.of());
        if(docks!=null){
            docks.host.table().coordinator().cancelSupply(workerId());
            docks.host.refinery().requestIngredientSmelting(workerId(),java.util.List.of());
        }
        if(level!=null && !level.isClientSide && leasedWorkstationPos!=null && level.isLoaded(leasedWorkstationPos)){
            var table=ProjectTableEntity.at(level,leasedWorkstationPos);
            if(table!=null)table.coordinator().cancelSupply(workerId());
        }
        stockRecheck=0;
        waitingFor("");
        shortageRevision = Long.MIN_VALUE;
        clearPrep();
        if(level!=null&&leasedWorkstationPos!=null&&level.isLoaded(leasedWorkstationPos)&&level.getBlockEntity(leasedWorkstationPos) instanceof GolemWorkstation ws)ws.requestIngredientSmelting(workerId(),java.util.List.of());
    }
    public final void onFacingChanged() {
        releaseCurrentWorkstation();
    }

    public final void releaseCurrentWorkstation() {
        if (level == null || level.isClientSide) return;
        if (leasedWorkstationPos != null) {
            releaseLeasedPosition(leasedWorkstationPos);
            leasedWorkstationPos = null;
        }
        BlockPos front = locateCandidateWorkstationPos();
        if (front != null) {
            releaseLeasedPosition(front);
        }
        lastLeaseState = GolemWorkstation.LeaseResult.INVALID;
        workstationDy = NO_TABLE_DY;
    }

    private void releaseLeasedPosition(BlockPos pos) {
        if (level != null && pos != null && level.isLoaded(pos)
                && level.getBlockEntity(pos) instanceof GolemWorkstation ws) {
            ws.releaseWorkerLease(workerId());
        }
    }

    protected final void setActiveBlockState(boolean active) {
        if (level == null || level.isClientSide || isRemoved()) return;
        if (active && waitStarted >= 0) waitingFor("");
        if(beltMounted())return; // no block to light up
        BlockState s = getBlockState();
        if (s.hasProperty(AbstractMechanicalGolemBlock.ACTIVE)
                && s.getValue(AbstractMechanicalGolemBlock.ACTIVE) != active) {
            level.setBlock(worldPosition, s.setValue(AbstractMechanicalGolemBlock.ACTIVE, active), 3);
        }
    }

    protected final boolean hasAnyUpgrade() {
        for (ItemStack s : upgrades) if (!s.isEmpty()) return true;
        return false;
    }

    protected abstract boolean hasPackedCargo();

    protected abstract void writeCargo(CompoundTag tag, HolderLookup.Provider registries);

    protected abstract void readCargo(CompoundTag tag, HolderLookup.Provider registries);

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        if(!beltMounted())super.write(tag, registries, clientPacket);
        else if(clientPacket){tag.putInt("BeltRPM",Math.round(workRpm()));tag.putBoolean("BeltJob",stationJob!=null);}
        if (customName != null) tag.putString("CustomName", Component.Serializer.toJson(customName, registries));
        if (paintColor != null) tag.putString("GolemPaint", paintColor.getSerializedName());
        if (!clientPacket) {
            tag.putUUID("WorkerId", workerId());
            if (leasedWorkstationPos != null) {
                tag.putLong("LeasedWorkstation", leasedWorkstationPos.asLong());
            }
        }
        tag.putString("LeaseState", lastLeaseState.name());
        if (waitStarted >= 0) {
            tag.putLong("WaitStarted", waitStarted);
            tag.putString("WaitReason", waitReason);
        }
        writePreparation(tag, registries, !clientPacket);
        writeSkills(tag);
        tag.putInt("WorkstationDy", workstationDy);
        if (hasAnyUpgrade()) {
            CompoundTag up = new CompoundTag();
            ContainerHelper.saveAllItems(up, upgrades, registries);
            tag.put("GolemUpgrades", up);
        }
        writeCargo(tag, registries);
        mobility.write(tag,registries,clientPacket);
    }

    /** Every requirement one preparation is checked against when it pays; nested steps carry their parent's demand. */
    private static final com.mojang.serialization.Codec<java.util.List<net.minecraft.world.item.crafting.Ingredient>> DEMAND_CODEC =
            net.minecraft.world.item.crafting.Ingredient.CODEC_NONEMPTY.listOf();
    /** {@code durable}: a save or a packed item, which must resume the preparation. Client packets omit the demand. */
    private void writePreparation(CompoundTag tag, HolderLookup.Provider registries, boolean durable) {
        // An unpaid station job is kept with its preparation so the step pays against the same order after loading.
        if(stationJob!=null && (dispatchPaid() || prepRecipe!=null))tag.put("StationJob",stationJob.save(registries));
        if(personalProduction!=null||!productionTarget().isEmpty())personalProduction().write(tag);
        if(personalProduction().policy()==ProductionPolicy.CRAFT_COUNT){
            tag.putLong("CraftRemaining",remainingCrafts);
            if(countedBatch)tag.putBoolean("CountedBatch",true);
        }
        if(drawerDelivery&&dispatchPaid())tag.putBoolean("DrawerDelivery",true);
        if (prepRecipe != null) {
            tag.putString("PrepRecipe", prepRecipe.toString());
            if(durable)tag.putString("PrepProfile",prepProfile);
            tag.putFloat("PrepRemaining", prepRemaining);
            tag.putFloat("PrepTotal", prepTotal);
            if (prepBatch > 1) tag.putInt("PrepBatch", prepBatch);
            if (!prepProduct.isEmpty()) tag.put("PrepProduct", prepProduct.save(registries));
            if (durable && !prepDemand.isEmpty())
                DEMAND_CODEC.encodeStart(registries.createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE), prepDemand)
                        .resultOrPartial(error -> LOGGER.warn("Golem {} could not save its preparation demand: {}", worldPosition, error))
                        .ifPresent(demand -> tag.put("PrepDemand", demand));
        }
        if (subCrafts > 0) tag.putLong("SubCrafts", subCrafts);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        if(!beltMounted())super.read(tag, registries, clientPacket);
        else if(clientPacket){displayedRpm=tag.getInt("BeltRPM");displayedJob=tag.getBoolean("BeltJob");}
        waitStarted = tag.contains("WaitStarted") ? tag.getLong("WaitStarted") : -1;
        waitReason = tag.getString("WaitReason");
        customName = tag.contains("CustomName", 8) ? parseCustomNameSafe(tag.getString("CustomName"), registries) : null;
        paintColor = DyeColor.byName(tag.getString("GolemPaint"), null);
        if (!clientPacket) {
            if (tag.hasUUID("WorkerId")) workerId = tag.getUUID("WorkerId");
            leasedWorkstationPos = tag.contains("LeasedWorkstation")
                    ? BlockPos.of(tag.getLong("LeasedWorkstation"))
                    : null;
        }
        if (tag.contains("LeaseState")) {
            try {
                lastLeaseState = GolemWorkstation.LeaseResult.valueOf(tag.getString("LeaseState"));
            } catch (IllegalArgumentException ignored) {
                lastLeaseState = GolemWorkstation.LeaseResult.INVALID;
            }
        }
        workstationDy = tag.contains("WorkstationDy") ? tag.getInt("WorkstationDy") : NO_TABLE_DY;
        readPreparation(tag, registries);
        readSkills(tag);
        upgrades.clear();
        if (tag.contains("GolemUpgrades", 10)) {
            ContainerHelper.loadAllItems(tag.getCompound("GolemUpgrades"), upgrades, registries);
        }
        readCargo(tag, registries);
        mobility.read(tag,registries);
    }

    private void readPreparation(CompoundTag tag, HolderLookup.Provider registries) {
        stationJob=WorkshopCoordinator.Job.read(tag.getCompound("StationJob"),registries);
        personalProduction=tag.contains("StockQuantity")?ProductionSettings.read(tag):null;
        // Unconfigured targets from older saves were continuous. Fresh workers have no target yet.
        if(personalProduction==null && (tag.contains("ArtisanTarget")||tag.contains("ProcessTarget")||tag.contains("TargetProduct")))
            personalProduction=ProductionSettings.CONTINUOUS;
        remainingCrafts=tag.contains("CraftRemaining")?Math.max(0,tag.getLong("CraftRemaining")):personalProduction().quantity();
        countedBatch=tag.getBoolean("CountedBatch");
        drawerDelivery=tag.getBoolean("DrawerDelivery");
        prepRecipe = net.minecraft.resources.ResourceLocation.tryParse(tag.getString("PrepRecipe"));
        if (tag.getString("PrepRecipe").isEmpty()) prepRecipe = null;
        if(prepRecipe!=null)prepProfile=tag.contains("PrepProfile")?tag.getString("PrepProfile"):IndustrialProfile.NORMAL.id();
        prepRemaining = Math.max(0, tag.getFloat("PrepRemaining"));
        prepTotal = Math.max(0, tag.getFloat("PrepTotal"));
        prepBatch = Math.max(1, tag.getInt("PrepBatch"));
        prepProduct = ItemStack.parseOptional(registries, tag.getCompound("PrepProduct"));
        // Older saves have no demand: the step is then checked against the order itself, and replans if that fails.
        prepDemand = prepRecipe == null || !tag.contains("PrepDemand") ? java.util.List.of()
                : DEMAND_CODEC.parse(registries.createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE), tag.get("PrepDemand"))
                        .resultOrPartial(error -> LOGGER.warn("Golem {} could not restore its preparation demand: {}", worldPosition, error))
                        .map(java.util.List::copyOf).orElse(java.util.List.of());
        // A preparation made for a station job that cannot be restored (a transient supply request) has no owner now.
        if (prepRecipe != null && tag.contains("StationJob") && stationJob == null) {
            prepRecipe = null; prepProduct = ItemStack.EMPTY; prepDemand = java.util.List.of(); prepRemaining = prepTotal = 0; prepBatch = 1;
        }
        subCrafts = tag.getLong("SubCrafts");
    }

    @Override
    protected void collectImplicitComponents(net.minecraft.core.component.DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (customName != null) builder.set(DataComponents.CUSTOM_NAME, customName);
        if (paintColor != null) builder.set(DataComponents.BASE_COLOR, paintColor);
        if ((!beltMounted() && !hasPackedCargo() && personalProduction==null && !hasAnyUpgrade() && skills.isEmpty() && recipes.empty() && prepRecipe == null && subCrafts == 0 && mobility.empty()) || level == null) return;
        CompoundTag packed = new CompoundTag();
        packed.putUUID("WorkerId",workerId());
        if (hasAnyUpgrade()) {
            CompoundTag up = new CompoundTag();
            ContainerHelper.saveAllItems(up, upgrades, level.registryAccess());
            packed.put("GolemUpgrades", up);
        }
        writeCargo(packed, level.registryAccess());
        writePreparation(packed, level.registryAccess(), true);
        writeSkills(packed);
        mobility.write(packed,level.registryAccess());
        if (!packed.isEmpty()) {
            builder.set(FanModuleContent.CARGO.get(), CustomData.of(packed));
        }
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove("CustomName");
        tag.remove("GolemPaint");
    }

    @Override
    protected void applyImplicitComponents(BlockEntity.DataComponentInput input) {
        super.applyImplicitComponents(input);
        customName = input.get(DataComponents.CUSTOM_NAME);
        paintColor = input.get(DataComponents.BASE_COLOR);
        var packed = input.getOrDefault(FanModuleContent.CARGO.get(), CustomData.EMPTY);
        if (!packed.isEmpty() && level != null) {
            CompoundTag tag = packed.copyTag();
            // Physical relocation revokes the walking trip while retaining this worker's learned identity.
            this.workerId = tag.hasUUID("WorkerId")?tag.getUUID("WorkerId"):UUID.randomUUID();
            this.leasedWorkstationPos = null;
            upgrades.clear();
            if (tag.contains("GolemUpgrades", 10)) {
                ContainerHelper.loadAllItems(tag.getCompound("GolemUpgrades"), upgrades, level.registryAccess());
            }
            readCargo(tag, level.registryAccess());
            readPreparation(tag, level.registryAccess());
            readSkills(tag);
            mobility.read(tag,level.registryAccess());
            mobility.relocated();
            setChanged();
        }
    }

    private void writeSkills(CompoundTag tag) {
        recipes.write(tag);
        if(paidRecipe!=null)tag.putString("PaidRecipe",paidRecipe.toString());
        if(orderKnowledge!=0)tag.putInt("OrderFabricationKnowledge",orderKnowledge);
        if(orderIssuer!=null)tag.putUUID("OrderIssuer",orderIssuer);
        if(paidCredit!=null)tag.put("PaidProduction",paidCredit.save());
        if (!skills.isEmpty()) tag.put("GolemSkills", skills.save());
        if (practicedSkill != null) tag.putString("PracticedSkill", practicedSkill.id());
    }
    private void readSkills(CompoundTag tag) {
        recipes.read(tag);
        paidRecipe=ResourceLocation.tryParse(tag.getString("PaidRecipe"));
        orderKnowledge=tag.getInt("OrderFabricationKnowledge");
        orderIssuer=tag.hasUUID("OrderIssuer")?tag.getUUID("OrderIssuer"):null;
        paidCredit=ProductionMastery.Credit.read(tag.getCompound("PaidProduction"));
        skills.load(tag.getCompound("GolemSkills"));
        practicedSkill = GolemSkills.Discipline.read(tag.getString("PracticedSkill"), null);
    }
}
