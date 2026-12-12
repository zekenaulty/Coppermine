package dev.mycraft.copperline;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import java.util.UUID;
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
    protected static final int NO_TABLE_DY = -99;

    private UUID workerId = UUID.randomUUID();
    @Nullable private Component customName;
    @Nullable private DyeColor paintColor;
    private BlockPos leasedWorkstationPos;
    protected GolemWorkstation.LeaseResult lastLeaseState = GolemWorkstation.LeaseResult.INVALID;
    protected int workstationDy = NO_TABLE_DY;
    protected final NonNullList<ItemStack> upgrades = NonNullList.withSize(UPGRADE_SLOTS, ItemStack.EMPTY);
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
        double turns = (level.getGameTime() + (double) partialTicks) * Math.abs(getSpeed()) / 2048.0;
        return (float) (turns - Math.floor(turns));
    }
    public float leanAmount(float dt){return getBlockState().getValue(AbstractMechanicalGolemBlock.ACTIVE)?1:0;}
    public SequencedAssemblyHelper.StepKind currentStepKind(){return SequencedAssemblyHelper.StepKind.DEPLOYING;}
    public ItemStack activeWorkpiece(){return ItemStack.EMPTY;}
    public ItemStack committedStepItem(){return ItemStack.EMPTY;}
    public int completedSteps(){return 0;}
    public abstract String workerRole();

    public abstract Component quickStatus();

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
        lines.add(Component.literal("Successful work only; no player skill XP."));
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
        return rpm * (1 + skillSpeedBonus(skill));
    }
    /** A tool visibly doing the current job; no invented equipment for workers without tool slots. */
    public ItemStack activeTool() { return ItemStack.EMPTY; }

    @Override
    public boolean addToGoggleTooltip(java.util.List<Component> tooltip, boolean isPlayerSneaking) {
        super.addToGoggleTooltip(tooltip, isPlayerSneaking);
        if (customName != null) tooltip.add(Component.literal("    ").append(customName));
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

    public final boolean hasLinkedWorkstation() {
        return lastLeaseState == GolemWorkstation.LeaseResult.ACQUIRED && workstationDy != NO_TABLE_DY;
    }

    public final boolean isPausedByRedstone() {
        return level != null && level.hasNeighborSignal(worldPosition);
    }

    /**
     * Locates a {@link GolemWorkstation} directly in front of the golem at {@code dy in {0, -1, +1}},
     * checking that the tabletop workspace isn't obstructed when reaching down from a 1-block pedestal.
     */
    public final BlockPos locateCandidateWorkstationPos() {
        if (level == null) return null;
        BlockPos front = worldPosition.relative(facing());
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
        return null;
    }

    protected final GolemWorkstation resolveWorkstation() {
        if (level == null || level.isClientSide) return null;
        BlockPos candidate = locateCandidateWorkstationPos();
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
    private java.util.List<net.minecraft.world.item.crafting.Ingredient> prepDemand=java.util.List.of();
    private ItemStack prepProduct=ItemStack.EMPTY;
    private float prepRemaining,prepTotal;
    /** Runs of the step being prepared, decided when it starts (see {@link WorkshopPlanner#batch}). */
    private int prepBatch=1;
    private WorkshopPlanner.Step plannedStep;
    private long planRevision=Long.MIN_VALUE,planTick=Long.MIN_VALUE;
    private long subCrafts;
    public long subCrafts(){return subCrafts;}
    public ItemStack preparing(){return prepRecipe==null?ItemStack.EMPTY:prepProduct.copy();}
    /** PROCESS, STRIP and LAVA producers this golem may run as a sub-step (already checked against its heat and tools). */
    protected boolean runsNative(WorkshopPlanner.Producer producer,GolemWorkstation ws){return false;}
    /** Filled buckets this golem would draw for a producer's fluids; null when it cannot hold them. */
    protected java.util.List<net.minecraft.world.item.crafting.Ingredient> fluidNeeds(WorkshopPlanner.Producer producer){return producer.fluids().isEmpty()?java.util.List.of():null;}
    /** Materials this golem may draw on: its workstation's drawer, unless it keeps a buffer of its own. */
    protected WorkshopPlanner.Stock stock(GolemWorkstation ws){
        var table=ProjectTableEntity.at(level,ws.workstationPos());return table==null?null:WorkshopPlanner.tableStock(table);
    }
    /** Pay a finished step. Golems with tools or a basin override this. */
    protected boolean commitStep(net.minecraft.server.level.ServerLevel level,GolemWorkstation ws,WorkshopPlanner.Stock stock,WorkshopPlanner.Producer producer,java.util.List<net.minecraft.world.item.crafting.Ingredient> demand){
        return WorkshopPlanner.commit(level,stock,producer,demand);
    }
    /** The crafting grid the workstation offers now: an Advanced Refinery's, while it turns; 0 anywhere else. */
    protected static int gridAt(GolemWorkstation ws){return ws instanceof AdvancedRefineryEntity r?r.workingGridSize():0;}
    /** Before asking the kiln to fire {@code input}, make sure it sits in the workstation drawer. */
    protected void stageForKiln(GolemWorkstation ws,net.minecraft.world.item.crafting.Ingredient input){}
    private void clearPrep(){prepDemand=java.util.List.of();prepRecipe=null;prepProduct=ItemStack.EMPTY;prepRemaining=prepTotal=0;prepBatch=1;plannedStep=null;planTick=Long.MIN_VALUE;}
    private static String name(ItemStack s){return s.isEmpty()?"parts":s.getHoverName().getString();}
    /**
     * Works one tick toward a missing part of {@code order} from the golem's stock. Returns a status line
     * while busy, or null when nothing in stock can help (the caller then reports its ordinary wait).
     */
    protected final String prepare(GolemWorkstation ws,java.util.List<net.minecraft.world.item.crafting.Ingredient> order,float rpm){return prepare(ws,order,rpm,true);}
    /** As above; {@code fetch} false leaves storage in reach alone (a golem that fetches for itself elsewhere). */
    protected final String prepare(GolemWorkstation ws,java.util.List<net.minecraft.world.item.crafting.Ingredient> order,float rpm,boolean fetch){
        if(!(level instanceof net.minecraft.server.level.ServerLevel sl)||rpm<=0)return null;
        var stock=stock(ws);if(stock==null)return null;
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
            if(runs>0)completedWork(GolemSkills.forProducer(producer),(long)runs*GolemSkills.workUnits(producer));
            clearPrep();subCrafts+=runs;setChanged();
            return paid?"Prepared "+(runs>1?runs+" × ":"")+name(made):null;
        }
        long rev=ws.supplyRevision()+stockRevision(),now=level.getGameTime();
        // Plan only when stock changed, or every two seconds; the plan itself is bounded.
        if(rev!=planRevision||now-planTick>=40){
            plannedStep=WorkshopPlanner.plan(sl,stock,order,new WorkshopPlanner.Abilities(){
                public boolean runs(WorkshopPlanner.Producer p){return runsNative(p,ws);}
                public boolean fires(){return ws instanceof AdvancedRefineryEntity;}
                public int grid(){return gridAt(ws);}
                public java.util.List<net.minecraft.world.item.crafting.Ingredient> fluidNeeds(WorkshopPlanner.Producer p){return AbstractMechanicalGolemEntity.this.fluidNeeds(p);}
            });
            planRevision=rev;planTick=now;
        }
        var step=plannedStep;if(step==null)return null;
        if(step.kind()==WorkshopPlanner.Kind.SMELT){
            stageForKiln(ws,step.inputs().getFirst());
            // The kiln fires only what improves the whole demand, so send all of it (it is capped at 16 positions).
            var demand=step.demand().size()<=16?step.demand():java.util.List.of(step.need());
            ws.requestIngredientSmelting(workerId(),demand);
            return "Waiting · kiln firing "+name(step.product());
        }
        prepRecipe=step.recipe();prepDemand=step.demand();prepProduct=step.product().copy();
        practicing(GolemSkills.forProducer(step.producer()));
        var ins=new java.util.ArrayList<>(step.inputs());ins.addAll(step.extra());
        prepBatch=step.extra().isEmpty()?WorkshopPlanner.batch(stock.view(),ins,step.producer().outputs(),step.demand(),CopperlineConfig.batchMax()):1;
        prepTotal=prepRemaining=CopperlineConfig.batchWork(Math.max(1,step.producer().work()),prepBatch);plannedStep=null;setChanged();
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
        return GolemReach.around(level,worldPosition,ws==null?null:ws.workstationPos());
    }
    /** Deliver {@code outputs} to the workstation drawer, or, when it is full, all of them to storage in reach. */
    protected final boolean deliver(GolemWorkstation ws,java.util.List<ItemStack> outputs){
        return ws.tryDepositOutputsAtomically(outputs)||reach(ws).putAll(outputs);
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
        var table=ProjectTableEntity.at(level,ws.workstationPos());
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
            var got=reach.take(in::test,Math.min(shortfall,64));
            if(!got.isEmpty()){
                if(ws.tryDepositOutputsAtomically(got)){for(var g:got){moved+=g.getCount();}continue;}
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
        super.write(tag, registries, clientPacket);
        if (customName != null) tag.putString("CustomName", Component.Serializer.toJson(customName, registries));
        if (paintColor != null) tag.putString("GolemPaint", paintColor.getSerializedName());
        if (!clientPacket) {
            tag.putUUID("WorkerId", workerId());
            if (leasedWorkstationPos != null) {
                tag.putLong("LeasedWorkstation", leasedWorkstationPos.asLong());
            }
        }
        tag.putString("LeaseState", lastLeaseState.name());
        if (prepRecipe != null) {
            tag.putString("PrepRecipe", prepRecipe.toString());
            tag.putFloat("PrepRemaining", prepRemaining);
            tag.putFloat("PrepTotal", prepTotal);
            if (prepBatch > 1) tag.putInt("PrepBatch", prepBatch);
            if (!prepProduct.isEmpty()) tag.put("PrepProduct", prepProduct.save(registries));
        }
        if (subCrafts > 0) tag.putLong("SubCrafts", subCrafts);
        writeSkills(tag);
        tag.putInt("WorkstationDy", workstationDy);
        if (hasAnyUpgrade()) {
            CompoundTag up = new CompoundTag();
            ContainerHelper.saveAllItems(up, upgrades, registries);
            tag.put("GolemUpgrades", up);
        }
        writeCargo(tag, registries);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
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
        prepRecipe = net.minecraft.resources.ResourceLocation.tryParse(tag.getString("PrepRecipe"));
        if (tag.getString("PrepRecipe").isEmpty()) prepRecipe = null;
        prepRemaining = Math.max(0, tag.getFloat("PrepRemaining"));
        prepTotal = Math.max(0, tag.getFloat("PrepTotal"));
        prepBatch = Math.max(1, tag.getInt("PrepBatch"));
        prepProduct = ItemStack.parseOptional(registries, tag.getCompound("PrepProduct"));
        subCrafts = tag.getLong("SubCrafts");
        readSkills(tag);
        upgrades.clear();
        if (tag.contains("GolemUpgrades", 10)) {
            ContainerHelper.loadAllItems(tag.getCompound("GolemUpgrades"), upgrades, registries);
        }
        readCargo(tag, registries);
    }

    @Override
    protected void collectImplicitComponents(net.minecraft.core.component.DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (customName != null) builder.set(DataComponents.CUSTOM_NAME, customName);
        if (paintColor != null) builder.set(DataComponents.BASE_COLOR, paintColor);
        if ((!hasPackedCargo() && !hasAnyUpgrade() && skills.isEmpty()) || level == null) return;
        CompoundTag packed = new CompoundTag();
        if (hasAnyUpgrade()) {
            CompoundTag up = new CompoundTag();
            ContainerHelper.saveAllItems(up, upgrades, level.registryAccess());
            packed.put("GolemUpgrades", up);
        }
        writeCargo(packed, level.registryAccess());
        writeSkills(packed);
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
            // Always start relocated golems with a fresh worker UUID so old leases never collide.
            this.workerId = UUID.randomUUID();
            this.leasedWorkstationPos = null;
            upgrades.clear();
            if (tag.contains("GolemUpgrades", 10)) {
                ContainerHelper.loadAllItems(tag.getCompound("GolemUpgrades"), upgrades, level.registryAccess());
            }
            readCargo(tag, level.registryAccess());
            readSkills(tag);
            setChanged();
        }
    }

    private void writeSkills(CompoundTag tag) {
        if (!skills.isEmpty()) tag.put("GolemSkills", skills.save());
        if (practicedSkill != null) tag.putString("PracticedSkill", practicedSkill.id());
    }
    private void readSkills(CompoundTag tag) {
        skills.load(tag.getCompound("GolemSkills"));
        practicedSkill = GolemSkills.Discipline.read(tag.getString("PracticedSkill"), null);
    }
}
