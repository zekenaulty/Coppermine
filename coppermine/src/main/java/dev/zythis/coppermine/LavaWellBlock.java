package dev.zythis.coppermine;

import com.simibubi.create.content.kinetics.base.HorizontalKineticBlock;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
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
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.fluids.FluidUtil;

/**
 * Lava Well: a Cobble Crucible built over a heat source. Shafts couple on either side or underneath. A crucible
 * core is fitted by hand and taken back from the front with an empty hand while crouching. Buckets and Create fluid
 * items draw lava from it. An empty hand shows its status.
 */
public final class LavaWellBlock extends HorizontalKineticBlock implements IBE<LavaWellEntity> {
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");

    public LavaWellBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(HORIZONTAL_FACING, Direction.NORTH).setValue(ACTIVE, false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(ACTIVE);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(HORIZONTAL_FACING, ctx.getHorizontalDirection().getOpposite());
    }
    @Override public Direction.Axis getRotationAxis(BlockState state) { return state.getValue(HORIZONTAL_FACING).getClockWise().getAxis(); }
    @Override public boolean hasShaftTowards(LevelReader world, BlockPos pos, BlockState state, Direction face) {
        return face == Direction.DOWN || face.getAxis() == getRotationAxis(state);
    }
    @Override public boolean canHarvestBlock(BlockState state, BlockGetter view, BlockPos pos, Player player) { return true; }

    private boolean delivering(Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof LavaWellEntity well && well.delivering();
    }

    @Override
    public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) {
        return delivering(context.getLevel(), context.getClickedPos())
                ? InteractionResult.FAIL : super.onSneakWrenched(state, context);
    }

    @Override
    public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player, boolean harvest, FluidState fluid) {
        return !delivering(level, pos) && super.onDestroyedByPlayer(state, level, pos, player, harvest, fluid);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (delivering(level, pos)) return state;
        if (!level.isClientSide && player.isCreative() && level.getBlockEntity(pos) instanceof LavaWellEntity be) {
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
            return player instanceof ServerPlayer sp && level.getBlockEntity(pos) instanceof LavaWellEntity be && be.exchangeCore(sp, hand, false)
                    ? ItemInteractionResult.CONSUME : ItemInteractionResult.FAIL;
        }
        if (!stack.isEmpty() && FluidUtil.getFluidHandler(stack.copyWithCount(1)).isPresent()) {
            if (!(player instanceof ServerPlayer sp) || !Copperline.canUse(sp, pos, hand)) return ItemInteractionResult.SUCCESS;
            return FluidUtil.interactWithFluidHandler(player, hand, level, pos, hit.getDirection())
                    ? ItemInteractionResult.CONSUME : ItemInteractionResult.FAIL;
        }
        return super.useItemOn(stack, state, level, pos, player, hand, hit);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty()) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (player instanceof ServerPlayer sp && sp.canInteractWithBlock(pos, 0) && Copperline.canUse(sp, pos, InteractionHand.MAIN_HAND)
                && level.getBlockEntity(pos) instanceof LavaWellEntity be) {
            if (sp.isShiftKeyDown() && hit.getDirection() == state.getValue(HORIZONTAL_FACING) && be.core() != CrucibleCore.NONE)
                return be.exchangeCore(sp, InteractionHand.MAIN_HAND, true) ? InteractionResult.CONSUME : InteractionResult.FAIL;
            sp.displayClientMessage(be.status(), true);
        }
        return InteractionResult.CONSUME;
    }

    @Override protected boolean hasAnalogOutputSignal(BlockState state) { return true; }
    @Override protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof LavaWellEntity be ? be.analogSignal() : 0;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        super.animateTick(state, level, pos, random);
        if (!state.getValue(ACTIVE) || random.nextInt(3) != 0) return;
        double x = pos.getX() + .5 + (random.nextDouble() - .5) * .35, z = pos.getZ() + .5 + (random.nextDouble() - .5) * .35;
        level.addParticle(random.nextInt(4) == 0 ? ParticleTypes.LAVA : ParticleTypes.SMOKE, x, pos.getY() + .96, z, 0, .02, 0);
    }

    @Override public Class<LavaWellEntity> getBlockEntityClass() { return LavaWellEntity.class; }
    @Override public net.minecraft.world.level.block.entity.BlockEntityType<? extends LavaWellEntity> getBlockEntityType() { return FirstLavaContent.LAVA_WELL_ENTITY.get(); }
}
