package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.api.stress.BlockStressValues;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.crafting.CompoundIngredient;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/**
 * Tends the Crop and Tree Pots it can reach (the 26 blocks around it) for the Project Table or refinery in front of
 * it. In order of urgency it empties output trays into the drawer, harvests ripe pots, gives pots the soil their
 * plant needs, plants empty pots, waters pots that use water, spends its bone meal, and composts surplus plant matter
 * with gravel into dirt. Each action costs rotational work.
 *
 * <p>The pot owns the choice of plant. The gardener tends existing plants and fetches the exact seed requested
 * by an empty pot. An unassigned pot stays fallow.
 *
 * <p>Water comes from an Advanced Refinery's water reservoir, or from water buckets in the drawer (the empty bucket
 * goes back).
 */
public final class GardenerGolemEntity extends AbstractMechanicalGolemEntity {
    /** Work per action: 1,024 is 32 ticks at 32 RPM, 4 ticks at 256 RPM. */
    public static final float ACTION_WORK=1024;
    /** Composting never takes a plant item below one stack, and stops once the drawer holds a stack of dirt. */
    public static final int RESERVE=64, DIRT_TARGET=64, COMPOST_PER_DIRT=8;
    /** A pot that uses water gets one bucket, once: pots never drink it down. */
    public static final int WATER_LOW=GardenPotEntity.WATER_CAPACITY;
    private float work;
    /** Bone meal goes round the pots in turn, so a fast crop cannot starve a slow tree. */
    private int mealCursor;
    /**
     * Optional tools. A hoe adds one of the main produce to every Crop Pot harvest; shears add two leaf blocks to every
     * Tree Pot harvest. Each costs the tool one use. An Omni-Tool with tilling fits the hoe slot and one with shearing
     * the shears slot: it learns that function from the work (no player earns skill), a tilling one speeds the
     * Gardener up with its level, and the Gardener mends it with its core material from the drawer (or storage in
     * reach) rather than replacing it. An empty slot that its pots could use is filled from the drawer (or storage in
     * reach), and when there is no such tool the Gardener crafts an ordinary one if the drawer holds what it takes.
     */
    public static final int HOE=0,SHEARS=1;
    public final net.neoforged.neoforge.items.ItemStackHandler tools=new net.neoforged.neoforge.items.ItemStackHandler(2){
        @Override public int getSlotLimit(int slot){return 1;}
        @Override public boolean isItemValid(int slot,ItemStack s){
            return slot==HOE?s.getItem() instanceof net.minecraft.world.item.HoeItem||OmniTool.has(s,OmniTool.Function.TILLING)
                :s.getItem() instanceof net.minecraft.world.item.ShearsItem||OmniTool.has(s,OmniTool.Function.SHEARING);
        }
        @Override protected void onContentsChanged(int slot){setChanged();sendData();}
    };
    private long toolUses;
    public long toolUses(){return toolUses;}
    public ItemStack fittedTool(OmniTool.Function function){
        if(function!=OmniTool.Function.SHEARING&&function!=OmniTool.Function.TILLING)return ItemStack.EMPTY;
        return tools.getStackInSlot(workingSocket(function==OmniTool.Function.SHEARING?SHEARS:HOE));
    }
    @Override public ItemStack activeTool(){
        return fittedTool(currentDiscipline()==GolemSkills.Discipline.WOODCUTTING?OmniTool.Function.SHEARING:OmniTool.Function.TILLING);
    }
    /** Working now: linked to a workstation, turning, not paused. Pots in reach leave their harvest to it. */
    public boolean tending(){return harvesting&&(personalProduction().policy()!=ProductionPolicy.CRAFT_COUNT||remainingCrafts()>0)
            &&hasLinkedWorkstation()&&workRpm()!=0&&!isOverStressed()&&!isPausedByRedstone();}
    private String state="Place a Project Table or Advanced Refinery in front";
    private long harvests,plantings,boosts,dirtMade,waterings;
    private ItemStack harvestTarget=ItemStack.EMPTY;
    private boolean harvesting=true;
    @Override protected ProductionSettings defaultProduction(){return ProductionSettings.ALWAYS_WORK;}
    @Override protected ItemStack productionTarget(){return harvestTarget;}
    @Override protected void productionConfigured(){harvesting=true;}
    void selectHarvest(ItemStack sample){
        selectPlayerPolicy(sample);harvestTarget=sample.copyWithCount(1);harvesting=!sample.isEmpty();setChanged();sendData();
    }
    private boolean requestedHarvest(List<ItemStack> outputs){return harvestTarget.isEmpty()||outputs.stream().anyMatch(s->s.is(harvestTarget.getItem()));}
    boolean canTravelForHarvest(GolemWorkstation ws){return harvesting&&stockWait(ws).isEmpty()
            &&(personalProduction().policy()!=ProductionPolicy.KEEP_STOCK||!harvestTarget.isEmpty());}
    void harvestDelivered(List<ItemStack> outputs,boolean complete){
        finishCountedDelivery(outputs,complete);
    }
    @Override protected List<ItemStack> paidOutputs(){return mobility.harvestOutputs();}
    @Override protected boolean dispatchPaid(){return mobility.hasHarvest();}

    public GardenerGolemEntity(BlockPos p,BlockState s){super(GardenContent.GARDENER_ENTITY.get(),p,s);}
    @Override public String workerRole(){return "gardening";}
    public String status(){return mobility.away()?mobility.status():beltStatus(state);}
    @Override public String reportAction(){
        if(mobility.away())return mobility.status();
        for(int slot=0;slot<2;slot++){
            var tool=tools.getStackInSlot(slot);
            if(OmniTool.broken(tool))return beltStatus(state)+" · supply "+OmniTool.repairItem(tool).getDescription().getString()+" to mend "+tool.getHoverName().getString();
        }
        return beltStatus(state);
    }
    @Override protected String reportOrder(){return "Tending nearby Crop and Tree Pots";}
    @Override protected float remainingActionWork(){return Math.max(0,ACTION_WORK-work);}
    static final String RIPENING="Waiting for the next ripe pot";
    @Override protected int expectedWaitTicks(){
        return state.equals(RIPENING)?pots().stream().filter(GardenPotEntity::canGrow)
                .mapToInt(GardenPotEntity::ticksLeft).filter(t->t>=0).min().orElse(-1):-1;
    }
    public long harvests(){return harvests;}
    public long plantings(){return plantings;}
    public long boosts(){return boosts;}
    public long dirtMade(){return dirtMade;}
    public long waterings(){return waterings;}
    @Override public float calculateStressApplied(){return lastStressApplied=(float)BlockStressValues.getImpact(AllBlocks.MECHANICAL_MIXER.get())+mobility.stress();}
    @Override public Component quickStatus(){
        return Component.literal("Gardener Golem · "+pots().size()+" pots · "+state+" · "+harvests+" harvests, "+dirtMade+" dirt");
    }
    public Component menuTitle(){return Component.translatable("block.coppermine.gardener_golem");}

    /** Pots within one block in every direction, except the workstation itself. */
    public List<GardenPotEntity> pots(){
        if(beltMounted())return docks==null?List.of():docks.pots(dockSlot);
        var out=new ArrayList<GardenPotEntity>();if(level==null)return out;
        for(var at:BlockPos.betweenClosed(worldPosition.offset(-1,-1,-1),worldPosition.offset(1,1,1)))
            if (level.isLoaded(at) && (!(level instanceof net.minecraft.server.level.ServerLevel server)
                    || GolemOperator.ticking(server, at)) && level.getBlockEntity(at) instanceof GardenPotEntity pot) out.add(pot);
        return out;
    }
    private void idle(String text){state=text;waitingFor(text);setActiveBlockState(false);}

    @Override public void tick(){
        super.tick();if(level==null||level.isClientSide||isRemoved())return;
        if(mobility.away())return;
        var ws=resolveWorkstation();
        if(ws==null){idle(lastLeaseState==GolemWorkstation.LeaseResult.OCCUPIED?"Workshop already claimed":"Place a Project Table or Advanced Refinery in front");return;}
        if(isPausedByRedstone()){idle("Paused by redstone");return;}
        float rpm=Math.abs(workRpm());if(rpm==0||isOverStressed()){idle(isOverStressed()?"Dock overstressed · reduce load or add power":"Connect a working shaft");return;}
        var table=ws.drawer(level);if(table==null){idle("No drawer to work from");return;}
        if(dispatchPaid()){idle("Make room for the returning harvest");return;}
        if(!harvesting){idle("Harvest order cleared");return;}
        if(personalProduction().policy()==ProductionPolicy.KEEP_STOCK&&harvestTarget.isEmpty()){idle("Choose a harvest target in Order");return;}
        var waiting=stockWait(ws);if(!waiting.isEmpty()){idle(waiting);return;}
        mend(ws);
        var tooling=toolUp(ws,table,rpm);
        if(tooling!=null){if(!tooling.equals(state)){state=tooling;sendData();}showPreparation(tooling);setChanged();return;}
        var skill=nextGardenDiscipline();practicing(skill);
        work=Math.min(ACTION_WORK,work+workSpeed(rpm,skill));
        if(work<ACTION_WORK)return;
        var done=act((ServerLevel)level,ws,table);
        if(done!=null){work=0;state=done;setActiveBlockState(true);setChanged();sendData();}
        else {
            if(personalProduction().policy()==ProductionPolicy.UNTIL_DEPLETED&&pots().stream().noneMatch(p->p.hasOutputs()||p.ready())){
                selectHarvest(ItemStack.EMPTY);idle("Depleted · harvest order cleared");
            }else idle(waiting());
        }
    }
    private GolemSkills.Discipline nextGardenDiscipline(){
        var nearby=pots();
        if(nearby.stream().anyMatch(GardenPotEntity::hasOutputs))return GolemSkills.Discipline.GARDENING;
        for(var pot:nearby)if(pot.ready()&&!pot.needsReplant())return pot.tree()?GolemSkills.Discipline.WOODCUTTING:GolemSkills.Discipline.GARDENING;
        return GolemSkills.Discipline.GARDENING;
    }
    @Override protected float workSpeed(float rpm,GolemSkills.Discipline skill){
        float speed=super.workSpeed(rpm,skill);
        // Only an actual ripe-pot harvest uses the hoe or shears. Carrying, watering and crafting do not.
        if(skill!=GolemSkills.Discipline.GARDENING&&skill!=GolemSkills.Discipline.WOODCUTTING)return speed;
        var nearby=pots();if(nearby.stream().anyMatch(GardenPotEntity::hasOutputs))return speed;
        for(var pot:nearby)if(pot.ready()&&!pot.needsReplant()){
            var function=pot.tree()?OmniTool.Function.SHEARING:OmniTool.Function.TILLING;
            return speed*(1+OmniTool.golemBonus(fittedTool(function),function));
        }
        return speed;
    }
    private String waiting(){
        var pots=pots();if(pots.isEmpty())return beltMounted()?"Install Crop or Tree Pots":"Place Crop or Tree Pots next to me";
        if(pots.stream().noneMatch(GardenPotEntity::assigned))return "Choose a plant in a pot, or plant it by hand";
        for(var pot:pots){
            String location=beltMounted()?" · pot "+pot.getBlockPos().getX():" · pot "+pot.getBlockPos().toShortString();
            if(pot.hasOutputs()||pot.ready())return (beltMounted()?"Make room in belt supplies":"Make room for harvest in the drawer or nearby storage")+location;
            if(!pot.assigned())continue;
            if(!pot.planted())return "Supply "+pot.lock().getHoverName().getString()+" for planting"+location;
            if(!pot.canGrow())return pot.plant().getHoverName().getString()+" · "+pot.status()+location;
        }
        return RIPENING;
    }
    /** One action, or null when nothing needs doing. */
    private String act(ServerLevel sl,GolemWorkstation ws,ProjectTableEntity table){
        var pots=pots();
        fetchFromReach(ws,supplies(pots));
        for(var pot:pots)if(pot.hasOutputs()){
            if(!requestedHarvest(pot.outputs()))continue;
            if(!deliver(ws,pot.outputs()))continue;
            countPersonalOutput(pot.takeOutputs(),true);return "Emptied a pot's tray";
        }
        for(var pot:pots)if(pot.ready()&&!pot.needsReplant()){
            var plant=pot.plant();var drops=new ArrayList<>(pot.rollHarvest(sl));
            int used=withTool(pot,plant,drops);
            if(!requestedHarvest(drops))continue;
            var find=harvestFind(pot,used);
            if(!deliver(ws,find==null?drops:find.with(drops)))continue;
            countPersonalOutput(drops,true);
            committed(sl,pot,find);
            if(used>=0){tools.setStackInSlot(used,OmniTool.golemUse(tools.getStackInSlot(used),sl,pot.tree()?OmniTool.Function.SHEARING:OmniTool.Function.TILLING,1));toolUses++;}
            pot.harvested();harvests++;
            if(!beltMounted())VillageSchematics.produced(this, "garden", 1);
            completedWork(pot.tree()?GolemSkills.Discipline.WOODCUTTING:GolemSkills.Discipline.GARDENING,1);
            return "Harvested "+plant.getHoverName().getString();
        }
        for(var pot:pots){
            var plant=pot.intendedPlant();if(plant.isEmpty()||pot.needsReplant())continue;
            var soils=GardenPotEntity.needs(plant).soils();if(soils.contains(GardenPotEntity.soilOf(pot.soil())))continue;
            var soil=ws.tryWithdrawMatching(s->soils.contains(GardenPotEntity.soilOf(s)),1);if(soil.isEmpty())continue;
            var old=pot.takeSoil();
            if(!old.isEmpty()&&!ws.tryDepositOutputsAtomically(List.of(old))){pot.setSoil(old);ws.tryDepositOutputsAtomically(List.of(soil));continue;}
            pot.setSoil(soil);completedWork(GolemSkills.Discipline.GARDENING,1);return "Gave "+plant.getHoverName().getString()+" "+soil.getHoverName().getString();
        }
        for(var pot:pots)if(!pot.planted()&&pot.assigned()){
            var seed=ws.tryWithdrawMatching(pot::accepts,1);
            if(!seed.isEmpty()&&pot.plant(seed)){plantings++;completedWork(GolemSkills.Discipline.GARDENING,1);return "Planted "+seed.getHoverName().getString();}
            if(!seed.isEmpty())ws.tryDepositOutputsAtomically(List.of(seed));
        }
        for(var pot:pots)if(!pot.needsReplant()&&pot.usesWater()&&pot.water()<WATER_LOW&&water(table,pot)){waterings++;completedWork(GolemSkills.Discipline.GARDENING,1);return "Watered "+pot.plant().getHoverName().getString();}
        for(int n=0;n<pots.size();n++){
            var pot=pots.get(Math.floorMod(mealCursor+n,pots.size()));
            if(!pot.canGrow()||pot.ready())continue;
            if(ws.tryConsumeSupplyIngredient(Ingredient.of(Items.BONE_MEAL),1,false).isEmpty())break;
            mealCursor=Math.floorMod(mealCursor+n+1,pots.size());
            pot.boneMeal();boosts++;completedWork(GolemSkills.Discipline.GARDENING,1);if(!beltMounted())sl.levelEvent(1505,pot.getBlockPos(),15);return "Bone meal on "+pot.plant().getHoverName().getString();
        }
        if(compost(table)){dirtMade++;completedWork(GolemSkills.Discipline.GARDENING,1);return "Composted surplus into dirt";}
        return null;
    }
    private static Ingredient toolFor(int slot){return slot==HOE?Ingredient.of(net.minecraft.tags.ItemTags.HOES):Ingredient.of(Items.SHEARS);}
    /** At the reached pot. Outputs enter the worker's durable pannier and physically return with it. */
    List<ItemStack> collectRemote(GardenPotEntity pot,ProjectTableEntity table){
        boolean tray=pot.hasOutputs();
        if(!tray&&(!pot.ready()||pot.needsReplant()))return List.of();
        var drops=new ArrayList<>(tray?pot.outputs():pot.rollHarvest((ServerLevel)level));
        int tool=tray?-1:withTool(pot,pot.plant(),drops);
        if(!canTravelForHarvest(table)||!requestedHarvest(drops))return List.of();
        var find=tray?null:harvestFind(pot,tool);
        if(find!=null)drops=new ArrayList<>(find.with(drops));
        var staged=table.scratch();for(var item:drops)if(!staged.depositDrawer(-1,item,true).isEmpty())return List.of();else staged.depositDrawer(-1,item,false);
        if(tray)pot.takeOutputs();else{
            committed((ServerLevel)level,pot,find);
            if(tool>=0){tools.setStackInSlot(tool,OmniTool.golemUse(tools.getStackInSlot(tool),(ServerLevel)level,pot.tree()?OmniTool.Function.SHEARING:OmniTool.Function.TILLING,1));toolUses++;}
            pot.harvested();harvests++;completedWork(pot.tree()?GolemSkills.Discipline.WOODCUTTING:GolemSkills.Discipline.GARDENING,1);
        }
        setChanged();sendData();return drops;
    }
    /** A held harvest's find roll, by pot, kept until that harvest is stored. Not saved: a reload rolls again. */
    private record PendingFind(BlockState state,HarvestSkill.GolemFind find){}
    private final java.util.Map<BlockPos,PendingFind> pendingFinds=new java.util.HashMap<>();
    /**
     * The find this harvest rolls (#259), or null. Only an Omni-Tool doing the harvest rolls one, as a player's pot
     * harvest earns a find only through an Omni-Tool. A harvest that wasn't stored keeps its roll for its next attempt.
     */
    HarvestSkill.GolemFind harvestFind(GardenPotEntity pot,int socket){
        if(socket<0||!OmniTool.is(tools.getStackInSlot(socket)))return null;
        var state=pot.harvestState();
        var held=pendingFinds.get(pot.getBlockPos());
        if(held!=null&&held.state().equals(state))return held.find();
        var find=HarvestSkill.golemFind(skills(),level.random,tools.getStackInSlot(socket),state);
        pendingFinds.put(pot.getBlockPos().immutable(),new PendingFind(state,find));
        return find;
    }
    /** The harvest and its find are stored: move the ledger once and ring for a find. */
    private void committed(ServerLevel sl,GardenPotEntity pot,HarvestSkill.GolemFind find){
        pendingFinds.remove(pot.getBlockPos());
        if(find==null)return;
        find.commit(skills());
        if(find.found())Copperline.ring(sl,pot.getBlockPos(),1.25f);
    }
    private static OmniTool.Function function(int slot){return slot==HOE?OmniTool.Function.TILLING:OmniTool.Function.SHEARING;}
    /** Both sockets can drive a head on the same physical tool. Wear and XP go to that actual socket. */
    private int workingSocket(int slot){
        var f=function(slot);
        return !OmniTool.can(tools.getStackInSlot(slot),f)&&OmniTool.can(tools.getStackInSlot(1-slot),f)?1-slot:slot;
    }
    private boolean wants(int slot,List<GardenPotEntity> pots){
        return !working(slot)&&pots.stream().anyMatch(p->p.assigned()&&p.tree()==(slot==SHEARS));
    }
    private long inspectToolsAt;
    private int harvestRank=1;
    void learnFittings(net.minecraft.server.level.ServerPlayer player){
        int rank=HarvestSkill.rank(player);
        if(rank>harvestRank){harvestRank=rank;inspectToolsAt=0;setChanged();}
    }
    private static boolean plainHead(ItemStack stack,int slot){
        boolean head=slot==HOE?stack.getItem() instanceof net.minecraft.world.item.HoeItem:stack.getItem() instanceof net.minecraft.world.item.ShearsItem;
        if(!head)return false;
        var sample=stack.copyWithCount(1);
        if(sample.isDamaged())sample.setDamageValue(0);
        return ItemStack.isSameItemSameComponents(sample,new ItemStack(stack.getItem()));
    }
    private static int drawerSlot(ProjectTableEntity drawer,java.util.function.Predicate<ItemStack> accepts){
        for(int pos=ProjectTableEntity.GRID;pos<ProjectTableEntity.GRID+drawer.drawerSlots();pos++)
            if(drawer.automationCount(pos)>0&&accepts.test(drawer.drawerPreview(pos)))return pos;
        return -1;
    }
    private boolean canMend(ItemStack stack,ProjectTableEntity table,GolemWorkstation ws){
        return !OmniTool.broken(stack)||table.countAvailableIngredient(Ingredient.of(OmniTool.repairItem(stack)))>0||canReachRepairMetal(ws,OmniTool.repairItem(stack));
    }
    /**
     * Take a head/tool from a scratch drawer and return the displaced tool in the same transaction.
     * Only ordinary uncustomized hoes and shears can be consumed automatically as add-on heads.
     */
    private String preferOmni(ProjectTableEntity table,int slot,GolemWorkstation ws){
        var f=function(slot);if(OmniTool.can(fittedTool(f),f))return null;
        var held=tools.getStackInSlot(slot);var other=tools.getStackInSlot(1-slot);
        boolean mayFit=table.hasModule(StationModule.TOOLMAKING)
                &&harvestRank>=(slot==HOE?CopperlineConfig.tillingRank():CopperlineConfig.shearingRank());
        if(OmniTool.has(held,f)&&canMend(held,table,ws))return null;
        int candidate=drawerSlot(table,s->OmniTool.has(s,f)&&canMend(s,table,ws));
        var reach=candidate<0?reach(ws):GolemReach.NONE;
        if(candidate<0&&held.isEmpty()){
            var ready=reach.take(s->OmniTool.can(s,f),1);
            if(!ready.isEmpty()){
                tools.setStackInSlot(slot,ready.getFirst());
                return "Equipped "+ready.getFirst().getHoverName().getString();
            }
        }else if(candidate<0&&reach.fetchOne(table,s->OmniTool.can(s,f))){
            candidate=drawerSlot(table,s->OmniTool.can(s,f));
        }
        boolean extendOther=candidate<0&&mayFit&&OmniTool.is(other)&&!OmniTool.has(other,f)&&canMend(other,table,ws);
        if(candidate<0&&!extendOther&&mayFit){
            // Take at most one unmodified tool before considering a new head.
            candidate=drawerSlot(table,s->OmniTool.is(s)&&canMend(s,table,ws));
            if(candidate<0&&(plainHead(held,slot)||drawerSlot(table,s->plainHead(s,slot))>=0||reach.canTakeOne(s->plainHead(s,slot)))
                    &&reach.fetchOne(table,OmniTool::usable))candidate=drawerSlot(table,OmniTool::usable);
        }
        if(candidate<0&&!extendOther)return null;
        var sample=extendOther?other:table.drawerPreview(candidate);
        boolean add=!OmniTool.has(sample,f);
        if(add&&!mayFit)return null;
        boolean useHeld=add&&plainHead(held,slot);
        int donor=add&&!useHeld?drawerSlot(table,s->plainHead(s,slot)):-1;
        if(add&&!useHeld&&donor<0){
            if(!reach.fetchOne(table,s->plainHead(s,slot)))return null;
            donor=drawerSlot(table,s->plainHead(s,slot));if(donor<0)return null;
        }
        var staged=table.scratch();
        var next=extendOther?other:staged.withdrawAutomated(candidate,1,false);
        if(next.isEmpty())return null;
        if(add){
            var head=useHeld?held:staged.withdrawAutomated(donor,1,false);
            var plan=ToolmakingMenu.gardenHead(next,head,harvestRank);
            if(plan.result().isEmpty())return null;
            next=plan.result();
        }
        if(!extendOther&&!useHeld&&!held.isEmpty()&&!staged.depositDrawer(-1,held.copy(),false).isEmpty())return null;
        table.applySupply(staged);
        if(extendOther&&useHeld)tools.setStackInSlot(slot,ItemStack.EMPTY);
        tools.setStackInSlot(extendOther?1-slot:slot,next);
        if(add)completedWork(GolemSkills.Discipline.TOOLMAKING,1);
        return (add?"Fitted "+f.getSerializedName()+" head to ":"Equipped ")+next.getHoverName().getString();
    }
    private String toolUp(GolemWorkstation ws,ProjectTableEntity table,float rpm){
        var pots=pots();
        if(level.getGameTime()>=inspectToolsAt){
            inspectToolsAt=level.getGameTime()+20;
            for(int slot=0;slot<2;slot++){
                boolean tree=slot==SHEARS;
                if(pots.stream().noneMatch(p->p.assigned()&&p.tree()==tree))continue;
                String fitted=preferOmni(table,slot,ws);
                if(fitted!=null)return fitted;
            }
        }
        for(int slot=0;slot<2;slot++){
            if(!wants(slot,pots))continue;
            final int s=slot;
            // A broken tool is still the player's tool. It will resume once its core metal is available.
            if(!tools.getStackInSlot(slot).isEmpty())continue;
            var fit=ws.tryWithdrawMatching(t->!OmniTool.is(t)&&tools.isItemValid(s,t),1);
            if(!fit.isEmpty()){tools.setStackInSlot(slot,fit);return "Fitted "+fit.getHoverName().getString();}
            var making=prepare(ws,List.of(toolFor(slot)),rpm,false);
            if(making!=null)return making;
        }
        return null;
    }
    private boolean working(int slot){
        var t=tools.getStackInSlot(workingSocket(slot));return !t.isEmpty()&&!OmniTool.broken(t);
    }
    private long mendTick=-1000;
    /** Mend a fitted Omni-Tool from the drawer with its core material once it is a quarter worn. */
    private void mend(GolemWorkstation ws){
        long now=level.getGameTime();if(now-mendTick<20)return;mendTick=now;
        for(int slot:new int[]{HOE,SHEARS}){
            var t=tools.getStackInSlot(slot);int units=OmniTool.repairUnits(t);
            if(units==0||(!OmniTool.broken(t)&&t.getDamageValue()<t.getMaxDamage()/4))continue;
            var metal=OmniTool.repairItem(t);
            int have=Math.min(units,ws.countAvailableIngredient(Ingredient.of(metal)));
            if(have==0){
                if(!canReachRepairMetal(ws,metal)||reach(ws).take(s->s.is(metal),1).isEmpty())continue;
                have=1;
            }else{
                var paid=ws.tryWithdrawMatching(m->m.is(metal),have);if(paid.isEmpty())continue;
                have=paid.getCount();
            }
            tools.setStackInSlot(slot,OmniTool.repair(t,have));toolRepairs++;completedWork(GolemSkills.Discipline.TOOLMAKING,1);
        }
    }
    private long toolRepairs;
    public long toolRepairs(){return toolRepairs;}
    /** Add a fitted tool's extra to {@code drops}; returns the tool slot that did the work, or -1. */
    private int withTool(GardenPotEntity pot,ItemStack plant,List<ItemStack> drops){
        if(!pot.tree()&&working(HOE)){
            var main=mainProduce(drops,plant);if(main.isEmpty())return -1;
            drops.add(main.copyWithCount(1));return workingSocket(HOE);
        }
        if(pot.tree()&&working(SHEARS)){
            var sapling=GardenPotEntity.plantBlockOf(plant);if(sapling==null)return -1;
            drops.add(new ItemStack(GardenPotEntity.leavesFor(sapling),2));return workingSocket(SHEARS);
        }
        return -1;
    }
    /** The harvest's main produce: the most plentiful drop that is not the seed, else the seed (carrots, cane). */
    static ItemStack mainProduce(List<ItemStack> drops,ItemStack plant){
        ItemStack best=ItemStack.EMPTY;
        for(var s:drops)if(!s.isEmpty()&&!ItemStack.isSameItem(s,plant)&&s.getCount()>best.getCount())best=s;
        if(!best.isEmpty())return best;
        for(var s:drops)if(ItemStack.isSameItem(s,plant))return s;
        return ItemStack.EMPTY;
    }
    /** What the pots are short of: soil for their plant, a seed for an empty pot, and bone meal while anything grows. */
    private List<Ingredient> supplies(List<GardenPotEntity> pots){
        var out=new ArrayList<Ingredient>();
        var requestedSeeds=new HashSet<Item>();
        var requestedSoils=new HashSet<EnumSet<GardenPotEntity.Soil>>();
        for(var pot:pots){
            var plant=pot.intendedPlant();
            if(plant.isEmpty()||pot.needsReplant())continue;
            var soils=GardenPotEntity.needs(plant).soils();
            if(!soils.contains(GardenPotEntity.soilOf(pot.soil()))&&requestedSoils.add(soils)){
                out.add(CompoundIngredient.of(soils.stream().map(soil->Ingredient.of(soil.tag)).toArray(Ingredient[]::new)));
            }
            if(!pot.planted()&&requestedSeeds.add(plant.getItem()))out.add(Ingredient.of(plant.getItem()));
        }
        if(pots.stream().anyMatch(p->p.canGrow()&&!p.ready()))out.add(Ingredient.of(Items.BONE_MEAL));
        for(int slot:new int[]{HOE,SHEARS}){
            if(wants(slot,pots))out.add(toolFor(slot)); // fetch a spare from storage in reach
            var t=tools.getStackInSlot(slot);
            if(OmniTool.repairUnits(t)>0&&t.getDamageValue()>=t.getMaxDamage()/4)out.add(Ingredient.of(OmniTool.repairItem(t))); // and mending material
        }
        return out;
    }
    /**
     * A bucket's worth of water: from a Spring or tank in reach, from the refinery's reservoir (keeping what it needs to
     * run), or from a water bucket in the drawer (the empty bucket goes back).
     */
    private boolean water(ProjectTableEntity table,GardenPotEntity pot){
        if(pot.waterRoom()<1000)return false;
        var got=reach(null).drain(net.minecraft.world.level.material.Fluids.WATER,1000);
        if(!got.isEmpty()){pot.pour(got.getAmount());return true;}
        var refinery=beltMounted()?table.portableRefinery()
                :level.getBlockEntity(table.getBlockPos()) instanceof AdvancedRefineryEntity plant?plant:null;
        if(refinery!=null&&refinery.water.getFluidAmount()>=2000){
            refinery.water.drain(1000,IFluidHandler.FluidAction.EXECUTE);pot.pour(1000);return true;
        }
        // The drawer transaction returns the empty bucket as a crafting remainder.
        if(table.transformSupply(List.of(Ingredient.of(Items.WATER_BUCKET)),List.of(),false)){pot.pour(1000);return true;}
        return false;
    }
    /** Eight units of surplus plant matter and one gravel make one dirt. */
    boolean compost(ProjectTableEntity table){
        if(table.countItem(Items.DIRT)>=DIRT_TARGET||table.countItem(Items.GRAVEL)<1)return false;
        var ins=new ArrayList<Ingredient>();
        for(int i=0;i<table.drawerSlots()&&ins.size()<COMPOST_PER_DIRT;i++){
            var s=table.drawerPreview(ProjectTableEntity.GRID+i);
            if(s.isEmpty()||ComposterBlock.COMPOSTABLES.getFloat(s.getItem())<=0)continue;
            int spare=table.drawerCount(ProjectTableEntity.GRID+i)-RESERVE;
            for(int n=0;n<spare&&ins.size()<COMPOST_PER_DIRT;n++)ins.add(Ingredient.of(s.getItem()));
        }
        if(ins.size()<COMPOST_PER_DIRT)return false;
        ins.add(Ingredient.of(Items.GRAVEL));
        return table.transformSupply(ins,List.of(new ItemStack(Items.DIRT)),false);
    }

    @Override protected boolean hasPackedCargo(){
        return !harvestTarget.isEmpty()||!harvesting||harvestRank>1||harvests>0||plantings>0||boosts>0||dirtMade>0||waterings>0||toolUses>0||toolRepairs>0
            ||!tools.getStackInSlot(HOE).isEmpty()||!tools.getStackInSlot(SHEARS).isEmpty();
    }
    @Override protected void writeCargo(CompoundTag t,HolderLookup.Provider r){
        if(!harvestTarget.isEmpty())t.put("HarvestTarget",harvestTarget.save(r));t.putBoolean("Harvesting",harvesting);
        if(work>0)t.putFloat("GardenWork",work);t.putString("GardenState",state);
        t.putLong("Harvests",harvests);t.putLong("Plantings",plantings);t.putLong("Boosts",boosts);t.putLong("DirtMade",dirtMade);t.putLong("Waterings",waterings);
        if(!tools.getStackInSlot(HOE).isEmpty()||!tools.getStackInSlot(SHEARS).isEmpty())t.put("Tools",tools.serializeNBT(r));
        if(harvestRank>1)t.putInt("FittingHarvestRank",harvestRank);
        if(toolUses>0)t.putLong("ToolUses",toolUses);
        if(toolRepairs>0)t.putLong("ToolRepairs",toolRepairs);
        if(mealCursor>0)t.putInt("MealCursor",mealCursor);
    }
    @Override protected void readCargo(CompoundTag t,HolderLookup.Provider r){
        harvestTarget=ItemStack.parseOptional(r,t.getCompound("HarvestTarget"));harvesting=!t.contains("Harvesting")||t.getBoolean("Harvesting");
        work=Math.max(0,t.getFloat("GardenWork"));if(t.contains("GardenState"))state=t.getString("GardenState");
        harvests=t.getLong("Harvests");plantings=t.getLong("Plantings");boosts=t.getLong("Boosts");dirtMade=t.getLong("DirtMade");waterings=t.getLong("Waterings");
        tools.setStackInSlot(HOE,ItemStack.EMPTY);tools.setStackInSlot(SHEARS,ItemStack.EMPTY);
        if(t.contains("Tools",10)){tools.deserializeNBT(r,t.getCompound("Tools"));if(tools.getSlots()!=2)tools.setSize(2);}
        harvestRank=Math.max(1,t.getInt("FittingHarvestRank"));
        toolUses=t.getLong("ToolUses");
        toolRepairs=Math.max(0,t.getLong("ToolRepairs"));mealCursor=Math.max(0,t.getInt("MealCursor"));
    }
}
