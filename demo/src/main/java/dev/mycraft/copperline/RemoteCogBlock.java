package dev.mycraft.copperline;

import com.simibubi.create.content.kinetics.base.DirectionalKineticBlock;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

public final class RemoteCogBlock extends DirectionalKineticBlock implements IBE<RemoteCogEntity> {
    public RemoteCogBlock(Properties properties) { super(properties); }

    @Override public Direction.Axis getRotationAxis(BlockState state) { return state.getValue(FACING).getAxis(); }
    @Override public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction face) {
        return face.getAxis() == getRotationAxis(state);
    }
    @Override public Class<RemoteCogEntity> getBlockEntityClass() { return RemoteCogEntity.class; }
    @Override public BlockEntityType<? extends RemoteCogEntity> getBlockEntityType() { return SolarThermalContent.COG_ENTITY.get(); }
}
