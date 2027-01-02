package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.processing.recipe.StandardProcessingRecipe;
import java.util.*;
import java.util.function.Predicate;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.*;
import net.neoforged.neoforge.fluids.capability.*;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

/** Two rock sources and a paid processing line share the actual Project Table implementation. */
public final class AdvancedRefineryEntity extends com.simibubi.create.content.kinetics.base.GeneratingKineticBlockEntity implements DryRefinerControls, GolemWorkstation, PackedWorkshop.Machine {
    private CompanionGolem carrier;
    private BeltWorkshop beltWorkshop;
    private int portableRpm;
    final RefineryOverflow overflow=new RefineryOverflow();
    final RefineryHall hall=new RefineryHall(this);
    private boolean coupled;
    public boolean hallCoupled(){return level!=null&&level.isClientSide?coupled:hall.formed();}
    private boolean reclamation;
    private ItemStack reclamationItem=ItemStack.EMPTY;
    public boolean hasReclamation(){return reclamation;}
    public ItemStack reclamationSample(){
        return !reclamation?ItemStack.EMPTY:reclamationItem.isEmpty()?new ItemStack(BeltContent.RECLAMATION.get()):reclamationItem.copy();
    }
    boolean installReclamation(){return installReclamation(new ItemStack(BeltContent.RECLAMATION.get()));}
    boolean installReclamation(ItemStack stack){
        if(reclamation||beltWorkshop==null||!stack.is(BeltContent.RECLAMATION.get()))return false;
        reclamation=true;reclamationItem=stack.copyWithCount(1);setChanged();return true;
    }
    public ItemStack removeReclamation(){
        if(!reclamation)return ItemStack.EMPTY;
        var out=reclamationSample();
        reclamation=false;reclamationItem=ItemStack.EMPTY;
        setChanged();sendData();return out;
    }
    boolean setOverflow(RefineryOverflow.Mode mode){
        if(mode==null||mode==overflow.mode||level==null||level.isClientSide||isRemoved())return false;
        overflow.mode=mode;setChanged();sendData();return true;
    }
    private boolean recovering(){
        return reclamation&&overflow.mode!=RefineryOverflow.Mode.STOP&&beltWorkshop!=null
                &&water.getFluidAmount()>=OPERATING&&lava.getFluidAmount()>=OPERATING
                &&beltWorkshop.running()&&portableRpm>0&&engines.enabled()&&!HubContent.isHub(level)
                &&beltWorkshop.accessible(beltWorkshop.player())&&beltWorkshop.refinery()==this
                &&BeltContent.worn(beltWorkshop.player())==beltWorkshop.belt();
    }
    boolean portable(){return carrier!=null||beltWorkshop!=null;}
    int portableKind(){return beltWorkshop!=null?2:carrier!=null?1:0;}
    BeltWorkshop beltWorkshop(){return beltWorkshop;}
    boolean accessibleTo(Player player){
        if(beltWorkshop!=null)return beltWorkshop.accessible(player)&&beltWorkshop.refinery()==this&&table.canOpen(player);
        return portable()?carrier.canUseWorkshop(player)&&carrier.workshop().refinery()==this&&table.canOpen(player)
                :!isRemoved()&&net.minecraft.world.Container.stillValidBlockEntity(this,player)&&table.canOpen(player);
    }
    CompanionGolem carrier(){return carrier;}
    void openPortableControls(ServerPlayer player){if(beltWorkshop!=null)beltWorkshop.openControls(player);else if(carrier!=null)carrier.openControls(player);}
    void attachTo(BeltWorkshop belt){beltWorkshop=belt;table.attachTo(belt);setLevel(belt.player().level());}
    void attachTo(CompanionGolem companion){
        carrier=companion;
        table.attachTo(companion);
        setLevel(companion.level());
    }
    void portableTick(int rpm){
        portableRpm=rpm;
        // Running a dock by itself must not claim the crew's lava buckets for an idle refinery.
        if(rpm!=0&&(beltWorkshop==null||portablePlantDemand()))runProduction(rpm,!workshopHeat().isAtLeast(com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel.KINDLED)); // a portable station has no signals
    }
    boolean portableNeedsDrive(){
        return beltWorkshop!=null&&beltWorkshop.docks.occupied()||portablePlantDemand();
    }
    private boolean portablePlantDemand(){
        return crafting()||water.getFluidAmount()>=OPERATING&&lava.getFluidAmount()>=OPERATING
                &&(cobbleEnabled||deepslateEnabled||refiningEnabled||andesiteEnabled||trayWaiting()||kilnStacks()>0||ingredientSmelting.pending()
                ||washWork>0||!washPending.isEmpty()||!trayPending.isEmpty()||!heatPending.isEmpty()||!cobblePending.isEmpty()||!deepPending.isEmpty());
    }
    public float operatingRpm(){return portable()?portableRpm:getSpeed();}
    @Override public void setChanged(){if(beltWorkshop!=null)beltWorkshop.changed();else if(!portable())super.setChanged();}
    @Override public void sendData(){if(!portable())super.sendData();}
    public final RefineryEngines engines=new RefineryEngines();
    public final RefineryHearth hearth=new RefineryHearth(this);
    /** Fitted generators make the refinery a power plant. Fuel units retain their own balances. */
    public final RefineryGenerator generator=new RefineryGenerator(this);
    /** Fitted FE batteries store power for the line and take it from conduits (#161). */
    public final RefineryBatteries batteries=new RefineryBatteries(this);
    /** Fitted ThermoCells store heat on the Solar Hearth's node (#161). */
    public final RefineryThermalCells thermalCells=new RefineryThermalCells(this);
    /**
     * FE in and out of the refinery (#161). Pulls draw the generator buffer, then the batteries; only batteries take
     * power in. It is a storage to the FE network, so sources fill it after the machines on the line.
     */
    public final class PowerPort implements net.neoforged.neoforge.energy.IEnergyStorage, FeNetwork.Storage {
        @Override public int receiveEnergy(int max,boolean simulate){return portable()||isRemoved()?0:batteries.receive(max,simulate);}
        @Override public int extractEnergy(int max,boolean simulate){
            if(portable()||isRemoved()||generator.dispatching())return 0;
            int n=generator.extract(max,simulate);
            return n+batteries.extract(max-n,simulate);
        }
        @Override public int getEnergyStored(){return (int)Math.min(Integer.MAX_VALUE,(long)generator.stored()+batteries.stored());}
        @Override public int getMaxEnergyStored(){return (int)Math.min(Integer.MAX_VALUE,(long)generator.capacity()+batteries.capacity());}
        @Override public boolean canExtract(){return !portable()&&!isRemoved()&&!generator.dispatching()&&(!batteries.empty()||generator.canExtract());}
        @Override public boolean canReceive(){return !portable()&&!isRemoved()&&!batteries.empty();}
    }
    public final PowerPort power=new PowerPort();
    /** Whether the refinery has an FE port at all: a generator or a battery fitted. */
    public boolean hasPowerPort(){return !generator.empty()||!batteries.empty();}
    /** A generator or battery came or went: the refinery's FE port and conduit links change with it. */
    void powerChanged(){
        setChanged();
        if(!portable()&&level instanceof net.minecraft.server.level.ServerLevel server){
            FeNetwork.invalidate(server);
            server.invalidateCapabilities(worldPosition);
            server.updateNeighborsAt(worldPosition,getBlockState().getBlock());
            sendData();
        }
    }
    /** A ThermoCell came or went: the hearth's heat node changes with it. */
    void heatChanged(){
        setChanged();
        if(!portable()&&level!=null&&!level.isClientSide){SolarThermalNetwork.markDirty(level,worldPosition);sendData();}
    }
    public com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel workshopHeat(){
        if(portable()){
            if(!hearth.empty())return hearth.heatLevel();
            return portableRpm>0&&lava.getFluidAmount()>=OPERATING
                    ?com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel.KINDLED
                    :com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel.NONE;
        }
        return hearth.empty()?WorkshopHeat.kilnBelow(level,worldPosition):hearth.heatLevel();
    }
    public boolean installHearth(ItemStack stack){return (level==null||!level.isClientSide)&&hearth.install(stack);}
    public boolean installGenerator(ItemStack stack){return !portable()&&(level==null||!level.isClientSide)&&generator.install(stack);}
    public boolean installBattery(ItemStack stack){return !portable()&&(level==null||!level.isClientSide)&&batteries.install(stack);}
    /** ThermoCells sit on the hearth's heat node, so they need a fitted Solar Hearth. */
    public boolean installThermalCell(ItemStack stack){return !hearth.empty()&&(level==null||!level.isClientSide)&&thermalCells.install(stack);}
    private int generatedRpm;
    float beltImpact(){return Math.max(1,calculateStressApplied()+beltWorkshop.docks.stress());}
    public float networkLoad(){return beltWorkshop!=null?Math.abs(portableRpm)*beltImpact():hasNetwork()?stress:0;}
    public float networkBudget(){return beltWorkshop!=null?engines.ratedCapacity():hasNetwork()?capacity:0;}
    @Override public float getGeneratedSpeed(){return generatedRpm;}
    @Override public float calculateAddedStressCapacity(){
        return lastCapacityProvided=generatedRpm==0?0:engines.ratedCapacity()/Math.abs(generatedRpm);
    }
    public boolean installEngine(ItemStack mill) {
        if(!(level instanceof net.minecraft.server.level.ServerLevel)||!engines.install(mill))return false;
        engineChanged();return true;
    }
    public ItemStack removeEngine(int tier) {
        if(!(level instanceof net.minecraft.server.level.ServerLevel))return ItemStack.EMPTY;
        var result=engines.remove(tier);
        if(!result.isEmpty())engineChanged();
        return result;
    }
    public boolean setEngineControls(boolean on,boolean reverse,int rpm) {
        if(!(level instanceof net.minecraft.server.level.ServerLevel)||!engines.controls(on,reverse,rpm))return false;
        engineChanged();return true;
    }
    private void engineChanged(){updateEngines();setChanged();sendData();}
    /** An opposing live input holds the engine clutch open. Re-engage after that source is disconnected. */
    private void updateEngines() {
        if(portable()||!(level instanceof net.minecraft.server.level.ServerLevel)||isRemoved())return;
        int desired=engines.empty()||!engines.enabled()?0:engines.selectedRpm()*(engines.reversed()?-1:1);
        float shaft=getTheoreticalSpeed();
        if(desired!=0 && shaft!=0 && Math.signum(shaft)!=Math.signum(desired)
                && (hasSource() || (hasNetwork() && getOrCreateNetwork().sources.keySet().stream().anyMatch(be->be!=this&&be.isSource()))))
            desired=0;
        float coefficient=desired==0?0:engines.ratedCapacity()/Math.abs(desired);
        if(desired==generatedRpm && Float.compare(lastCapacityProvided,coefficient)==0)return;
        generatedRpm=desired;
        updateGeneratedRotation();
        if(desired==0)lastCapacityProvided=0;
        setChanged();
    }
    @Override public void lazyTick(){super.lazyTick();updateEngines();}
    private void setActive(boolean active){if(!portable())DryRefinerControls.setActive(this,active);}
    private final ProjectTableEntity table;
    private final RequestedIngredientSmelting ingredientSmelting=new RequestedIngredientSmelting(this);
    public final net.neoforged.neoforge.items.ItemStackHandler meshes=new net.neoforged.neoforge.items.ItemStackHandler(RefineryMesh.SLOTS){
        @Override public int getSlotLimit(int slot){return 1;}
        @Override public boolean isItemValid(int slot,ItemStack s){return RefineryMesh.of(s).ordinal()==slot+1;}
        @Override protected void onContentsChanged(int slot){setChanged();sendData();}
    };
    /** Lava above the 1,000 mB operating charge is spent by the andesite lane. */
    public static final int OPERATING=1000,LAVA_CAPACITY=4000;
    public final RefineryFluidPool fluids=new RefineryFluidPool(()->{setChanged();sendData();});
    public final FluidTank water=fluids.waterTank(),lava=fluids.lavaTank();
    /** The installed kiln's own bay, separate from the drawer. Fan heat blasts every stack in it at once. */
    public static final int KILN_BAY=IntegratedKilnEntity.BASE;
    public final net.neoforged.neoforge.items.ItemStackHandler kilnBay=new net.neoforged.neoforge.items.ItemStackHandler(KILN_BAY){
        @Override protected void onContentsChanged(int slot){setChanged();}
    };
    /**
     * The player's smelting tray: anything a furnace or blast furnace would cook goes in, and boards the kiln bay with
     * the next batch (or a batch still in its first half). Its results come back to the tray's own output, never the
     * drawer, so the refinery still works as an ordinary kiln.
     */
    public static final int TRAY=9;
    public final net.neoforged.neoforge.items.ItemStackHandler trayIn=new net.neoforged.neoforge.items.ItemStackHandler(TRAY){
        @Override public boolean isItemValid(int slot,ItemStack s){return level==null||KilnFanHeat.find(level,s)!=null;}
        @Override protected void onContentsChanged(int slot){setChanged();}
    };
    public final net.neoforged.neoforge.items.ItemStackHandler trayOut=new net.neoforged.neoforge.items.ItemStackHandler(TRAY){
        @Override protected void onContentsChanged(int slot){setChanged();}
    };
    /** Bay slots holding tray stock: their results go back to the tray. */
    private final boolean[] trayBay=new boolean[KILN_BAY];
    private final List<ItemStack> trayPending=new ArrayList<>();
    private final List<ItemStack> cobblePending=new ArrayList<>(),deepPending=new ArrayList<>(),washPending=new ArrayList<>(),heatPending=new ArrayList<>();
    // Output addresses never shift inside an extraction transaction when another paid lane becomes empty.
    private final int[] productSpans=new int[7];
    private float washWork,heatWork;
    private final SourceLane cobbleLane=new SourceLane(),deepLane=new SourceLane();
    private final int[] cogCores=new int[4];
    private final List<ArrayList<ItemStack>> cogCoreStacks=List.of(new ArrayList<>(),new ArrayList<>(),new ArrayList<>(),new ArrayList<>());
    public static final int[] CORE_LIMIT={1,1,1,3};
    private int driveMultiplier=1;
    public int driveMultiplier(){return driveMultiplier;}
    public int coreCount(int tier){return tier>=0&&tier<cogCores.length?cogCores[tier]:0;}
    public static int coreTier(int credits){return switch(credits){case 1->0;case 2->1;case 4->2;case 8->3;default->-1;};}
    public static int coreTier(ItemStack stack){return stack.getItem() instanceof CogCoreItem core?coreTier(core.driveCredits()):-1;}
    public boolean fitCogCore(int credits){
        int tier=coreTier(credits);
        return tier>=0&&fitCogCore(new ItemStack(AdvancedWorksContent.COG_CORES.get(tier).get()));
    }
    public boolean fitCogCore(ItemStack stack){
        int tier=coreTier(stack);
        if(tier<0||cogCores[tier]>=CORE_LIMIT[tier])return false;
        cogCores[tier]++;cogCoreStacks.get(tier).add(stack.copyWithCount(1));
        driveMultiplier+=(1<<tier);restress();return true;
    }
    public boolean removeCogCore(int credits){return !removeCogCoreTier(coreTier(credits)).isEmpty();}
    public ItemStack removeCogCoreTier(int tier){
        if(tier<0||tier>=cogCores.length||cogCores[tier]==0)return ItemStack.EMPTY;
        cogCores[tier]--;
        var list=cogCoreStacks.get(tier);
        var out=list.isEmpty()?new ItemStack(AdvancedWorksContent.COG_CORES.get(tier).get()):list.removeLast();
        driveMultiplier-=(1<<tier);restress();return out;
    }
    /** Absolute shaft speed is capped for production, even on an unusually fast Create network. */
    private float productionSpeed(){return Math.min(Math.abs(operatingRpm()),256)*driveMultiplier;}
    private int weave,washCursor;
    /** One physical cobble charge follows the selected route; only the original gravel crusher visits the meshes. */
    public enum CobbleRoute {
        GRAVEL_CRUSH(Items.GRAVEL,AllRecipeTypes.CRUSHING),
        GRAVEL_WASH(Items.GRAVEL,AllRecipeTypes.SPLASHING),
        SAND_CRUSH(Items.SAND,AllRecipeTypes.CRUSHING),
        SAND_WASH(Items.SAND,AllRecipeTypes.SPLASHING);
        final Item feed;
        final AllRecipeTypes finish;
        CobbleRoute(Item feed,AllRecipeTypes finish){this.feed=feed;this.finish=finish;}
        public String key(){return name().toLowerCase(Locale.ROOT);}
    }
    private CobbleRoute cobbleRoute=CobbleRoute.GRAVEL_CRUSH;
    public CobbleRoute cobbleRoute(){return cobbleRoute;}
    public boolean setCobbleRoute(CobbleRoute route){
        if(route==null||route==cobbleRoute||isRemoved()||level==null||level.isClientSide)return false;
        cobbleRoute=route;sourceCatalog=null;cobbleLane.reset();
        // Already rolled stock remains in cobblePending until it can be delivered, under its original recipe.
        setChanged();sendData();return true;
    }
    public boolean cobbleEnabled=true,deepslateEnabled=true,refiningEnabled=true,andesiteEnabled=false;
    private final List<ItemStack> andesitePending=new ArrayList<>();
    private float andesiteWork;
    private long andesiteMade;
    public long andesiteMade(){return andesiteMade;}
    private String state="Fill water and lava reservoirs";
    private long made;

    // ---- Crafting grid (Mechanical Crafting Module): crafters fed in set its size; they cost stress like placed ones ----
    private int crafters;
    /** The player's grid, nine cells wide; only the top-left {@link #gridSize()} square takes items. */
    public final net.neoforged.neoforge.items.ItemStackHandler craftGrid=new net.neoforged.neoforge.items.ItemStackHandler(GridCrafting.CELLS){
        @Override public boolean isItemValid(int slot,ItemStack s){int n=gridSize();return (beltWorkshop==null||BeltContent.fits(s))&&slot%GridCrafting.MAX<n&&slot/GridCrafting.MAX<n;}
        @Override protected void onContentsChanged(int slot){setChanged();}
    };
    public static final int CRAFT_OUT=4;
    public final net.neoforged.neoforge.items.ItemStackHandler craftOut=new net.neoforged.neoforge.items.ItemStackHandler(CRAFT_OUT){
        @Override protected void onContentsChanged(int slot){setChanged();}
    };
    private final List<ItemStack> craftPending=new ArrayList<>();
    private float craftWork,craftTotal;
    private int craftRuns;
    private long gridCrafts;

    public AdvancedRefineryEntity(BlockPos p,BlockState s){
        super(AdvancedWorksContent.REFINERY_ENTITY.get(),p,s);
        setLazyTickRate(10);
        table=new ProjectTableEntity(p,tableState(s)){
            @Override AdvancedRefineryEntity owningRefinery(){return AdvancedRefineryEntity.this;}
            @Override public boolean isRemoved(){return AdvancedRefineryEntity.this.isRemoved();}
            @Override public boolean stillValid(Player player){return accessibleTo(player);}
            @Override public void setChanged(){super.setChanged();AdvancedRefineryEntity.this.setChanged();}
            @Override public int maxActiveWorkers(){return 4;}
            @Override public boolean supportsProducts(){return true;}
            @Override protected Component getDefaultName(){return Component.literal("Refinery");}
        };
    }
    private CompoundTag moduleData(HolderLookup.Provider r){var tag=new CompoundTag();writeModule(tag,r);return tag;}
    @Override protected void write(CompoundTag t,HolderLookup.Provider r,boolean packet){
        super.write(t,r,packet);
        var module = moduleData(r);
        if (packet) {
            module.getCompound("SharedTable").remove("WorkshopSurvey");
            module.remove("HallDraw");
            if (hall.formed()) t.putBoolean("HallCoupled",true);
        } else hall.saveWorld(t);
        t.put("CopperlineRefiner",module);t.putInt("EngineGeneratedRpm",generatedRpm);
        if(packet)t.putString("PlantStatus",state);
    }
    @Override protected void read(CompoundTag t,HolderLookup.Provider r,boolean packet){
        generatedRpm=t.getInt("EngineGeneratedRpm");super.read(t,r,packet);readModule(t.getCompound("CopperlineRefiner"),r);
        if(packet){state=t.getString("PlantStatus");coupled=t.getBoolean("HallCoupled");}
        else hall.loadWorld(t);
    }
    @Override protected void collectImplicitComponents(net.minecraft.core.component.DataComponentMap.Builder b){
        super.collectImplicitComponents(b);
        if(level!=null){var tag=moduleData(level.registryAccess());if(!RefineryOverflow.defaultOnly(tag))b.set(FanModuleContent.CARGO.get(),net.minecraft.world.item.component.CustomData.of(tag));}
    }
    @Override protected void applyImplicitComponents(DataComponentInput input){
        super.applyImplicitComponents(input);var cargo=input.get(FanModuleContent.CARGO.get());
        if(cargo!=null&&level!=null){readModule(cargo.copyTag(),level.registryAccess());setChanged();}
        table.controls.rest(); // placed or fitted from its item: nothing counted before it was packed may fire
        if(level!=null&&!level.isClientSide)restress();
    }
    private static BlockState tableState(BlockState s){return ProjectTableContent.BLOCK.get().defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING,s.getValue(DryRefinerBlock.FACING));}
    public ProjectTableEntity table(){return table;}
    public net.neoforged.neoforge.items.IItemHandler itemPort(Direction side){return new RefineryItemPort(this,side);}
    public IFluidHandler fluidPort(){return new WorkshopFluidPort(this,fluids);}
    /**
     * A Project Table that becomes this refinery brings its copper tanks and fluids along (#172). They join the
     * refinery's pool so the workshop keeps a single fluid inventory; anything past the tank limit stays with the
     * embedded table's data rather than being lost. Upgrade paths check {@link #canAdoptTableFluids} first.
     */
    boolean adoptTableFluids(){return table!=null&&fluids.absorb(table.fluids);}
    boolean canAdoptTableFluids(ProjectTableEntity from){return from==null||fluids.canAbsorb(from.fluids);}
    IFluidHandler portableFluidPort(){return fluids;}
    @Override public void setLevel(Level l){super.setLevel(l);table.setLevel(l);}
    /** The refinery's channel endpoints (#171) live in its workbench. A new refinery joins the networks beside it;
     *  one that leaves drops out at their next refresh, which checks every station it reads. */
    @Override public void onLoad(){super.onLoad();if(level instanceof net.minecraft.server.level.ServerLevel sl)ConduitRedstone.invalidate(sl);}
    @Override public void setBlockState(BlockState s){super.setBlockState(s);if(table!=null)table.setBlockState(tableState(s));}
    @Override public float calculateStressApplied(){
        return lastStressApplied=(float)(driveMultiplier*(2*BlockStressValues.getImpact(AllBlocks.MECHANICAL_DRILL.get())
            +2*BlockStressValues.getImpact(AllBlocks.MILLSTONE.get())+4*BlockStressValues.getImpact(AllBlocks.CRUSHING_WHEEL.get())
            +5*BlockStressValues.getImpact(AllBlocks.ENCASED_FAN.get()))+crafters*BlockStressValues.getImpact(AllBlocks.MECHANICAL_CRAFTER.get())
            +(table.hasModule(StationModule.TOOLMAKING)?4:0)+hall.stress());
    }
    // ---------------- crafting grid ----------------
    public boolean gridFitted(){return table.hasModule(StationModule.MECHANICAL_CRAFTING);}
    public int crafters(){return crafters;}
    public static int crafterCap(){int n=CopperlineConfig.gridMax();return GridCrafting.crafters(n);}
    /** The grid side: the largest square the crafters fill, up to the configured maximum. 0 without the module. */
    public int gridSize(){return gridFitted()?Math.min(CopperlineConfig.gridMax(),(int)Math.floor(Math.sqrt(crafters))):0;}
    /** The grid a golem may plan with: none while the refinery is not turning. */
    public int workingGridSize(){
        return level==null||operatingRpm()==0||isOverStressed()||redstonePaused()?0:gridSize();
    }
    /** Take up to {@code n} crafters; returns how many were fitted (0 when full, -1 without the module). */
    public int feedCrafters(int n){
        if(!gridFitted())return -1;
        int fit=Math.max(0,Math.min(n,crafterCap()-crafters));if(fit==0)return 0;
        crafters+=fit;restress();return fit;
    }
    /** Give one crafter back, unless the cells it would take away still hold items. */
    public String crafterEjectBlockReason(){
        if(crafters==0)return "No Mechanical Crafters installed.";
        int after=Math.min(CopperlineConfig.gridMax(),(int)Math.floor(Math.sqrt(crafters-1)));
        for(int i=0;i<GridCrafting.CELLS;i++)
            if((i%GridCrafting.MAX>=after||i/GridCrafting.MAX>=after)&&!craftGrid.getStackInSlot(i).isEmpty())
                return "Clear items from the outer grid row and column first.";
        return null;
    }
    public boolean removeCrafter(){
        if(crafterEjectBlockReason()!=null)return false;
        crafters--;restress();return true;
    }
    void onModulesChanged(){restress();}
    void clampWashCursor(){washCursor=Math.floorMod(washCursor,Math.max(1,table.drawerSlots()));}
    private void restress(){setChanged();sendData();if(!portable()&&hasNetwork())getOrCreateNetwork().updateStressFor(this,calculateStressApplied());}
    void hallStressChanged(){restress();}
    public boolean crafting(){return craftWork>0||!craftPending.isEmpty();}
    public int craftProgress(){return craftTotal<=0||!crafting()?0:(int)Math.max(0,Math.min(1000,1000-1000*craftWork/craftTotal));}
    public int craftRuns(){return crafting()?craftRuns:0;}
    public long gridCrafts(){return gridCrafts;}
    /**
     * Start crafting what the grid shows: once, or ({@code all}) as many times as the grid's items allow, up to a stack
     * of the result. Every run is paid from the grid when it starts; the results come out when the crafters finish.
     * Returns null when started, else why not.
     */
    public String craft(boolean all){
        int side=gridSize();if(side==0)return "Fit a Mechanical Crafting Module and Mechanical Crafters";
        if(crafting())return "The crafters are busy";
        var first=GridCrafting.find(level,craftGrid,side);if(first==null)return "Nothing in the grid matches a recipe that fits "+side+"×"+side;
        int cap=all?Math.min(CopperlineConfig.batchMax(),first.result().getMaxStackSize()/Math.max(1,first.result().getCount())):1;
        int runs=0;
        while(runs<Math.max(1,cap)){
            var m=runs==0?first:GridCrafting.find(level,craftGrid,side);
            if(m==null||!m.recipe().id().equals(first.recipe().id())||!ItemStack.isSameItemSameComponents(m.result(),first.result()))break;
            for(int r=0;r<side;r++)for(int c=0;c<side;c++){int i=r*GridCrafting.MAX+c;if(!craftGrid.getStackInSlot(i).isEmpty())craftGrid.extractItem(i,1,false);}
            craftPending.add(m.result().copy());for(var rest:m.remainders())craftPending.add(rest.copy());
            runs++;
        }
        table.practice.craft(first.result(),runs,null);
        craftRuns=runs;craftTotal=craftWork=CopperlineConfig.batchWork(GridCrafting.work(first.cells()),runs);
        setChanged();sendData();return null;
    }
    /** Crafters turn with the refinery. Finished items wait for room in the output slots. */
    private void craftTick(float speed){
        if(!crafting())return;
        if(craftWork>0){craftWork=Math.max(0,craftWork-speed);setChanged();if(craftWork>0)return;}
        for(int i=0;i<craftPending.size();){
            var rest=craftPending.get(i);
            for(int o=0;o<CRAFT_OUT&&!rest.isEmpty();o++)rest=craftOut.insertItem(o,rest,false);
            if(rest.isEmpty())craftPending.remove(i);else{craftPending.set(i,rest);return;}
        }
        finishCraftBatch();setChanged();sendData();
    }
    private void finishCraftBatch(){gridCrafts+=craftRuns;craftRuns=0;craftTotal=0;}
    public boolean isGridCompletelyEmpty(){return gridEmpty();}
    private boolean gridEmpty(){
        for(int i=0;i<GridCrafting.CELLS;i++)if(!craftGrid.getStackInSlot(i).isEmpty())return false;
        for(int i=0;i<CRAFT_OUT;i++)if(!craftOut.getStackInSlot(i).isEmpty())return false;
        return craftPending.isEmpty();
    }
    public String status(){return state;}
    public long sourceCharges(){return made;}
    @Override public boolean canResetMachine(){return !hall.formed()&&hall.job.empty()&&!generator.dispatching()&&table.canResetMachine()&&fluids.isEmpty()&&cobblePending.isEmpty()&&deepPending.isEmpty()&&washPending.isEmpty()&&heatPending.isEmpty()&&andesitePending.isEmpty()&&kilnStacks()==0&&trayEmpty()&&gridEmpty();}
    public boolean trayEmpty(){
        if(!trayPending.isEmpty())return false;
        for(int i=0;i<TRAY;i++)if(!trayIn.getStackInSlot(i).isEmpty()||!trayOut.getStackInSlot(i).isEmpty())return false;
        return true;
    }
    /** Bay slots cooking the player's tray stock. */
    public int trayStacks(){int n=0;for(int i=0;i<KILN_BAY;i++)if(trayBay[i]&&!kilnBay.getStackInSlot(i).isEmpty())n++;return n;}
    public int kilnStacks(){int n=0;for(int i=0;i<KILN_BAY;i++)if(!kilnBay.getStackInSlot(i).isEmpty())n++;return n;}
    public int kilnItems(){int n=0;for(int i=0;i<KILN_BAY;i++)n+=kilnBay.getStackInSlot(i).getCount();return n;}
    /** Remaining fraction of the current kiln batch, 0..1000. */
    public int kilnProgress(){int total=KilnFanHeat.ticks();return kilnStacks()==0?0:(int)Math.max(0,Math.min(1000,1000-1000L*Math.round(heatWork)/total));}
    @Override public boolean isFactoryDefault(){return !reclamation&&overflow.pristine()&&fluids.installedTanks()==0&&hearth.empty()&&generator.empty()&&batteries.empty()&&thermalCells.empty()&&engines.empty()&&canResetMachine()&&table.isFactoryDefault()&&noMeshes()&&made==0&&weave==0&&cobbleLane.empty()&&deepLane.empty()&&driveMultiplier==1&&cobbleRoute==CobbleRoute.GRAVEL_CRUSH&&cobbleEnabled&&deepslateEnabled&&refiningEnabled&&!andesiteEnabled&&andesiteWork==0&&andesiteMade==0&&crafters==0;}
    @Override public void resetMachine(ServerPlayer p){
        if(!canResetMachine())return;
        if(reclamation)p.getInventory().placeItemBackInInventory(reclamationSample());
        reclamation=false;reclamationItem=ItemStack.EMPTY;overflow.reset();
        for(var tankItem:fluids.clearTanksForReset())p.getInventory().placeItemBackInInventory(tankItem);
        table.resetMachine(p);for(int i=0;i<meshes.getSlots();i++){var mesh=meshes.extractItem(i,1,false);if(!mesh.isEmpty())p.getInventory().placeItemBackInInventory(mesh);}
        for(int left=crafters;left>0;left-=64)p.getInventory().placeItemBackInInventory(AllBlocks.MECHANICAL_CRAFTER.asStack(Math.min(64,left)));
        for(int i=0;i<cogCores.length;i++)while(cogCores[i]>0)p.getInventory().placeItemBackInInventory(removeCogCoreTier(i));
        for(int tier=0;tier<RefineryEngines.TIERS.size();tier++)
            while(engines.count(tier)>0)p.getInventory().placeItemBackInInventory(engines.remove(tier));
        while(!thermalCells.empty())p.getInventory().placeItemBackInInventory(thermalCells.remove());
        p.getInventory().placeItemBackInInventory(hearth.remove());
        while(!generator.empty())p.getInventory().placeItemBackInInventory(generator.remove());
        while(!batteries.empty())p.getInventory().placeItemBackInInventory(batteries.remove());
        engineChanged();
        Arrays.fill(cogCores,0);driveMultiplier=1;crafters=0;gridCrafts=0;restress();
        cobbleLane.reset();deepLane.reset();washWork=heatWork=andesiteWork=0;made=andesiteMade=0;washCursor=weave=0;cobbleRoute=CobbleRoute.GRAVEL_CRUSH;sourceCatalog=null;cobbleEnabled=deepslateEnabled=refiningEnabled=true;andesiteEnabled=false;setChanged();sendData();
    }
    public boolean noMeshes(){for(int i=0;i<meshes.getSlots();i++)if(!meshes.getStackInSlot(i).isEmpty())return false;return true;}
    /** Cumulative screens retain lower tiers' finds, so stored older screens must never dilute the best one. */
    private RecipeHolder<SiftingRecipe> bestSiftingRecipe(ItemStack feed){
        RecipeHolder<SiftingRecipe> best=null;int tier=0;
        for(int slot=0;slot<meshes.getSlots();slot++){
            var stack=meshes.getStackInSlot(slot);var kind=RefineryMesh.of(stack);
            if(kind.tier()<=tier)continue;
            var recipe=SiftingRecipe.find(level,feed,stack).orElse(null);
            if(recipe!=null){best=recipe;tier=kind.tier();}
        }
        return best;
    }
    /** The screen selected for the next gravel charge, also shown by stationary and portable controls. */
    public RefineryMesh activeMesh(){
        if(level==null||cobbleRoute!=CobbleRoute.GRAVEL_CRUSH)return RefineryMesh.NONE;
        var recipe=bestSiftingRecipe(new ItemStack(Items.GRAVEL));
        return recipe==null?RefineryMesh.NONE:RefineryMesh.of(new ItemStack(recipe.value().mesh()));
    }
    public int heatTicks(){return Math.max(1,(int)Math.ceil(KilnFanHeat.ticks()*32f/Math.max(1,productionSpeed())));}
    public void control(int button){
        if(button==1)cobbleEnabled=!cobbleEnabled;
        if(button==2)deepslateEnabled=!deepslateEnabled;
        if(button==3)refiningEnabled=!refiningEnabled;
        if(button==5)andesiteEnabled=!andesiteEnabled;
        setChanged();sendData();
    }
    @Override public boolean acceptsManual(ItemStack s){return false;}
    @Override public boolean onHeldItem(ServerPlayer p,InteractionHand h){return false;}
    @Override public void onEmptyHand(ServerPlayer p){p.openMenu(table,worldPosition);}
    @Override public void onConfigure(ServerPlayer p){AdvancedWorksContent.openPlant(p,this);}
    @Override public boolean addToGoggleTooltip(List<Component> lines,boolean sneak){super.addToGoggleTooltip(lines,sneak);lines.add(Component.literal("Kiln heat: "+SolarThermalNetwork.heatLabel(workshopHeat())+(hearth.empty()?" - below refinery":" - installed "+hearth.sample().getHoverName().getString())));if(!generator.empty())lines.add(Component.literal("Power plant: "+generator.lastOutput()+" / "+generator.rate()+" FE/t - "+generator.count()+" generator"+(generator.count()==1?"":"s")));if(!batteries.empty())lines.add(Component.literal("Batteries: "+FeNetwork.fe(batteries.stored())+" / "+FeNetwork.fe(batteries.capacity())+" FE - "+batteries.count()+" fitted"));if(!thermalCells.empty())lines.add(Component.literal("ThermoCells: "+thermalCells.storedJoules()/1000+" / "+thermalCells.capacity()/1000+" kJ - "+thermalCells.count()+" fitted"));lines.add(Component.literal("Advanced Refinery · "+state));lines.add(Component.literal("Water "+water.getFluidAmount()+" / Lava "+lava.getFluidAmount()+" mB · Heat charge "+heatTicks()+" ticks"));
        if(fluids.expanded())lines.add(Component.literal("Fluid pool · "+fluids.usedVolume()+" / "+fluids.totalCapacity()+" mB · "+fluids.usedDistinctTypes()+"/"+fluids.maxDistinctTypes()+" types ("+fluids.installedTanks()+" tanks)"));
        lines.add(Component.literal("Refinery drive · "+driveMultiplier+"× / 32×"));
        if(andesiteEnabled)lines.add(Component.literal(lava.getFluidAmount()>OPERATING?"Andesite · "+andesiteMade+" made":"Andesite · add lava above "+OPERATING+" mB"));return true;}

    private StandardProcessingRecipe<?> recipe(AllRecipeTypes kind,ItemStack in){
        for(var holder:level.getRecipeManager().getAllRecipesFor(kind.getType()))
            if(holder.value() instanceof StandardProcessingRecipe<?> r&&r.getIngredients().size()==1&&r.getIngredients().getFirst().test(in)&&AllRecipeTypes.CAN_BE_AUTOMATED.test(holder))return r;
        return null;
    }
    private static List<ItemStack> clean(List<ItemStack> list){return list.stream().filter(s->!s.isEmpty()).map(ItemStack::copy).toList();}
    /** A cold charge crosses every stage; a full pipeline pays its slowest stage for subsequent charges. */
    private record SourcePlan(boolean deep,CobbleRoute route,List<StandardProcessingRecipe<?>> stages) {
        private int millTicks(int stage, int rpm) {
            return 1 + Math.ceilDiv(stages.get(stage).getProcessingDuration(), Math.clamp(rpm/16,1,512));
        }
        double cycle(float rawSpeed, boolean primed) {
            double rpm=Math.clamp((double)rawSpeed,1,256);
            double drill=(deep?CrucibleCore.DEEPSLATE:CrucibleCore.NONE).workRequired()/rpm;
            // Single-item wheels roll below 20 remaining, then take one ejection tick.
            double finish=!deep&&route.finish==AllRecipeTypes.SPLASHING
                    ?HydraulicWashingChamberEntity.requiredExposures(1)*8.0/rpm
                    :1+Math.max(1,stages.getLast().getProcessingDuration()/20);
            double total=drill+finish,slowest=Math.max(drill,finish);
            for(int stage=0;stage<stages.size()-1;stage++){
                int ticks=millTicks(stage,(int)rpm);total+=ticks;slowest=Math.max(slowest,ticks);
            }
            return primed?slowest:total;
        }
        float oldSerialWork() {
            float work=(deep?CrucibleCore.DEEPSLATE:CrucibleCore.NONE).workRequired();
            for(var stage:stages)work+=stage.getProcessingDuration()*12.5f;
            return work;
        }
    }
    private static final class SourceLane {
        double fraction;
        float oldWork;
        boolean primed;
        boolean empty(){return !primed&&fraction==0&&oldWork==0;}
        void reset(){primed=false;fraction=0;oldWork=0;}
        void load(CompoundTag tag,String key){
            primed=tag.getBoolean(key+"Primed");
            fraction=tag.getDouble(key+"Fraction");
            if(!Double.isFinite(fraction)||fraction<0||fraction>=1)fraction=0;
            oldWork=Math.max(0,tag.getFloat(key+"Work"));
            if(!Float.isFinite(oldWork))oldWork=0;
        }
        void save(CompoundTag tag,String key){
            if(primed)tag.putBoolean(key+"Primed",true);
            if(fraction>0)tag.putDouble(key+"Fraction",fraction);
            if(oldWork>0)tag.putFloat(key+"Work",oldWork);
        }
    }
    private Collection<RecipeHolder<?>> sourceCatalog;
    private SourcePlan cobblePlan,deepPlan;
    private List<CraftingRecipe> packingRecipes=List.of();
    private void refreshRecipes(){
        var manager=level.getRecipeManager();
        var catalog=manager.getRecipes();
        if(sourceCatalog==catalog)return;
        sourceCatalog=catalog;
        var cobble=recipe(AllRecipeTypes.MILLING,new ItemStack(Items.COBBLESTONE));
        var sand=recipe(AllRecipeTypes.MILLING,new ItemStack(Items.SAND));
        var finish=recipe(cobbleRoute.finish,new ItemStack(cobbleRoute.feed));
        var deep=recipe(AllRecipeTypes.CRUSHING,new ItemStack(Items.COBBLED_DEEPSLATE));
        boolean gravel=cobbleRoute.feed==Items.GRAVEL;
        cobblePlan=cobble==null||finish==null||gravel&&sand==null?null:
                new SourcePlan(false,cobbleRoute,gravel?List.of(cobble,sand,finish):List.of(cobble,finish));
        deepPlan=deep==null?null:new SourcePlan(true,null,List.of(deep));
        packingRecipes=manager.getAllRecipesFor(RecipeType.CRAFTING).stream().filter(holder->{
            String id=holder.id().getPath();
            return holder.id().getNamespace().equals("coppermine")&&(id.startsWith("packing/")&&(id.contains("fines_pile")||id.contains("grain_pile"))
                ||Set.of("quarry_redstone","glowstone_dust_from_luminous_grit","quartz_from_quartz_chips","lapis_from_concentrate","clay_ball_from_dust",
                    "ancient_debris_from_flecks").contains(id)); // Netherite Mesh gravel (#430): nine flecks pack into debris
        }).map(RecipeHolder::value).toList();
    }
    private List<ItemStack> rollSource(SourcePlan plan){
        var result=new ArrayList<ItemStack>();
        if(plan.deep())return clean(plan.stages().getFirst().rollResults(level.random));
        var feed=new ItemStack(Items.COBBLESTONE);
        for(int stage=0;stage<plan.stages().size();stage++){
            boolean terminal=stage==plan.stages().size()-1;
            var r=feed.isComponentsPatchEmpty()?plan.stages().get(stage)
                    :recipe(terminal?plan.route().finish:AllRecipeTypes.MILLING,feed);
            if(r==null){result.add(feed);break;}
            if(terminal&&plan.route()==CobbleRoute.GRAVEL_CRUSH){
                var sift=bestSiftingRecipe(feed);
                if(sift!=null)result.addAll(sift.value().roll(level.random));
            }
            var products=r.rollResults(level.random);
            if(terminal){result.addAll(products);break;}
            Item next=stage==0?Items.SAND:Items.GRAVEL;boolean passed=false;
            for(var s:products){if(!passed&&s.is(next)){feed=s.copyWithCount(1);passed=true;if(s.getCount()>1)result.add(s.copyWithCount(s.getCount()-1));}else result.add(s);}
            if(!passed)break;
        }
        return clean(result);
    }
    private boolean flush(List<ItemStack> stock){if(stock.isEmpty())return true;if(!table.tryDepositOutputsAtomically(stock))return false;stock.clear();return true;}

    /** Only generated lines can discard. Finished wash, kiln, tray and crafting jobs stay payable in full. */
    private boolean flushGenerated(List<ItemStack> stock,boolean fresh){
        if(stock.isEmpty())return true;
        if(overflow.mode==RefineryOverflow.Mode.STOP)return flush(stock);
        var plan=table.planRefineryOutput();
        var held=new ArrayList<ItemStack>();
        var lost=new ArrayList<ItemStack>();
        boolean stored=false;
        for(var product:stock){
            if(product.isEmpty())continue;
            var remaining=deposit(plan,product);
            stored|=remaining.getCount()!=product.getCount();
            if(remaining.isEmpty())continue;
            if(overflow.mode.discards(plan.exactCount(product)>0))lost.add(remaining);
            else held.add(remaining);
        }
        if(!stored&&lost.isEmpty())return false;
        stock.clear();stock.addAll(held);
        if(stored)table.commitRefineryOutput(plan);
        long count=overflow.record(lost);
        if(count>0){
            overflow.lastStored=plan.exactCount(lost.getLast());
            overflow.lastCapacity=plan.capacity(lost.getLast());
            if(fresh&&recovering())overflow.reclaim(beltWorkshop.player(),count);
        }
        setChanged();
        return stock.isEmpty();
    }
    private static ItemStack deposit(CountedTableDrawer plan,ItemStack product){
        var rest=product.copy();
        while(!rest.isEmpty()){
            var slice=rest.split(rest.getMaxStackSize());
            var rejected=plan.deposit(-1,slice,false);
            if(!rejected.isEmpty())return product.copyWithCount(rest.getCount()+rejected.getCount());
        }
        return ItemStack.EMPTY;
    }

    CompoundTag overflowView(){
        var view=overflow.view(reclamation,recovering());
        fluids.appendView(view,level==null?null:level.registryAccess(),table.hasModule(StationModule.TOOLMAKING));
        String[] names={"Cobble","Deep","Wash","Kiln","Andesite"};
        for(int i=0;i<names.length;i++){
            var batch=productLane(i);
            if(batch.isEmpty()||i==2&&washWork>0)continue;
            var plan=table.planRefineryOutput();
            for(var product:batch){
                var rest=deposit(plan,product);
                if(rest.isEmpty())continue;
                long stored=table.physicalSupply(product);
                RefineryOverflow.blocked(view,names[i],product,stored,plan.capacity(product),plan.size());
                break;
            }
        }
        return view;
    }

    private List<ItemStack> productLane(int lane){
        return switch(lane){case 0->cobblePending;case 1->deepPending;case 2->washPending;
            case 3->heatPending;case 4->andesitePending;case 5->trayPending;case 6->craftPending;
            default->throw new IndexOutOfBoundsException(lane);};
    }
    /** Finished queues remain exportable when an unrelated stock group prevents an atomic drawer deposit. */
    int productSlots(){
        int slots=table.drawerSlots()+TRAY+CRAFT_OUT+1;
        for(int lane=0;lane<productSpans.length;lane++){
            productSpans[lane]=Math.max(productSpans[lane],productLane(lane).size());slots+=productSpans[lane];
        }
        return slots;
    }
    private StandardProcessingRecipe<?> mineralWashRecipe(ItemStack stack){
        var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id.getNamespace().equals("coppermine")&&id.getPath().endsWith("_fines_pile")?recipe(AllRecipeTypes.SPLASHING,stack):null;
    }
    private boolean mineralHeatInput(ItemStack stack){
        var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        // Packed Ancient Debris fires to netherite scrap, so a Netherite Mesh line runs unattended to scrap (#430).
        return (id.getNamespace().equals("coppermine")&&id.getPath().startsWith("washed_")&&id.getPath().endsWith("_pile")||stack.is(Items.ANCIENT_DEBRIS))
                &&KilnFanHeat.find(level,stack)!=null;
    }
    private boolean finishingInput(ItemStack stack){
        if(!refiningEnabled||stack.isEmpty())return false;
        refreshRecipes();
        return mineralWashRecipe(stack)!=null||mineralHeatInput(stack)
                ||packingRecipes.stream().anyMatch(recipe->recipe.getIngredients().stream().anyMatch(ingredient->ingredient.test(stack)));
    }
    /**
     * Physical extraction, like Storage, ignores crafting reserves. Refine retains only its own finishing inputs.
     * Grids, fitted parts, unpaid work and products still behind a processing timer are never output slots.
     */
    ItemStack takeProduct(int slot,int amount,boolean simulate){return takeProduct(slot,amount,simulate,false);}
    /** The refinery's own direct transfer (#159) is automated work, so it leaves the drawer reserves in place. */
    ItemStack takeProduct(int slot,int amount,boolean simulate,boolean automated){
        if(isRemoved()||level==null||slot<0||amount<=0||slot>=productSlots())return ItemStack.EMPTY;
        int drawers=table.drawerSlots();
        if(slot<drawers){
            int physical=ProjectTableEntity.GRID+slot;
            if(finishingInput(table.drawerPreview(physical)))return ItemStack.EMPTY;
            return automated?table.withdrawAutomated(physical,amount,simulate):table.withdrawDrawer(physical,amount,simulate);
        }
        slot-=drawers;
        if(slot<TRAY)return trayOut.extractItem(slot,amount,simulate);
        slot-=TRAY;
        if(slot<CRAFT_OUT)return craftOut.extractItem(slot,amount,simulate);
        slot-=CRAFT_OUT;
        if(slot==0)return table.takeBufferedCraft(amount,simulate);
        slot--;
        for(int lane=0;lane<productSpans.length;lane++){
            if(slot>=productSpans[lane]){slot-=productSpans[lane];continue;}
            var pending=productLane(lane);
            if(slot>=pending.size()||lane==2&&washWork>0||lane==6&&craftWork>0)return ItemStack.EMPTY;
            var held=pending.get(slot);
            if(held.isEmpty()||lane<5&&finishingInput(held))return ItemStack.EMPTY;
            int count=Math.min(amount,Math.min(held.getCount(),held.getMaxStackSize()));
            var result=held.copyWithCount(count);
            if(!simulate){
                pending.set(slot,held.getCount()==count?ItemStack.EMPTY:held.copyWithCount(held.getCount()-count));
                if(pending.stream().allMatch(ItemStack::isEmpty)){
                    pending.clear();if(lane==6)finishCraftBatch();
                }
                setChanged();
            }
            return result;
        }
        return ItemStack.EMPTY;
    }
    private void source(boolean deep,float speed){
        var pending=deep?deepPending:cobblePending;if(!flushGenerated(pending,false))return;
        if(deep?!deepslateEnabled:!cobbleEnabled)return;
        SourcePlan plan=deep?deepPlan:cobblePlan;
        if(plan==null)return;
        var lane=deep?deepLane:cobbleLane;
        if(lane.oldWork>0){
            // A legacy charge already paid this fraction of its serial lap. Preserve just that charge.
            lane.fraction=Math.min(0.999999999,lane.oldWork/plan.oldSerialWork());lane.oldWork=0;
        }
        double budget=CopperlineConfig.refineryEfficiency()*driveMultiplier;
        while(budget>0){
            double period=plan.cycle(speed,lane.primed),left=period*(1-lane.fraction);
            if(budget+1e-10<left){lane.fraction+=budget/period;return;}
            lane.fraction=0;lane.primed=true;budget-=left;
            pending.addAll(rollSource(plan));made++;
            if(!flushGenerated(pending,true))return;
        }
    }
    // ---- Andesite: the line's own gravel and milling flint, compacted with surplus lava ----
    private StandardProcessingRecipe<?> andesiteRecipe(){
        for(var holder:level.getRecipeManager().getAllRecipesFor(AllRecipeTypes.COMPACTING.getType()))
            if(holder.value() instanceof StandardProcessingRecipe<?> r&&AllRecipeTypes.CAN_BE_AUTOMATED.test(holder)
                    &&r.getRollableResults().stream().anyMatch(o->o.getStack().is(Items.ANDESITE))
                    &&r.getIngredients().stream().anyMatch(in->in.test(new ItemStack(Items.FLINT)))
                    &&r.getIngredients().stream().anyMatch(in->in.test(new ItemStack(Items.GRAVEL))))return r;
        return null;
    }
    private static int lavaCost(StandardProcessingRecipe<?> r){int n=0;for(var f:r.getFluidIngredients())n+=f.amount();return n;}
    /** One charge: three cobble milled to gravel, two of those milled for flint, then 2 flint + 1 gravel + lava. */
    public float andesiteWorkRequired(){
        var cobble=recipe(AllRecipeTypes.MILLING,new ItemStack(Items.COBBLESTONE));var sand=recipe(AllRecipeTypes.MILLING,new ItemStack(Items.SAND));
        var gravel=recipe(AllRecipeTypes.MILLING,new ItemStack(Items.GRAVEL));var press=andesiteRecipe();
        if(cobble==null||sand==null||gravel==null||press==null)return Float.POSITIVE_INFINITY;
        return (3*(Math.max(1,cobble.getProcessingDuration())+Math.max(1,sand.getProcessingDuration()))+2*Math.max(1,gravel.getProcessingDuration())+Math.max(1,press.getProcessingDuration()))*12.5f;
    }
    /** Lava buckets in the drawer (an Artisan Golem's crucible output, say) top up the reservoir; empties go back. */
    private void drawLavaBuckets(){
        boolean wanted=lava.getFluidAmount()<OPERATING||andesiteEnabled;
        if(!wanted||lava.getFluidAmount()>LAVA_CAPACITY-1000||fluids.roomForPure(Fluids.LAVA)<1000)return;
        if(table.transformSupply(List.of(Ingredient.of(Items.LAVA_BUCKET)),List.of(),false))
            lava.fill(new FluidStack(Fluids.LAVA,1000),IFluidHandler.FluidAction.EXECUTE);
    }
    private void andesite(float speed){
        if(!flushGenerated(andesitePending,false)||!andesiteEnabled)return;
        float required=andesiteWorkRequired();if(Float.isInfinite(required))return;
        var press=andesiteRecipe();int cost=lavaCost(press);
        if(lava.getFluidAmount()<OPERATING+cost)return; // never dips into the operating charge
        andesiteWork+=speed;if(andesiteWork<required)return;
        andesiteWork=0;
        var gravelMill=recipe(AllRecipeTypes.MILLING,new ItemStack(Items.GRAVEL));
        int flint=0;
        for(int n=0;n<2;n++)for(var s:gravelMill.rollResults(level.random)){
            if(s.isEmpty())continue;
            if(s.is(Items.FLINT)&&flint<2){int take=Math.min(2-flint,s.getCount());flint+=take;s.shrink(take);}
            if(!s.isEmpty())andesitePending.add(s.copy()); // iron fines and coal dust join the metal line
        }
        if(flint==2){
            lava.drain(cost,IFluidHandler.FluidAction.EXECUTE);
            for(var s:press.rollResults(level.random))if(!s.isEmpty())andesitePending.add(s.copy());
            andesiteMade++;
        }else if(flint>0)andesitePending.add(new ItemStack(Items.FLINT,flint)); // a datapack changed the mill: keep what it gave
        flushGenerated(andesitePending,true);setChanged();
    }
    private void pack(){
        // Follow only the line's explicit consolidation recipes; never spend the player's pinned grid.
        for(var r:packingRecipes){
            var out=r.getResultItem(level.registryAccess());
            if(!out.isEmpty())table.transformSupply(r.getIngredients(),List.of(out),false);
        }
    }
    void wash(float speed,double diamondChance){
        if(washWork>0||!washPending.isEmpty()){
            washWork=Math.max(0,washWork-speed*4/32);if(washWork==0)flush(washPending);return;
        }
        if(!refiningEnabled)return;
        int slots=table.drawerSlots();
        for(int offset=0;offset<slots;offset++){
            int i=(washCursor+offset)%slots;
            var s=table.drawerPreview(ProjectTableEntity.GRID+i);if(s.isEmpty())continue;
            var r=mineralWashRecipe(s);if(r==null)continue;
            var input=table.withdrawAutomated(ProjectTableEntity.GRID+i,driveMultiplier,false);
            if(input.isEmpty())continue;
            washCursor=(i+1)%slots;
            var unit=input.copyWithCount(1);
            for(int n=0;n<input.getCount();n++){
                washPending.addAll(clean(r.rollResults(level.random)));
                if(table.practice.unlocked()&&diamondChance>0){
                    var bonus=table.practice.bonus(level.random.nextDouble(),diamondChance);
                    if(!bonus.isEmpty())washPending.add(bonus);
                }
                if(unit.hasCraftingRemainingItem())washPending.add(unit.getCraftingRemainingItem());
            }
            washWork=HydraulicWashingChamberEntity.requiredExposures(input.getCount());return;
        }
    }
    boolean requestBuilderFiring(UUID worker, List<Ingredient> ingredients, ConstructionProduction.Request drawing) {
        return ingredientSmelting.request(worker, ingredients, drawing);
    }

    @Override public boolean requestIngredientSmelting(UUID worker,List<Ingredient> ingredients){return ingredientSmelting.request(worker,ingredients);}
    /** Load golem charges into the bay's empty slots in full stacks; returns how many bay slots are now filled. */
    private int board(){
        var cooking=new java.util.ArrayList<ItemStack>();var free=new java.util.ArrayList<Integer>();
        for(int i=0;i<KILN_BAY;i++){var s=kilnBay.getStackInSlot(i);if(s.isEmpty())free.add(i);else cooking.add(s);}
        if(free.isEmpty()||!ingredientSmelting.pending())return cooking.size();
        int used=0;
        for(var charge:ingredientSmelting.batch(free.size(),cooking)){
            int units=charge.input().getCount(),max=charge.input().getMaxStackSize();
            for(int i=0;i<table.drawerSlots()&&units>0&&used<free.size();i++){
                if(!ItemStack.isSameItemSameComponents(table.drawerPreview(ProjectTableEntity.GRID+i),charge.input()))continue;
                while(units>0&&used<free.size()){
                    var taken=table.withdrawAutomated(ProjectTableEntity.GRID+i,Math.min(units,max),false);
                    if(!loadKiln(free.get(used),taken))break;
                    units-=taken.getCount();used++;
                }
            }
        }
        if(used>0)setChanged();
        return cooking.size()+used;
    }
    private boolean loadKiln(int slot,ItemStack stack){
        if(stack.isEmpty())return false;
        kilnBay.setStackInSlot(slot,stack);trayBay[slot]=false;return true;
    }
    /** Move the player's tray stock into empty bay slots, a whole tray stack per slot. Returns how many boarded. */
    private int boardTray(){
        if(!trayPending.isEmpty())return 0; // the last results are still waiting for room in the tray output
        int boarded=0;
        for(int t=0;t<TRAY;t++){
            var s=trayIn.getStackInSlot(t);if(s.isEmpty())continue;
            if(KilnFanHeat.find(level,s)==null)continue;
            int slot=-1;for(int i=0;i<KILN_BAY;i++)if(kilnBay.getStackInSlot(i).isEmpty()){slot=i;break;}
            if(slot<0)break;
            kilnBay.setStackInSlot(slot,trayIn.extractItem(t,s.getCount(),false));trayBay[slot]=true;boarded++;
        }
        if(boarded>0)setChanged();
        return boarded;
    }
    private boolean trayWaiting(){for(int t=0;t<TRAY;t++)if(!trayIn.getStackInSlot(t).isEmpty())return true;return false;}
    /** Results for the tray go to its output slots; what does not fit waits here. */
    private void flushTray(){
        for(int i=0;i<trayPending.size();){
            var rest=trayPending.get(i);
            for(int t=0;t<TRAY&&!rest.isEmpty();t++)rest=trayOut.insertItem(t,rest,false);
            if(rest.isEmpty())trayPending.remove(i);else{trayPending.set(i,rest);return;}
        }
    }
    /** Fill the empty bay: every golem charge first, in full stacks across as many slots as they need, then washed piles. */
    private boolean loadBatch(boolean refining){
        boardTray();
        int slot=board(); // golem orders are explicit: they fire whether or not Refine is on
        if(!refining){if(slot==0)return false;heatWork=KilnFanHeat.ticks();setChanged();return true;}
        for(int i=0;i<table.drawerSlots()&&slot<KILN_BAY;i++){
            var s=table.drawerPreview(ProjectTableEntity.GRID+i);if(s.isEmpty())continue;
            if(!mineralHeatInput(s))continue;
            // One drawer group can fill several bay slots, a full stack each.
            while(slot<KILN_BAY&&loadKiln(slot,table.withdrawAutomated(ProjectTableEntity.GRID+i,s.getMaxStackSize(),false)))slot++;
        }
        if(slot==0)return false;
        heatWork=KilnFanHeat.ticks();setChanged();return true;
    }
    private void heat(float speed,boolean refining){
        flushTray();
        if(!workshopHeat().isAtLeast(com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel.KINDLED))return;
        // Finished products wait here for drawer space; the bay stays free for the next batch.
        if(!heatPending.isEmpty()&&!flush(heatPending))return;
        if(kilnStacks()==0){loadBatch(refining);return;}
        // Late orders board a batch still in its first half instead of waiting a whole cycle; the charge restarts.
        int cycle=KilnFanHeat.ticks();
        if(heatWork>cycle/2f&&level.getGameTime()%5==0){int before=kilnStacks();int after=boardTray()+board();if(after>before)heatWork=cycle;}
        heatWork=Math.max(0,heatWork-speed/32);if(heatWork>0)return;
        for(int i=0;i<KILN_BAY;i++){
            var s=kilnBay.getStackInSlot(i);if(s.isEmpty())continue;
            var job=KilnFanHeat.find(level,s);var into=trayBay[i]?trayPending:heatPending;
            if(job==null)into.add(s.copy()); // a datapack change: return the stock unchanged
            else{
                int total=job.output().getCount()*s.getCount(),max=job.output().getMaxStackSize();
                for(;total>0;total-=max)into.add(job.output().copyWithCount(Math.min(max,total)));
            }
            kilnBay.setStackInSlot(i,ItemStack.EMPTY);trayBay[i]=false;
        }
        flushTray();flush(heatPending);setChanged();
    }
    @Override public void tick(){
        super.tick();if(level==null||level.isClientSide||isRemoved())return;
        if(!hearth.empty())SolarThermalNetwork.tickEndpoint((net.minecraft.server.level.ServerLevel)level,worldPosition);
        generator.tick((net.minecraft.server.level.ServerLevel)level);
        batteries.tick((net.minecraft.server.level.ServerLevel)level);
        table.transferTick();
        if(level.getGameTime()%4==0)catchItems();
        table.signals.plant(plantTick());
        hall.tick((net.minecraft.server.level.ServerLevel)level);
    }
    /** The station's pause (#162): block redstone, or its bound channel endpoint. Never on a belt. */
    public boolean redstonePaused(){return table.signals.paused();}
    /** Runs the plant for a tick and returns its lit status outputs (#162). */
    private int plantTick(){
        boolean cold=!workshopHeat().isAtLeast(com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel.KINDLED);
        int lit=cold?StationSignals.Role.KILN_COLD.bit():0;
        if(redstonePaused()){state="Paused by redstone";setActive(false);return lit;}
        float speed=Math.abs(getSpeed());if(speed==0||isOverStressed()){state="Connect a working shaft";setActive(false);return lit|StationSignals.Role.NO_DRIVE.bit();}
        return lit|runProduction(speed,cold);
    }
    private int runProduction(float speed,boolean cold){
        craftTick(speed); // the crafters need rotation, not the reservoirs
        if(level.getGameTime()%20==0)drawLavaBuckets();
        if(water.getFluidAmount()<1000||lava.getFluidAmount()<1000){state="Fill water and lava reservoirs";setActive(false);return StationSignals.Role.NEEDS_FLUIDS.bit();}
        refreshRecipes();
        source(false,speed);source(true,speed);
        float lineSpeed=productionSpeed();
        andesite(lineSpeed);
        if(refiningEnabled){
            int interval=Math.max(1,10/driveMultiplier);
            if(level.getGameTime()%interval==0)pack();
        }
        // A paid wash finishes even after Refine is switched off; only new input boarding is disabled.
        if(refiningEnabled||washWork>0||!washPending.isEmpty())wash(lineSpeed,CopperlineConfig.diamondChance());
        // The kiln also serves the player's tray and golem orders when refining is switched off.
        if(refiningEnabled||trayWaiting()||ingredientSmelting.pending()||kilnStacks()>0||!trayPending.isEmpty()||!heatPending.isEmpty())heat(lineSpeed,refiningEnabled);
        boolean held=!cobblePending.isEmpty()||!deepPending.isEmpty()||!andesitePending.isEmpty()||heatWork==0&&!heatPending.isEmpty()||washWork==0&&!washPending.isEmpty();
        state=held?"Output held · check Refine → Overflow":"Refining · "+Math.round(speed)+" RPM";
        if(cold)state+=" · kiln needs heat below or an installed hearth";
        boolean active=cobbleEnabled||deepslateEnabled||refiningEnabled;
        setActive(active);setChanged();
        if(level.getGameTime()%20==0)sendData();
        return held?StationSignals.Role.OUTPUT_HELD.bit():active?StationSignals.Role.RUNNING.bit():0;
    }
    /**
     * Items dropped or thrown onto the top, or tipped off the end of a belt above, go into the drawer. With golems on
     * every side, the top is the one face a player and a belt can both reach.
     */
    private void catchItems(){
        var box=new net.minecraft.world.phys.AABB(worldPosition.getX(),worldPosition.getY()+1,worldPosition.getZ(),worldPosition.getX()+1,worldPosition.getY()+1.5,worldPosition.getZ()+1);
        for(var drop:level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,box,e->e.isAlive()&&!e.getItem().isEmpty())){
            var s=drop.getItem();var rest=table.depositDrawer(-1,s.copy(),false);
            if(rest.getCount()==s.getCount())continue;
            if(rest.isEmpty())drop.discard();else drop.setItem(rest);
            caught++;
        }
    }
    private long caught;
    /** Item entities caught on top (for tests and the goggles). */
    public long caughtDrops(){return caught;}
    protected void writeModule(CompoundTag t,HolderLookup.Provider r){
        writeModule(t,r,false);
    }
    void writeModule(CompoundTag t,HolderLookup.Provider r,boolean embeddedInBelt){
        hall.job.save(t,r);
        overflow.save(t);
        if(reclamation){
            t.putBoolean("Reclamation",true);
            if(!reclamationItem.isEmpty()&&!reclamationItem.isComponentsPatchEmpty())t.put("ReclamationItem",reclamationItem.save(r));
        }
        engines.write(t,r);hearth.write(t,r);generator.write(t,r);batteries.write(t,r);thermalCells.write(t,r);
        if(table==null)return;
        if(!table.isFactoryDefault()||!table.activeWorkerLeases().isEmpty())t.put("SharedTable",embeddedInBelt?table.saveForBelt(r):table.saveCustomOnly(r));
        fluids.write(t,r);
        if(!noMeshes())t.put("Meshes",meshes.serializeNBT(r));
        if(!trayEmpty()){
            t.put("TrayIn",trayIn.serializeNBT(r));t.put("TrayOut",trayOut.serializeNBT(r));
            saveJob(t,r,"Tray",trayPending,0);
        }
        var flagged=new ArrayList<Integer>();for(int i=0;i<KILN_BAY;i++)if(trayBay[i]&&!kilnBay.getStackInSlot(i).isEmpty())flagged.add(i);
        if(!flagged.isEmpty())t.putIntArray("TrayBay",flagged);
        if(andesiteEnabled)t.putBoolean("Andesite",true);if(andesiteWork>0)t.putFloat("AndesiteWork",andesiteWork);if(andesiteMade!=0)t.putLong("AndesiteMade",andesiteMade);
        saveJob(t,r,"AndesiteOut",andesitePending,0);
        if(!cobbleEnabled)t.putBoolean("NoCobble",true);if(!deepslateEnabled)t.putBoolean("NoDeepslate",true);if(!refiningEnabled)t.putBoolean("NoRefining",true);
        if(cobbleRoute!=CobbleRoute.GRAVEL_CRUSH)t.putString("CobbleRoute",cobbleRoute.key());
        if(made!=0)t.putLong("SourceCharges",made);if(weave!=0)t.putInt("Weave",weave);
        if(driveMultiplier>1){
            t.putIntArray("CogCores",cogCores.clone());
            boolean custom=false;
            for(var list:cogCoreStacks)for(var s:list)if(!s.isComponentsPatchEmpty())custom=true;
            if(custom){
                var items=new ListTag();
                for(var list:cogCoreStacks)for(var s:list)items.add(s.save(r));
                t.put("CogCoreItems",items);
            }
        }
        if(washCursor!=0)t.putInt("WashCursor",washCursor);
        cobbleLane.save(t,"Cobble");deepLane.save(t,"Deep");
        saveJob(t,r,"Cobble",cobblePending,0);saveJob(t,r,"Deep",deepPending,0);saveJob(t,r,"Wash",washPending,washWork);saveJob(t,r,"Heat",heatPending,heatWork);
        if(kilnStacks()>0)t.put("KilnBay",kilnBay.serializeNBT(r));
        if(crafters>0)t.putInt("Crafters",crafters);if(gridCrafts>0)t.putLong("GridCrafts",gridCrafts);
        if(!gridEmpty()){t.put("CraftGrid",craftGrid.serializeNBT(r));t.put("CraftOut",craftOut.serializeNBT(r));}
        saveJob(t,r,"Craft",craftPending,craftWork);if(craftTotal>0)t.putFloat("CraftTotal",craftTotal);if(craftRuns>0)t.putInt("CraftRuns",craftRuns);
    }
    private void saveJob(CompoundTag t,HolderLookup.Provider r,String key,List<ItemStack> stock,float work){
        if(work>0)t.putFloat(key+"Work",work);
        if(!stock.isEmpty()){var list=new ListTag();for(var s:stock)if(!s.isEmpty())list.add(s.save(r));if(!list.isEmpty())t.put(key+"Products",list);}
    }
    private float loadJob(CompoundTag t,HolderLookup.Provider r,String key,List<ItemStack> stock){stock.clear();for(var tag:t.getList(key+"Products",Tag.TAG_COMPOUND)){var s=ItemStack.parseOptional(r,(CompoundTag)tag);if(!s.isEmpty())stock.add(s);}return Math.max(0,t.getFloat(key+"Work"));}
    protected void readModule(CompoundTag t,HolderLookup.Provider r){
        hall.job.load(t,r);
        overflow.load(t);
        reclamation=t.getBoolean("Reclamation");
        reclamationItem=reclamation&&t.contains("ReclamationItem",10)?ItemStack.parseOptional(r,t.getCompound("ReclamationItem")):ItemStack.EMPTY;
        engines.read(t,r);hearth.read(t,r);generator.read(t,r);batteries.read(t,r);thermalCells.read(t,r);
        Arrays.fill(productSpans,0);
        ingredientSmelting.clear();table.loadAdditional(t.getCompound("SharedTable"),r);
        // Older saves had one slot per weave that existed then; keep them where they were and add the new slots.
        var fitted=new ArrayList<ItemStack>();
        if(t.contains("Meshes",10)){meshes.deserializeNBT(r,t.getCompound("Meshes"));for(int i=0;i<meshes.getSlots();i++)fitted.add(meshes.getStackInSlot(i));}
        meshes.setSize(RefineryMesh.SLOTS);
        for(int i=0;i<fitted.size()&&i<RefineryMesh.SLOTS;i++)meshes.setStackInSlot(i,fitted.get(i));
        for(int i=0;i<TRAY;i++){trayIn.setStackInSlot(i,ItemStack.EMPTY);trayOut.setStackInSlot(i,ItemStack.EMPTY);}
        if(t.contains("TrayIn",10)){trayIn.deserializeNBT(r,t.getCompound("TrayIn"));if(trayIn.getSlots()!=TRAY)trayIn.setSize(TRAY);}
        if(t.contains("TrayOut",10)){trayOut.deserializeNBT(r,t.getCompound("TrayOut"));if(trayOut.getSlots()!=TRAY)trayOut.setSize(TRAY);}
        loadJob(t,r,"Tray",trayPending);
        java.util.Arrays.fill(trayBay,false);for(int i:t.getIntArray("TrayBay"))if(i>=0&&i<KILN_BAY)trayBay[i]=true;
        fluids.read(t,r);
        adoptTableFluids();
        andesiteEnabled=t.getBoolean("Andesite");andesiteMade=t.getLong("AndesiteMade");loadJob(t,r,"AndesiteOut",andesitePending);andesiteWork=Math.max(0,t.getFloat("AndesiteWork"));
        cobbleEnabled=!t.getBoolean("NoCobble");deepslateEnabled=!t.getBoolean("NoDeepslate");refiningEnabled=!t.getBoolean("NoRefining");made=t.getLong("SourceCharges");weave=t.getInt("Weave");
        cobbleRoute=CobbleRoute.GRAVEL_CRUSH;
        for(var route:CobbleRoute.values())if(route.key().equals(t.getString("CobbleRoute")))cobbleRoute=route;
        sourceCatalog=null;
        int[] counts=t.getIntArray("CogCores");driveMultiplier=1;
        cogCoreStacks.forEach(List::clear);
        for(var entry:t.getList("CogCoreItems",Tag.TAG_COMPOUND)){
            var item=ItemStack.parseOptional(r,(CompoundTag)entry);
            int tier=coreTier(item);
            if(tier>=0&&cogCoreStacks.get(tier).size()<CORE_LIMIT[tier])cogCoreStacks.get(tier).add(item.copyWithCount(1));
        }
        for(int i=0;i<cogCores.length;i++){
            int saved=i<counts.length?Math.clamp(counts[i],0,CORE_LIMIT[i]):0;
            cogCores[i]=Math.max(saved,cogCoreStacks.get(i).size());
            while(cogCoreStacks.get(i).size()<cogCores[i])cogCoreStacks.get(i).add(new ItemStack(AdvancedWorksContent.COG_CORES.get(i).get()));
            driveMultiplier+=cogCores[i]*(1<<i);
        }
        cobbleLane.load(t,"Cobble");deepLane.load(t,"Deep");
        washCursor=Math.floorMod(t.getInt("WashCursor"),Math.max(1,table.drawerSlots()));
        loadJob(t,r,"Cobble",cobblePending);loadJob(t,r,"Deep",deepPending);washWork=loadJob(t,r,"Wash",washPending);heatWork=loadJob(t,r,"Heat",heatPending);
        if(t.contains("KilnBay",10)){kilnBay.deserializeNBT(r,t.getCompound("KilnBay"));if(kilnBay.getSlots()!=KILN_BAY)kilnBay.setSize(KILN_BAY);}
        else{for(int i=0;i<KILN_BAY;i++)kilnBay.setStackInSlot(i,ItemStack.EMPTY);heatWork=0;} // a one-pile charge from an older save completes on its next flush
        crafters=t.getInt("Crafters");gridCrafts=t.getLong("GridCrafts");
        for(int i=0;i<GridCrafting.CELLS;i++)craftGrid.setStackInSlot(i,ItemStack.EMPTY);
        for(int i=0;i<CRAFT_OUT;i++)craftOut.setStackInSlot(i,ItemStack.EMPTY);
        if(t.contains("CraftGrid",10)){craftGrid.deserializeNBT(r,t.getCompound("CraftGrid"));if(craftGrid.getSlots()!=GridCrafting.CELLS)craftGrid.setSize(GridCrafting.CELLS);}
        if(t.contains("CraftOut",10)){craftOut.deserializeNBT(r,t.getCompound("CraftOut"));if(craftOut.getSlots()!=CRAFT_OUT)craftOut.setSize(CRAFT_OUT);}
        craftWork=loadJob(t,r,"Craft",craftPending);craftTotal=Math.max(0,t.getFloat("CraftTotal"));craftRuns=t.getInt("CraftRuns");
    }
    @Override public BlockPos workstationPos(){return worldPosition;}
    @Override public int maxActiveWorkers(){return 4;}
    @Override public LeaseResult acquireWorkerLease(UUID id,BlockPos pos,String role){return table.acquireWorkerLease(id,pos,role);}
    @Override public void releaseWorkerLease(UUID id){ingredientSmelting.remove(id);table.releaseWorkerLease(id); }
    @Override public boolean holdsWorkerLease(UUID id){return table.holdsWorkerLease(id);}
    @Override public List<Lease> activeWorkerLeases(){return table.activeWorkerLeases();}
    @Override public long supplyRevision(){return table.supplyRevision();}
    @Override public int countAvailableIngredient(Ingredient in){return table.countAvailableIngredient(in);}
    @Override public int countAvailableFluidMilliBuckets(SizedFluidIngredient in,FluidStack buffer){
        int buffered=buffer!=null&&!buffer.isEmpty()&&in.ingredient().test(buffer)?buffer.getAmount():0;
        return Math.max(buffered+fluids.availableForGolem(in),table.countAvailableFluidMilliBuckets(in,buffer));
    }
    @Override public boolean hasSupplyIngredient(Ingredient in){return table.hasSupplyIngredient(in);}
    @Override public ItemStack tryWithdrawMatching(Predicate<ItemStack> filter,int count){return table.tryWithdrawMatching(filter,count);}
    @Override public ItemStack tryConsumeSupplyIngredient(Ingredient in,int n,boolean rem){return table.tryConsumeSupplyIngredient(in,n,rem);}
    @Override public FluidStack tryConsumeSupplyFluid(SizedFluidIngredient in){
        var fromPool=fluids.consumeForGolem(in);
        return !fromPool.isEmpty()?fromPool:table.tryConsumeSupplyFluid(in);
    }
    @Override public boolean tryDepositOutputsAtomically(List<ItemStack> out){return table.tryDepositOutputsAtomically(out);}
}
