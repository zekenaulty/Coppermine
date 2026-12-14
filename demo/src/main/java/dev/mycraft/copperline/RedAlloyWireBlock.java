package dev.mycraft.copperline;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.capabilities.Capabilities;

/**
 * A flat strip of red alloy, laid on the floor like redstone, that carries FE to lights and small machines.
 * It joins other wire, conduits and anything with an FE port beside it, and the block it lies on.
 */
public final class RedAlloyWireBlock extends Block implements ConduitConnectable {
    public static final BooleanProperty NORTH = BlockStateProperties.NORTH, EAST = BlockStateProperties.EAST,
            SOUTH = BlockStateProperties.SOUTH, WEST = BlockStateProperties.WEST;
    static final Map<Direction, BooleanProperty> SIDES = Map.of(Direction.NORTH, NORTH, Direction.EAST, EAST, Direction.SOUTH, SOUTH, Direction.WEST, WEST);
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 1, 16);

    public RedAlloyWireBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(NORTH, false).setValue(EAST, false).setValue(SOUTH, false).setValue(WEST, false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(NORTH, EAST, SOUTH, WEST); }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPE; }

    @Override
    public boolean canConnectConduit(BlockGetter level, BlockPos pos, BlockState state, Direction side, ConduitDomain domain) {
        return domain == ConduitDomain.ENERGY && side != Direction.UP;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        var below = pos.below();
        return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
    }

    static boolean joins(BlockGetter level, BlockPos pos, Direction dir) {
        var other = pos.relative(dir);
        var state = level.getBlockState(other);
        if (state.getBlock() instanceof RedAlloyWireBlock) return true;
        if (state.getBlock() instanceof ConduitConnectable c) return c.canConnectConduit(level, other, state, dir.getOpposite(), ConduitDomain.ENERGY);
        return level instanceof Level real && real.hasChunkAt(other)
                && real.getCapability(Capabilities.EnergyStorage.BLOCK, other, dir.getOpposite()) != null;
    }

    private BlockState linked(BlockGetter level, BlockPos pos, BlockState state) {
        for (var e : SIDES.entrySet()) state = state.setValue(e.getValue(), joins(level, pos, e.getKey()));
        return state;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return linked(ctx.getLevel(), ctx.getClickedPos(), defaultBlockState());
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (dir == Direction.DOWN && !canSurvive(state, level, pos)) return Blocks.AIR.defaultBlockState();
        if (level instanceof Level real) FeNetwork.invalidate(real);
        var side = SIDES.get(dir);
        return side == null ? state : state.setValue(side, joins(level, pos, dir));
    }

    @Override protected void onPlace(BlockState s, Level l, BlockPos p, BlockState old, boolean moved) {
        super.onPlace(s, l, p, old, moved);
        if (!s.is(old.getBlock())) FeNetwork.invalidate(l);
    }
    @Override protected void onRemove(BlockState s, Level l, BlockPos p, BlockState next, boolean moved) {
        super.onRemove(s, l, p, next, moved);
        if (!s.is(next.getBlock())) FeNetwork.invalidate(l);
    }
}
