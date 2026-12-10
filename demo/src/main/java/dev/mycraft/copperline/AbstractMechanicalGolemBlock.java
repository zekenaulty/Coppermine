package dev.mycraft.copperline;

import com.simibubi.create.content.equipment.wrench.WrenchItem;
import com.simibubi.create.content.kinetics.base.HorizontalKineticBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Shared directional kinetic pedestal base for Copperline Mechanical Golems.
 * Connects rotational shafts at the rear or underneath so the workspace in front stays unobstructed.
 */
public abstract class AbstractMechanicalGolemBlock extends HorizontalKineticBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");

    private static final VoxelShape SHAPE = Shapes.or(
            Block.box(1, 0, 1, 15, 5, 15),
            Block.box(3, 5, 3, 13, 15.5, 13)
    );

    protected AbstractMechanicalGolemBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState()
                .setValue(FACING, Direction.NORTH)
                .setValue(ACTIVE, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(ACTIVE);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Level level = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        Direction look = ctx.getHorizontalDirection();
        // Auto-face a Project Table when placed behind or beside one; otherwise face the player.
        for (Direction dir : new Direction[]{look, look.getOpposite(), look.getClockWise(), look.getCounterClockWise()}) {
            if (hasWorkstationAhead(level, pos, dir)) {
                return defaultBlockState().setValue(FACING, dir);
            }
        }
        return defaultBlockState().setValue(FACING, look.getOpposite());
    }

    private static boolean hasWorkstationAhead(LevelReader level, BlockPos pos, Direction dir) {
        BlockPos front = pos.relative(dir);
        for (int dy : new int[]{0, -1, 1}) {
            if (level.getBlockEntity(front.offset(0, dy, 0)) instanceof GolemWorkstation) {
                return true;
            }
        }
        return false;
    }

    @Override
    public Direction.Axis getRotationAxis(BlockState state) {
        return state.getValue(FACING).getAxis();
    }

    @Override
    public boolean hasShaftTowards(LevelReader world, BlockPos pos, BlockState state, Direction face) {
        return face == Direction.DOWN || face == state.getValue(FACING).getOpposite();
    }

    @Override
    public void onBlockStateChange(LevelReader level, BlockPos pos, BlockState oldState, BlockState newState) {
        super.onBlockStateChange(level, pos, oldState, newState);
        if (oldState.getBlock() == this && newState.getBlock() == this
                && oldState.getValue(FACING) != newState.getValue(FACING)
                && level.getBlockEntity(pos) instanceof AbstractMechanicalGolemEntity golem) {
            golem.onFacingChanged();
        }
    }

    @Override
    public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) {
        var player = context.getPlayer();
        if (player != null && player.isCreative()) {
            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.literal("Mine the golem to preserve its recipe and active workpiece."), true);
            }
            return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
        }
        return super.onSneakWrenched(state, context);
    }

    @Override
    public boolean canHarvestBlock(BlockState state, BlockGetter view, BlockPos pos, Player player) {
        return true;
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof AbstractMechanicalGolemEntity golem) {
            golem.releaseCurrentWorkstation();
            if (player.isCreative()) {
                var item = new ItemStack(this);
                item.applyComponents(golem.collectComponents());
                if (item.has(FanModuleContent.CARGO.get())) {
                    Block.popResource(level, pos, item);
                }
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock()) && !level.isClientSide
                && level.getBlockEntity(pos) instanceof AbstractMechanicalGolemEntity golem) {
            golem.releaseCurrentWorkstation();
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.getMainHandItem().getItem() instanceof WrenchItem
                || player.getOffhandItem().getItem() instanceof WrenchItem) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (player instanceof ServerPlayer sp && sp.canInteractWithBlock(pos, 0)
                && Copperline.canUse(sp, pos, InteractionHand.MAIN_HAND)
                && level.getBlockEntity(pos) instanceof AbstractMechanicalGolemEntity golem) {
            if (player.isShiftKeyDown() && player.getMainHandItem().isEmpty() && player.getOffhandItem().isEmpty()) {
                sp.displayClientMessage(golem.quickStatus(), true);
                return InteractionResult.CONSUME;
            }
            openGolemMenu(sp, pos, golem);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    protected abstract void openGolemMenu(ServerPlayer player, BlockPos pos, AbstractMechanicalGolemEntity golem);
}
