package dev.zythis.coppermine;

import com.simibubi.create.content.equipment.wrench.WrenchItem;
import com.simibubi.create.content.kinetics.base.HorizontalKineticBlock;
import net.createmod.catnip.math.VoxelShaper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.DyeItem;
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
 * A vertical through-shaft and its rear takeoff share the dock's 1:1 drive.
 */
public abstract class AbstractMechanicalGolemBlock extends HorizontalKineticBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");
    private static final VoxelShaper FRAME=VoxelShaper.forHorizontal(Shapes.or(
            Block.box(.75,0,0,15.25,2.1,15.3),
            Block.box(.85,2.1,13.4,2.15,14.7,15),Block.box(13.85,2.1,13.4,15.15,14.7,15),
            Block.box(5,2.1,12.55,11,11.1,16),Block.box(.85,13.7,13.4,15.15,14.7,15),
            Block.box(5.2,13.1,5.2,10.8,15.64,10.8),Block.box(6,15.64,6,10,16,10)),Direction.NORTH);

    // North-facing landing rails, runner, rear bearings and crown. The shared body's fixed reach envelope lets
    // the server select the parked worker while its tools move on the client; the aisle beside it stays open.
    private static final VoxelShaper SHAPE = VoxelShaper.forHorizontal(Shapes.or(
            Block.box(.75, 0, 0, 15.25, 2.1, 15.3),
            Block.box(.88, 2.1, .54, 2.07, 4.76, 1.71),
            Block.box(13.93, 2.1, .54, 15.12, 4.76, 1.71),
            Block.box(4.95, 2.1, .4, 6.65, 4.55, 5.84),
            Block.box(9.35, 2.1, .4, 11.05, 4.55, 5.84),
            Block.box(6.55, 2.1, 2.15, 9.45, 5.24, 4.12),
            Block.box(7.13, 5.24, 2.50, 8.87, 7.28, 4.26),
            Block.box(6.05, 7.15, 1.44, 9.95, 10.27, 5.46),
            Block.box(5.01, 8.55, 1.55, 10.99, 10.33, 4.18),
            Block.box(7.05, 10.19, 1.67, 8.95, 11.90, 3.91),
            Block.box(5.52, 11.35, .08, 10.48, 13.90, 4.02),
            Block.box(.85, 2.1, 13.4, 2.15, 14.7, 15),
            Block.box(13.85, 2.1, 13.4, 15.15, 14.7, 15),
            Block.box(5, 2.1, 12.55, 11, 11.1, 16),
            Block.box(.85, 13.7, 13.4, 15.15, 14.7, 15),
            Block.box(6.6, 13.1, 12.55, 9.4, 15.5, 15.4),
            Block.box(7.37, 13.25, 9.54, 8.63, 13.77, 13.6),
            Block.box(5.2, 13.1, 5.2, 10.8, 15.64, 10.8),
            Block.box(6, 15.64, 6, 10, 16, 10)
    ), Direction.NORTH);

    protected AbstractMechanicalGolemBlock(Properties properties) {
        super(properties.dynamicShape());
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
        if(level.getBlockEntity(pos) instanceof AbstractMechanicalGolemEntity golem&&golem.mobility.away())return FRAME.get(state.getValue(FACING));
        return SHAPE.get(state.getValue(FACING));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Level level = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        Direction look = ctx.getHorizontalDirection();
        // Auto-face a Project Table when placed behind or beside one; otherwise face the player.
        for (Direction dir : new Direction[]{look, look.getOpposite(), look.getClockWise(), look.getCounterClockWise()}) {
            if (hasWorkstationAhead(level, pos, dir)) {
                return defaultBlockState().setValue(FACING, dir.getOpposite());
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
        return Direction.Axis.Y;
    }

    @Override
    public boolean hasShaftTowards(LevelReader world, BlockPos pos, BlockState state, Direction face) {
        return face.getAxis() == Direction.Axis.Y || face == state.getValue(FACING).getOpposite();
    }

    @Override
    protected boolean areStatesKineticallyEquivalent(BlockState oldState, BlockState newState) {
        // Turning the frame moves the rear takeoff. Changing a worker's ACTIVE flag leaves every shaft connected.
        return oldState.is(this) && newState.is(this) && oldState.getValue(FACING) == newState.getValue(FACING);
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
                if (GolemBlockItem.isIndividual(item)) {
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
    protected final ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                                    Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(stack.getItem() instanceof DyeItem) && !stack.is(Items.NAME_TAG) && !stack.is(Items.WET_SPONGE)) {
            return useWorkItem(stack, state, level, pos, player, hand, hit);
        }
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer sp) || !sp.canInteractWithBlock(pos, 0)
                || !IntegrationContent.mayModify(sp, pos, hand)
                || !(level.getBlockEntity(pos) instanceof AbstractMechanicalGolemEntity golem)) {
            return ItemInteractionResult.FAIL;
        }
        if (stack.is(Items.NAME_TAG)) {
            Component name = stack.get(DataComponents.CUSTOM_NAME);
            if (name == null) {
                sp.displayClientMessage(Component.translatable("coppermine.golem.blank_name_tag"), true);
                return ItemInteractionResult.CONSUME;
            }
            if (!name.equals(golem.getCustomName())) {
                golem.rename(name);
                stack.consume(1, player);
            }
            sp.displayClientMessage(Component.translatable("coppermine.golem.named", name), true);
        } else if (stack.getItem() instanceof DyeItem dye) {
            var color = dye.getDyeColor();
            if (color != golem.paintColor()) {
                golem.repaint(color);
                stack.consume(1, player);
            }
            sp.displayClientMessage(Component.translatable("coppermine.golem.painted", golem.getName(),
                    Component.translatable("color.minecraft." + color.getSerializedName())), true);
        } else {
            if (golem.paintColor() != null) golem.repaint(null);
            sp.displayClientMessage(Component.translatable("coppermine.golem.unpainted", golem.getName()), true);
        }
        return ItemInteractionResult.CONSUME;
    }

    protected ItemInteractionResult useWorkItem(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                               Player player, InteractionHand hand, BlockHitResult hit) {
        return super.useItemOn(stack, state, level, pos, player, hand, hit);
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
                Component name = golem.getCustomName();
                sp.displayClientMessage(name == null ? golem.quickStatus()
                        : name.copy().append(" · ").append(golem.quickStatus()), true);
                return InteractionResult.CONSUME;
            }
            openGolemMenu(sp, pos, golem);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    protected abstract void openGolemMenu(ServerPlayer player, BlockPos pos, AbstractMechanicalGolemEntity golem);
}
