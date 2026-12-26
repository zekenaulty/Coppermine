package dev.zythis.coppermine;

import com.simibubi.create.content.processing.sequenced.SequencedAssemblyRecipe;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * Executes Create's actual {@link SequencedAssemblyRecipe} definitions step-by-step against a linked
 * {@link ProjectTableEntity} workstation, owning intermediate workpieces and progress across saves/unloads.
 */
public final class AssemblyGolemEntity extends AbstractMechanicalGolemEntity {
    public static final int WORK_PER_STEP = 2048;

    public enum Status {
        NO_TARGET("Idle · Select a Sequenced Assembly target (drag from JEI)"),
        INVALID_TARGET("Idle · Selected item has no Sequenced Assembly recipe"),
        NO_WORKSTATION("Idle · Place a Project Table directly in front"),
        WORKSTATION_OCCUPIED("Idle · Project Table is already claimed by another golem"),
        REDSTONE_PAUSED("Paused · Redstone signal applied"),
        NO_POWER("Idle · Connect a shaft to the rear, top or bottom of the dock"),
        MISSING_BASE("Waiting · Project Table needs base ingredient"),
        MISSING_STEP("Waiting · Project Table needs step ingredient"),
        OUTPUT_FULL("Paused · Project Table supply drawer is full"),
        PREPARING("Preparing parts from workshop stock"),
        WORKING("Assembling on Project Table"),
        STOCK_WAIT("Waiting for stock demand");

        private final String label;

        Status(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    private ItemStack targetProduct = ItemStack.EMPTY;
    private ResourceLocation selectedRecipeId;

    // Golem-owned persistent manufacturing state
    private ItemStack activeWorkpiece = ItemStack.EMPTY;
    private ItemStack committedBaseItem = ItemStack.EMPTY;
    private ItemStack committedStepItem = ItemStack.EMPTY;
    private boolean committedKeepOnly;
    private boolean stepCommitted;
    private int completedSteps;
    private int stepProgress;
    private ItemStack pendingOutput = ItemStack.EMPTY;
    private FluidStack fluidBuffer = FluidStack.EMPTY;
    private long batchesCompleted;

    private Status status = Status.NO_TARGET;
    @Override protected boolean dispatchPaid(){return hasInFlightItems();}
    @Override protected boolean hasPersonalOrder(){return !targetProduct.isEmpty();}
    @Override protected ItemStack productionTarget(){return targetProduct;}
    @Override protected List<ItemStack> paidOutputs(){
        if(!pendingOutput.isEmpty())return List.of(pendingOutput);
        if(activeWorkpiece.isEmpty()||level==null)return List.of();
        var selected=resolveActiveRecipe();
        return selected==null?List.of():List.of(selected.value().getResultItem(level.registryAccess()));
    }
    private String stepDetail = "";
    @Override protected String reportOrder(){
        return targetProduct.isEmpty()?menuTitle().getString():"Assembling "+targetProduct.getHoverName().getString();
    }
    @Override public String reportAction(){
        return mobility.away()?mobility.status():beltStatus(currentAction());
    }
    private String currentAction(){
        if(!stepDetail.isEmpty())return stepDetail;
        if(status==Status.WORKING)return "Step "+(completedSteps+1)+" · "+currentStepKind.name().toLowerCase(java.util.Locale.ROOT);
        if(status==Status.NO_POWER&&isOverStressed())return "Dock overstressed · reduce load or add power";
        return status.label();
    }
    @Override protected float remainingActionWork(){return status==Status.WORKING?Math.max(0,WORK_PER_STEP-stepProgress):0;}
    private SequencedAssemblyHelper.StepKind currentStepKind = SequencedAssemblyHelper.StepKind.DEPLOYING;

    // Client-side smooth animation state
    private float prevAnimPhase;
    private float animPhase;
    private float prevLean;
    private float lean;

    public AssemblyGolemEntity(BlockPos pos, BlockState state) {
        super(GolemContent.ASSEMBLY_GOLEM_ENTITY.get(), pos, state);
    }

    @Override
    public String workerRole() {
        return "sequenced_assembly";
    }

    public Component menuTitle() {
        return Component.translatable("block.coppermine.mechanical_assembly_golem");
    }

    public ItemStack targetProduct() {
        return targetProduct.copy();
    }

    public ResourceLocation selectedRecipeId() {
        return selectedRecipeId;
    }

    /** Ingredients still needed by a paid sequenced assembly, excluding the base and any paid current step. */
    List<Ingredient> remainingStationInputs(){
        if(activeWorkpiece.isEmpty() || stationJob()==null)return List.of();
        var holder=resolveActiveRecipe();
        if(holder==null)return List.of();
        var result=new ArrayList<Ingredient>(); var recipe=holder.value();
        for(int i=completedSteps+(stepCommitted?1:0);i<SequencedAssemblyHelper.totalSteps(recipe);i++){
            var spec=SequencedAssemblyHelper.describeStep(recipe,i);
            if(spec.requiresItem() && (!spec.keepHeldItem() || !result.contains(spec.itemIngredient())))result.add(spec.itemIngredient());
            if(result.size()>=ProjectTableEntity.MAX_ORDER)break;
        }
        return result;
    }

    public Status status() {
        return status;
    }

    public SequencedAssemblyHelper.StepKind currentStepKind() {
        return currentStepKind;
    }

    public ItemStack activeWorkpiece() {
        return activeWorkpiece.copy();
    }

    public ItemStack committedStepItem() {
        return committedStepItem.copy();
    }

    public ItemStack pendingOutput() {
        return pendingOutput.copy();
    }

    public FluidStack fluidBuffer() {
        return fluidBuffer.copy();
    }

    public int completedSteps() {
        return completedSteps;
    }

    public int stepProgress() {
        return stepProgress;
    }

    public long batchesCompleted() {
        return batchesCompleted;
    }

    public float animPhase(float partialTicks) {
        return Mth.lerp(partialTicks, prevAnimPhase, animPhase);
    }

    public float leanAmount(float partialTicks) {
        return Mth.lerp(partialTicks, prevLean, lean);
    }

    public int targetItemId() {
        return targetProduct.isEmpty() ? 0 : BuiltInRegistries.ITEM.getId(targetProduct.getItem());
    }

    public int analogSignal() {
        var holder = resolveActiveRecipe();
        if (holder == null) return 0;
        if (!pendingOutput.isEmpty()) return 15;
        if (activeWorkpiece.isEmpty()) return 0;
        int total = SequencedAssemblyHelper.totalSteps(holder.value()) * WORK_PER_STEP;
        int done = completedSteps * WORK_PER_STEP + stepProgress;
        return Math.max(1, Math.min(14, (int) Math.round(14.0 * done / Math.max(1, total))));
    }

    public List<RecipeHolder<SequencedAssemblyRecipe>> candidateRecipes() {
        if (level == null || targetProduct.isEmpty()) return List.of();
        return SequencedAssemblyHelper.findRecipesForProduct(level, targetProduct.getItem());
    }

    public RecipeHolder<SequencedAssemblyRecipe> resolveActiveRecipe() {
        if(stationJob()!=null)return SequencedAssemblyHelper.findById(level,stationJob().recipe());
        if (level == null || targetProduct.isEmpty()) return null;
        var selected = SequencedAssemblyHelper.findById(level,selectedRecipeId);
        if (selected != null && selected.value().getResultItem(level.registryAccess()).is(targetProduct.getItem())) return selected;
        return candidateRecipes().stream().findFirst().orElse(null);
    }

    public int activeRecipeIndex() {
        List<RecipeHolder<SequencedAssemblyRecipe>> candidates = candidateRecipes();
        if (candidates.isEmpty()) return 0;
        if (selectedRecipeId != null) {
            for (int i = 0; i < candidates.size(); i++) {
                if (candidates.get(i).id().equals(selectedRecipeId)) return i;
            }
        }
        return 0;
    }

    /** Programmatic / UI target selection; safely evacuates any in-progress items if the recipe changes. */
    public boolean applyPlayerTargetSelection(ServerPlayer actor, ItemStack requestedTarget, ResourceLocation explicitRecipeId) {
        if (level == null || level.isClientSide) return false;
        if(actor!=null&&requestedTarget!=null)selectPlayerPolicy(requestedTarget);
        clearIngredientPreparation();
        if (requestedTarget == null || requestedTarget.isEmpty()) {
            if (targetProduct.isEmpty() && selectedRecipeId == null && !hasInFlightItems()) return false;
            if(stationJob()==null)evacuateInFlightItems(actor);
            targetProduct = ItemStack.EMPTY;
            selectedRecipeId = null;
            status = Status.NO_TARGET;
            setActiveBlockState(false);
            setChanged();
            sendData();
            return true;
        }

        Item cleanItem = requestedTarget.getItem();
        List<RecipeHolder<SequencedAssemblyRecipe>> matches = SequencedAssemblyHelper.findRecipesForProduct(level, cleanItem);
        ResourceLocation chosenId = null;
        if (!matches.isEmpty()) {
            if (explicitRecipeId != null && matches.stream().anyMatch(r -> r.id().equals(explicitRecipeId))) {
                chosenId = explicitRecipeId;
            } else {
                chosenId = matches.getFirst().id();
            }
        }

        boolean sameRecipe = !targetProduct.isEmpty()
                && targetProduct.is(cleanItem)
                && java.util.Objects.equals(selectedRecipeId, chosenId);
        if (sameRecipe) return false;

        if(stationJob()==null)evacuateInFlightItems(actor);
        targetProduct = new ItemStack(cleanItem, 1);
        selectedRecipeId = chosenId;
        status = matches.isEmpty() ? Status.INVALID_TARGET : Status.NO_POWER;
        setActiveBlockState(false);
        setChanged();
        sendData();
        return true;
    }

    public boolean cycleRecipeChoice(ServerPlayer actor, int delta) {
        if (level == null || level.isClientSide || targetProduct.isEmpty()) return false;
        List<RecipeHolder<SequencedAssemblyRecipe>> matches = candidateRecipes();
        if (matches.size() <= 1) return false;
        int cur = activeRecipeIndex();
        int next = Math.floorMod(cur + delta, matches.size());
        ResourceLocation nextId = matches.get(next).id();
        return applyPlayerTargetSelection(actor, targetProduct, nextId);
    }

    private boolean hasInFlightItems() {
        return !activeWorkpiece.isEmpty()
                || (!committedStepItem.isEmpty() && !committedKeepOnly)
                || !pendingOutput.isEmpty();
    }

    /** Returns any committed materials or half-built transitional item to the Project Table (or player / ground). */
    public void evacuateInFlightItems(ServerPlayer fallbackPlayer) {
        if (level == null || level.isClientSide) return;
        paidFor(null);
        List<ItemStack> toReturn = new ArrayList<>();
        if (!pendingOutput.isEmpty()) {
            toReturn.add(pendingOutput.copy());
            pendingOutput = ItemStack.EMPTY;
        }
        if (!committedStepItem.isEmpty() && !committedKeepOnly) {
            toReturn.add(committedStepItem.copy());
        }
        committedStepItem = ItemStack.EMPTY;
        committedKeepOnly = false;
        stepCommitted = false;
        stepProgress = 0;

        if (!activeWorkpiece.isEmpty()) {
            var currentRecipe = resolveActiveRecipe();
            if (completedSteps == 0 && !committedBaseItem.isEmpty()) {
                toReturn.add(committedBaseItem.copy());
            } else if (currentRecipe != null) {
                toReturn.add(SequencedAssemblyHelper.buildTransitionalStack(currentRecipe, completedSteps));
            } else {
                toReturn.add(activeWorkpiece.copy());
            }
            activeWorkpiece = ItemStack.EMPTY;
        }
        committedBaseItem = ItemStack.EMPTY;
        completedSteps = 0;

        if (toReturn.isEmpty()) return;
        GolemWorkstation ws = resolveWorkstation();
        publishPaid(ws);
        for (ItemStack item : toReturn) {
            if (item.isEmpty()) continue;
            if (ws != null && ws.tryDepositOutputsAtomically(List.of(item))) {
                continue;
            }
            if (docks!=null)fallbackPlayer=docks.host.player();
            if (fallbackPlayer != null) {
                fallbackPlayer.getInventory().placeItemBackInInventory(item.copy());
            } else {
                Block.popResource(level, worldPosition.above(), item.copy());
            }
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null) return;
        if (level.isClientSide) {
            tickClientAnimation();
            return;
        }
        if(mobility.away())return;
        tickServerManufacturing();
    }

    private void tickClientAnimation() {
        // Both interpolation endpoints stay on the same side of a turn boundary.
        prevAnimPhase = animPhase % 1f;
        animPhase = prevAnimPhase;
        prevLean = lean;
        boolean working = status == Status.WORKING
                || getBlockState().getValue(AbstractMechanicalGolemBlock.ACTIVE);
        float rpm = Math.abs(workRpm());
        if (working && rpm > 0f) {
            animPhase += rpm / (float) WORK_PER_STEP;
            lean += (1.0f - lean) * 0.22f;
        } else {
            lean += (0.0f - lean) * 0.16f;
        }
    }

    private void tickServerManufacturing() {
        GolemWorkstation ws = resolveWorkstation();
        checkStationDispatch(ws);
        if (stockTarget().isEmpty()) {
            updateStatus(Status.NO_TARGET, false);
            return;
        }
        if (ws == null) {
            updateStatus(lastLeaseState == GolemWorkstation.LeaseResult.OCCUPIED
                    ? Status.WORKSTATION_OCCUPIED
                    : Status.NO_WORKSTATION, false);
            return;
        }
        if (isPausedByRedstone()) {
            updateStatus(Status.REDSTONE_PAUSED, false);
            return;
        }

        // Flush any waiting finished output before starting or advancing further work.
        if (!pendingOutput.isEmpty()) {
            if (!deliver(ws, List.of(pendingOutput))) {
                updateStatus(Status.OUTPUT_FULL, false);
                return;
            }
            var delivered=pendingOutput;
            pendingOutput = ItemStack.EMPTY;
            publishPaid(ws);
            batchesCompleted++;deliveredRecipe(1);
            finishStationBatch(ws,List.of(delivered));setChanged();sendData();return;
        }

        int rpm = Math.round(Math.abs(workRpm()));
        if (rpm <= 0 || isOverStressed()) {
            updateStatus(Status.NO_POWER, false);
            return;
        }

        if (activeWorkpiece.isEmpty()) {
            var waiting=stockWait(ws);
            if(!waiting.isEmpty()){updateStatus(Status.STOCK_WAIT,false,waiting);return;}
        }
        RecipeHolder<SequencedAssemblyRecipe> holder = resolveActiveRecipe();
        if (holder == null) {
            updateStatus(Status.INVALID_TARGET, false);
            return;
        }
        if (stationJob()==null && !holder.id().equals(selectedRecipeId)) {
            selectedRecipeId = holder.id();
            setChanged();
        }
        SequencedAssemblyRecipe recipe = holder.value();
        int totalSteps = SequencedAssemblyHelper.totalSteps(recipe);

        // 1. Acquire or resume workpiece from the Project Table drawer
        if (activeWorkpiece.isEmpty()) {
            ItemStack resumed = ws.tryWithdrawMatching(
                    s -> SequencedAssemblyHelper.matchingTransitionalStep(s, holder) > 0, 1);
            if (!resumed.isEmpty()) {
                completedSteps = SequencedAssemblyHelper.matchingTransitionalStep(resumed, holder);
                activeWorkpiece = SequencedAssemblyHelper.buildTransitionalStack(holder, completedSteps);
                beginStockCharge(ws);
                committedBaseItem = ItemStack.EMPTY;
                stepCommitted = false;
                stepProgress = 0;
                setChanged();
                sendData();
            } else {
                ItemStack base = ws.tryConsumeSupplyIngredient(recipe.getIngredient(), 1, true);
                if (base.isEmpty()) {
                    String preparation=prepare(ws, List.of(recipe.getIngredient()), rpm);
                    if (preparation != null) {
                        updateStatus(Status.PREPARING, preparingWork(), preparation);
                        return;
                    }
                    ws.requestIngredientSmelting(workerId(),List.of(recipe.getIngredient()));
                    if(clearDepletedOrder(ws,List.of(recipe.getIngredient()))){updateStatus(Status.NO_TARGET,false);return;}
                    updateStatus(Status.MISSING_BASE, false, "Supply "+GolemWorkReport.ingredient(recipe.getIngredient())+" to start the workpiece"+reserveHint(ws,List.of(recipe.getIngredient())));
                    return;
                }
                committedBaseItem = base;
                completedSteps = 0;
                activeWorkpiece = SequencedAssemblyHelper.buildTransitionalStack(holder, 0);
                beginStockCharge(ws);
                stepCommitted = false;
                stepProgress = 0;
                setChanged();
                sendData();
            }
        }

        if (completedSteps >= totalSteps) {
            completedSteps = totalSteps - 1;
        }

        // 2. Commit the required ingredient/fluid for the current step
        SequencedAssemblyHelper.StepSpec spec = SequencedAssemblyHelper.describeStep(recipe, completedSteps);
        if (currentStepKind != spec.kind()) {
            currentStepKind = spec.kind();
            sendData();
        }
        if (!stepCommitted) {
            if (!commitCurrentStepInputs(ws, spec)) {
                String preparation=spec.requiresItem()?prepare(ws,List.of(spec.itemIngredient()),rpm):null;
                if (preparation != null) {
                    updateStatus(Status.PREPARING, preparingWork(), preparation);
                    return;
                }
                if(spec.requiresItem())ws.requestIngredientSmelting(workerId(),List.of(spec.itemIngredient()));
                String need;
                if(spec.requiresFluid()&&ws.countAvailableFluidMilliBuckets(spec.fluidIngredient(),fluidBuffer)<spec.fluidIngredient().amount()){
                    need=spec.fluidIngredient().amount()+" mB "+GolemWorkReport.fluid(spec.fluidIngredient());
                }else if(spec.requiresItem()){
                    need=GolemWorkReport.ingredient(spec.itemIngredient())+(spec.keepHeldItem()?" (held tool, kept)":"");
                }else need="space for this operation";
                updateStatus(Status.MISSING_STEP,false,"Step "+(completedSteps+1)+" · "+spec.description().getString()+" · supply "+need+" at the workshop"+(spec.requiresItem()?reserveHint(ws,List.of(spec.itemIngredient())):""));
                return;
            }
            stepCommitted = true;
            stepProgress = 0;
            setChanged();
            sendData();
        }

        // 3. Advance assembly step using rotational power
        updateStatus(Status.WORKING, true);
        practicing(GolemSkills.Discipline.ASSEMBLY);
        paidFor(holder.id());
        stepProgress += Math.max(1, Math.round(workSpeed(rpm, GolemSkills.Discipline.ASSEMBLY)));
        if (stepProgress < WORK_PER_STEP) {
            setChanged();
            if(level.getGameTime()%10==0)sendData();
            return;
        }

        // Step complete!
        stepProgress = 0;
        stepCommitted = false;
        committedStepItem = ItemStack.EMPTY;
        committedKeepOnly = false;
        completedSteps++;
        completedWork(GolemSkills.Discipline.ASSEMBLY, 1);

        float pitch = 0.95f + (completedSteps % 4) * 0.08f;
        var sound = switch (spec.kind()) {
            case PRESSING -> SoundEvents.ANVIL_LAND;
            case CUTTING -> SoundEvents.UI_STONECUTTER_TAKE_RESULT;
            case FILLING -> SoundEvents.BUCKET_EMPTY_LAVA;
            default -> SoundEvents.COPPER_PLACE;
        };
        float vol = spec.kind() == SequencedAssemblyHelper.StepKind.PRESSING ? 0.14f : 0.24f;
        if(!beltMounted())level.playSound(null, worldPosition, sound, SoundSource.BLOCKS, vol, pitch);

        if (completedSteps < totalSteps) {
            activeWorkpiece = SequencedAssemblyHelper.buildTransitionalStack(holder, completedSteps);
        } else {
            ItemStack rolled = SequencedAssemblyHelper.rollResultPool(recipe, level.random);
            activeWorkpiece = ItemStack.EMPTY;
            committedBaseItem = ItemStack.EMPTY;
            completedSteps = 0;
            if (deliver(ws, List.of(rolled))) {
                batchesCompleted++;deliveredRecipe(1);
                finishStationBatch(ws,List.of(rolled));
            } else {
                pendingOutput = rolled;
                updateStatus(Status.OUTPUT_FULL, false);
            }
            publishPaid(ws);
        }
        setChanged();
        sendData();
    }

    private boolean commitCurrentStepInputs(GolemWorkstation ws, SequencedAssemblyHelper.StepSpec spec) {
        // Pre-check fluid before withdrawing any item so dual steps never partially commit.
        if (spec.requiresFluid()) {
            int neededMb = spec.fluidIngredient().amount();
            int availableMb = ws.countAvailableFluidMilliBuckets(spec.fluidIngredient(), fluidBuffer);
            if (availableMb < neededMb) return false;
        }
        ItemStack displayOrTaken = ItemStack.EMPTY;
        boolean keepFlag = false;
        if (spec.requiresItem()) {
            if (spec.keepHeldItem()) {
                if (!ws.hasSupplyIngredient(spec.itemIngredient())) return false;
                ItemStack[] choices = spec.itemIngredient().getItems();
                displayOrTaken = choices.length > 0 ? choices[0].copyWithCount(1) : ItemStack.EMPTY;
                keepFlag = true;
            } else {
                displayOrTaken = ws.tryConsumeSupplyIngredient(spec.itemIngredient(), 1, true);
                if (displayOrTaken.isEmpty()) return false;
            }
        }
        if (spec.requiresFluid()) {
            int neededMb = spec.fluidIngredient().amount();
            if (!fluidBuffer.isEmpty() && !spec.fluidIngredient().ingredient().test(fluidBuffer)) {
                fluidBuffer = FluidStack.EMPTY;
            }
            while (fluidBuffer.getAmount() < neededMb) {
                FluidStack drained = ws.tryConsumeSupplyFluid(spec.fluidIngredient());
                if (drained.isEmpty()) {
                    if (!displayOrTaken.isEmpty() && !keepFlag) {
                        ws.tryDepositOutputsAtomically(List.of(displayOrTaken));
                    }
                    return false;
                }
                if (fluidBuffer.isEmpty()) {
                    fluidBuffer = drained.copy();
                } else {
                    fluidBuffer.grow(drained.getAmount());
                }
            }
            fluidBuffer.shrink(neededMb);
            if (fluidBuffer.isEmpty()) fluidBuffer = FluidStack.EMPTY;
            if (displayOrTaken.isEmpty()) {
                displayOrTaken = new ItemStack(Items.LAVA_BUCKET);
                keepFlag = true;
            }
        }
        committedStepItem = displayOrTaken;
        committedKeepOnly = keepFlag;
        return true;
    }

    private void updateStatus(Status next, boolean activeBlock) {
        updateStatus(next,activeBlock,"");
    }
    private void updateStatus(Status next, boolean activeBlock, String detail) {
        boolean changed=status!=next||!stepDetail.equals(detail);
        status=next;
        stepDetail=detail;
        if(!activeBlock)waitingFor(reportAction());
        setActiveBlockState(activeBlock);
        if (changed) {
            setChanged();
            sendData();
        }
    }

    /** Returns live available count in the linked Project Table for up to 8 consolidated requirement rows. */
    public int availableRequirementCount(int rowIndex) {
        if (level == null || level.isClientSide) return 0;
        var holder = resolveActiveRecipe();
        if (holder == null) return 0;
        var reqs = SequencedAssemblyHelper.consolidateRequirements(holder.value());
        if (rowIndex < 0 || rowIndex >= reqs.size()) return 0;
        BlockPos candidate = locateCandidateWorkstationPos();
        var ws=docks!=null?docks.host.refinery():candidate!=null&&level.getBlockEntity(candidate) instanceof GolemWorkstation station?station:null;
        if(ws==null)return 0;
        if (!ws.holdsWorkerLease(workerId())) return 0;
        var req = reqs.get(rowIndex);
        int raw = req.isFluid()
                ? ws.countAvailableFluidMilliBuckets(req.fluidIngredient(), fluidBuffer)
                : ws.countAvailableIngredient(req.itemIngredient());
        return Math.min(32_767, Math.max(0, raw));
    }

    @Override
    public Component quickStatus() {
        String target = targetProduct.isEmpty() ? "No target" : targetProduct.getHoverName().getString();
        int rpm = Math.round(Math.abs(workRpm()));
        var holder = resolveActiveRecipe();
        String progress = holder == null
                ? ""
                : " · Step " + Math.min(completedSteps + (activeWorkpiece.isEmpty() ? 0 : 1),
                        SequencedAssemblyHelper.totalSteps(holder.value()))
                + "/" + SequencedAssemblyHelper.totalSteps(holder.value());
        return Component.literal("Assembly Golem · " + target + progress + " · " + rpm + " RPM · " + status.label());
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        super.addToGoggleTooltip(tooltip, isPlayerSneaking);
        var holder = resolveActiveRecipe();
        if (holder != null) {
            int total = SequencedAssemblyHelper.totalSteps(holder.value());
            int shown = activeWorkpiece.isEmpty() ? 0 : Math.min(total, completedSteps + 1);
            tooltip.add(Component.literal("    Progress: Step " + shown + " / " + total
                    + " (" + batchesCompleted + " completed)").withStyle(ChatFormatting.YELLOW));
        }
        return true;
    }

    @Override
    protected boolean hasPackedCargo() {
        return !targetProduct.isEmpty()
                || selectedRecipeId != null
                || hasInFlightItems()
                || !fluidBuffer.isEmpty()
                || batchesCompleted > 0;
    }

    @Override
    protected void writeCargo(CompoundTag tag, HolderLookup.Provider registries) {
        if (!targetProduct.isEmpty()) {
            tag.put("TargetProduct", targetProduct.save(registries));
        }
        if (selectedRecipeId != null) {
            tag.putString("SelectedRecipe", selectedRecipeId.toString());
        }
        if (!activeWorkpiece.isEmpty()) {
            tag.put("ActiveWorkpiece", activeWorkpiece.save(registries));
        }
        if (!committedBaseItem.isEmpty()) {
            tag.put("CommittedBase", committedBaseItem.save(registries));
        }
        if (!committedStepItem.isEmpty()) {
            tag.put("CommittedStepItem", committedStepItem.save(registries));
        }
        tag.putBoolean("CommittedKeepOnly", committedKeepOnly);
        tag.putBoolean("StepCommitted", stepCommitted);
        tag.putInt("CompletedSteps", completedSteps);
        tag.putInt("StepProgress", stepProgress);
        if (!pendingOutput.isEmpty()) {
            tag.put("PendingOutput", pendingOutput.save(registries));
        }
        if (!fluidBuffer.isEmpty()) {
            tag.put("FluidBuffer", fluidBuffer.save(registries));
        }
        tag.putLong("BatchesCompleted", batchesCompleted);
        tag.putString("GolemStatus", status.name());
        if(!stepDetail.isEmpty())tag.putString("StepDetail",stepDetail);
        tag.putString("StepKind", currentStepKind.name());
    }

    @Override
    protected void readCargo(CompoundTag tag, HolderLookup.Provider registries) {
        stepDetail=tag.getString("StepDetail");
        targetProduct = tag.contains("TargetProduct", 10)
                ? ItemStack.parseOptional(registries, tag.getCompound("TargetProduct"))
                : ItemStack.EMPTY;
        selectedRecipeId = tag.contains("SelectedRecipe", 8)
                ? ResourceLocation.tryParse(tag.getString("SelectedRecipe"))
                : null;
        activeWorkpiece = tag.contains("ActiveWorkpiece", 10)
                ? ItemStack.parseOptional(registries, tag.getCompound("ActiveWorkpiece"))
                : ItemStack.EMPTY;
        committedBaseItem = tag.contains("CommittedBase", 10)
                ? ItemStack.parseOptional(registries, tag.getCompound("CommittedBase"))
                : ItemStack.EMPTY;
        committedStepItem = tag.contains("CommittedStepItem", 10)
                ? ItemStack.parseOptional(registries, tag.getCompound("CommittedStepItem"))
                : ItemStack.EMPTY;
        committedKeepOnly = tag.getBoolean("CommittedKeepOnly");
        stepCommitted = tag.getBoolean("StepCommitted");
        completedSteps = Math.max(0, tag.getInt("CompletedSteps"));
        stepProgress = Math.max(0, tag.getInt("StepProgress"));
        pendingOutput = tag.contains("PendingOutput", 10)
                ? ItemStack.parseOptional(registries, tag.getCompound("PendingOutput"))
                : ItemStack.EMPTY;
        fluidBuffer = tag.contains("FluidBuffer", 10)
                ? FluidStack.parseOptional(registries, tag.getCompound("FluidBuffer"))
                : FluidStack.EMPTY;
        batchesCompleted = Math.max(0L, tag.getLong("BatchesCompleted"));
        if (tag.contains("GolemStatus", 8)) {
            try {
                status = Status.valueOf(tag.getString("GolemStatus"));
            } catch (IllegalArgumentException ignored) {
                status = Status.NO_TARGET;
            }
        }
        if (tag.contains("StepKind", 8)) {
            try {
                currentStepKind = SequencedAssemblyHelper.StepKind.valueOf(tag.getString("StepKind"));
            } catch (IllegalArgumentException ignored) {
                currentStepKind = SequencedAssemblyHelper.StepKind.DEPLOYING;
            }
        }
    }
}
