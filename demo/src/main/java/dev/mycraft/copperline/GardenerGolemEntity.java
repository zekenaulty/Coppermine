package dev.mycraft.copperline;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.api.stress.BlockStressValues;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/**
 * Tends the Crop and Tree Pots it can reach (the 26 blocks around it) for the Project Table or refinery in front of
 * it. In order of urgency it empties output trays into the drawer, harvests ripe pots, gives pots the soil their
 * plant needs, plants empty pots, waters pots that use water, spends its bone meal, and composts surplus plant matter
 * with gravel into dirt. Each action costs rotational work.
 *
 * <p>What it plants: a pot's own locked plant first; otherwise the Gardener's chosen crop (for Crop Pots) or
 * sapling (for Tree Pots); with no choice, the first seed in the drawer that fits.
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
    private ItemStack crop=ItemStack.EMPTY,sapling=ItemStack.EMPTY;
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
        return function==OmniTool.Function.SHEARING?tools.getStackInSlot(SHEARS)
                :function==OmniTool.Function.TILLING?tools.getStackInSlot(HOE):ItemStack.EMPTY;
    }
    @Override public ItemStack activeTool(){
        return fittedTool(currentDiscipline()==GolemSkills.Discipline.WOODCUTTING?OmniTool.Function.SHEARING:OmniTool.Function.TILLING);
    }
    /** Working now: linked to a workstation, turning, not paused. Pots in reach leave their harvest to it. */
    public boolean tending(){return hasLinkedWorkstation()&&getSpeed()!=0&&!isOverStressed()&&!isPausedByRedstone();}
    private String state="Place a Project Table or Advanced Refinery in front";
    private long harvests,plantings,boosts,dirtMade,waterings;

    public GardenerGolemEntity(BlockPos p,BlockState s){super(GardenContent.GARDENER_ENTITY.get(),p,s);}
    @Override public String workerRole(){return "gardening";}
    public String status(){return state;}
    public long harvests(){return harvests;}
    public long plantings(){return plantings;}
    public long boosts(){return boosts;}
    public long dirtMade(){return dirtMade;}
    public long waterings(){return waterings;}
    public ItemStack crop(){return crop.copy();}
    public ItemStack sapling(){return sapling.copy();}
    /** Choose the plant for Crop Pots ({@code tree} false) or Tree Pots; empty means anything that fits. */
    public boolean choose(boolean tree,ItemStack s){
        if(!s.isEmpty()&&!(tree?GardenPotEntity.treePlant(s):GardenPotEntity.cropPlant(s)))return false;
        var pick=s.isEmpty()?ItemStack.EMPTY:s.copyWithCount(1);
        if(tree)sapling=pick;else crop=pick;
        setChanged();sendData();return true;
    }
    public boolean editable(ServerPlayer p){return !isRemoved()&&p.canInteractWithBlock(worldPosition,4);}
    @Override public float calculateStressApplied(){return lastStressApplied=(float)BlockStressValues.getImpact(AllBlocks.MECHANICAL_MIXER.get());}
    @Override public Component quickStatus(){
        return Component.literal("Gardener Golem · "+pots().size()+" pots · "+state+" · "+harvests+" harvests, "+dirtMade+" dirt");
    }
    public Component menuTitle(){return Component.translatable("block.mycraft.gardener_golem");}

    /** Pots within one block in every direction, except the workstation itself. */
    public List<GardenPotEntity> pots(){
        var out=new ArrayList<GardenPotEntity>();if(level==null)return out;
        for(var at:BlockPos.betweenClosed(worldPosition.offset(-1,-1,-1),worldPosition.offset(1,1,1)))
            if(level.isLoaded(at)&&level.getBlockEntity(at) instanceof GardenPotEntity pot)out.add(pot);
        return out;
    }
    private void idle(String text){if(!text.equals(state)){state=text;sendData();}setActiveBlockState(false);}

    @Override public void tick(){
        super.tick();if(level==null||level.isClientSide||isRemoved())return;
        var ws=resolveWorkstation();
        if(ws==null){idle(lastLeaseState==GolemWorkstation.LeaseResult.OCCUPIED?"Workshop already claimed":"Place a Project Table or Advanced Refinery in front");return;}
        if(isPausedByRedstone()){idle("Paused by redstone");return;}
        float rpm=Math.abs(getSpeed());if(rpm==0||isOverStressed()){idle("Connect a working shaft");return;}
        var table=ProjectTableEntity.at(level,ws.workstationPos());if(table==null){idle("No drawer to work from");return;}
        var tooling=toolUp(ws,rpm);
        if(tooling!=null){if(!tooling.equals(state)){state=tooling;sendData();}setActiveBlockState(true);setChanged();return;}
        mend(ws);
        var skill=nextGardenDiscipline();practicing(skill);
        work=Math.min(ACTION_WORK,work+workSpeed(rpm,skill));
        if(work<ACTION_WORK)return;
        var done=act((ServerLevel)level,ws,table);
        if(done!=null){work=0;state=done;setActiveBlockState(true);setChanged();sendData();}
        else idle(waiting());
    }
    private GolemSkills.Discipline nextGardenDiscipline(){
        var nearby=pots();
        if(nearby.stream().anyMatch(GardenPotEntity::hasOutputs))return GolemSkills.Discipline.GARDENING;
        for(var pot:nearby)if(pot.ready())return pot.tree()?GolemSkills.Discipline.WOODCUTTING:GolemSkills.Discipline.GARDENING;
        return GolemSkills.Discipline.GARDENING;
    }
    @Override protected float workSpeed(float rpm,GolemSkills.Discipline skill){
        float speed=super.workSpeed(rpm,skill);
        // Only an actual ripe-pot harvest uses the hoe or shears. Carrying, watering and crafting do not.
        if(skill!=GolemSkills.Discipline.GARDENING&&skill!=GolemSkills.Discipline.WOODCUTTING)return speed;
        var nearby=pots();if(nearby.stream().anyMatch(GardenPotEntity::hasOutputs))return speed;
        for(var pot:nearby)if(pot.ready()){
            var function=pot.tree()?OmniTool.Function.SHEARING:OmniTool.Function.TILLING;
            return speed*(1+OmniTool.golemBonus(fittedTool(function),function));
        }
        return speed;
    }
    private String waiting(){
        var pots=pots();if(pots.isEmpty())return "Place Crop or Tree Pots next to me";
        for(var pot:pots){var s=pot.status();if(!s.startsWith("Growing"))return "Waiting · a pot: "+s;}
        return "Waiting · nothing to tend";
    }
    /** The plant this Gardener wants in {@code pot}: its lock, else the chosen crop or sapling; empty for anything. */
    ItemStack wanted(GardenPotEntity pot){
        var lock=pot.lock();if(!lock.isEmpty())return lock;
        return pot.tree()?sapling.copy():crop.copy();
    }
    /** One action, or null when nothing needs doing. */
    private String act(ServerLevel sl,GolemWorkstation ws,ProjectTableEntity table){
        var pots=pots();
        fetchFromReach(ws,supplies(pots));
        for(var pot:pots)if(pot.hasOutputs()){
            if(!deliver(ws,pot.outputs()))return null; // drawer and storage in reach full: leave the tray
            pot.takeOutputs();return "Emptied a pot's tray";
        }
        for(var pot:pots)if(pot.ready()){
            var plant=pot.plant();var drops=new ArrayList<>(pot.rollHarvest(sl));
            int used=withTool(pot,plant,drops);
            if(!deliver(ws,drops))return null; // drawer and storage in reach full: leave it ripe
            if(used>=0){tools.setStackInSlot(used,OmniTool.golemUse(tools.getStackInSlot(used),sl,used==HOE?OmniTool.Function.TILLING:OmniTool.Function.SHEARING,1));toolUses++;}
            pot.harvested();harvests++;
            completedWork(pot.tree()?GolemSkills.Discipline.WOODCUTTING:GolemSkills.Discipline.GARDENING,1);
            return "Harvested "+plant.getHoverName().getString();
        }
        for(var pot:pots){
            var plant=pot.planted()?pot.plant():wanted(pot);if(plant.isEmpty())continue;
            var soils=GardenPotEntity.needs(plant).soils();if(soils.contains(GardenPotEntity.soilOf(pot.soil())))continue;
            var soil=ws.tryWithdrawMatching(s->soils.contains(GardenPotEntity.soilOf(s)),1);if(soil.isEmpty())continue;
            var old=pot.takeSoil();
            if(!old.isEmpty()&&!ws.tryDepositOutputsAtomically(List.of(old))){pot.setSoil(old);ws.tryDepositOutputsAtomically(List.of(soil));continue;}
            pot.setSoil(soil);completedWork(GolemSkills.Discipline.GARDENING,1);return "Gave "+plant.getHoverName().getString()+" "+soil.getHoverName().getString();
        }
        for(var pot:pots)if(!pot.planted()){
            var want=wanted(pot);
            var seed=ws.tryWithdrawMatching(s->pot.accepts(s)&&(want.isEmpty()||ItemStack.isSameItem(want,s)),1);
            if(!seed.isEmpty()&&pot.plant(seed)){plantings++;completedWork(GolemSkills.Discipline.GARDENING,1);return "Planted "+seed.getHoverName().getString();}
            if(!seed.isEmpty())ws.tryDepositOutputsAtomically(List.of(seed));
        }
        for(var pot:pots)if(pot.usesWater()&&pot.water()<WATER_LOW&&water(table,pot)){waterings++;completedWork(GolemSkills.Discipline.GARDENING,1);return "Watered "+pot.plant().getHoverName().getString();}
        for(int n=0;n<pots.size();n++){
            var pot=pots.get(Math.floorMod(mealCursor+n,pots.size()));
            if(!pot.canGrow()||pot.ready())continue;
            if(ws.tryConsumeSupplyIngredient(Ingredient.of(Items.BONE_MEAL),1,false).isEmpty())break;
            mealCursor=Math.floorMod(mealCursor+n+1,pots.size());
            pot.boneMeal();boosts++;completedWork(GolemSkills.Discipline.GARDENING,1);sl.levelEvent(1505,pot.getBlockPos(),15);return "Bone meal on "+pot.plant().getHoverName().getString();
        }
        if(compost(table)){dirtMade++;completedWork(GolemSkills.Discipline.GARDENING,1);return "Composted surplus into dirt";}
        return null;
    }
    private static Ingredient toolFor(int slot){return slot==HOE?Ingredient.of(net.minecraft.tags.ItemTags.HOES):Ingredient.of(Items.SHEARS);}
    /** A tool slot one of the pots would use: the hoe for Crop Pots, shears for Tree Pots. */
    private boolean wants(int slot,List<GardenPotEntity> pots){
        return tools.getStackInSlot(slot).isEmpty()&&pots.stream().anyMatch(p->p.tree()==(slot==SHEARS));
    }
    /**
     * Fill an empty tool slot the pots would use: from the drawer, else by crafting one from it. A status line while
     * that happens, or null to garden as usual.
     */
    private String toolUp(GolemWorkstation ws,float rpm){
        var pots=pots();
        for(int slot:new int[]{HOE,SHEARS}){
            if(!wants(slot,pots))continue;
            final int s=slot;var fit=ws.tryWithdrawMatching(t->tools.isItemValid(s,t),1);
            if(!fit.isEmpty()){tools.setStackInSlot(slot,fit);return "Fitted "+fit.getHoverName().getString();}
            var making=prepare(ws,List.of(toolFor(slot)),rpm,false); // its tending fetches spare tools from reach
            if(making!=null)return making;
        }
        return null;
    }
    /** A tool in {@code slot} that can work: an Omni-Tool that has worn out cannot until it is mended. */
    private boolean working(int slot){var t=tools.getStackInSlot(slot);return !t.isEmpty()&&!OmniTool.broken(t);}
    private long mendTick=-1000;
    /** Mend a fitted Omni-Tool from the drawer with its core material once it is a quarter worn. */
    private void mend(GolemWorkstation ws){
        long now=level.getGameTime();if(now-mendTick<20)return;mendTick=now;
        for(int slot:new int[]{HOE,SHEARS}){
            var t=tools.getStackInSlot(slot);int units=OmniTool.repairUnits(t);
            if(units==0||(!OmniTool.broken(t)&&t.getDamageValue()<t.getMaxDamage()/4))continue;
            var metal=OmniTool.repairItem(t);
            int have=Math.min(units,ws.countAvailableIngredient(Ingredient.of(metal)));if(have<=0)continue;
            var paid=ws.tryWithdrawMatching(m->m.is(metal),have);if(paid.isEmpty())continue;
            tools.setStackInSlot(slot,OmniTool.repair(t,paid.getCount()));toolRepairs++;completedWork(GolemSkills.Discipline.TOOLMAKING,1);
        }
    }
    private long toolRepairs;
    public long toolRepairs(){return toolRepairs;}
    /** Add a fitted tool's extra to {@code drops}; returns the tool slot that did the work, or -1. */
    private int withTool(GardenPotEntity pot,ItemStack plant,List<ItemStack> drops){
        if(!pot.tree()&&working(HOE)){
            var main=mainProduce(drops,plant);if(main.isEmpty())return -1;
            drops.add(main.copyWithCount(1));return HOE;
        }
        if(pot.tree()&&working(SHEARS)){
            var sapling=GardenPotEntity.plantBlockOf(plant);if(sapling==null)return -1;
            drops.add(new ItemStack(GardenPotEntity.leavesFor(sapling),2));return SHEARS;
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
        for(var pot:pots){
            var plant=pot.planted()?pot.plant():wanted(pot);
            if(!plant.isEmpty()){
                var soils=GardenPotEntity.needs(plant).soils();
                if(!soils.contains(GardenPotEntity.soilOf(pot.soil())))out.add(Ingredient.of(soils.iterator().next().tag));
            }
            if(!pot.planted()&&!plant.isEmpty())out.add(Ingredient.of(plant));
        }
        if(pots.stream().anyMatch(p->p.canGrow()&&!p.ready()))out.add(Ingredient.of(Items.BONE_MEAL));
        for(int slot:new int[]{HOE,SHEARS}){
            if(wants(slot,pots))out.add(toolFor(slot)); // fetch a spare from storage in reach
            var t=tools.getStackInSlot(slot);
            if(OmniTool.repairUnits(t)>0&&t.getDamageValue()>=t.getMaxDamage()/4)out.add(Ingredient.of(OmniTool.repairItem(t))); // and mending material
        }
        return out.size()>16?out.subList(0,16):out;
    }
    /**
     * A bucket's worth of water: from a Spring or tank in reach, from the refinery's reservoir (keeping what it needs to
     * run), or from a water bucket in the drawer (the empty bucket goes back).
     */
    private boolean water(ProjectTableEntity table,GardenPotEntity pot){
        if(pot.waterRoom()<1000)return false;
        var got=reach(null).drain(net.minecraft.world.level.material.Fluids.WATER,1000);
        if(!got.isEmpty()){pot.pour(got.getAmount());return true;}
        if(level.getBlockEntity(table.getBlockPos()) instanceof AdvancedRefineryEntity refinery&&refinery.water.getFluidAmount()>=2000){
            refinery.water.drain(1000,IFluidHandler.FluidAction.EXECUTE);pot.pour(1000);return true;
        }
        if(table.transformSupply(List.of(Ingredient.of(Items.WATER_BUCKET)),List.of(new ItemStack(Items.BUCKET)),false)){pot.pour(1000);return true;}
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

    @Override protected boolean hasPackedCargo(){return harvests>0||dirtMade>0||!crop.isEmpty()||!sapling.isEmpty()||!tools.getStackInSlot(HOE).isEmpty()||!tools.getStackInSlot(SHEARS).isEmpty();}
    @Override protected void writeCargo(CompoundTag t,HolderLookup.Provider r){
        if(work>0)t.putFloat("GardenWork",work);t.putString("GardenState",state);
        t.putLong("Harvests",harvests);t.putLong("Plantings",plantings);t.putLong("Boosts",boosts);t.putLong("DirtMade",dirtMade);t.putLong("Waterings",waterings);
        if(!crop.isEmpty())t.put("Crop",crop.save(r));
        if(!sapling.isEmpty())t.put("Sapling",sapling.save(r));
        if(!tools.getStackInSlot(HOE).isEmpty()||!tools.getStackInSlot(SHEARS).isEmpty())t.put("Tools",tools.serializeNBT(r));
        if(toolUses>0)t.putLong("ToolUses",toolUses);
        if(toolRepairs>0)t.putLong("ToolRepairs",toolRepairs);
        if(mealCursor>0)t.putInt("MealCursor",mealCursor);
    }
    @Override protected void readCargo(CompoundTag t,HolderLookup.Provider r){
        work=Math.max(0,t.getFloat("GardenWork"));if(t.contains("GardenState"))state=t.getString("GardenState");
        harvests=t.getLong("Harvests");plantings=t.getLong("Plantings");boosts=t.getLong("Boosts");dirtMade=t.getLong("DirtMade");waterings=t.getLong("Waterings");
        crop=ItemStack.parseOptional(r,t.getCompound("Crop"));sapling=ItemStack.parseOptional(r,t.getCompound("Sapling"));
        tools.setStackInSlot(HOE,ItemStack.EMPTY);tools.setStackInSlot(SHEARS,ItemStack.EMPTY);
        if(t.contains("Tools",10)){tools.deserializeNBT(r,t.getCompound("Tools"));if(tools.getSlots()!=2)tools.setSize(2);}
        toolUses=t.getLong("ToolUses");
        toolRepairs=Math.max(0,t.getLong("ToolRepairs"));mealCursor=Math.max(0,t.getInt("MealCursor"));
    }
}
