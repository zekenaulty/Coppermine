package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import dev.zythis.coppermine.MachineItemSides.Face;
import dev.zythis.coppermine.MachineItemSides.Mode;
import java.util.stream.IntStream;

/** Slots 0..2 are vanilla's one furnace lane. Each bank has 59 stable indices, of which 32 start unlocked. */
public final class IntegratedKilnEntity extends AbstractFurnaceBlockEntity implements PackedWorkshop.Machine {
    public static final int INTAKE=0,FUEL=1,OUTPUT=2;
    public static final int BASE=32, LINED=59;
    private static final int[] CLOSED={};
    private static Mode factoryRole(Face f){return switch(f){case TOP->Mode.INTAKE;case BOTTOM->Mode.OUTPUT;default->Mode.FUEL;};}
    private final MachineItemSides sides=new MachineItemSides(IntegratedKilnEntity::factoryRole);
    private static final int INVENTORY=3+3*LINED;
    private static final int[][][] FACES=new int[2][3][];
    static {
        for(int expansion=0;expansion<=1;expansion++){
            int n=expansion==0?BASE:LINED;
            for(int b=0;b<3;b++) {
                final int bank=b;
                var slots=IntStream.range(0,n).map(i->baySlot(bank,i));
                if (b==OUTPUT) slots=IntStream.concat(slots,IntStream.concat(IntStream.of(2,1),
                        IntStream.range(0,n).map(i->baySlot(FUEL,i))));
                FACES[expansion][b]=slots.toArray();
            }
        }
    }
    private final RecipeManager.CachedCheck<SingleRecipeInput, SmeltingRecipe> recipes=RecipeManager.createCheck(RecipeType.SMELTING);
    public enum HeatMode { AUTO, FUEL_ONLY, MECHANICAL_ONLY }
    private HeatMode heatMode=HeatMode.AUTO;
    private int fanTicks;
    /**
     * Fan heat blasts the whole intake bay at once, like a fan over dropped stacks. A batch is the
     * snapshot taken when the cycle starts: items added later wait for the next cycle.
     */
    private record BatchEntry(int slot,ItemStack sample){}
    private final java.util.List<BatchEntry> batch=new java.util.ArrayList<>();
    private boolean lastDrive, fanActive, fanOutputFits;
    private ItemStack lookupInput=ItemStack.EMPTY;
    private KilnFanHeat.Job lookupResult;
    private long lookupUntil=-1;
    private boolean liner, changed=true;
    private ItemStack linerItem=ItemStack.EMPTY;
    public IntegratedKilnEntity(BlockPos pos,BlockState state) {
        super(IntegrationContent.KILN_ENTITY.get(),pos,state,RecipeType.SMELTING);
        items=NonNullList.withSize(INVENTORY,ItemStack.EMPTY);
    }
    public static int baySlot(int bay,int index){
        return 3+java.util.Objects.checkIndex(bay,3)*LINED+java.util.Objects.checkIndex(index,LINED);
    }
    public int capacity(){return liner?LINED:BASE;}
    public boolean lined(){return liner;}
    ItemStack installedLiner(){return linerItem.copy();}
    public boolean installLiner(){return installLiner(new ItemStack(IntegrationContent.LINER.get()));}
    boolean installLiner(ItemStack stack){
        if(liner||!stack.is(IntegrationContent.LINER.get()))return false;
        liner=true;linerItem=stack.copyWithCount(1);setChanged();notifyPorts();return true;
    }
    public Direction front(){return getBlockState().getValue(AbstractFurnaceBlock.FACING);}
    public Mode sideMode(Direction side){return side==null?Mode.DISABLED:sides.get(Face.fromWorld(front(),side));}
    Mode sideMode(Face face){return sides.get(face);}
    void configure(Face face,Mode mode){if(sides.set(face,mode)){setChanged();notifyPorts();}}
    void resetSides(){if(sides.reset()){setChanged();notifyPorts();}}
    private void notifyPorts(){
        if(level instanceof ServerLevel sl){sl.invalidateCapabilities(worldPosition);sl.updateNeighborsAt(worldPosition,getBlockState().getBlock());}
    }
    @Override public void setBlockState(BlockState state){
        var was=getBlockState();super.setBlockState(state);
        if(was.hasProperty(AbstractFurnaceBlock.FACING)&&state.hasProperty(AbstractFurnaceBlock.FACING)
                &&was.getValue(AbstractFurnaceBlock.FACING)!=state.getValue(AbstractFurnaceBlock.FACING))notifyPorts();
    }
    public int furnaceData(int index){return dataAccess.get(index);}
    public HeatMode heatMode(){return heatMode;}
    public void setHeatMode(HeatMode next){if(heatMode!=next){heatMode=next;setChanged();}}
    public boolean fanActive(){return fanActive;}
    private int heatState;
    public int heatStatus(){return heatState;}
    public int fanProgress(){return fanTicks;}
    private void clearFanWork(){fanTicks=0;batch.clear();}
    public int batchStacks(){return batch.size();}
    public int batchItems(){int n=0;for(var e:batch)n+=e.sample().getCount();return n;}
    /** Whether intake-bay index {@code index} is part of the cycle that is cooking. */
    public boolean inBatch(int index){int slot=baySlot(INTAKE,index);for(var e:batch)if(e.slot()==slot)return true;return false;}
    private KilnFanHeat.Job fanJob(ItemStack s,boolean force){
        if(s.isEmpty()||level==null)return null;
        if(force||level.getGameTime()>=lookupUntil||!ItemStack.isSameItemSameComponents(s,lookupInput)){
            lookupInput=s.copyWithCount(1);lookupResult=KilnFanHeat.find(level,s);lookupUntil=level.getGameTime()+64;
        }
        return lookupResult;
    }
    @Override public boolean canResetMachine(){return isEmpty()&&furnaceData(0)==0&&furnaceData(2)==0;}
    @Override public boolean isFactoryDefault(){
        if(liner||heatMode!=HeatMode.AUTO||fanTicks>0||!canResetMachine()||level==null)return false;
        for(var f:Face.values())if(sides.get(f)!=factoryRole(f))return false;
        // Vanilla owns the private recipesUsed map. Inspect its own saved representation only on packing/reset.
        return saveCustomOnly(level.registryAccess()).getCompound("RecipesUsed").isEmpty();
    }
    @Override public void resetMachine(net.minecraft.server.level.ServerPlayer p){
        if(!canResetMachine())return;
        awardUsedRecipesAndPopExperience(p); // vanilla grants the recipes, pays stored XP once, then clears its bank
        if(liner){var returned=linerItem;liner=false;linerItem=ItemStack.EMPTY;p.getInventory().placeItemBackInInventory(returned);}
        sides.reset();heatMode=HeatMode.AUTO;clearFanWork();
        for(int i=0;i<4;i++)dataAccess.set(i,0);
        setChanged();notifyPorts();
    }
    @Override public void afterUnpacking(){
        if(level instanceof ServerLevel sl){
            var state=getBlockState();boolean hot=heatMode!=HeatMode.MECHANICAL_ONLY&&furnaceData(0)>0;
            if(state.getValue(AbstractFurnaceBlock.LIT)!=hot)sl.setBlockAndUpdate(worldPosition,state.setValue(AbstractFurnaceBlock.LIT,hot));
            setChanged();notifyPorts();
        }
    }
    @Override public int getContainerSize(){return INVENTORY;}
    @Override protected Component getDefaultName(){return Component.translatable("block.coppermine.integrated_kiln");}
    @Override protected AbstractContainerMenu createMenu(int id, Inventory inv){return new IntegratedKilnMenu(id,inv,this);}
    @Override public void setChanged(){changed=true;super.setChanged();}
    @Override public void setItem(int slot,ItemStack stack){super.setItem(slot,stack);if(slot!=0)setChanged();}
    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider registries){
        super.saveAdditional(tag,registries);tag.putBoolean("KilnLiner",liner);
        if(liner)tag.put("KilnLinerItem",linerItem.save(registries));
        tag.put("KilnItemSides",sides.save());
        // Vanilla infers duration from unburned fuel at load. Our individual fuel charges may leave that slot empty.
        tag.putInt("KilnBurnDuration",dataAccess.get(1));
        if(heatMode!=HeatMode.AUTO)tag.putString("HeatMode",heatMode.name());
        if(!batch.isEmpty()){
            var list=new net.minecraft.nbt.ListTag();
            for(var e:batch){var entry=new CompoundTag();entry.putInt("Slot",e.slot());entry.put("Item",e.sample().save(registries));list.add(entry);}
            tag.put("FanBatch",list);tag.putInt("FanTicks",fanTicks);
        }
    }
    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider registries){
        liner=tag.getBoolean("KilnLiner");super.loadAdditional(tag,registries);
        linerItem=liner?ItemStack.parseOptional(registries,tag.getCompound("KilnLinerItem")):ItemStack.EMPTY;
        if(liner)linerItem=linerItem.is(IntegrationContent.LINER.get())?linerItem.copyWithCount(1):new ItemStack(IntegrationContent.LINER.get());
        sides.load(tag.getCompound("KilnItemSides"));
        if(tag.contains("KilnBurnDuration")) dataAccess.set(1,tag.getInt("KilnBurnDuration"));
        try{heatMode=HeatMode.valueOf(tag.getString("HeatMode"));}catch(IllegalArgumentException ignored){heatMode=HeatMode.AUTO;}
        clearFanWork();
        // Saves from the one-charge fan lane carry no batch. Their charge stays in place and joins the next batch.
        for(var t:tag.getList("FanBatch",net.minecraft.nbt.Tag.TAG_COMPOUND)){
            var entry=(CompoundTag)t;int slot=entry.getInt("Slot");var sample=ItemStack.parseOptional(registries,entry.getCompound("Item"));
            if(!sample.isEmpty()&&(slot==0||slot>=baySlot(INTAKE,0)&&slot<baySlot(INTAKE,0)+LINED))batch.add(new BatchEntry(slot,sample));
        }
        if(!batch.isEmpty())fanTicks=Math.max(0,Math.min(KilnFanHeat.ticks()-1,tag.getInt("FanTicks")));
        fanActive=false;lastDrive=false;lookupUntil=-1;changed=true;
    }
    public boolean isCharge(ItemStack s){return !s.isEmpty()&&getBurnDuration(s)>0;}
    public boolean fuelBayAccepts(ItemStack s){return isCharge(s)||s.is(Items.BUCKET);}
    ItemStack cooked(ItemStack s){
        if(s.isEmpty()||level==null)return ItemStack.EMPTY;
        var input=new SingleRecipeInput(s);
        return recipes.getRecipeFor(input,level).map(r->r.value().assemble(input,level.registryAccess())).orElse(ItemStack.EMPTY);
    }
    private static boolean fits(ItemStack old,ItemStack add){return old.isEmpty()||ItemStack.isSameItemSameComponents(old,add);}
    int space(int bay,ItemStack stack){
        int count=0;
        for(int i=0;i<capacity();i++){var old=getItem(baySlot(bay,i));if(fits(old,stack))count+=Math.max(0,getMaxStackSize(stack)-old.getCount());}
        return count;
    }
    /** Merge just real items. Refunded containers and finished products use the same checked storage path. */
    int deposit(int bay,ItemStack stack){
        int before=stack.getCount();
        for(int pass=0;pass<2;pass++) for(int i=0;i<capacity()&&!stack.isEmpty();i++){
            int slot=baySlot(bay,i);var old=getItem(slot);
            if(old.isEmpty()!=(pass==1)||!fits(old,stack))continue;
            int n=Math.min(stack.getCount(),getMaxStackSize(stack)-old.getCount());if(n<=0)continue;
            // Bank slots have no lane transition. Finish both sides before comparator callbacks.
            items.set(slot,stack.copyWithCount(old.getCount()+n));stack.shrink(n);
        }
        int moved=before-stack.getCount();
        if(moved>0)setChanged();
        return moved;
    }
    private void retire(int lane,int bank){
        var stack=getItem(lane);
        if(stack.isEmpty())return;
        if(deposit(bank,stack)>0){if(stack.isEmpty())items.set(lane,ItemStack.EMPTY);setChanged();}
    }
    private boolean holdSpongeBucket(){return getItem(1).is(Items.BUCKET)&&getItem(0).is(Items.WET_SPONGE)&&dataAccess.get(0)>0;}
    private void feed(boolean drive,boolean permitFuel){
        retire(2,OUTPUT);
        if(!getItem(1).isEmpty()&&!isCharge(getItem(1))&&(!holdSpongeBucket()||dataAccess.get(0)<=1))retire(1,FUEL);
        if(!getItem(2).isEmpty())return; // a completed item could not be cleared
        if(getItem(0).isEmpty()){
            for(int i=0;i<capacity();i++){
                int slot=baySlot(INTAKE,i);var stack=getItem(slot);if(stack.isEmpty())continue;
                // Under fan heat, fan-cookable stock is blasted in place as part of the batch.
                if((drive||!permitFuel)&&fanJob(stack,false)!=null)continue;
                var result=permitFuel?cooked(stack):ItemStack.EMPTY;
                if(result.isEmpty()||space(OUTPUT,result)<result.getCount())continue;
                setItem(0,removeItem(slot,1));break;
            }
        }
        if(!permitFuel||drive&&fanJob(getItem(0),false)!=null)return;
        if(getItem(0).is(Items.WET_SPONGE)&&dataAccess.get(0)>1&&getItem(1).isEmpty()){
            for(int i=0;i<capacity();i++)if(getItem(baySlot(FUEL,i)).is(Items.BUCKET)){setItem(1,removeItem(baySlot(FUEL,i),1));break;}
        }
        if(!getItem(0).isEmpty()&&dataAccess.get(0)<=1&&getItem(1).isEmpty()){
            var result=cooked(getItem(0));
            if(result.isEmpty()||space(OUTPUT,result)<result.getCount())return;
            for(int i=0;i<capacity();i++){
                int slot=baySlot(FUEL,i);
                if(isCharge(getItem(slot))){setItem(1,removeItem(slot,1));break;}
            }
        }
    }
    private void startBatch(){
        clearFanWork();
        var known=new java.util.HashMap<net.minecraft.world.item.Item,Boolean>();
        java.util.function.Predicate<ItemStack> heatable=st->st.isComponentsPatchEmpty()
                ?known.computeIfAbsent(st.getItem(),i->KilnFanHeat.find(level,st)!=null):KilnFanHeat.find(level,st)!=null;
        // A charge already in the furnace lane (fuel-started, or from an older save) joins the batch.
        if(!getItem(0).isEmpty()&&heatable.test(getItem(0)))batch.add(new BatchEntry(0,getItem(0).copy()));
        for(int i=0;i<capacity();i++){
            int slot=baySlot(INTAKE,i);var stack=getItem(slot);
            if(!stack.isEmpty()&&heatable.test(stack))batch.add(new BatchEntry(slot,stack.copy()));
        }
    }
    /** Cookable units of this entry still present: the snapshot count, if the same stock is still there. */
    private int present(BatchEntry e){
        var now=getItem(e.slot());
        return ItemStack.isSameItemSameComponents(now,e.sample())?Math.min(now.getCount(),e.sample().getCount()):0;
    }
    /** A valid, blocked sample retains its work. Unrelated new inputs cannot inherit an abandoned cycle. */
    private boolean anyBatchOutputFits(boolean fresh){
        boolean valid=false;
        for(var e:batch){
            if(present(e)==0)continue;
            var job=fanJob(getItem(e.slot()),fresh);
            if(job==null)continue;
            valid=true;
            if(space(OUTPUT,job.output())>=job.output().getCount())return true;
        }
        if(!valid){clearFanWork();setChanged();}
        return false;
    }

    private record Firing(int slot,int units,KilnFanHeat.Job job){}
    /** Resolve shared space in slot order before paying. No inventory calls between debit and publication. */
    private boolean completeBatch(ElectricKilnHeaterEntity heater,int steps){
        var output=new ItemStack[capacity()];
        for(int i=0;i<output.length;i++)output[i]=getItem(baySlot(OUTPUT,i)).copy();
        var firing=new java.util.ArrayList<Firing>();
        for(var e:batch){
            int units=present(e);if(units==0)continue;
            var job=KilnFanHeat.find(level,getItem(e.slot()));if(job==null)continue;
            var product=job.output();
            int per=product.getCount(), room=0;
            for(var stack:output)if(fits(stack,product))room+=Math.max(0,getMaxStackSize(product)-stack.getCount());
            units=Math.min(units,room/per);if(units==0)continue;
            int left=units*per;
            for(int pass=0;pass<2;pass++)for(int i=0;i<output.length&&left>0;i++){
                var old=output[i];
                if(old.isEmpty()!=(pass==1)||!fits(old,product))continue;
                int n=Math.min(left,getMaxStackSize(product)-old.getCount());if(n<=0)continue;
                output[i]=product.copyWithCount(old.getCount()+n);left-=n;
            }
            firing.add(new Firing(e.slot(),units,job));
        }
        if(firing.isEmpty()||!debit(heater,steps))return false;
        for(var f:firing){
            items.get(f.slot()).shrink(f.units());
            if(f.slot()==0)dataAccess.set(2,0);
        }
        for(int i=0;i<output.length;i++)items.set(baySlot(OUTPUT,i),output[i]);
        clearFanWork();setChanged();
        for(var f:firing){
            VillageSchematics.produced(this,"smelting",f.job().output().getCount()*f.units());
            MiningProof.fired(this,f.job().recipe(),f.job().output());
        }
        return true;
    }
    private boolean debit(ElectricKilnHeaterEntity heater,int steps){
        return heater==null||(!isRemoved()&&heatMode!=HeatMode.FUEL_ONLY&&level.getBlockEntity(worldPosition)==this
                &&level.getBlockEntity(worldPosition.below())==heater&&heater.pay(steps));
    }
    private boolean advanceBatch(boolean recheck,ElectricKilnHeaterEntity heater){
        int remaining=Math.max(1,KilnFanHeat.ticks()-fanTicks);
        int steps=heater==null?1:Math.min(remaining,heater.availableSteps());
        if(steps<1)return false;
        if(heater!=null||recheck||remaining==steps)fanOutputFits=anyBatchOutputFits(heater!=null||remaining==steps);
        if(!fanOutputFits)return false;
        if(remaining==steps)return completeBatch(heater,steps);
        if(!debit(heater,steps))return false;
        fanTicks+=steps;
        level.blockEntityChanged(worldPosition);
        return true;
    }
    /** Never move a sampled item out of its slot on a speculative fuel fallback. */
    private boolean canResumeFuel(){
        if(!getItem(2).isEmpty())return false;
        if(dataAccess.get(0)<=1&&!isCharge(getItem(1))){
            if(!getItem(1).isEmpty())return false;
            boolean fuel=false;
            for(int i=0;i<capacity();i++)if(isCharge(getItem(baySlot(FUEL,i)))){fuel=true;break;}
            if(!fuel)return false;
        }
        if(!getItem(0).isEmpty())return canCook(getItem(0));
        for(int i=0;i<capacity();i++)if(canCook(getItem(baySlot(INTAKE,i))))return true;
        return false;
    }
    private boolean canCook(ItemStack stack){
        var result=cooked(stack);
        return !result.isEmpty()&&space(OUTPUT,result)>=result.getCount();
    }
    private void light(boolean lit){
        var state=getBlockState();
        if(state.getValue(AbstractFurnaceBlock.LIT)!=lit)level.setBlock(worldPosition,state.setValue(AbstractFurnaceBlock.LIT,lit),3);
    }
    // The menu carries the actual provider, even while inhibited or using fuel.
    private int heaterEnergy;
    int heaterEnergy(){return heaterEnergy;}
    enum ElectricState { ABSENT, FUEL_ONLY, INHIBITED, LOW, EMPTY, BLOCKED, HEATING, READY }
    private ElectricState electricState=ElectricState.ABSENT;
    ElectricState electricState(){return electricState;}
    /** Keep already-paid heat, progress and reserved stock until a safe restart. */
    private boolean holdBlast(ServerLevel level, WorkshopLot lot) {
        if (lot == null || !BlastHouse.hold(level, lot)) return false;
        changed = true;
        fanActive = false;
        light(false);
        return true;
    }

    public static void tick(net.minecraft.world.level.Level l,BlockPos pos,BlockState state,IntegratedKilnEntity k){
        if(!(l instanceof ServerLevel server))return;
        var blast = WorkshopSpecialists.blastLot(k);
        if (k.holdBlast(server, blast)) return;
        var below=l.getBlockEntity(pos.below());
        var heater=below instanceof ElectricKilnHeaterEntity h?h:null;
        var source=below instanceof KilnHeatProvider heat?heat:null;
        boolean supplied=heater!=null?heater.availableSteps()>0:source!=null&&source.suppliesHeat();
        boolean drive=k.heatMode!=HeatMode.FUEL_ONLY&&supplied;
        boolean permitFuel=k.heatMode!=HeatMode.MECHANICAL_ONLY;
        boolean tower = permitFuel && !drive && k.batch.isEmpty() && WorkshopSpecialists.active(k, k.changed);
        if (tower) {
            WorkshopTower.charge((ServerLevel) l, k);
            if (k.isRemoved() || l.getBlockEntity(pos) != k || k.holdBlast(server, blast)) return;
        }
        boolean recheck=k.changed||drive!=k.lastDrive||((l.getGameTime()+pos.asLong())&127)==0||k.dataAccess.get(0)==1;
        k.lastDrive=drive;
        k.heatState=below instanceof ThermalExchangeEntity?supplied?2:1:source==null?0:supplied?5:4;
        k.heaterEnergy=heater==null?0:heater.energy();
        k.electricState=heater==null?ElectricState.ABSENT:k.heatMode==HeatMode.FUEL_ONLY?ElectricState.FUEL_ONLY:
                heater.inhibited()?ElectricState.INHIBITED:!supplied?ElectricState.LOW:ElectricState.EMPTY;
        boolean hold=false;
        if(recheck){
            if(!drive&&permitFuel&&!k.batch.isEmpty()){
                k.retire(2,OUTPUT);
                hold=!k.canResumeFuel();
            }
            if(!hold)k.feed(drive,permitFuel);
            if(drive&&k.batch.isEmpty())k.startBatch();
            k.changed=false;
        }else hold=!drive&&!k.batch.isEmpty();
        boolean batching=drive&&!k.batch.isEmpty();
        k.fanActive=batching&&k.advanceBatch(recheck,heater);
        if(heater!=null){
            if(batching)k.electricState=k.fanActive?ElectricState.HEATING:k.batch.isEmpty()?ElectricState.EMPTY:
                    k.fanOutputFits?ElectricState.READY:ElectricState.BLOCKED;
            k.heaterEnergy=heater.energy();
            heater.showHeat(k.fanActive);
        }
        if(source!=null){
            if(k.fanActive)k.heatState=source instanceof ThermalExchangeEntity?3:6;
            source.showHeat(k.fanActive);
        }
        if(batching||hold||!permitFuel){
            k.light(k.fanActive);
            return;
        }
        // If fuel actually takes over, its own cook timer is authoritative for this charge.
        int heat=k.dataAccess.get(0), previousCook=k.dataAccess.get(2), previousOutput=k.getItem(2).getCount(); boolean hadInput=!k.getItem(0).isEmpty();
        AbstractFurnaceBlockEntity.serverTick(l,pos,state,k);
        // Only a real, successful fuel tick can light the tower. Never advance an idle,
        // jammed, inhibited or borrowed fan charge. Vanilla owns fuel and its container.
        if (k.isRemoved() || l.getBlockEntity(pos) != k) return;
        if (k.holdBlast(server, blast)) {
            if (k.getItem(2).getCount() > previousOutput)
                VillageSchematics.produced(k, "smelting", k.getItem(2).getCount() - previousOutput);
            return;
        }
        int cooked = k.dataAccess.get(2);
        if (tower && cooked > previousCook && cooked + 1 < k.dataAccess.get(3) && WorkshopSpecialists.active(k)
                && !k.fireTowerCharge(heat, previousCook)) {
            k.dataAccess.set(2, Math.min(k.dataAccess.get(3) - 1, cooked + 7));
            k.setChanged();
        }
        if (k.getItem(2).getCount() > previousOutput)
            VillageSchematics.produced(k, "smelting", k.getItem(2).getCount() - previousOutput);
        if(!k.batch.isEmpty()&&(k.dataAccess.get(2)>previousCook||k.getItem(2).getCount()>previousOutput)){k.clearFanWork();k.setChanged();} // fuel took over
        k.light(k.dataAccess.get(0)>0);
        if(heat==0&&k.dataAccess.get(0)>0&&k.getItem(0).is(Items.WET_SPONGE))k.changed=true;
        if(!k.getItem(2).isEmpty() && (hadInput&&k.getItem(0).isEmpty())) {k.retire(2,OUTPUT);k.changed=true;}
        if(!k.getItem(1).isEmpty()&&!k.isCharge(k.getItem(1))&&!k.holdSpongeBucket()
                &&(heat==0||hadInput&&k.getItem(0).isEmpty()))k.retire(1,FUEL);
        if((heat>0 && k.dataAccess.get(0)==0) || (hadInput&&k.getItem(0).isEmpty()))k.changed=true;
        if (tower && WorkshopSpecialists.active(k) && !k.holdBlast(server, blast)) WorkshopTower.collect(server, k);
    }

    /** Admit at most one stack of the same washed metal. Charge the entire work against
     * existing burn credit, alongside the one vanilla step. No second fuel or recipe roll. */
    private boolean fireTowerCharge(int previousHeat, int previousCook) {
        var first = getItem(0);
        if (previousCook != 0 || first.getCount() != 1 || !WorkshopSpecialists.washed(first)
                || !getItem(2).isEmpty()) return false;
        var input = new SingleRecipeInput(first);
        var recipe = recipes.getRecipeFor(input, level).orElse(null);
        if (recipe == null || !recipe.id().equals(Copperline.id("smelting/" +
                net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(first.getItem()).getPath()))) return false;
        var job = KilnFanHeat.find(level, first);
        if (job == null || !job.recipe().equals(recipe.id()) || !WorkshopSpecialists.matchesSmelt(first, job.output())) return false;
        int cost = Math.max(1, Math.ceilDiv(recipe.value().getCookingTime(), 8));
        int burn = dataAccess.get(0);
        int spent = previousHeat > 1 && burn == previousHeat - 1 ? 1 : 0;
        int limit = Math.min(job.output().getMaxStackSize(), Math.min((burn + spent) / cost, space(OUTPUT, job.output())));
        if (limit < 1) return false;
        int paid = 1;
        for (int i = 0; i < capacity() && paid < limit; i++) {
            var extra = getItem(baySlot(INTAKE, i));
            if (!ItemStack.isSameItemSameComponents(first, extra)) continue;
            int take = Math.min(extra.getCount(), limit - paid);
            extra.shrink(take);
            paid += take;
        }
        items.set(0, ItemStack.EMPTY);
        dataAccess.set(2, 0);
        dataAccess.set(0, burn - (paid * cost - spent));
        deposit(OUTPUT, job.output().copyWithCount(paid));
        for (int i = 0; i < paid; i++) setRecipeUsed(recipe);
        setChanged();
        VillageSchematics.produced(this, "smelting", paid);
        MiningProof.fired(this, job.recipe(), job.output());
        return true;
    }
    private boolean available(int slot,int bank){
        int first=baySlot(bank,0);
        return slot>=first&&slot-first<capacity();
    }
    @Override public int[] getSlotsForFace(Direction side){
        if(isRemoved())return CLOSED;
        return switch(sideMode(side)){case DISABLED->CLOSED;case INTAKE->FACES[liner?1:0][INTAKE];
            case FUEL->FACES[liner?1:0][FUEL];case OUTPUT->FACES[liner?1:0][OUTPUT];};
    }
    @Override public boolean canPlaceItem(int slot,ItemStack stack){
        return available(slot,INTAKE)?(!cooked(stack).isEmpty()||fanJob(stack,false)!=null):available(slot,FUEL)&&fuelBayAccepts(stack);
    }
    @Override public boolean canPlaceItemThroughFace(int slot,ItemStack s,Direction face){
        if(isRemoved())return false;
        return switch(sideMode(face)){
            case INTAKE->available(slot,INTAKE)&&canPlaceItem(slot,s);
            case FUEL->available(slot,FUEL)&&canPlaceItem(slot,s);
            default->false;};
    }
    @Override public boolean canTakeItemThroughFace(int slot,ItemStack stack,Direction face){
        return !isRemoved() && sideMode(face)==Mode.OUTPUT && (available(slot,OUTPUT)||slot==2
                || ((slot==1||available(slot,FUEL))&&!isCharge(stack)&&!stack.isEmpty()&&(slot!=1||!holdSpongeBucket())));
    }
}
