package dev.mycraft.copperline;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.kinetics.deployer.ItemApplicationRecipe;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import com.simibubi.create.content.processing.recipe.HeatCondition;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import com.simibubi.create.content.processing.sequenced.SequencedAssemblyRecipe;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * One golem for the whole bench: mixing, pressing and compacting (with item application, deploying and,
 * with a saw, cutting) in Process mode; ordinary crafting-table recipes in Crafting mode; Sequenced Assembly in
 * Assembly mode. A tool slot takes an axe (wears) or a Mechanical Saw (does not) for stripping logs. Its own
 * Stone Crucible fires lava buckets, its basin holds 4,000 mB, and parts it makes for itself stay in its own
 * buffer: only finished targets go to the workstation.
 */
public final class ArtisanGolemEntity extends AbstractMechanicalGolemEntity {
    public enum Mode{PROCESS,CRAFTING,ASSEMBLY;
        public String label(){return switch(this){case PROCESS->"Process";case CRAFTING->"Crafting";case ASSEMBLY->"Assembly";};}}
    public static final int TANK=4000, ASSEMBLY_STEP=AssemblyGolemEntity.WORK_PER_STEP;

    public final FluidTank tank=new FluidTank(TANK){@Override protected void onContentsChanged(){setChanged();sendData();}};
    public final ItemStackHandler tool=new ItemStackHandler(1){
        @Override public int getSlotLimit(int slot){return 1;}
        @Override public boolean isItemValid(int slot,ItemStack s){return isTool(s);}
        @Override protected void onContentsChanged(int slot){setChanged();sendData();}
    };
    private final ProjectTableEntity buffer;
    private Mode mode=Mode.PROCESS;
    private ItemStack target=ItemStack.EMPTY;
    private ResourceLocation chosen;
    private final List<ItemStack> products=new ArrayList<>();
    private boolean committed;
    private float remaining,total;
    private long batches;
    private String state="Choose an output from JEI";

    public ArtisanGolemEntity(BlockPos p,BlockState s){
        super(ArtisanGolemContent.ENTITY.get(),p,s);
        buffer=new ProjectTableEntity(p,ProjectTableContent.BLOCK.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,net.minecraft.core.Direction.NORTH)){
            @Override public boolean isRemoved(){return ArtisanGolemEntity.this.isRemoved();}
            @Override public boolean stillValid(Player player){return net.minecraft.world.Container.stillValidBlockEntity(ArtisanGolemEntity.this,player);}
            @Override public void setChanged(){super.setChanged();ArtisanGolemEntity.this.setChanged();}
            @Override protected Component getDefaultName(){return Component.translatable("gui.mycraft.artisan.buffer");}
        };
    }
    @Override public void setLevel(Level l){super.setLevel(l);buffer.setLevel(l);}
    public ProjectTableEntity buffer(){return buffer;}
    public static boolean isTool(ItemStack s){return s.getItem() instanceof AxeItem||isSaw(s);}
    static boolean isSaw(ItemStack s){return AllBlocks.MECHANICAL_SAW.isIn(s);}
    public ItemStack fittedTool(){return tool.getStackInSlot(0);}
    public boolean strips(){return isTool(fittedTool());}
    public Mode mode(){return mode;}
    public ItemStack target(){return target.copy();}
    public String status(){return state;}
    public long batches(){return batches;}
    public int progress(){return !committed||total<=0?0:Math.clamp(Math.round(1000*(1-remaining/total)),0,1000);}
    @Override public String workerRole(){return "artisan";}
    public Component menuTitle(){return Component.translatable("block.mycraft.artisan_golem");}
    @Override public Component quickStatus(){return Component.literal(menuTitle().getString()+" · "+mode.label()+" · "+state);}
    // The three golems it replaces, in one body.
    @Override public float calculateStressApplied(){
        return lastStressApplied=(float)(BlockStressValues.getImpact(AllBlocks.MECHANICAL_MIXER.get())+BlockStressValues.getImpact(AllBlocks.MECHANICAL_PRESS.get())+GolemContent.ASSEMBLY_GOLEM_STRESS);
    }

    // ---------------- recipe choice ----------------
    /** Recipe ids for the current target in the current mode. */
    public List<ResourceLocation> recipes(){
        if(!(level instanceof ServerLevel sl)||target.isEmpty())return List.of();
        var out=new ArrayList<ResourceLocation>();
        if(mode==Mode.ASSEMBLY){for(var h:SequencedAssemblyHelper.findRecipesForProduct(sl,target.getItem()))out.add(h.id());return out;}
        for(var p:WorkshopPlanner.producersFor(sl,target.getItem())){
            boolean fits=mode==Mode.CRAFTING?p.kind()==WorkshopPlanner.Kind.CRAFT
                    :(p.kind()==WorkshopPlanner.Kind.PROCESS&&supported(p))||p.kind()==WorkshopPlanner.Kind.STRIP||p.kind()==WorkshopPlanner.Kind.LAVA;
            if(fits)out.add(p.id());
        }
        out.sort(Comparator.comparing(ResourceLocation::toString));
        return out;
    }
    // Immutable lists throw on contains(null): a newly placed golem has no target or chosen recipe yet.
    public ResourceLocation selected(){var list=recipes();if(chosen!=null&&list.contains(chosen))return chosen;return list.isEmpty()?null:list.getFirst();}
    public void select(ItemStack sample,ResourceLocation recipe){
        clearIngredientPreparation();target=sample.isEmpty()?ItemStack.EMPTY:sample.copyWithCount(1);chosen=recipe;
        // Pick the first mode that can make it, so a JEI drop "just works".
        if(!target.isEmpty()&&recipes().isEmpty())for(var m:Mode.values()){mode=m;if(!recipes().isEmpty())break;}
        chosen=selected();setChanged();sendData();
    }
    public void cycle(int delta){var list=recipes();if(list.isEmpty())return;clearIngredientPreparation();int i=Math.max(0,list.indexOf(selected()));chosen=list.get(Math.floorMod(i+delta,list.size()));setChanged();sendData();}
    public void nextMode(){clearIngredientPreparation();mode=Mode.values()[(mode.ordinal()+1)%Mode.values().length];chosen=selected();setChanged();sendData();}
    public boolean editable(ServerPlayer p){return !isRemoved()&&p.containerMenu instanceof ArtisanGolemMenu m&&m.golem()==this&&p.canInteractWithBlock(worldPosition,0)&&IntegrationContent.mayModify(p,worldPosition,net.minecraft.world.InteractionHand.MAIN_HAND);}

    // ---------------- abilities ----------------
    private static final Set<String> TYPES=Set.of("mixing","pressing","compacting","item_application","deploying","cutting");
    private boolean supported(WorkshopPlanner.Producer p){
        var holder=p.holder();if(holder==null)return false;
        var key=net.minecraft.core.registries.BuiltInRegistries.RECIPE_TYPE.getKey(holder.value().getType());
        if(key==null||!key.getNamespace().equals("create")||!TYPES.contains(key.getPath()))return false;
        // A deployer that keeps its held item would need the item back; the bench consumes what it applies.
        return !(holder.value() instanceof ItemApplicationRecipe a&&a.shouldKeepHeldItem());
    }
    private HeatLevel heatLevel(GolemWorkstation ws){
        HeatLevel best=HeatLevel.NONE;
        for(var pos:List.of(worldPosition.below(),ws.workstationPos().below())){
            if(!level.isLoaded(pos))continue;HeatLevel h=level.getBlockEntity(pos) instanceof SolarHeatReceiverEntity solar&&!solar.isPaused()?solar.heatLevel():BasinBlockEntity.getHeatLevelOf(level.getBlockState(pos));
            if(h.ordinal()>best.ordinal())best=h;
        }return best;
    }
    private boolean needsSaw(WorkshopPlanner.Producer p){return p.holder()!=null&&p.holder().value().getType()==AllRecipeTypes.CUTTING.getType();}
    @Override protected boolean runsNative(WorkshopPlanner.Producer p,GolemWorkstation ws){
        return switch(p.kind()){
            case STRIP->strips();
            case LAVA->true;
            case PROCESS->supported(p)&&(!needsSaw(p)||isSaw(fittedTool()))
                    &&p.holder().value() instanceof ProcessingRecipe<?,?> r&&r.getRequiredHeat().testBlazeBurner(heatLevel(ws));
            default->false;
        };
    }
    private static Item bucketFor(Fluid f){return f==Fluids.LAVA?Items.LAVA_BUCKET:f==Fluids.WATER?Items.WATER_BUCKET:null;}
    /** Which fluid an ingredient wants, among those this basin can draw from buckets. */
    private static Fluid fluidOf(SizedFluidIngredient f){
        for(var fluid:List.of(Fluids.LAVA,Fluids.WATER))if(f.ingredient().test(new FluidStack(fluid,f.amount())))return fluid;
        return null;
    }
    private List<Ingredient> bucketsFor(List<SizedFluidIngredient> fluids){
        var out=new ArrayList<Ingredient>();
        for(var f:fluids){
            var fluid=fluidOf(f);if(fluid==null)return null;
            var held=tank.getFluid();
            if(!held.isEmpty()&&held.getFluid()!=fluid)return null; // one basin, one fluid at a time
            int have=held.isEmpty()?0:held.getAmount();
            for(int need=f.amount()-have;need>0;need-=1000)out.add(Ingredient.of(bucketFor(fluid)));
        }
        return out;
    }
    @Override protected List<Ingredient> fluidNeeds(WorkshopPlanner.Producer p){return p.fluids().isEmpty()?List.of():bucketsFor(p.fluids());}
    /** Empty filled buckets from stock into the basin until {@code fluids} are covered. */
    private boolean topUp(WorkshopPlanner.Stock stock,List<SizedFluidIngredient> fluids,boolean simulate){
        fillFromReach(fluids);
        var buckets=bucketsFor(fluids);if(buckets==null)return false;if(buckets.isEmpty())return true;
        if(tank.getFluidAmount()+1000*buckets.size()>TANK||!stock.transform(buckets,List.of(),true))return false;
        if(simulate)return true;
        if(!stock.transform(buckets,List.of(),false))return false;
        var fluid=fluidOf(fluids.getFirst());
        tank.fill(new FluidStack(fluid,1000*buckets.size()),IFluidHandler.FluidAction.EXECUTE);
        return true;
    }
    /** Draw recipe fluids into the basin from a Spring or tank in reach before reaching for filled buckets. */
    private void fillFromReach(List<SizedFluidIngredient> fluids){
        if(fluids.isEmpty()||level==null||level.getGameTime()%10!=0)return;
        GolemReach reach=null;
        for(var f:fluids){
            var fluid=fluidOf(f);if(fluid==null)continue;
            var held=tank.getFluid();if(!held.isEmpty()&&held.getFluid()!=fluid)continue;
            int need=Math.min(f.amount()-held.getAmount(),TANK-tank.getFluidAmount());if(need<=0)continue;
            if(reach==null)reach=reach(null);
            var got=reach.drain(fluid,need);if(!got.isEmpty())tank.fill(got,IFluidHandler.FluidAction.EXECUTE);
        }
    }
    private void drain(List<SizedFluidIngredient> fluids){for(var f:fluids)tank.drain(f.amount(),IFluidHandler.FluidAction.EXECUTE);}
    private void wearTool(WorkshopPlanner.Producer p){
        if(p.kind()!=WorkshopPlanner.Kind.STRIP)return;
        var t=fittedTool();if(t.isEmpty()||isSaw(t))return;
        var worn=t.copy();worn.hurtAndBreak(1,(ServerLevel)level,null,i->{});
        tool.setStackInSlot(0,worn.isEmpty()?ItemStack.EMPTY:worn);
    }

    // ---------------- stock: own buffer first, then the workstation ----------------
    @Override protected WorkshopPlanner.Stock stock(GolemWorkstation ws){
        var table=ProjectTableEntity.at(level,ws.workstationPos());if(table==null)return null;
        return new WorkshopPlanner.Stock(){
            public ProjectTableEntity view(){return ProjectTableEntity.mergedView(buffer,table);}
            public boolean transform(List<Ingredient> ins,List<ItemStack> outs,boolean simulate){
                // Split each position to the buffer while it has a matching unit, the rest to the workstation.
                for(int attempt=0;attempt<3;attempt++){
                    var fromBuffer=new ArrayList<Ingredient>();var fromTable=new ArrayList<Ingredient>();
                    var taken=new HashMap<Ingredient,Integer>();
                    for(var in:ins){
                        int used=taken.getOrDefault(in,0);
                        boolean useBuffer=attempt==0?buffer.countAvailableIngredient(in)>used:attempt==2;
                        if(useBuffer){fromBuffer.add(in);taken.merge(in,1,Integer::sum);}else fromTable.add(in);
                    }
                    if(buffer.transformSupply(fromBuffer,outs,true)&&table.transformSupply(fromTable,List.of(),true)){
                        if(simulate)return true;
                        return buffer.transformSupply(fromBuffer,outs,false)&&table.transformSupply(fromTable,List.of(),false);
                    }
                }
                return false;
            }
        };
    }
    @Override protected long stockRevision(){return buffer.supplyRevision()*31;}
    @Override protected boolean commitStep(ServerLevel sl,WorkshopPlanner.Stock stock,WorkshopPlanner.Producer p,List<Ingredient> demand){
        if(p.kind()==WorkshopPlanner.Kind.STRIP&&!strips())return false;
        if(!WorkshopPlanner.improves(stock.view(),demand,p.inputs(),p.outputs()))return false;
        if(!p.fluids().isEmpty()&&!topUp(stock,p.fluids(),false))return false;
        for(var f:p.fluids())if(tank.getFluidAmount()<f.amount())return false;
        if(!stock.transform(p.inputs(),p.roll(sl),false))return false;
        drain(p.fluids());wearTool(p);return true;
    }
    @Override protected void stageForKiln(GolemWorkstation ws,Ingredient input){
        // The kiln fires whole stacks in one batch, so hand over up to four stacks while the drawer runs low.
        var table=ProjectTableEntity.at(level,ws.workstationPos());if(table==null)return;
        int stack=input.getItems().length>0?input.getItems()[0].getMaxStackSize():1;
        if(table.countAvailableIngredient(input)>=stack)return;
        for(int moves=0;moves<4;moves++){
            int n=Math.min(stack,buffer.countAvailableIngredient(input));if(n<=0)return;
            var moved=buffer.tryConsumeSupplyIngredient(input,n,false);if(moved.isEmpty())return;
            if(!table.tryDepositOutputsAtomically(List.of(moved))){buffer.tryDepositOutputsAtomically(List.of(moved));return;}
        }
    }

    // ---------------- work ----------------
    private void idle(String text){state=text;setActiveBlockState(false);}
    private record Order(List<Ingredient> items,List<SizedFluidIngredient> fluids,List<Ingredient> present,float work,HeatCondition heat){}
    private Order order(ServerLevel sl,ResourceLocation id){
        if(mode==Mode.ASSEMBLY){
            var holder=SequencedAssemblyHelper.findById(sl,id);if(holder==null)return null;
            SequencedAssemblyRecipe r=holder.value();int steps=SequencedAssemblyHelper.totalSteps(r);
            var items=new ArrayList<Ingredient>();var fluids=new ArrayList<SizedFluidIngredient>();var present=new ArrayList<Ingredient>();
            items.add(r.getIngredient());
            for(int k=0;k<steps;k++){
                var spec=SequencedAssemblyHelper.describeStep(r,k);
                if(spec.requiresItem()){if(spec.keepHeldItem())present.add(spec.itemIngredient());else items.add(spec.itemIngredient());}
                if(spec.requiresFluid())fluids.add(spec.fluidIngredient());
            }
            return items.size()>16?null:new Order(items,fluids,present,steps*(float)ASSEMBLY_STEP,HeatCondition.NONE);
        }
        var p=WorkshopPlanner.producer(sl,id);if(p==null)return null;
        var heat=p.holder()!=null&&p.holder().value() instanceof ProcessingRecipe<?,?> r?r.getRequiredHeat():HeatCondition.NONE;
        return new Order(p.inputs(),p.fluids(),List.of(),Math.max(1,p.work()),heat);
    }
    private List<ItemStack> results(ServerLevel sl,ResourceLocation id){
        if(mode==Mode.ASSEMBLY){var h=SequencedAssemblyHelper.findById(sl,id);return h==null?List.of():List.of(SequencedAssemblyHelper.rollResultPool(h.value(),sl.random));}
        var p=WorkshopPlanner.producer(sl,id);return p==null?List.of():p.roll(sl);
    }
    @Override public void tick(){
        super.tick();if(level==null||level.isClientSide||isRemoved())return;
        if(level.getGameTime()%10==0)sendData();
        var ws=resolveWorkstation();
        if(ws==null){idle(lastLeaseState==GolemWorkstation.LeaseResult.OCCUPIED?"Workshop already claimed":"Place a Project Table or Advanced Refinery in front");return;}
        if(isPausedByRedstone()){idle("Paused by redstone");return;}
        float rpm=Math.abs(getSpeed());if(rpm==0||isOverStressed()){idle("Connect a working shaft");return;}
        var sl=(ServerLevel)level;
        if(committed){
            remaining=Math.max(0,remaining-rpm);setChanged();setActiveBlockState(true);
            if(remaining>0){state="Working · "+mode.label();return;}
            if(!deliver(ws,products)){idle("Output full · fit a drawer");return;}
            products.clear();committed=false;batches++;state="Batch deposited";setActiveBlockState(false);setChanged();sendData();return;
        }
        var id=selected();if(id==null){idle(target.isEmpty()?"Choose an output from JEI":"No "+mode.label().toLowerCase(Locale.ROOT)+" recipe · try another mode");return;}
        var order=order(sl,id);if(order==null){idle("That recipe is too large for the bench");return;}
        var producer=mode==Mode.ASSEMBLY?null:WorkshopPlanner.producer(sl,id);
        if(producer!=null&&producer.kind()!=WorkshopPlanner.Kind.CRAFT&&!runsNative(producer,ws)){
            idle(producer.kind()==WorkshopPlanner.Kind.STRIP?"Fit an axe or Mechanical Saw":needsSaw(producer)&&!isSaw(fittedTool())?"Fit a Mechanical Saw":"Needs "+order.heat().getSerializedName()+" heat below workshop or golem");return;
        }
        var stock=stock(ws);if(stock==null){idle("Place a Project Table or Advanced Refinery in front");return;}
        if(bucketsFor(order.fluids())==null){idle("Empty the basin: it holds another fluid");return;}
        for(var in:order.present())if(stock.view().countAvailableIngredient(in)<=0){idle("Needs a tool part in stock");return;}
        boolean ready=topUp(stock,order.fluids(),true)&&stock.transform(order.items(),List.of(),true);
        if(!ready){
            var needs=new ArrayList<>(order.items());var extra=bucketsFor(order.fluids());if(extra!=null)needs.addAll(extra);needs.addAll(order.present());
            var preparing=needs.size()<=16?prepare(ws,needs,rpm):null;
            if(preparing!=null){state=preparing;setActiveBlockState(true);return;}
            idle("Waiting for a complete ingredient batch");return;
        }
        // Roll before paying: a recipe that yields nothing must never eat its inputs.
        var made=results(sl,id);if(made.isEmpty()){idle("That recipe produced nothing here");return;}
        if(!topUp(stock,order.fluids(),false)||!stock.transform(order.items(),List.of(),false)){idle("Waiting for a complete ingredient batch");return;}
        drain(order.fluids());if(producer!=null)wearTool(producer);
        products.addAll(made);
        total=remaining=order.work();committed=true;state="Working · "+mode.label();setChanged();sendData();setActiveBlockState(true);
    }
    @Override public SequencedAssemblyHelper.StepKind currentStepKind(){return mode==Mode.ASSEMBLY?SequencedAssemblyHelper.StepKind.DEPLOYING:SequencedAssemblyHelper.StepKind.PRESSING;}
    @Override public ItemStack activeWorkpiece(){return committed?target.copy():ItemStack.EMPTY;}
    @Override public int completedSteps(){return (int)(batches%8);}

    // ---------------- saving and packing ----------------
    @Override protected boolean hasPackedCargo(){return !target.isEmpty()||committed||!tank.isEmpty()||batches>0||!fittedTool().isEmpty()||!buffer.isFactoryDefault()||mode!=Mode.PROCESS;}
    @Override protected void writeCargo(CompoundTag t,HolderLookup.Provider r){
        if(!target.isEmpty())t.put("ArtisanTarget",target.save(r));if(chosen!=null)t.putString("ArtisanRecipe",chosen.toString());
        t.putString("ArtisanMode",mode.name());
        if(committed)t.putBoolean("ArtisanCommitted",true);t.putFloat("Remaining",remaining);t.putFloat("Total",total);t.putLong("Batches",batches);t.putString("ArtisanState",state);
        if(!tank.isEmpty())t.put("Basin",tank.writeToNBT(r,new CompoundTag()));
        if(!fittedTool().isEmpty())t.put("Tool",fittedTool().save(r));
        if(!buffer.isFactoryDefault())t.put("Buffer",buffer.saveCustomOnly(r));
        var items=new ListTag();for(var s:products)if(!s.isEmpty())items.add(s.save(r));if(!items.isEmpty())t.put("ArtisanProducts",items);
    }
    @Override protected void readCargo(CompoundTag t,HolderLookup.Provider r){
        target=ItemStack.parseOptional(r,t.getCompound("ArtisanTarget"));chosen=ResourceLocation.tryParse(t.getString("ArtisanRecipe"));
        try{mode=Mode.valueOf(t.getString("ArtisanMode"));}catch(IllegalArgumentException e){mode=Mode.PROCESS;}
        committed=t.getBoolean("ArtisanCommitted");remaining=Math.max(0,t.getFloat("Remaining"));total=Math.max(0,t.getFloat("Total"));batches=t.getLong("Batches");state=t.getString("ArtisanState");
        tank.readFromNBT(r,t.getCompound("Basin"));
        tool.setStackInSlot(0,t.contains("Tool",10)?ItemStack.parseOptional(r,t.getCompound("Tool")):ItemStack.EMPTY);
        buffer.loadAdditional(t.getCompound("Buffer"),r);
        products.clear();for(var tag:t.getList("ArtisanProducts",Tag.TAG_COMPOUND)){var s=ItemStack.parseOptional(r,(CompoundTag)tag);if(!s.isEmpty())products.add(s);}
    }
    /** Everything inside: buffer stock, the tool, and a finished batch that has not been delivered. */
    public List<ItemStack> contents(){
        var out=new ArrayList<ItemStack>();
        for(int i=0;i<buffer.getContainerSize();i++){var s=buffer.getItem(i);if(!s.isEmpty())out.add(s.copy());}
        if(!fittedTool().isEmpty())out.add(fittedTool().copy());
        for(var s:products)out.add(s.copy());
        return out;
    }
}
