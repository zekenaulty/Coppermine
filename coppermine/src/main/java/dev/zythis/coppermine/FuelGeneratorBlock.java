package dev.zythis.coppermine;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

/** Fuel goes in above and unburned stock leaves below. All four sides supply FE. */
public final class FuelGeneratorBlock extends BaseEntityBlock implements ConduitConnectable {
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    public final int tier;

    public FuelGeneratorBlock(Properties properties, int tier) {
        super(properties);
        this.tier = tier;
        registerDefaultState(stateDefinition.any().setValue(LIT, false));
    }

    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return simpleCodec(p -> new FuelGeneratorBlock(p, tier)); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(LIT); }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new FuelGeneratorEntity(pos, state); }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, PowerContent.FUEL_GENERATOR_ENTITY.get(), FuelGeneratorEntity::serverTick);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        // Reject a damaged or over-capacity payload before placing a block or consuming the kit.
        var stack = context.getItemInHand();
        if (stack.has(FanModuleContent.CARGO.get()) && (stack.getCount() != 1
                || FuelGeneratorStore.fromItem(stack, context.getLevel().registryAccess()) == null)) return null;
        return defaultBlockState();
    }

    @Override public boolean canConnectConduit(BlockGetter level, BlockPos pos, BlockState state, Direction side, ConduitDomain domain) {
        return side != null && (side.getAxis().isHorizontal() ? domain == ConduitDomain.ENERGY : domain == ConduitDomain.ITEM);
    }

    @Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(state, level, pos, old, moved);
        if (!old.is(this)) FeNetwork.invalidate(level);
    }
    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        super.onRemove(state, level, pos, next, moved);
        if (!next.is(this) && level instanceof ServerLevel server) {
            FeNetwork.invalidate(server);
            server.updateNeighbourForOutputSignal(pos, this);
        }
    }
    @Override protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbor, BlockPos from, boolean moved) {
        super.neighborChanged(state, level, pos, neighbor, from, moved);
        FeNetwork.invalidate(level);
    }

    @Override protected boolean hasAnalogOutputSignal(BlockState state) { return true; }
    @Override protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof FuelGeneratorEntity generator ? generator.analogSignal() : 0;
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (player.isShiftKeyDown() || !FuelGeneratorStore.accepts(stack)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer sp) || !sp.canInteractWithBlock(pos, 0) || !IntegrationContent.mayModify(sp, pos, hand)
                || !(level.getBlockEntity(pos) instanceof FuelGeneratorEntity generator)) return ItemInteractionResult.FAIL;
        var left = generator.itemPort(Direction.UP).insertItem(0, stack, false);
        stack.consume(stack.getCount() - left.getCount(), sp);
        sp.displayClientMessage(generator.status(), true);
        return ItemInteractionResult.CONSUME;
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty()) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer sp) || !sp.canInteractWithBlock(pos, 0)
                || !(level.getBlockEntity(pos) instanceof FuelGeneratorEntity generator)) return InteractionResult.FAIL;
        if (sp.isShiftKeyDown()) {
            if (!IntegrationContent.mayModify(sp, pos, InteractionHand.MAIN_HAND)) return InteractionResult.FAIL;
            var stock = generator.itemPort(Direction.DOWN).extractItem(0, 64, false);
            if (!stock.isEmpty()) sp.setItemInHand(InteractionHand.MAIN_HAND, stock);
        } else if (!Copperline.canUse(sp, pos, InteractionHand.MAIN_HAND)) return InteractionResult.FAIL;
        sp.displayClientMessage(generator.status(), true);
        return InteractionResult.CONSUME;
    }

    @Override public boolean canHarvestBlock(BlockState state, BlockGetter view, BlockPos pos, Player player) { return true; }

    @Override public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && player.isCreative() && level.getBlockEntity(pos) instanceof FuelGeneratorEntity generator
                && (!generator.store().empty() || generator.getCustomName() != null)) {
            var item = new ItemStack(this);
            item.applyComponents(generator.collectComponents());
            Block.popResource(level, pos, item);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }
}
