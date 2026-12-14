package dev.mycraft.copperline;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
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
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * An FE generator built on the solar line. A solar generator is a photovoltaic panel and needs open sky and
 * sunlight; a glowstone core generator lights its sealed cells from inside and runs day and night, anywhere.
 */
public final class PowerGeneratorBlock extends BaseEntityBlock implements ConduitConnectable {
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    private static final VoxelShape PANEL = Block.box(0, 0, 0, 16, 8, 16);
    public final int fePerTick;
    public final boolean glowstone;
    public final int tier;

    public PowerGeneratorBlock(Properties properties, int fePerTick, boolean glowstone, int tier) {
        super(properties);
        this.fePerTick = fePerTick;
        this.glowstone = glowstone;
        this.tier = tier;
        registerDefaultState(stateDefinition.any().setValue(LIT, false));
    }

    @Override protected MapCodec<? extends BaseEntityBlock> codec() {
        return simpleCodec(p -> new PowerGeneratorBlock(p, fePerTick, glowstone, tier));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(LIT); }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return glowstone ? Shapes.block() : PANEL; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new PowerGeneratorEntity(pos, state); }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, PowerContent.GENERATOR_ENTITY.get(), PowerGeneratorEntity::serverTick);
    }

    @Override
    public boolean canConnectConduit(BlockGetter level, BlockPos pos, BlockState state, Direction side, ConduitDomain domain) {
        // A panel keeps its face to the sky.
        return domain == ConduitDomain.ENERGY && (glowstone || side != Direction.UP);
    }

    /** Output at this moment: full rate for a glowstone core, the panel's share of the sun otherwise. */
    public int output(Level level, BlockPos pos) {
        if (glowstone) return fePerTick;
        if (!SolarThermalNetwork.panelSeesSky(level, pos)) return 0;
        return Math.round(fePerTick * SolarThermalNetwork.solarFactor(level));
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

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isShiftKeyDown()) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp && level.getBlockEntity(pos) instanceof PowerGeneratorEntity be)
            sp.displayClientMessage(be.status(), true);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
