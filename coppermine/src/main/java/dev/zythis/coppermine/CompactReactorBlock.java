package dev.zythis.coppermine;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT;

public final class CompactReactorBlock extends BaseEntityBlock implements ConduitConnectable {
    /** Cosmetic mirror of fitted sides for the client. Never read by the simulation. */
    public static final IntegerProperty JACKET = IntegerProperty.create("jacket", 0, 3);

    public CompactReactorBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(HORIZONTAL_FACING, Direction.NORTH).setValue(LIT, false).setValue(JACKET, 0));
    }

    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return simpleCodec(CompactReactorBlock::new); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HORIZONTAL_FACING, LIT, JACKET);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(HORIZONTAL_FACING, ctx.getHorizontalDirection().getOpposite());
    }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new CompactReactorEntity(pos, state); }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, CompactReactorContent.ENTITY.get(), CompactReactorEntity::tick);
    }
    @Override public boolean canConnectConduit(BlockGetter level, BlockPos pos, BlockState state, Direction side, ConduitDomain domain) {
        return domain == ConduitDomain.HEAT || domain == ConduitDomain.REDSTONE;
    }

    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        super.onRemove(state, level, pos, next, moved);
        if (!state.is(next.getBlock())) SolarThermalNetwork.markDirty(level, pos);
    }
    @Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(state, level, pos, old, moved);
        if (!state.is(old.getBlock())) SolarThermalNetwork.markDirty(level, pos);
    }

    // The controller is the only copy of its paid cargo. Keep the normal harvest hook,
    // but default to dropping it even after a slow bare-hand break.
    @Override public boolean canHarvestBlock(BlockState state, BlockGetter level, BlockPos pos, Player player) {
        return NeoForge.EVENT_BUS.post(new PlayerEvent.HarvestCheck(player, state, level, pos, true)).canHarvest();
    }

    @Override public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && player.isCreative() && level.getBlockEntity(pos) instanceof CompactReactorEntity be) {
            var drop = new ItemStack(this);
            drop.applyComponents(be.collectComponents());
            if (drop.has(FanModuleContent.CARGO.get())) Block.popResource(level, pos, drop);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override protected boolean hasAnalogOutputSignal(BlockState state) { return true; }
    @Override protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof CompactReactorEntity reactor ? reactor.signal() : 0;
    }

    static void publishState(Level level, BlockPos pos, BlockState next) {
        if (!(level instanceof ServerLevel server) || ReactorOutput.ready(server, pos, 2)) {
            level.setBlock(pos, next, UPDATE_CLIENTS);
            return;
        }
        // UPDATE_CLIENTS still walks all six shapes. This block has no indirect shapes.
        // Keep vanilla's order, incoming face and depth for the neighbors that can observe us.
        if (!level.setBlock(pos, next, UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE) || level.getBlockState(pos) != next) return;
        for (Direction side : UPDATE_SHAPE_ORDER) {
            BlockPos near = pos.relative(side);
            if (!ReactorOutput.ready(server, near, 0)) continue;
            // LIT and JACKET change no support or connections. At a cut even a stair
            // or repeater can look into the missing column during a shape update.
            // An observer checks its own facing and queues its own pulse safely.
            if (!ReactorOutput.ready(server, near, 1) && !level.getBlockState(near).is(Blocks.OBSERVER)) continue;
            level.neighborShapeChanged(side.getOpposite(), next, near, pos, UPDATE_CLIENTS, UPDATE_LIMIT - 1);
        }
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer sp && level.getBlockEntity(pos) instanceof CompactReactorEntity reactor)
            CompactReactorMenu.open(sp, reactor);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
