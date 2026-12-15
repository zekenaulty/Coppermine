package dev.mycraft.copperline;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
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
 * An FE battery on the thermal cell's frame: each tier packs five of the one below. It charges from the network
 * and discharges into machines and lights, never into another battery. A redstone signal holds its charge in reserve.
 * Mining it keeps the charge in the item.
 */
public final class PowerBatteryBlock extends BaseEntityBlock implements ConduitConnectable {
    public static final IntegerProperty CHARGE = InsulatedThermalCellBlock.CHARGE;
    public static final int BASE_CAPACITY = 200_000, BASE_RATE = 400;
    /** 1, 5, 25 or 125 base batteries. */
    public final int multiplier;

    public PowerBatteryBlock(Properties properties, int multiplier) {
        super(properties);
        this.multiplier = multiplier;
        registerDefaultState(stateDefinition.any().setValue(CHARGE, 0));
    }

    public int capacity() { return BASE_CAPACITY * multiplier; }
    public int rate() { return BASE_RATE * multiplier; }

    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return simpleCodec(p -> new PowerBatteryBlock(p, multiplier)); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(CHARGE); }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new PowerBatteryEntity(pos, state); }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, PowerContent.BATTERY_ENTITY.get(), PowerBatteryEntity::serverTick);
    }

    @Override
    public boolean canConnectConduit(BlockGetter level, BlockPos pos, BlockState state, Direction side, ConduitDomain domain) {
        return domain == ConduitDomain.ENERGY;
    }

    @Override public boolean canHarvestBlock(BlockState state, BlockGetter view, BlockPos pos, Player player) { return true; }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && player.isCreative() && level.getBlockEntity(pos) instanceof PowerBatteryEntity be) {
            var item = new ItemStack(this);
            item.applyComponents(be.collectComponents());
            if (item.has(FanModuleContent.CARGO.get())) Block.popResource(level, pos, item);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override protected void onPlace(BlockState s, Level l, BlockPos p, BlockState old, boolean moved) {
        super.onPlace(s, l, p, old, moved);
        if (!s.is(old.getBlock())) FeNetwork.invalidate(l);
    }
    @Override protected void onRemove(BlockState s, Level l, BlockPos p, BlockState next, boolean moved) {
        super.onRemove(s, l, p, next, moved);
        if (!s.is(next.getBlock())) FeNetwork.invalidate(l);
    }
    @Override protected void neighborChanged(BlockState s, Level l, BlockPos p, Block b, BlockPos from, boolean moved) {
        super.neighborChanged(s, l, p, b, from, moved);
        FeNetwork.invalidate(l);
    }

    @Override protected boolean hasAnalogOutputSignal(BlockState state) { return true; }
    @Override protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof PowerBatteryEntity be ? be.analogSignal() : 0;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isShiftKeyDown()) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp && level.getBlockEntity(pos) instanceof PowerBatteryEntity be) {
            sp.displayClientMessage(be.status(), true);
            if (be.energy() > 0)
                PowerQuests.witness(sp, PowerQuests.STORED_CHARGE, "Charge banked · This battery will carry your lights through the night.");
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
