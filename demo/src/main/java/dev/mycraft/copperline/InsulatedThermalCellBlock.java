package dev.mycraft.copperline;

import com.mojang.serialization.MapCodec;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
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
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Pre-brass insulated copper-core thermal mass battery (1,800 kJ).
 * Absorbs surplus solar power during peak sunlight and sustains Receivers across clouds or night.
 * Redstone holds stored heat in reserve; mining preserves charge inside the item.
 */
public final class InsulatedThermalCellBlock extends BaseEntityBlock implements ConduitConnectable, IWrenchable {
    public static final IntegerProperty CHARGE = IntegerProperty.create("charge", 0, 3);
    private static final MapCodec<InsulatedThermalCellBlock> CODEC = simpleCodec(InsulatedThermalCellBlock::new);

    /** How many base cells this block is worth: 1, 5, 25 or 125. */
    public final int multiplier;
    public InsulatedThermalCellBlock(Properties properties) {
        this(properties, 1);
    }
    public InsulatedThermalCellBlock(Properties properties, int multiplier) {
        super(properties);
        this.multiplier = multiplier;
        registerDefaultState(stateDefinition.any().setValue(CHARGE, 0));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(CHARGE);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new InsulatedThermalCellEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, SolarThermalContent.CELL_ENTITY.get(), InsulatedThermalCellEntity::tickServer);
    }

    @Override
    public boolean canConnectConduit(BlockGetter level, BlockPos pos, BlockState state, Direction side, ConduitDomain domain) {
        return domain == ConduitDomain.HEAT;
    }

    @Override
    public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) {
        var player = context.getPlayer();
        if (player != null && player.isCreative()) {
            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.literal("Mine the thermal cell to preserve its stored heat."), true);
            }
            return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
        }
        return IWrenchable.super.onSneakWrenched(state, context);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && player.isCreative() && level.getBlockEntity(pos) instanceof InsulatedThermalCellEntity be) {
            var item = new ItemStack(this);
            item.applyComponents(be.collectComponents());
            if (item.has(FanModuleContent.CARGO.get())) Block.popResource(level, pos, item);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    public boolean canHarvestBlock(BlockState state, BlockGetter view, BlockPos pos, Player player) {
        return true;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide && !state.is(oldState.getBlock())) {
            SolarThermalNetwork.markDirty(level, pos);
        }
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock, BlockPos neighborPos, boolean movedByPiston) {
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, movedByPiston);
        if (!level.isClientSide) {
            SolarThermalNetwork.markDirty(level, pos);
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        super.onRemove(state, level, pos, newState, movedByPiston);
        if (!level.isClientSide && !state.is(newState.getBlock())) {
            SolarThermalNetwork.markDirty(level, pos);
        }
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof InsulatedThermalCellEntity be ? be.analogSignal() : 0;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isShiftKeyDown() || !player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty()) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (player instanceof ServerPlayer sp && level instanceof ServerLevel sl
                && level.getBlockEntity(pos) instanceof InsulatedThermalCellEntity be) {
            SolarThermalNetwork.inspect(sl, pos);
            sp.displayClientMessage(be.status(), true);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }
}
