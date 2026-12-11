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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Tends the Crop and Tree Pots it can reach (the 26 blocks around it) for the Project Table or refinery in front
 * of it: harvests into the drawer, replants from it, spends its bone meal, and composts surplus plant matter
 * with gravel into dirt. Each action costs rotational work.
 */
public final class GardenerGolemEntity extends AbstractMechanicalGolemEntity {
    /** Work per action: 1,024 is 32 ticks at 32 RPM, 4 ticks at 256 RPM. */
    public static final float ACTION_WORK=1024;
    /** Composting never takes a plant item below one stack, and stops once the drawer holds a stack of dirt. */
    public static final int RESERVE=64, DIRT_TARGET=64, COMPOST_PER_DIRT=8;
    private float work;
    /** Bone meal goes round the pots in turn, so a fast crop cannot starve a slow tree. */
    private int mealCursor;
    private String state="Place a Project Table or Advanced Refinery in front";
    private long harvests,plantings,boosts,dirtMade;

    public GardenerGolemEntity(BlockPos p,BlockState s){super(GardenContent.GARDENER_ENTITY.get(),p,s);}
    @Override public String workerRole(){return "gardening";}
    public String status(){return state;}
    public long harvests(){return harvests;}
    public long plantings(){return plantings;}
    public long boosts(){return boosts;}
    public long dirtMade(){return dirtMade;}
    @Override public float calculateStressApplied(){return lastStressApplied=(float)BlockStressValues.getImpact(AllBlocks.MECHANICAL_MIXER.get());}
    @Override public Component quickStatus(){
        return Component.literal("Gardener Golem · "+pots().size()+" pots · "+state+" · "+harvests+" harvests, "+dirtMade+" dirt");
    }

    /** Pots within one block in every direction, except the workstation itself. */
    public List<GardenPotEntity> pots(){
        var out=new ArrayList<GardenPotEntity>();if(level==null)return out;
        for(var at:BlockPos.betweenClosed(worldPosition.offset(-1,-1,-1),worldPosition.offset(1,1,1)))
            if(level.isLoaded(at)&&level.getBlockEntity(at) instanceof GardenPotEntity pot)out.add(pot);
        return out;
    }
    private void idle(String text){state=text;setActiveBlockState(false);}

    @Override public void tick(){
        super.tick();if(level==null||level.isClientSide||isRemoved())return;
        var ws=resolveWorkstation();
        if(ws==null){idle(lastLeaseState==GolemWorkstation.LeaseResult.OCCUPIED?"Workshop already claimed":"Place a Project Table or Advanced Refinery in front");return;}
        if(isPausedByRedstone()){idle("Paused by redstone");return;}
        float rpm=Math.abs(getSpeed());if(rpm==0||isOverStressed()){idle("Connect a working shaft");return;}
        var table=ProjectTableEntity.at(level,ws.workstationPos());if(table==null){idle("No drawer to work from");return;}
        work=Math.min(ACTION_WORK,work+rpm);
        if(work<ACTION_WORK)return;
        var done=act((ServerLevel)level,ws,table);
        if(done!=null){work=0;state=done;setActiveBlockState(true);setChanged();}
        else idle(pots().isEmpty()?"Place Crop or Tree Pots next to me":"Waiting · nothing to tend");
    }
    /** One action, or null when nothing needs doing. */
    private String act(ServerLevel sl,GolemWorkstation ws,ProjectTableEntity table){
        var pots=pots();
        for(var pot:pots)if(pot.ready()){
            var crop=pot.plant();var drops=pot.rollHarvest(sl);
            if(!ws.tryDepositOutputsAtomically(drops))return null; // drawer full: leave it ready
            pot.harvested();harvests++;return "Harvested "+crop.getHoverName().getString();
        }
        for(var pot:pots)if(!pot.planted()){
            var seed=ws.tryWithdrawMatching(pot::accepts,1);
            if(!seed.isEmpty()&&pot.plant(seed)){plantings++;return "Planted "+seed.getHoverName().getString();}
        }
        for(int n=0;n<pots.size();n++){
            var pot=pots.get(Math.floorMod(mealCursor+n,pots.size()));
            if(!pot.planted()||pot.ready())continue;
            if(ws.tryConsumeSupplyIngredient(Ingredient.of(Items.BONE_MEAL),1,false).isEmpty())break;
            mealCursor=Math.floorMod(mealCursor+n+1,pots.size());
            pot.boneMeal();boosts++;sl.levelEvent(1505,pot.getBlockPos(),15);return "Bone meal on "+pot.plant().getHoverName().getString();
        }
        if(compost(table)){dirtMade++;return "Composted surplus into dirt";}
        return null;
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

    @Override protected boolean hasPackedCargo(){return harvests>0||dirtMade>0;}
    @Override protected void writeCargo(CompoundTag t,HolderLookup.Provider r){
        if(work>0)t.putFloat("GardenWork",work);t.putString("GardenState",state);
        t.putLong("Harvests",harvests);t.putLong("Plantings",plantings);t.putLong("Boosts",boosts);t.putLong("DirtMade",dirtMade);
    }
    @Override protected void readCargo(CompoundTag t,HolderLookup.Provider r){
        work=Math.max(0,t.getFloat("GardenWork"));if(t.contains("GardenState"))state=t.getString("GardenState");
        harvests=t.getLong("Harvests");plantings=t.getLong("Plantings");boosts=t.getLong("Boosts");dirtMade=t.getLong("DirtMade");
    }
}
