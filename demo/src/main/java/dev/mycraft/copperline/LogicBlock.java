package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Front output, then clockwise. Sequencers use top and bottom inputs. */
public final class LogicBlock extends Block implements EntityBlock {
    static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    static final IntegerProperty OUTPUT = IntegerProperty.create("output", 0, 4);
    private static final VoxelShape SHAPE = box(0, 0, 0, 16, 6, 16);
    final LogicCircuit.Type type;

    LogicBlock(Properties properties, LogicCircuit.Type type) {
        super(properties);
        this.type = type;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(OUTPUT, 0));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, OUTPUT);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
    }
    @Override protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }
    @Override protected BlockState mirror(BlockState state, Mirror mirror) {
        return rotate(state, mirror.getRotation(state.getValue(FACING)));
    }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }
    @Override public LogicBlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new LogicBlockEntity(pos, state);
    }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> be) {
        if (level.isClientSide || be != LightingContent.LOGIC_ENTITY.get()) return null;
        return (world, pos, s, entity) -> ((LogicBlockEntity)entity).step(world, pos, s);
    }
    @Override protected boolean isSignalSource(BlockState state) { return true; }
    @Override protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction query) {
        int active = state.getValue(OUTPUT);
        if (active == 0 || active > type.outputs) return 0;
        var face = query.getOpposite();
        var front = state.getValue(FACING);
        int pin = face == front ? 1 : face == front.getClockWise() ? 2 : face == front.getOpposite() ? 3
                : face == front.getCounterClockWise() ? 4 : 0;
        return active == pin ? 15 : 0;
    }
    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        super.onRemove(state, level, pos, next, moved);
        if (!state.is(next.getBlock()) && !level.isClientSide) level.updateNeighborsAt(pos, this);
    }
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player p, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(p instanceof ServerPlayer sp) || !p.isAlive() || p.isSpectator() || !sp.canInteractWithBlock(pos, 0)
                || !IntegrationContent.mayModify(sp, pos, InteractionHand.MAIN_HAND)
                || !(level.getBlockEntity(pos) instanceof LogicBlockEntity be)) return InteractionResult.FAIL;
        int n = be.logic.setting;
        int step = type.maximum < 20 ? 1 : n >= 1200 ? 200 : n >= 200 ? 20 : n >= 20 ? 5 : 1;
        int next = n + (p.isSecondaryUseActive() ? -step : step);
        be.logic.configure(next < type.minimum() ? type.maximum : next > type.maximum ? type.minimum() : next);
        be.setChanged();
        sp.displayClientMessage(Component.translatable(getDescriptionId()).append(" · " + type.setting(be.logic.setting)), true);
        return InteractionResult.CONSUME;
    }
}
