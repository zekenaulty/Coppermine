package dev.mycraft.copperline;

import com.simibubi.create.content.equipment.wrench.WrenchItem;
import com.simibubi.create.content.kinetics.base.HorizontalKineticBlock;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.SimpleMenuProvider;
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
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Mechanized crucible packing a drill, sealed lava and water chambers, an internal chute and a 27-slot barrel.
 * Accepts swappable CrucibleCore upgrades (Deepslate, Nether, Obsidian) to change the generated stone bed.
 */
public final class CobbleCrucibleBlock extends HorizontalKineticBlock implements IBE<CobbleCrucibleEntity> {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");
    public static final EnumProperty<CrucibleCore> CORE = EnumProperty.create("core", CrucibleCore.class);

    public CobbleCrucibleBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState()
                .setValue(FACING, Direction.NORTH)
                .setValue(ACTIVE, false)
                .setValue(CORE, CrucibleCore.NONE));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(ACTIVE, CORE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    public Direction.Axis getRotationAxis(BlockState state) {
        return state.getValue(FACING).getClockWise().getAxis();
    }

    @Override
    public boolean hasShaftTowards(LevelReader world, BlockPos pos, BlockState state, Direction face) {
        return face.getAxis() == getRotationAxis(state);
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, level, pos, oldState, isMoving);
        if (!level.isClientSide && !state.is(oldState.getBlock())) {
            level.scheduleTick(pos, this, 1);
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockEntity(pos) instanceof CobbleCrucibleEntity be) {
            be.syncCoreBlockState();
        }
    }

    @Override
    public void onBlockStateChange(LevelReader level, BlockPos pos, BlockState oldState, BlockState newState) {
        super.onBlockStateChange(level, pos, oldState, newState);
        if (level instanceof ServerLevel server && oldState.getBlock() == this && newState.getBlock() == this
                && oldState.getValue(FACING) != newState.getValue(FACING)) {
            server.invalidateCapabilities(pos);
            server.updateNeighborsAt(pos, this);
        }
    }

    @Override
    public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) {
        var player = context.getPlayer();
        if (player != null && player.isCreative()) {
            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.literal("Mine the crucible to recover its contents and fitted core."), true);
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
        if (!level.isClientSide && player.isCreative() && level.getBlockEntity(pos) instanceof CobbleCrucibleEntity be) {
            var item = new ItemStack(this);
            item.applyComponents(be.collectComponents());
            if (item.has(FanModuleContent.CARGO.get())) Block.popResource(level, pos, item);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!player.isShiftKeyDown() && CrucibleCore.of(stack) != CrucibleCore.NONE) {
            if (level.isClientSide) return ItemInteractionResult.SUCCESS;
            return player instanceof ServerPlayer sp
                    && level.getBlockEntity(pos) instanceof CobbleCrucibleEntity be
                    && be.exchangeCore(sp, hand, false)
                    ? ItemInteractionResult.CONSUME
                    : ItemInteractionResult.FAIL;
        }
        return super.useItemOn(stack, state, level, pos, player, hand, hit);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.getMainHandItem().getItem() instanceof WrenchItem
                || player.getOffhandItem().getItem() instanceof WrenchItem) {
            return InteractionResult.PASS;
        }
        if (player.isShiftKeyDown()) {
            if (!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty()) {
                return InteractionResult.PASS;
            }
            if (level.isClientSide) return InteractionResult.SUCCESS;
            if (player instanceof ServerPlayer sp && sp.canInteractWithBlock(pos, 0)
                    && Copperline.canUse(sp, pos, InteractionHand.MAIN_HAND)
                    && level.getBlockEntity(pos) instanceof CobbleCrucibleEntity be) {
                if (hit.getDirection() == state.getValue(FACING) && be.installedCore() != CrucibleCore.NONE) {
                    return be.exchangeCore(sp, InteractionHand.MAIN_HAND, true)
                            ? InteractionResult.CONSUME
                            : InteractionResult.FAIL;
                }
                sp.displayClientMessage(be.status(), true);
            }
            return InteractionResult.CONSUME;
        }
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (player instanceof ServerPlayer sp && sp.canInteractWithBlock(pos, 0)
                && Copperline.canUse(sp, pos, InteractionHand.MAIN_HAND)
                && level.getBlockEntity(pos) instanceof CobbleCrucibleEntity be) {
            sp.openMenu(new SimpleMenuProvider(
                    (id, inv, user) -> new CobbleCrucibleMenu(id, inv, be.barrelContainer()),
                    be.menuTitle()), pos);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof CobbleCrucibleEntity be ? be.analogSignal() : 0;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        super.animateTick(state, level, pos, random);
        if (!state.getValue(ACTIVE) || random.nextInt(3) != 0) return;
        double x = pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 0.35;
        double z = pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 0.35;
        var particle = state.getValue(CORE) == CrucibleCore.NETHER ? ParticleTypes.FLAME : ParticleTypes.WHITE_SMOKE;
        level.addParticle(particle, x, pos.getY() + 0.96, z, 0, 0.025, 0);
    }

    @Override
    public Class<CobbleCrucibleEntity> getBlockEntityClass() {
        return CobbleCrucibleEntity.class;
    }

    @Override
    public net.minecraft.world.level.block.entity.BlockEntityType<? extends CobbleCrucibleEntity> getBlockEntityType() {
        return FirstLavaContent.COBBLE_CRUCIBLE_ENTITY.get();
    }
}
