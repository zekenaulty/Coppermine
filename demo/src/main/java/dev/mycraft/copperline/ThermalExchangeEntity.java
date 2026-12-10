package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

public final class ThermalExchangeEntity extends FanModuleEntity implements KilnHeatProvider {
    private long workedAt=Long.MIN_VALUE;
    public ThermalExchangeEntity(BlockPos pos,BlockState state){super(FanModuleContent.THERMAL_ENTITY.get(),pos,state,Fluids.LAVA,1);}
    @Override public boolean suppliesHeat(){return !isRemoved() && workingDrive();}
    @Override public void showHeat(boolean used){
        if(level==null)return;
        if(used)workedAt=level.getGameTime();
        setActive(used);
    }
    @Override public void tick(){
        super.tick();
        if(level!=null&&!level.isClientSide&&getBlockState().getValue(FanModuleBlock.ACTIVE)
                &&(!suppliesHeat()||workedAt<level.getGameTime()-1))setActive(false);
    }
}
