package dev.mycraft.copperline;

import net.minecraft.world.level.block.entity.BlockEntityType;

public final class ThermalExchangeBlock extends FanModuleBlock<ThermalExchangeEntity> {
    public ThermalExchangeBlock(Properties properties){super(properties);}
    @Override public Class<ThermalExchangeEntity> getBlockEntityClass(){return ThermalExchangeEntity.class;}
    @Override public BlockEntityType<? extends ThermalExchangeEntity> getBlockEntityType(){return FanModuleContent.THERMAL_ENTITY.get();}
}
