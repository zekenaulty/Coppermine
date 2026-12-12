package dev.mycraft.copperline;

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
public final class AdvancedRefineryEntity extends DryRefinerEntity implements GolemWorkstation, PackedWorkshop.Machine {
    private final ProjectTableEntity table;
    private final RequestedIngredientSmelting ingredientSmelting=new RequestedIngredientSmelting(this);
    public final net.neoforged.neoforge.items.ItemStackHandler meshes=new net.neoforged.neoforge.items.ItemStackHandler(RefineryMesh.SLOTS){
        @Override public int getSlotLimit(int slot){return 1;}
        @Override public boolean isItemValid(int slot,ItemStack s){return RefineryMesh.of(s).ordinal()==slot+1;}
        @Override protected void onContentsChanged(int slot){setChanged();sendData();}
    };
    /** Lava above the 1,000 mB operating charge is spent by the andesite lane. */
    public static final int OPERATING=1000,LAVA_CAPACITY=4000;
    public final FluidTank water=tank(true),lava=tank(false);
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
    private final IFluidHandler fluidPort=new IFluidHandler(){
        public int getTanks(){return 2;}
        public FluidStack getFluidInTank(int i){return i==0?water.getFluid().copy():i==1?lava.getFluid().copy():FluidStack.EMPTY;}
        public int getTankCapacity(int i){return i==0?OPERATING:i==1?LAVA_CAPACITY:0;}
        public boolean isFluidValid(int i,FluidStack s){return i==0?water.isFluidValid(s):i==1&&lava.isFluidValid(s);}
        public int fill(FluidStack s,FluidAction a){return s.getFluid()==Fluids.WATER?water.fill(s,a):lava.fill(s,a);}
        public FluidStack drain(FluidStack s,FluidAction a){return s.getFluid()==Fluids.WATER?water.drain(s,a):lava.drain(s,a);}
        public FluidStack drain(int n,FluidAction a){return !water.isEmpty()?water.drain(n,a):lava.drain(n,a);}
    };
    private final List<ItemStack> cobblePending=new ArrayList<>(),deepPending=new ArrayList<>(),washPending=new ArrayList<>(),heatPending=new ArrayList<>();
    private float cobbleWork,deepWork,washWork,heatWork;
    private int weave;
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
        @Override public boolean isItemValid(int slot,ItemStack s){int n=gridSize();return slot%GridCrafting.MAX<n&&slot/GridCrafting.MAX<n;}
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
        table=new ProjectTableEntity(p,tableState(s)){
            @Override public boolean isRemoved(){return AdvancedRefineryEntity.this.isRemoved();}
            @Override public boolean stillValid(Player player){return net.minecraft.world.Container.stillValidBlockEntity(AdvancedRefineryEntity.this,player);}
            @Override public void setChanged(){super.setChanged();AdvancedRefineryEntity.this.setChanged();}
            @Override public int maxActiveWorkers(){return 4;}
            @Override protected Component getDefaultName(){return Component.literal("Refinery");}
        };
    }
    private FluidTank tank(boolean wet){return new FluidTank(wet?OPERATING:LAVA_CAPACITY,s->s.getFluid()==(wet?Fluids.WATER:Fluids.LAVA)){
        @Override protected void onContentsChanged(){setChanged();sendData();}
    };}
    @Override protected void write(CompoundTag t,HolderLookup.Provider r,boolean packet){super.write(t,r,packet);if(packet)t.putString("PlantStatus",state);}
    @Override protected void read(CompoundTag t,HolderLookup.Provider r,boolean packet){super.read(t,r,packet);if(packet)state=t.getString("PlantStatus");}
    private static BlockState tableState(BlockState s){return ProjectTableContent.BLOCK.get().defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING,s.getValue(DryRefinerBlock.FACING));}
    public ProjectTableEntity table(){return table;}
    public IFluidHandler fluidPort(){return new WorkshopFluidPort(this,fluidPort);}
    @Override public void setLevel(Level l){super.setLevel(l);table.setLevel(l);}
    @Override public void setBlockState(BlockState s){super.setBlockState(s);if(table!=null)table.setBlockState(tableState(s));}
    @Override public float calculateStressApplied(){
        return lastStressApplied=(float)(2*BlockStressValues.getImpact(AllBlocks.MECHANICAL_DRILL.get())
            +2*BlockStressValues.getImpact(AllBlocks.MILLSTONE.get())+4*BlockStressValues.getImpact(AllBlocks.CRUSHING_WHEEL.get())
            +5*BlockStressValues.getImpact(AllBlocks.ENCASED_FAN.get())+crafters*BlockStressValues.getImpact(AllBlocks.MECHANICAL_CRAFTER.get()));
    }
    // ---------------- crafting grid ----------------
    public boolean gridFitted(){return table.hasModule(StationModule.MECHANICAL_CRAFTING);}
    public int crafters(){return crafters;}
    public static int crafterCap(){int n=CopperlineConfig.gridMax();return GridCrafting.crafters(n);}
    /** The grid side: the largest square the crafters fill, up to the configured maximum. 0 without the module. */
    public int gridSize(){return gridFitted()?Math.min(CopperlineConfig.gridMax(),(int)Math.floor(Math.sqrt(crafters))):0;}
    /** The grid a golem may plan with: none while the refinery is not turning. */
    public int workingGridSize(){
        return level==null||getSpeed()==0||isOverStressed()||level.hasNeighborSignal(worldPosition)?0:gridSize();
    }
    /** Take up to {@code n} crafters; returns how many were fitted (0 when full, -1 without the module). */
    public int feedCrafters(int n){
        if(!gridFitted())return -1;
        int fit=Math.max(0,Math.min(n,crafterCap()-crafters));if(fit==0)return 0;
        crafters+=fit;restress();return fit;
    }
    /** Give one crafter back, unless the cells it would take away still hold items. */
    public boolean removeCrafter(){
        if(crafters==0)return false;
        int after=Math.min(CopperlineConfig.gridMax(),(int)Math.floor(Math.sqrt(crafters-1)));
        for(int i=0;i<GridCrafting.CELLS;i++)if((i%GridCrafting.MAX>=after||i/GridCrafting.MAX>=after)&&!craftGrid.getStackInSlot(i).isEmpty())return false;
        crafters--;restress();return true;
    }
    private void restress(){setChanged();sendData();if(hasNetwork())getOrCreateNetwork().updateStressFor(this,calculateStressApplied());}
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
        gridCrafts+=craftRuns;craftRuns=0;craftTotal=0;setChanged();sendData();
    }
    private boolean gridEmpty(){
        for(int i=0;i<GridCrafting.CELLS;i++)if(!craftGrid.getStackInSlot(i).isEmpty())return false;
        for(int i=0;i<CRAFT_OUT;i++)if(!craftOut.getStackInSlot(i).isEmpty())return false;
        return craftPending.isEmpty();
    }
    public String status(){return state;}
    public long sourceCharges(){return made;}
    @Override public boolean canResetMachine(){return table.canResetMachine()&&water.isEmpty()&&lava.isEmpty()&&cobblePending.isEmpty()&&deepPending.isEmpty()&&washPending.isEmpty()&&heatPending.isEmpty()&&andesitePending.isEmpty()&&kilnStacks()==0&&trayEmpty()&&gridEmpty();}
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
    @Override public boolean isFactoryDefault(){return canResetMachine()&&table.isFactoryDefault()&&noMeshes()&&made==0&&weave==0&&cobbleWork==0&&deepWork==0&&cobbleEnabled&&deepslateEnabled&&refiningEnabled&&!andesiteEnabled&&andesiteWork==0&&andesiteMade==0&&crafters==0;}
    @Override public void resetMachine(ServerPlayer p){
        if(!canResetMachine())return;table.resetMachine(p);for(int i=0;i<meshes.getSlots();i++){var mesh=meshes.extractItem(i,1,false);if(!mesh.isEmpty())p.getInventory().placeItemBackInInventory(mesh);}
        for(int left=crafters;left>0;left-=64)p.getInventory().placeItemBackInInventory(AllBlocks.MECHANICAL_CRAFTER.asStack(Math.min(64,left)));
        crafters=0;gridCrafts=0;restress();
        cobbleWork=deepWork=washWork=heatWork=andesiteWork=0;made=andesiteMade=0;weave=0;cobbleEnabled=deepslateEnabled=refiningEnabled=true;andesiteEnabled=false;setChanged();sendData();
    }
    public boolean noMeshes(){for(int i=0;i<meshes.getSlots();i++)if(!meshes.getStackInSlot(i).isEmpty())return false;return true;}
    public int heatTicks(){return Math.max(1,(int)Math.ceil(KilnFanHeat.ticks()*32f/Math.max(1,Math.abs(getSpeed()))));}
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
    @Override public boolean addToGoggleTooltip(List<Component> lines,boolean sneak){super.addToGoggleTooltip(lines,sneak);lines.add(Component.literal("Advanced Refinery · "+state));lines.add(Component.literal("Water "+water.getFluidAmount()+" / Lava "+lava.getFluidAmount()+" mB · Heat charge "+heatTicks()+" ticks"));
        if(andesiteEnabled)lines.add(Component.literal(lava.getFluidAmount()>OPERATING?"Andesite · "+andesiteMade+" made":"Andesite · add lava above "+OPERATING+" mB"));return true;}

    private StandardProcessingRecipe<?> recipe(AllRecipeTypes kind,ItemStack in){
        for(var holder:level.getRecipeManager().getAllRecipesFor(kind.getType()))
            if(holder.value() instanceof StandardProcessingRecipe<?> r&&r.getIngredients().size()==1&&r.getIngredients().getFirst().test(in)&&AllRecipeTypes.CAN_BE_AUTOMATED.test(holder))return r;
        return null;
    }
    private static List<ItemStack> clean(List<ItemStack> list){return list.stream().filter(s->!s.isEmpty()).map(ItemStack::copy).toList();}
    private float sourceWork(boolean deep){
        float w=deep?CrucibleCore.DEEPSLATE.workRequired():CrucibleCore.NONE.workRequired();
        for(var input:deep?List.of(new ItemStack(Items.COBBLED_DEEPSLATE)):List.of(new ItemStack(Items.COBBLESTONE),new ItemStack(Items.SAND),new ItemStack(Items.GRAVEL))){
            var r=recipe(input.is(Items.GRAVEL)||deep?AllRecipeTypes.CRUSHING:AllRecipeTypes.MILLING,input);
            if(r==null)return Float.POSITIVE_INFINITY;
            w+=Math.max(1,r.getProcessingDuration())*12.5f;
        }
        return w;
    }
    private List<ItemStack> rollSource(boolean deep){
        var result=new ArrayList<ItemStack>();
        if(deep){var r=recipe(AllRecipeTypes.CRUSHING,new ItemStack(Items.COBBLED_DEEPSLATE));if(r!=null)result.addAll(r.rollResults(level.random));return clean(result);}
        var feed=new ItemStack(Items.COBBLESTONE);
        for(int stage=0;stage<3;stage++){
            var r=recipe(stage==2?AllRecipeTypes.CRUSHING:AllRecipeTypes.MILLING,feed);if(r==null){result.add(feed);break;}
            if(stage==2){
                int slots=meshes.getSlots();
                for(int n=0;n<slots;n++){int slot=Math.floorMod(weave++,slots);var mesh=meshes.getStackInSlot(slot);if(mesh.isEmpty())continue;
                    var sift=SiftingRecipe.find(level,feed,mesh);if(sift.isPresent())result.addAll(sift.get().value().roll(level.random));break;}
            }
            var products=r.rollResults(level.random);
            if(stage==2){result.addAll(products);break;}
            Item next=stage==0?Items.SAND:Items.GRAVEL;boolean passed=false;
            for(var s:products){if(!passed&&s.is(next)){feed=s.copyWithCount(1);passed=true;if(s.getCount()>1)result.add(s.copyWithCount(s.getCount()-1));}else result.add(s);}
            if(!passed)break;
        }
        return clean(result);
    }
    private boolean flush(List<ItemStack> stock){if(stock.isEmpty())return true;if(!table.tryDepositOutputsAtomically(stock))return false;stock.clear();return true;}
    private void source(boolean deep,float speed){
        var pending=deep?deepPending:cobblePending;if(!flush(pending))return;
        if(deep?!deepslateEnabled:!cobbleEnabled)return;
        float required=sourceWork(deep),work=(deep?deepWork:cobbleWork)+speed;
        if(work>=required){pending.addAll(rollSource(deep));work=0;made++;flush(pending);}
        if(deep)deepWork=work;else cobbleWork=work;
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
        if(!wanted||lava.getFluidAmount()>LAVA_CAPACITY-1000)return;
        if(table.transformSupply(List.of(Ingredient.of(Items.LAVA_BUCKET)),List.of(),false))
            lava.fill(new FluidStack(Fluids.LAVA,1000),IFluidHandler.FluidAction.EXECUTE);
    }
    private void andesite(float speed){
        if(!flush(andesitePending)||!andesiteEnabled)return;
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
        flush(andesitePending);setChanged();
    }
    private void pack(){
        // Follow only the line's explicit consolidation recipes; never spend the player's pinned grid.
        for(var holder:level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)){
            String id=holder.id().getPath();if(!holder.id().getNamespace().equals("mycraft")||!(id.startsWith("packing/")&&(id.contains("fines_pile")||id.contains("grain_pile"))
                ||Set.of("quarry_redstone","glowstone_dust_from_luminous_grit","quartz_from_quartz_chips","lapis_from_concentrate","clay_ball_from_dust").contains(id)))continue;
            var r=holder.value();var out=r.getResultItem(level.registryAccess());
            if(!out.isEmpty())table.transformSupply(r.getIngredients(),List.of(out),false);
        }
    }
    private void wash(float speed){
        if(!washPending.isEmpty()){
            washWork=Math.max(0,washWork-speed*4/32);if(washWork==0)flush(washPending);return;
        }
        for(int i=0;i<table.drawerSlots();i++){
            var s=table.drawerPreview(ProjectTableEntity.GRID+i);if(s.isEmpty())continue;
            var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem());if(!id.getNamespace().equals("mycraft")||!id.getPath().endsWith("_fines_pile"))continue;
            var r=recipe(AllRecipeTypes.SPLASHING,s);if(r==null)continue;
            if(!table.transformSupply(List.of(Ingredient.of(s.getItem())),List.of(),false))continue;
            washPending.addAll(clean(r.rollResults(level.random)));washWork=HydraulicWashingChamberEntity.requiredExposures(1);return;
        }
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
                    var taken=table.withdrawDrawer(ProjectTableEntity.GRID+i,Math.min(units,max),false);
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
            var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem());if(!id.getNamespace().equals("mycraft")||!id.getPath().startsWith("washed_")||!id.getPath().endsWith("_pile"))continue;
            if(KilnFanHeat.find(level,s)==null)continue;
            // One drawer group can fill several bay slots, a full stack each.
            while(slot<KILN_BAY&&loadKiln(slot,table.withdrawDrawer(ProjectTableEntity.GRID+i,s.getMaxStackSize(),false)))slot++;
        }
        if(slot==0)return false;
        heatWork=KilnFanHeat.ticks();setChanged();return true;
    }
    private void heat(float speed,boolean refining){
        flushTray();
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
        if(level.getGameTime()%4==0)catchItems();
        if(level.hasNeighborSignal(worldPosition)){state="Paused by redstone";setActive(false);return;}
        float speed=Math.abs(getSpeed());if(speed==0||isOverStressed()){state="Connect a working shaft";setActive(false);return;}
        craftTick(speed); // the crafters need rotation, not the reservoirs
        if(level.getGameTime()%20==0)drawLavaBuckets();
        if(water.getFluidAmount()<1000||lava.getFluidAmount()<1000){state="Fill water and lava reservoirs";setActive(false);return;}
        source(false,speed);source(true,speed);andesite(speed);
        if(refiningEnabled){if(level.getGameTime()%10==0)pack();wash(speed);}
        // The kiln also serves the player's tray and golem orders when refining is switched off.
        if(refiningEnabled||trayWaiting()||ingredientSmelting.pending()||kilnStacks()>0||!trayPending.isEmpty()||!heatPending.isEmpty())heat(speed,refiningEnabled);
        state=(!cobblePending.isEmpty()||!deepPending.isEmpty()||heatWork==0&&!heatPending.isEmpty()||washWork==0&&!washPending.isEmpty())?"Drawer full · fit more Barrel Drawers":"Refining · "+Math.round(speed)+" RPM";
        setActive(cobbleEnabled||deepslateEnabled||refiningEnabled);setChanged();
        if(level.getGameTime()%20==0)sendData();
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
    @Override protected void writeModule(CompoundTag t,HolderLookup.Provider r){
        if(table==null)return;
        if(!table.isFactoryDefault()||!table.activeWorkerLeases().isEmpty())t.put("SharedTable",table.saveCustomOnly(r));
        if(!water.isEmpty())t.put("Water",water.writeToNBT(r,new CompoundTag()));if(!lava.isEmpty())t.put("Lava",lava.writeToNBT(r,new CompoundTag()));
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
        if(made!=0)t.putLong("SourceCharges",made);if(weave!=0)t.putInt("Weave",weave);
        saveJob(t,r,"Cobble",cobblePending,cobbleWork);saveJob(t,r,"Deep",deepPending,deepWork);saveJob(t,r,"Wash",washPending,washWork);saveJob(t,r,"Heat",heatPending,heatWork);
        if(kilnStacks()>0)t.put("KilnBay",kilnBay.serializeNBT(r));
        if(crafters>0)t.putInt("Crafters",crafters);if(gridCrafts>0)t.putLong("GridCrafts",gridCrafts);
        if(!gridEmpty()){t.put("CraftGrid",craftGrid.serializeNBT(r));t.put("CraftOut",craftOut.serializeNBT(r));}
        saveJob(t,r,"Craft",craftPending,craftWork);if(craftTotal>0)t.putFloat("CraftTotal",craftTotal);if(craftRuns>0)t.putInt("CraftRuns",craftRuns);
    }
    private void saveJob(CompoundTag t,HolderLookup.Provider r,String key,List<ItemStack> stock,float work){
        if(work>0)t.putFloat(key+"Work",work);if(!stock.isEmpty()){var list=new ListTag();for(var s:stock)list.add(s.save(r));t.put(key+"Products",list);}
    }
    private float loadJob(CompoundTag t,HolderLookup.Provider r,String key,List<ItemStack> stock){stock.clear();for(var tag:t.getList(key+"Products",Tag.TAG_COMPOUND)){var s=ItemStack.parseOptional(r,(CompoundTag)tag);if(!s.isEmpty())stock.add(s);}return Math.max(0,t.getFloat(key+"Work"));}
    @Override protected void readModule(CompoundTag t,HolderLookup.Provider r){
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
        water.readFromNBT(r,t.getCompound("Water"));lava.readFromNBT(r,t.getCompound("Lava"));
        andesiteEnabled=t.getBoolean("Andesite");andesiteMade=t.getLong("AndesiteMade");loadJob(t,r,"AndesiteOut",andesitePending);andesiteWork=Math.max(0,t.getFloat("AndesiteWork"));
        cobbleEnabled=!t.getBoolean("NoCobble");deepslateEnabled=!t.getBoolean("NoDeepslate");refiningEnabled=!t.getBoolean("NoRefining");made=t.getLong("SourceCharges");weave=t.getInt("Weave");
        cobbleWork=loadJob(t,r,"Cobble",cobblePending);deepWork=loadJob(t,r,"Deep",deepPending);washWork=loadJob(t,r,"Wash",washPending);heatWork=loadJob(t,r,"Heat",heatPending);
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
    @Override public int countAvailableFluidMilliBuckets(SizedFluidIngredient in,FluidStack buffer){return table.countAvailableFluidMilliBuckets(in,buffer);}
    @Override public boolean hasSupplyIngredient(Ingredient in){return table.hasSupplyIngredient(in);}
    @Override public ItemStack tryWithdrawMatching(Predicate<ItemStack> filter,int count){return table.tryWithdrawMatching(filter,count);}
    @Override public ItemStack tryConsumeSupplyIngredient(Ingredient in,int n,boolean rem){return table.tryConsumeSupplyIngredient(in,n,rem);}
    @Override public FluidStack tryConsumeSupplyFluid(SizedFluidIngredient in){return table.tryConsumeSupplyFluid(in);}
    @Override public boolean tryDepositOutputsAtomically(List<ItemStack> out){return table.tryDepositOutputsAtomically(out);}
}
