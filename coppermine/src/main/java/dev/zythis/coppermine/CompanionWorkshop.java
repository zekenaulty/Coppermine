package dev.zythis.coppermine;

import java.util.List;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;

/** All paid fittings and inventories travel with the companion. The workshop never joins a world block network. */
final class CompanionWorkshop {
    static final int TOOL=0, SPRING=1, ENGINE=2, SOLAR=3, EQUIPMENT_SLOTS=4;
    static final int CARGO_PAGE=9, MAX_CARGO=27;
    private final CompanionGolem golem;
    private ProjectTableEntity table;
    private AdvancedRefineryEntity refinery;
    private ItemStack hearth=ItemStack.EMPTY;
    private boolean running;
    private int cargoPages=1;
    static final int ARTISAN=0, ASSEMBLY=1, MIXER=2, PRESS=3, GARDENER=4, PROFESSIONS=5;
    static final int HEAT_CAPACITY=20000;
    private int heat;
    boolean gardening;
    final CompanionLogistics logistics=new CompanionLogistics();
    final CompanionProduction production=new CompanionProduction(this);
    final ItemStackHandler professions=new ItemStackHandler(PROFESSIONS){
        @Override public int getSlotLimit(int slot){return 1;}
        @Override public boolean isItemValid(int slot,ItemStack stack){return profession(stack)==slot;}
    };
    final GolemSkills skills=new GolemSkills();
    final FluidTank basin=new FluidTank(4000);
    final ItemStackHandler gear=new ItemStackHandler(EQUIPMENT_SLOTS){
        @Override public int getSlotLimit(int slot){return 1;}
        @Override public boolean isItemValid(int slot,ItemStack item){return accepts(slot,item);}
        @Override protected void onContentsChanged(int slot){refreshEquipment();}
    };
    final ItemStackHandler cargo=new ItemStackHandler(MAX_CARGO){
        @Override public boolean isItemValid(int slot,ItemStack stack){return slot<cargoSlots()&&!stack.is(CompanionContent.COMPANION.get());}
    };

    CompanionWorkshop(CompanionGolem golem){this.golem=golem;}
    int cargoSlots(){return cargoPages*CARGO_PAGE;}
    ProjectTableEntity table(){return table;}
    AdvancedRefineryEntity refinery(){return refinery;}
    boolean running(){return running;}
    void toggleRefinery(){if(refinery!=null)running=!running;}
    ItemStack tool(){return gear.getStackInSlot(TOOL);}
    ItemStack battery(){return gear.getStackInSlot(SPRING);}
    boolean hearthFitted(){return !hearth.isEmpty()||refinery!=null&&!refinery.hearth.empty();}
    boolean hasProfession(int slot){return !professions.getStackInSlot(slot).isEmpty();}
    static int profession(ItemStack stack){
        if(stack.is(ArtisanGolemContent.ITEM.get()))return ARTISAN;
        if(stack.is(GolemContent.ASSEMBLY_GOLEM_ITEM.get()))return ASSEMBLY;
        if(stack.is(ProcessGolemContent.MIXER_ITEM.get()))return MIXER;
        if(stack.is(ProcessGolemContent.PRESS_ITEM.get()))return PRESS;
        if(stack.is(GardenContent.GARDENER_ITEM.get()))return GARDENER;
        return -1;
    }
    CompanionGolem golem(){return golem;}
    int heat(){return heat;}
    // Burn at most one plain fuel item, and only on a successful action needing it. In particular,
    // never consume a Cobbleforge coal find simply because the companion has an empty heat bank.
    private static int fuelHeat(ItemStack stack) {
        if (stack.isEmpty() || !stack.isComponentsPatchEmpty()
                || !(stack.is(Items.COAL) || stack.is(Items.CHARCOAL) || stack.is(Items.COAL_BLOCK))) return 0;
        return Math.clamp(stack.getBurnTime(RecipeType.SMELTING), 0, HEAT_CAPACITY);
    }
    boolean canSpendHeat(int amount) { return payHeat(amount, true); }
    boolean spendHeat(int amount) { return payHeat(amount, false); }
    private boolean payHeat(int amount, boolean simulate) {
        if (amount < 0 || amount > HEAT_CAPACITY) return false;
        if (heat < amount) {
            for (int i = 0; i < cargoSlots(); i++) {
                int burn = fuelHeat(cargo.getStackInSlot(i));
                if (burn < amount - heat) continue;
                if (simulate) return true;
                cargo.extractItem(i, 1, false);
                heat = Math.min(HEAT_CAPACITY, heat + burn);
                break;
            }
        }
        if (heat < amount) return false;
        if (!simulate) heat -= amount;
        return true;
    }
    boolean hasDrive(){
        return !battery().isEmpty()?DriveBattery.charge(battery())>=2
                :RefineryEngines.tier(gear.getStackInSlot(ENGINE))>=0||golem.level() instanceof ServerLevel sl&&solarWatts(sl)>0;
    }
    boolean drive(){return battery().isEmpty()?hasDrive():DriveBattery.spend(battery(),2);}
    ProjectTableEntity cargoStock() {
        return ProjectTableEntity.cargoView(cargo, cargoSlots());
    }
    WorkshopPlanner.Stock stock() {
        return new WorkshopPlanner.Stock() {
            public ProjectTableEntity view() { return ProjectTableEntity.companionInputs(cargoStock(), table); }
            public boolean transform(List<Ingredient> inputs, List<ItemStack> outputs, boolean simulate) {
                return process(inputs, outputs, 0, simulate);
            }
        };
    }

    /** Reserve the fuel from cargo *after* the materials, so it cannot also pay for an ingredient. */
    boolean process(List<Ingredient> inputs, List<ItemStack> outputs, int cost, boolean simulate) {
        if (cost < 0 || cost > HEAT_CAPACITY) return false;
        int[] bank = {heat};
        boolean ok = transact(stores -> {
            var tx = GolemSupplies.reservePlain(stores, inputs);
            if (tx == null || !tx.returnContainers() || !tx.commit()) return false;
            if (bank[0] < cost) {
                var travel = stores.getLast();
                for (int slot = ProjectTableEntity.GRID; slot < travel.getContainerSize(); slot++) {
                    int burn = fuelHeat(travel.drawerPreview(slot));
                    if (burn < cost - bank[0]) continue;
                    if (travel.withdrawAutomated(slot, 1, false).isEmpty()) return false;
                    bank[0] = Math.min(HEAT_CAPACITY, bank[0] + burn);
                    break;
                }
            }
            return bank[0] >= cost && putOutputs(stores, outputs);
        }, simulate);
        if (ok && !simulate) heat = bank[0] - cost;
        return ok;
    }

    private static boolean putOutputs(List<ProjectTableEntity> stores, List<ItemStack> outputs) {
        for (var stack : outputs) {
            if (stack.isEmpty()) continue;
            if (!storable(stack)) return false;
            var rest = stack;
            for (var store : stores) {
                rest = supply(store, rest);
                if (rest.isEmpty()) break;
            }
            if (!rest.isEmpty()) return false;
        }
        return true;
    }

    /** Stage both inventories, including reserves and bucket returns, before publishing either. */
    boolean transact(Function<List<ProjectTableEntity>, Boolean> action, boolean simulate) {
        var travel = cargoStock();
        var drawer = table == null ? null : table.scratch();
        var stores = drawer == null ? List.of(travel) : List.of(drawer, travel);
        if (!action.apply(stores)) return false;
        var packed = new ItemStackHandler(cargoSlots());
        // Leave unrelated cargo where it was. A counted group may cover several independent physical stacks.
        for (int slot = 0; slot < cargoSlots(); slot++) {
            var old = cargo.getStackInSlot(slot);
            if (old.isEmpty()) continue;
            for (int i = ProjectTableEntity.GRID; i < travel.getContainerSize(); i++) {
                if (!ItemStack.isSameItemSameComponents(old, travel.drawerPreview(i))) continue;
                packed.setStackInSlot(slot, travel.withdrawDrawer(i, old.getCount(), false));
                break;
            }
        }
        for (int i = ProjectTableEntity.GRID; i < travel.getContainerSize(); i++) {
            while (travel.drawerCount(i) > 0) {
                var stack = travel.withdrawDrawer(i, Integer.MAX_VALUE, false);
                if (!storable(stack) || !ItemHandlerHelper.insertItemStacked(packed, stack, false).isEmpty()) return false;
            }
        }
        if (!simulate) {
            if (table != null) table.applySupply(drawer);
            applyCargo(packed);
        }
        return true;
    }

    /** Move the exact soil paid from stock into a pot, making room for its previous soil first. */
    ItemStack exchangeSoil(Ingredient wanted, ItemStack previous) {
        var taken = new ItemStack[]{ItemStack.EMPTY};
        boolean committed = transact(stores -> {
            var payment = GolemSupplies.reservePlain(stores, List.of(wanted));
            if (payment == null) return false;
            taken[0] = payment.paid(0);
            return payment.commit() && putOutputs(stores, List.of(previous));
        }, false);
        return committed ? taken[0] : ItemStack.EMPTY;
    }
    private void refreshEquipment(){
        golem.syncTool(tool());
        golem.showPower((battery().isEmpty()?0:DriveBattery.tier(battery()))|(gear.getStackInSlot(ENGINE).isEmpty()?0:4));
    }

    static boolean accepts(int slot,ItemStack item){
        return switch(slot){
            case TOOL->OmniTool.is(item);
            case SPRING->item.getItem() instanceof EquipmentContent.BatteryItem;
            case ENGINE->RefineryEngines.tier(item)>=0;
            case SOLAR->item.getItem() instanceof BlockItem block&&block.getBlock() instanceof SolarThermalPanelBlock;
            default->false;
        };
    }

    static boolean fitting(ItemStack item){
        if(profession(item)>=0)return true;
        var module=StationModule.of(item);
        if(module==StationModule.TOOLMAKING||module==StationModule.MECHANICAL_CRAFTING||module==StationModule.SURVEY_RECEIVER
                ||com.simibubi.create.AllBlocks.FLUID_TANK.isIn(item)
                ||item.is(com.simibubi.create.AllBlocks.MECHANICAL_CRAFTER.get().asItem()))return true;
        if(item.is(ProjectTableContent.ITEM.get())||RefineryUpgrade.isRefinery(item)||RefineryMesh.of(item)!=RefineryMesh.NONE
                ||item.is(CompanionContent.CARGO_RACK.get())||RefineryHearth.accepts(item)
                ||item.getItem() instanceof StorageMatrixItem||item.getItem() instanceof CogCoreItem
                ||item.is(ProjectTableContent.BARREL_DRAWER.get())||item.is(ProjectTableContent.PACKED_BARREL_DRAWER.get()))return true;
        for(int slot=0;slot<EQUIPMENT_SLOTS;slot++)if(accepts(slot,item))return true;
        return false;
    }

    private ProjectTableEntity createTable(){
        var result=new ProjectTableEntity(BlockPos.ZERO,ProjectTableContent.BLOCK.get().defaultBlockState());
        result.attachTo(golem);
        result.setLevel(golem.level());
        return result;
    }
    private AdvancedRefineryEntity createRefinery(){
        var result=new AdvancedRefineryEntity(BlockPos.ZERO,AdvancedWorksContent.REFINERY.get().defaultBlockState());
        result.attachTo(golem);
        return result;
    }

    /** Return the number of paid items installed, or zero when the fitting cannot be made. */
    int fit(ItemStack item,boolean secondary){
        if(item.isEmpty())return 0;
        int profession=profession(item);
        if(profession>=0){
            if(hasProfession(profession))return 0;
            professions.setStackInSlot(profession,item.copyWithCount(1));return 1;
        }
        if(item.is(CompanionContent.CARGO_RACK.get())){
            if(cargoSlots()==MAX_CARGO)return 0;
            cargoPages++;
            return 1;
        }
        if(item.is(ProjectTableContent.ITEM.get())){
            if(table!=null)return 0;
            var next=createTable();
            var data=item.get(DataComponents.BLOCK_ENTITY_DATA);
            if(data!=null)data.loadInto(next,golem.registryAccess());
            next.applyComponentsFromItemStack(item);
            if(!next.activeWorkerLeases().isEmpty())return 0;
            table=next;
            return 1;
        }
        if(RefineryUpgrade.isRefinery(item)){
            if(refinery!=null)return 0;
            var next=createRefinery();
            var data=item.get(DataComponents.BLOCK_ENTITY_DATA);
            if(data!=null)data.loadInto(next,golem.registryAccess());
            next.applyComponentsFromItemStack(item);
            // Two configured workshops cannot share the same grid, and two installed hearths cannot share a socket.
            if(!next.hall.job.empty()||next.generator.hasFuelGenerator()||!next.table().activeWorkerLeases().isEmpty()||!hearth.isEmpty()&&!next.hearth.empty())return 0;
            if(table!=null){
                if(!next.table().saveCustomOnly(golem.registryAccess()).equals(createTable().saveCustomOnly(golem.registryAccess())))return 0;
                if(!next.canAdoptTableFluids(table))return 0;
                next.table().loadAdditional(table.saveCustomOnly(golem.registryAccess()),golem.registryAccess());
                next.adoptTableFluids();
            }
            if(!hearth.isEmpty()){next.installHearth(hearth);hearth=ItemStack.EMPTY;}
            refinery=next;
            table=refinery.table();
            return 1;
        }
        if(item.getItem() instanceof StorageMatrixItem)return table==null?0:table.feedMatrices(item);
        var module=StationModule.of(item);
        if(module==StationModule.TOOLMAKING||module==StationModule.SURVEY_RECEIVER||module==StationModule.MECHANICAL_CRAFTING)
            return table!=null&&(!module.refineryOnly||refinery!=null)&&table.installModule(item)?1:0;
        if(RefineryFluidPool.isCreateTank(item))
            return table!=null&&table.hasModule(StationModule.TOOLMAKING)?table.fluidPool().installTanks(item,secondary?item.getCount():1):0;
        if(item.is(com.simibubi.create.AllBlocks.MECHANICAL_CRAFTER.get().asItem()))
            return refinery==null?0:Math.max(0,refinery.feedCrafters(secondary?item.getCount():1));
        if(item.is(ProjectTableContent.BARREL_DRAWER.get())||item.is(ProjectTableContent.PACKED_BARREL_DRAWER.get()))
            return table!=null&&table.installDrawer(item)?1:0;
        if(item.getItem() instanceof CogCoreItem)
            return refinery!=null&&refinery.fitCogCore(item)?1:0;
        var mesh=RefineryMesh.of(item);
        if(mesh!=RefineryMesh.NONE)
            return refinery!=null&&refinery.meshes.insertItem(mesh.ordinal()-1,item.copyWithCount(1),false).isEmpty()?1:0;
        if(RefineryHearth.accepts(item)){
            if(hearthFitted())return 0;
            if(refinery!=null)return refinery.installHearth(item)?1:0;
            hearth=item.copyWithCount(1);
            return 1;
        }
        if(secondary&&refinery!=null&&RefineryEngines.tier(item)>=0)return refinery.installEngine(item)?1:0;
        for(int slot=0;slot<EQUIPMENT_SLOTS;slot++){
            if(accepts(slot,item)&&gear.getStackInSlot(slot).isEmpty()){
                gear.setStackInSlot(slot,item.copyWithCount(1));
                return 1;
            }
        }
        return 0;
    }

    boolean transferFluid(ServerPlayer player,InteractionHand hand){
        var pool = table == null ? null : table.fluidPool();
        return pool != null && FluidUtil.interactWithFluidHandler(player, hand, pool)
                || FluidUtil.interactWithFluidHandler(player, hand, basin);
    }

    /*
     * Where gathered and produced items go (#260). An installed Project Table, or the table inside an installed
     * Refinery, takes them first in its supplies drawer, under that drawer's own capacity and exact-component
     * grouping. Whatever it cannot hold goes to the original cargo slots. Without a table, cargo alone is used.
     * Nothing already in cargo moves.
     */
    private static boolean storable(ItemStack stack){return !stack.isEmpty()&&!stack.is(CompanionContent.COMPANION.get());}

    /** Store what fits, supplies first, and return the rest. */
    ItemStack stow(ItemStack stack,boolean simulate){
        if(!storable(stack))return stack;
        var rest=stack;
        if(table!=null){
            if(stack.getCount()<=stack.getMaxStackSize())rest=table.depositDrawer(-1,stack,simulate);
            else{
                var supplies=table.scratch();
                rest=supply(supplies,stack);
                if(!simulate&&rest.getCount()<stack.getCount())table.applySupply(supplies);
            }
        }
        return rest.isEmpty()?rest:ItemHandlerHelper.insertItemStacked(cargo,rest,simulate);
    }

    /**
     * Store every stack or none. One trial on copies of the supplies drawer and the open cargo slots decides for the
     * whole list, including bonus outputs; only a complete trial is published.
     */
    boolean store(List<ItemStack> stacks){return deposit(stacks,false);}
    boolean deposit(List<ItemStack> stacks,boolean simulate){
        var supplies=table==null?null:table.scratch();
        var trial=new ItemStackHandler(cargoSlots()){
            @Override public boolean isItemValid(int slot,ItemStack stack){return storable(stack);}
        };
        for(int slot=0;slot<cargoSlots();slot++)trial.setStackInSlot(slot,cargo.getStackInSlot(slot).copy());
        for(var stack:stacks){
            if(stack.isEmpty())continue;
            if(!storable(stack))return false;
            var rest=supplies==null?stack.copy():supply(supplies,stack);
            if(!rest.isEmpty()&&!ItemHandlerHelper.insertItemStacked(trial,rest,false).isEmpty())return false;
        }
        if(!simulate){
            if(supplies!=null)table.applySupply(supplies);
            applyCargo(trial);
        }
        return true;
    }
    private void applyCargo(ItemStackHandler trial){
        for(int slot=0;slot<cargoSlots();slot++)
            if(!ItemStack.matches(cargo.getStackInSlot(slot),trial.getStackInSlot(slot)))cargo.setStackInSlot(slot,trial.getStackInSlot(slot));
    }

    /** Deposit legal-sized slices into a detached supplies copy; return what it could not hold. */
    private static ItemStack supply(ProjectTableEntity supplies,ItemStack stack){
        var rest=stack.copy();
        while(!rest.isEmpty()){
            var slice=rest.copyWithCount(Math.min(rest.getCount(),Math.max(1,rest.getMaxStackSize())));
            int held=slice.getCount()-supplies.depositDrawer(-1,slice,false).getCount();
            rest.shrink(held);
            if(held<slice.getCount())break;
        }
        return rest;
    }

    boolean mend(ItemStack material){
        var tool=tool();
        int value=OmniTool.repairValue(tool,material);
        if(value==0||!tool.isDamaged())return false;
        gear.setStackInSlot(TOOL,OmniTool.repairByValue(tool,value));
        skills.award(GolemSkills.Discipline.TOOLMAKING,1);
        return true;
    }

    /** Repair from cargo, or from the installed supplies drawer (#260), which now receives the companion's finds. */
    private void mendFromCargo(){
        var tool=tool();
        if(!OmniTool.is(tool)||tool.getDamageValue()<OmniTool.repairPer(tool))return;
        int selected=-1,best=0;
        boolean supplies=false;
        for(int slot=0;slot<cargoSlots();slot++){
            int value=OmniTool.repairValue(tool,cargo.getStackInSlot(slot));
            // Leave expensive blocks for deliberate repairs unless the tool can use all the material.
            if(value<=0||value<=best||OmniTool.repairPoints(tool,value)>tool.getDamageValue())continue;
            best=value;
            selected=slot;
        }
        // Cargo wins ties. Protected reserves in the drawer are never spent on repairs.
        if(table!=null)for(int slot=table.nextSupplySlot(ProjectTableEntity.GRID);slot>=0;slot=table.nextSupplySlot(slot+1)){
            if(table.automationCount(slot)<=0)continue;
            int value=OmniTool.repairValue(tool,table.drawerPreview(slot));
            if(value<=0||value<=best||OmniTool.repairPoints(tool,value)>tool.getDamageValue())continue;
            best=value;
            selected=slot;
            supplies=true;
        }
        if(selected>=0)mend(supplies?table.withdrawAutomated(selected,1,false):cargo.extractItem(selected,1,false));
    }

    private int solarWatts(ServerLevel level){
        if(!(gear.getStackInSlot(SOLAR).getItem() instanceof BlockItem item)
                ||!(item.getBlock() instanceof SolarThermalPanelBlock panel)
                ||!SolarThermalNetwork.panelSeesSky(level,golem.blockPosition()))return 0;
        return Math.round(panel.multiplier*SolarThermalNetwork.WATTS_PER_PANEL*SolarThermalNetwork.solarFactor(level));
    }

    void tick(ServerLevel level){
        if(HubContent.isHub(level)){
            production.pause("Production pauses in the public Exchange");
            if(refinery!=null)refinery.portableTick(0);
            return;
        }
        int engine=RefineryEngines.tier(gear.getStackInSlot(ENGINE));
        int solar=solarWatts(level);
        int thermal=solar+(refinery==null?0:refinery.hearth.watts());
        heat=Math.min(HEAT_CAPACITY,heat+thermal/20);
        int supply=(engine<0?0:8*(engine+1))+(solar+99)/100;
        var cell=battery();
        if(!cell.isEmpty())DriveBattery.receive(cell,supply);
        if(golem.tickCount%20==0)mendFromCargo();
        production.tick(level);
        if(refinery==null)return;
        refinery.hearth.portableTick(solar);
        if(!running){refinery.portableTick(0);return;}
        if(!refinery.portableNeedsDrive()){refinery.portableTick(0);return;}
        float impact=Math.max(1,refinery.calculateStressApplied());
        var rack=refinery.engines;
        float direct=rack.enabled()&&!rack.empty()?rack.ratedCapacity():0;
        int budget=cell.isEmpty()?supply:Math.min(128,DriveBattery.charge(cell));
        // 16 SU of flywheel work per drive unit. Internal refinery engines keep their usual SU limit.
        int rpm=Integer.highestOneBit(Math.min(rack.empty()?256:rack.selectedRpm(),(int)((direct+16*budget)/impact)));
        if(golem.rotorFlying())rpm=Math.min(rpm,32);
        int cost=(int)Math.ceil(Math.max(0,rpm*impact-direct)/16);
        if(rpm<8||!cell.isEmpty()&&!DriveBattery.spend(cell,cost))rpm=0;
        refinery.portableTick(rpm);
    }

    CompoundTag save(){
        var data=new CompoundTag();
        var regs=golem.registryAccess();
        data.putInt("CargoPages",cargoPages);
        data.put("Cargo",cargo.serializeNBT(regs));
        data.put("Gear",gear.serializeNBT(regs));
        data.put("Skills",skills.save());
        data.put("Basin",basin.writeToNBT(regs,new CompoundTag()));
        data.put("Professions",professions.serializeNBT(regs));
        data.put("Production",production.save());
        data.putInt("Heat",heat);data.putBoolean("Gardening",gardening);
        if(!hearth.isEmpty())data.put("Hearth",hearth.save(regs));
        if(refinery!=null){
            var plant=new CompoundTag();
            refinery.writeModule(plant,regs);
            data.put("Refinery",plant);
            data.putBoolean("Running",running);
        }else if(table!=null)data.put("Table",table.saveCustomOnly(regs));
        return data;
    }

    void load(CompoundTag data){
        var regs=golem.registryAccess();
        cargoPages=Math.clamp(data.getInt("CargoPages"),1,MAX_CARGO/CARGO_PAGE);
        if(data.getCompound("Cargo").getInt("Size")==MAX_CARGO)cargo.deserializeNBT(regs,data.getCompound("Cargo"));
        if(data.getCompound("Gear").getInt("Size")==EQUIPMENT_SLOTS)gear.deserializeNBT(regs,data.getCompound("Gear"));
        refreshEquipment();
        skills.load(data.getCompound("Skills"));
        basin.readFromNBT(regs,data.getCompound("Basin"));
        if(data.getCompound("Professions").getInt("Size")==PROFESSIONS)professions.deserializeNBT(regs,data.getCompound("Professions"));
        heat=Math.clamp(data.getInt("Heat"),0,HEAT_CAPACITY);gardening=data.getBoolean("Gardening");
        production.load(data.getCompound("Production"));
        hearth=ItemStack.parseOptional(regs,data.getCompound("Hearth"));
        refinery=null;
        table=null;
        if(data.contains("Refinery",10)){
            refinery=createRefinery();
            refinery.readModule(data.getCompound("Refinery"),regs);
            table=refinery.table();
        }else if(data.contains("Table",10)){
            table=createTable();
            table.loadAdditional(data.getCompound("Table"),regs);
        }
        running=refinery!=null&&data.getBoolean("Running");
    }
}
