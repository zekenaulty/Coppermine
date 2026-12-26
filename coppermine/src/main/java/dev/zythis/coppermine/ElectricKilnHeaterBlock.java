package dev.zythis.coppermine;

import com.mojang.serialization.MapCodec;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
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
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;

/** The front shows work. The back and both sides share one FE input. */
public final class ElectricKilnHeaterBlock extends BaseEntityBlock implements ConduitConnectable, IWrenchable {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    public ElectricKilnHeaterBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LIT, false));
    }

    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return simpleCodec(ElectricKilnHeaterBlock::new); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, LIT); }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new ElectricKilnHeaterEntity(pos, state); }

    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, PowerContent.HEATER_ENTITY.get(), ElectricKilnHeaterEntity::serverTick);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }
    @Override protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }
    @Override protected BlockState mirror(BlockState state, Mirror mirror) {
        return rotate(state, mirror.getRotation(state.getValue(FACING)));
    }

    static boolean input(BlockState state, Direction side) {
        return side != null && side.getAxis().isHorizontal() && side != state.getValue(FACING);
    }

    @Override public boolean canConnectConduit(BlockGetter view, BlockPos pos, BlockState state, Direction side, ConduitDomain domain) {
        return domain == ConduitDomain.ENERGY && input(state, side);
    }

    private static void portsChanged(Level level, BlockPos pos) {
        if (level instanceof ServerLevel server) {
            FeNetwork.invalidate(server);
            server.invalidateCapabilities(pos);
        }
    }

    @Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(state, level, pos, old, moved);
        if (!old.is(this)) portsChanged(level, pos);
    }
    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        super.onRemove(state, level, pos, next, moved);
        if (!next.is(this) && !level.isClientSide) {
            portsChanged(level, pos);
            level.updateNeighbourForOutputSignal(pos, this);
        }
    }
    @Override public void onBlockStateChange(LevelReader level, BlockPos pos, BlockState old, BlockState next) {
        super.onBlockStateChange(level, pos, old, next);
        if (level instanceof ServerLevel server && old.is(this) && next.is(this) && old.getValue(FACING) != next.getValue(FACING)) {
            portsChanged(server, pos);
            server.updateNeighborsAt(pos, this);
        }
    }

    @Override protected boolean hasAnalogOutputSignal(BlockState state) { return true; }
    @Override protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof ElectricKilnHeaterEntity heater ? heater.analogSignal() : 0;
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isShiftKeyDown() || !player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty())
            return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp && sp.canInteractWithBlock(pos, 0) && Copperline.canUse(sp, pos, InteractionHand.MAIN_HAND)
                && level.getBlockEntity(pos) instanceof ElectricKilnHeaterEntity heater)
            sp.displayClientMessage(heater.status(), true);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override public boolean canHarvestBlock(BlockState state, BlockGetter view, BlockPos pos, Player player) { return true; }

    @Override public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && player.isCreative() && level.getBlockEntity(pos) instanceof ElectricKilnHeaterEntity heater
                && heater.energy() > 0) {
            var item = new ItemStack(this);
            item.applyComponents(heater.collectComponents());
            Block.popResource(level, pos, item);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) {
        if (context.getPlayer() != null && context.getPlayer().isCreative()) {
            if (context.getPlayer() instanceof ServerPlayer sp)
                sp.displayClientMessage(Component.translatable("item.coppermine.workshop.move"), true);
            return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
        }
        return IWrenchable.super.onSneakWrenched(state, context);
    }
}
