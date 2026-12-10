package dev.mycraft.copperline;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.kinetics.base.GeneratingKineticBlockEntity;
import com.simibubi.create.infrastructure.config.AllConfigs;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.BlockState;

/** Generation is independent of the current network shaft speed, including when back-driven. */
public final class CompactWaterMillEntity extends GeneratingKineticBlockEntity {
    private int generatedRpm;
    private int preference; // Absent/zero selects the highest available gear (also the legacy behavior).
    private boolean reversed; // Sealed tiers have no current to set direction.
    public CompactWaterMillEntity(BlockPos pos,BlockState state){
        super(WaterMillContent.ENTITY.get(),pos,state);
        setLazyTickRate(10);
    }
    public WaterMillTier tier(){return getBlockState().getBlock() instanceof CompactWaterMillBlock mill?mill.tier:WaterMillTier.COMPACT;}
    private boolean heavy(){return tier().large;}
    // Pinned Create WaterWheelBlockEntity generates sign(flowScore) * 8 / size, sizes 1 and 2.
    static int nativeRpm(boolean heavy){return heavy?4:8;}
    static int outputRpm(boolean heavy){
        int rpm=nativeRpm(heavy),limit=AllConfigs.server().kinetics.maxRotationSpeed.get();
        // No continuously variable drive: only speeds a real chain of large/small gears can reach.
        for(int stage=0;stage<(heavy?6:5)&&rpm*2<=limit;stage++)rpm*=2;
        return rpm;
    }
    static float ratedCapacity(boolean heavy){
        var nativeWheel=heavy?AllBlocks.LARGE_WATER_WHEEL.get():AllBlocks.WATER_WHEEL.get();
        return (float)(4 * nativeRpm(heavy) * BlockStressValues.getCapacity(nativeWheel));
    }
    /** Four wheels' native SU for each first-tier mill packed inside. */
    static float ratedCapacity(WaterMillTier tier){return tier.mills*ratedCapacity(tier.large);}
    public int minimumRpm(){return nativeRpm(heavy());}
    public int maximumRpm(){return outputRpm(heavy());}
    public int selectedRpm(){return preference==0?maximumRpm():Math.min(preference,maximumRpm());}
    public float availableBudget(){return ratedCapacity(tier());}
    public boolean sealed(){return tier().sealed;}
    public boolean reversed(){return reversed;}
    public boolean setReversed(boolean value){
        if(!(level instanceof ServerLevel) || !sealed())return false;
        if(reversed!=value){reversed=value;checkDrive();setChanged();sendData();}
        return true;
    }
    public float networkDemand(){return hasNetwork()?stress:0;}
    public float networkBudget(){return hasNetwork()?capacity:0;}
    private boolean gear(int rpm){return rpm>=minimumRpm() && rpm<=256 && Integer.bitCount(rpm)==1;}
    public boolean setSelectedRpm(int rpm){
        if(!(level instanceof ServerLevel) || !gear(rpm) || rpm>maximumRpm())return false;
        int value=rpm==maximumRpm()?0:rpm;
        if(preference!=value){
            preference=value;
            checkDrive();
            // A dry or currently back-driven gearbox may retain the same physical speed.
            setChanged();
            sendData();
        }
        return true;
    }
    public static int carriedRpm(ItemStack stack){return stack.getOrDefault(MillGearing.OUTPUT_RPM.get(),0);}
    public static boolean carriedReverse(ItemStack stack){return stack.getOrDefault(MillGearing.REVERSED.get(),false);}
    @Override protected void collectImplicitComponents(DataComponentMap.Builder builder){
        super.collectImplicitComponents(builder);
        if(preference!=0)builder.set(MillGearing.OUTPUT_RPM.get(),preference);
        if(reversed)builder.set(MillGearing.REVERSED.get(),true);
    }
    @Override protected void applyImplicitComponents(DataComponentInput components){
        super.applyImplicitComponents(components);
        int value=components.getOrDefault(MillGearing.OUTPUT_RPM.get(),0);
        preference=gear(value)&&value<256?value:0;
        reversed=components.getOrDefault(MillGearing.REVERSED.get(),false);
    }
    @Override public float getGeneratedSpeed(){return generatedRpm;}
    @Override public float calculateAddedStressCapacity(){
        // KineticNetwork multiplies capacity by generated RPM, not absolute network speed.
        // Using saved RPM also permits old networks to reconcile on a server setting change.
        return lastCapacityProvided=ratedCapacity(tier()) / (generatedRpm==0 ? outputRpm(heavy()) : Math.abs(generatedRpm));
    }
    private int flowSign(ServerLevel level){
        if(sealed())return reversed?-1:1;
        BlockPos water=worldPosition.below();
        if(level.isOutsideBuildHeight(water))return 0;
        // FlowingFluid.getFlow reads four neighbours (and sometimes their floor). Don't request
        // any missing chunk just to test a current at the edge of a loaded area.
        for(Direction d:Direction.Plane.HORIZONTAL)
            if(!level.hasChunkAt(water.relative(d)))return 0;
        var state=level.getFluidState(water);
        if(!state.is(FluidTags.WATER) || state.isSource())return 0;
        var v=state.getFlow(level,water);
        boolean alongX=getBlockState().getValue(CompactWaterMillBlock.HORIZONTAL_AXIS)==Direction.Axis.X;
        double along=alongX?v.x:v.z, across=alongX?v.z:v.x;
        if(Math.abs(along)<1e-5 || Math.abs(across)>1e-5)return 0;
        return along>0?1:-1;
    }
    void checkDrive(){
        if(!(level instanceof ServerLevel server))return;
        int next=flowSign(server)*selectedRpm();
        if(next==generatedRpm && (next==0 || Float.compare(lastCapacityProvided,ratedCapacity(tier())/Math.abs(next))==0))return;
        generatedRpm=next;
        updateGeneratedRotation();
        setChanged();
    }
    @Override public void lazyTick(){super.lazyTick();checkDrive();}
    @Override protected void write(CompoundTag tag,HolderLookup.Provider regs,boolean packet){
        super.write(tag,regs,packet);tag.putInt("MillGeneratedRpm",generatedRpm);
        if(preference!=0)tag.putInt("MillOutputRpm",preference);
        if(reversed)tag.putBoolean("MillReversed",true);
    }
    @Override protected void read(CompoundTag tag,HolderLookup.Provider regs,boolean packet){
        int saved=tag.getInt("MillOutputRpm");preference=gear(saved)&&saved<256?saved:0;
        reversed=tag.getBoolean("MillReversed");
        generatedRpm=tag.getInt("MillGeneratedRpm");super.read(tag,regs,packet);
    }
}
