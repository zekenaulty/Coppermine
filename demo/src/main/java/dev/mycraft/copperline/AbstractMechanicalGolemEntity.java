package dev.mycraft.copperline;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.ContainerHelper;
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
public abstract class AbstractMechanicalGolemEntity extends KineticBlockEntity implements IHaveGoggleInformation {
    public static final int UPGRADE_SLOTS = 4;
    protected static final int NO_TABLE_DY = -99;

    private UUID workerId = UUID.randomUUID();
    private BlockPos leasedWorkstationPos;
    protected GolemWorkstation.LeaseResult lastLeaseState = GolemWorkstation.LeaseResult.INVALID;
    protected int workstationDy = NO_TABLE_DY;
    protected final NonNullList<ItemStack> upgrades = NonNullList.withSize(UPGRADE_SLOTS, ItemStack.EMPTY);

    protected AbstractMechanicalGolemEntity(BlockEntityType<?> typeIn, BlockPos pos, BlockState state) {
        super(typeIn, pos, state);
    }

    public final UUID workerId() {
        if (workerId == null) workerId = UUID.randomUUID();
        return workerId;
    }

    public float animPhase(float dt){return (level==null?0:level.getGameTime()+dt)*Math.abs(getSpeed())/2048f;}
    public float leanAmount(float dt){return getBlockState().getValue(AbstractMechanicalGolemBlock.ACTIVE)?1:0;}
    public SequencedAssemblyHelper.StepKind currentStepKind(){return SequencedAssemblyHelper.StepKind.DEPLOYING;}
    public ItemStack activeWorkpiece(){return ItemStack.EMPTY;}
    public ItemStack committedStepItem(){return ItemStack.EMPTY;}
    public int completedSteps(){return 0;}
    public abstract String workerRole();

    public abstract Component quickStatus();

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
    protected boolean commitStep(net.minecraft.server.level.ServerLevel level,WorkshopPlanner.Stock stock,WorkshopPlanner.Producer producer,java.util.List<net.minecraft.world.item.crafting.Ingredient> demand){
        return WorkshopPlanner.commit(level,stock,producer,demand);
    }
    /** Before asking the kiln to fire {@code input}, make sure it sits in the workstation drawer. */
    protected void stageForKiln(GolemWorkstation ws,net.minecraft.world.item.crafting.Ingredient input){}
    private void clearPrep(){prepDemand=java.util.List.of();prepRecipe=null;prepProduct=ItemStack.EMPTY;prepRemaining=prepTotal=0;plannedStep=null;planTick=Long.MIN_VALUE;}
    private static String name(ItemStack s){return s.isEmpty()?"parts":s.getHoverName().getString();}
    /**
     * Works one tick toward a missing part of {@code order} from the golem's stock. Returns a status line
     * while busy, or null when nothing in stock can help (the caller then reports its ordinary wait).
     */
    protected final String prepare(GolemWorkstation ws,java.util.List<net.minecraft.world.item.crafting.Ingredient> order,float rpm){
        if(!(level instanceof net.minecraft.server.level.ServerLevel sl)||rpm<=0)return null;
        var stock=stock(ws);if(stock==null)return null;
        if(prepRecipe!=null){
            prepRemaining=Math.max(0,prepRemaining-rpm);setChanged();
            if(prepRemaining>0)return "Preparing "+name(prepProduct)+" · "+Math.round(100*(1-prepRemaining/Math.max(1,prepTotal)))+"%";
            var made=prepProduct;var producer=WorkshopPlanner.producer(sl,prepRecipe);
            boolean paid=producer!=null&&commitStep(sl,stock,producer,prepDemand.isEmpty()?order:prepDemand);
            clearPrep();if(paid)subCrafts++;setChanged();
            return paid?"Prepared "+name(made):null;
        }
        long rev=ws.supplyRevision()+stockRevision(),now=level.getGameTime();
        // Plan only when stock changed, or every two seconds; the plan itself is bounded.
        if(rev!=planRevision||now-planTick>=40){
            plannedStep=WorkshopPlanner.plan(sl,stock,order,new WorkshopPlanner.Abilities(){
                public boolean runs(WorkshopPlanner.Producer p){return runsNative(p,ws);}
                public boolean fires(){return ws instanceof AdvancedRefineryEntity;}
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
        prepTotal=prepRemaining=Math.max(1,step.producer().work());plannedStep=null;setChanged();
        return "Preparing "+name(prepProduct);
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
            if (!prepProduct.isEmpty()) tag.put("PrepProduct", prepProduct.save(registries));
        }
        if (subCrafts > 0) tag.putLong("SubCrafts", subCrafts);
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
        prepProduct = ItemStack.parseOptional(registries, tag.getCompound("PrepProduct"));
        subCrafts = tag.getLong("SubCrafts");
        upgrades.clear();
        if (tag.contains("GolemUpgrades", 10)) {
            ContainerHelper.loadAllItems(tag.getCompound("GolemUpgrades"), upgrades, registries);
        }
        readCargo(tag, registries);
    }

    @Override
    protected void collectImplicitComponents(net.minecraft.core.component.DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (!hasPackedCargo() && !hasAnyUpgrade() || level == null) return;
        CompoundTag packed = new CompoundTag();
        if (hasAnyUpgrade()) {
            CompoundTag up = new CompoundTag();
            ContainerHelper.saveAllItems(up, upgrades, level.registryAccess());
            packed.put("GolemUpgrades", up);
        }
        writeCargo(packed, level.registryAccess());
        if (!packed.isEmpty()) {
            builder.set(FanModuleContent.CARGO.get(), CustomData.of(packed));
        }
    }

    @Override
    protected void applyImplicitComponents(BlockEntity.DataComponentInput input) {
        super.applyImplicitComponents(input);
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
            setChanged();
        }
    }
}
