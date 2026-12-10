package dev.mycraft.copperline;

import net.minecraft.world.level.block.entity.BlockEntityType;

public final class HydraulicWashingChamberBlock extends FanModuleBlock<HydraulicWashingChamberEntity> {
    public HydraulicWashingChamberBlock(Properties properties){super(properties);}
    @Override public Class<HydraulicWashingChamberEntity> getBlockEntityClass(){return HydraulicWashingChamberEntity.class;}
    @Override public BlockEntityType<? extends HydraulicWashingChamberEntity> getBlockEntityType(){return FanModuleContent.WASHING_ENTITY.get();}
}
