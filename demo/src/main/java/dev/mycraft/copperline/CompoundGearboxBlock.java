package dev.mycraft.copperline;

import com.simibubi.create.content.kinetics.base.DirectionalKineticBlock;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** A fixed train of large-to-small cog pairs, with LOW and HIGH shaft ends. */
public final class CompoundGearboxBlock extends DirectionalKineticBlock implements IBE<CompoundGearboxEntity> {
    private final int stages;

    public CompoundGearboxBlock(Properties properties, int stages) {
        super(properties);
        if (stages < 1 || stages > 6) throw new IllegalArgumentException("Compound gearbox stages must be 1..6");
        this.stages = stages;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
    }

    public int stages() { return stages; }
    public int ratio() { return 1 << stages; }
    public Direction highSpeedFace(BlockState state) { return state.getValue(FACING); }
    public Direction lowSpeedFace(BlockState state) { return highSpeedFace(state).getOpposite(); }

    @Override
    public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction face) {
        return face.getAxis() == getRotationAxis(state);
    }

    @Override
    public Direction.Axis getRotationAxis(BlockState state) { return highSpeedFace(state).getAxis(); }

    @Override
    protected boolean areStatesKineticallyEquivalent(BlockState oldState, BlockState newState) {
        // Swapping the ends changes the ratio even though the shaft axis is unchanged.
        return oldState.is(this) && newState.is(this)
                && oldState.getValue(FACING) == newState.getValue(FACING);
    }

    @Override
    public BlockState getRotatedBlockState(BlockState state, Direction targetedFace) {
        var high = highSpeedFace(state);
        // The native wrench still handles detaching/rejoining the network and sneak pickup.
        return state.setValue(FACING, high.getAxis() == targetedFace.getAxis()
                ? high.getOpposite() : high.getClockWise(targetedFace.getAxis()));
    }

    @Override
    public Class<CompoundGearboxEntity> getBlockEntityClass() { return CompoundGearboxEntity.class; }

    @Override
    public BlockEntityType<? extends CompoundGearboxEntity> getBlockEntityType() {
        return CompoundGearboxContent.ENTITY.get();
    }
}
