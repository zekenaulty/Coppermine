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
    public final net.neoforged.neoforge.items.ItemStackHandler meshes=new net.neoforged.neoforge.items.ItemStackHandler(3){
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
            +5*BlockStressValues.getImpact(AllBlocks.ENCASED_FAN.get()));
    }
    public String status(){return state;}
    public long sourceCharges(){return made;}
    @Override public boolean canResetMachine(){return table.canResetMachine()&&water.isEmpty()&&lava.isEmpty()&&cobblePending.isEmpty()&&deepPending.isEmpty()&&washPending.isEmpty()&&heatPending.isEmpty()&&andesitePending.isEmpty()&&kilnStacks()==0;}
    public int kilnStacks(){int n=0;for(int i=0;i<KILN_BAY;i++)if(!kilnBay.getStackInSlot(i).isEmpty())n++;return n;}
    public int kilnItems(){int n=0;for(int i=0;i<KILN_BAY;i++)n+=kilnBay.getStackInSlot(i).getCount();return n;}
    /** Remaining fraction of the current kiln batch, 0..1000. */
    public int kilnProgress(){int total=KilnFanHeat.ticks();return kilnStacks()==0?0:(int)Math.max(0,Math.min(1000,1000-1000L*Math.round(heatWork)/total));}
    @Override public boolean isFactoryDefault(){return canResetMachine()&&table.isFactoryDefault()&&meshes.getStackInSlot(0).isEmpty()&&meshes.getStackInSlot(1).isEmpty()&&meshes.getStackInSlot(2).isEmpty()&&made==0&&weave==0&&cobbleWork==0&&deepWork==0&&cobbleEnabled&&deepslateEnabled&&refiningEnabled&&!andesiteEnabled&&andesiteWork==0&&andesiteMade==0;}
    @Override public void resetMachine(ServerPlayer p){
        if(!canResetMachine())return;table.resetMachine(p);for(int i=0;i<3;i++){var mesh=meshes.extractItem(i,1,false);if(!mesh.isEmpty())p.getInventory().placeItemBackInInventory(mesh);}
        cobbleWork=deepWork=washWork=heatWork=andesiteWork=0;made=andesiteMade=0;weave=0;cobbleEnabled=deepslateEnabled=refiningEnabled=true;andesiteEnabled=false;setChanged();sendData();
    }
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
                for(int n=0;n<3;n++){int slot=Math.floorMod(weave++,3);var mesh=meshes.getStackInSlot(slot);if(mesh.isEmpty())continue;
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
        kilnBay.setStackInSlot(slot,stack);return true;
    }
    /** Fill the empty bay: every golem charge first, in full stacks across as many slots as they need, then washed piles. */
    private boolean loadBatch(){
        int slot=board();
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
    private void heat(float speed){
        // Finished products wait here for drawer space; the bay stays free for the next batch.
        if(!heatPending.isEmpty()&&!flush(heatPending))return;
        if(kilnStacks()==0){loadBatch();return;}
        // Late orders board a batch still in its first half instead of waiting a whole cycle; the charge restarts.
        int cycle=KilnFanHeat.ticks();
        if(heatWork>cycle/2f&&level.getGameTime()%5==0){int before=kilnStacks();if(board()>before)heatWork=cycle;}
        heatWork=Math.max(0,heatWork-speed/32);if(heatWork>0)return;
        for(int i=0;i<KILN_BAY;i++){
            var s=kilnBay.getStackInSlot(i);if(s.isEmpty())continue;
            var job=KilnFanHeat.find(level,s);
            if(job==null)heatPending.add(s.copy()); // a datapack change: return the stock unchanged
            else{
                int total=job.output().getCount()*s.getCount(),max=job.output().getMaxStackSize();
                for(;total>0;total-=max)heatPending.add(job.output().copyWithCount(Math.min(max,total)));
            }
            kilnBay.setStackInSlot(i,ItemStack.EMPTY);
        }
        flush(heatPending);setChanged();
    }
    @Override public void tick(){
        super.tick();if(level==null||level.isClientSide||isRemoved())return;
        if(level.hasNeighborSignal(worldPosition)){state="Paused by redstone";setActive(false);return;}
        float speed=Math.abs(getSpeed());if(speed==0||isOverStressed()){state="Connect a working shaft";setActive(false);return;}
        if(level.getGameTime()%20==0)drawLavaBuckets();
        if(water.getFluidAmount()<1000||lava.getFluidAmount()<1000){state="Fill water and lava reservoirs";setActive(false);return;}
        source(false,speed);source(true,speed);andesite(speed);
        if(refiningEnabled){if(level.getGameTime()%10==0)pack();wash(speed);heat(speed);}
        state=(!cobblePending.isEmpty()||!deepPending.isEmpty()||heatWork==0&&!heatPending.isEmpty()||washWork==0&&!washPending.isEmpty())?"Drawer full · fit more Barrel Drawers":"Refining · "+Math.round(speed)+" RPM";
        setActive(cobbleEnabled||deepslateEnabled||refiningEnabled);setChanged();
        if(level.getGameTime()%20==0)sendData();
    }
    @Override protected void writeModule(CompoundTag t,HolderLookup.Provider r){
        if(table==null)return;
        if(!table.isFactoryDefault()||!table.activeWorkerLeases().isEmpty())t.put("SharedTable",table.saveCustomOnly(r));
        if(!water.isEmpty())t.put("Water",water.writeToNBT(r,new CompoundTag()));if(!lava.isEmpty())t.put("Lava",lava.writeToNBT(r,new CompoundTag()));
        if(!meshes.getStackInSlot(0).isEmpty()||!meshes.getStackInSlot(1).isEmpty()||!meshes.getStackInSlot(2).isEmpty())t.put("Meshes",meshes.serializeNBT(r));
        if(andesiteEnabled)t.putBoolean("Andesite",true);if(andesiteWork>0)t.putFloat("AndesiteWork",andesiteWork);if(andesiteMade!=0)t.putLong("AndesiteMade",andesiteMade);
        saveJob(t,r,"AndesiteOut",andesitePending,0);
        if(!cobbleEnabled)t.putBoolean("NoCobble",true);if(!deepslateEnabled)t.putBoolean("NoDeepslate",true);if(!refiningEnabled)t.putBoolean("NoRefining",true);
        if(made!=0)t.putLong("SourceCharges",made);if(weave!=0)t.putInt("Weave",weave);
        saveJob(t,r,"Cobble",cobblePending,cobbleWork);saveJob(t,r,"Deep",deepPending,deepWork);saveJob(t,r,"Wash",washPending,washWork);saveJob(t,r,"Heat",heatPending,heatWork);
        if(kilnStacks()>0)t.put("KilnBay",kilnBay.serializeNBT(r));
    }
    private void saveJob(CompoundTag t,HolderLookup.Provider r,String key,List<ItemStack> stock,float work){
        if(work>0)t.putFloat(key+"Work",work);if(!stock.isEmpty()){var list=new ListTag();for(var s:stock)list.add(s.save(r));t.put(key+"Products",list);}
    }
    private float loadJob(CompoundTag t,HolderLookup.Provider r,String key,List<ItemStack> stock){stock.clear();for(var tag:t.getList(key+"Products",Tag.TAG_COMPOUND)){var s=ItemStack.parseOptional(r,(CompoundTag)tag);if(!s.isEmpty())stock.add(s);}return Math.max(0,t.getFloat(key+"Work"));}
    @Override protected void readModule(CompoundTag t,HolderLookup.Provider r){
        ingredientSmelting.clear();table.loadAdditional(t.getCompound("SharedTable"),r);if(t.contains("Meshes",10))meshes.deserializeNBT(r,t.getCompound("Meshes"));else meshes.setSize(3);
        water.readFromNBT(r,t.getCompound("Water"));lava.readFromNBT(r,t.getCompound("Lava"));
        andesiteEnabled=t.getBoolean("Andesite");andesiteMade=t.getLong("AndesiteMade");loadJob(t,r,"AndesiteOut",andesitePending);andesiteWork=Math.max(0,t.getFloat("AndesiteWork"));
        cobbleEnabled=!t.getBoolean("NoCobble");deepslateEnabled=!t.getBoolean("NoDeepslate");refiningEnabled=!t.getBoolean("NoRefining");made=t.getLong("SourceCharges");weave=t.getInt("Weave");
        cobbleWork=loadJob(t,r,"Cobble",cobblePending);deepWork=loadJob(t,r,"Deep",deepPending);washWork=loadJob(t,r,"Wash",washPending);heatWork=loadJob(t,r,"Heat",heatPending);
        if(t.contains("KilnBay",10)){kilnBay.deserializeNBT(r,t.getCompound("KilnBay"));if(kilnBay.getSlots()!=KILN_BAY)kilnBay.setSize(KILN_BAY);}
        else{for(int i=0;i<KILN_BAY;i++)kilnBay.setStackInSlot(i,ItemStack.EMPTY);heatWork=0;} // a one-pile charge from an older save completes on its next flush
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
