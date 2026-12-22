package dev.zythis.coppermine;

import com.mojang.serialization.MapCodec;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 1 m^2 parabolic solar thermal mirror collector.
 * Touching panels share heat laterally with zero per-port bottleneck; attach a conduit to any single panel edge or underside.
 */
public final class SolarThermalPanelBlock extends Block implements ConduitConnectable, IWrenchable {
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    private static final MapCodec<SolarThermalPanelBlock> CODEC = simpleCodec(SolarThermalPanelBlock::new);
    private static final VoxelShape SHAPE = Block.box(0.0, 0.0, 0.0, 16.0, 8.0, 16.0);

    /** How many base panels this block is worth: 1, 4, 16 or 64. */
    public final int multiplier;
    public SolarThermalPanelBlock(Properties properties) {
        this(properties, 1);
    }
    public SolarThermalPanelBlock(Properties properties, int multiplier) {
        super(properties);
        this.multiplier = multiplier;
        registerDefaultState(stateDefinition.any().setValue(LIT, false));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIT);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    @Override
    public boolean canConnectConduit(BlockGetter level, BlockPos pos, BlockState state, Direction side, ConduitDomain domain) {
        return domain == ConduitDomain.HEAT && side != Direction.UP;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide && !state.is(oldState.getBlock())) {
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
    public boolean canHarvestBlock(BlockState state, BlockGetter view, BlockPos pos, Player player) {
        return true;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty()) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (player instanceof ServerPlayer sp && level instanceof ServerLevel sl) {
            var summary = SolarThermalNetwork.inspect(sl, pos);
            if (!sp.getAbilities().instabuild && !sp.isSpectator() && !HubContent.exhibit(sl, pos) // Hub panels sign nothing (#387)
                    && summary.deliveredLevel().isAtLeast(com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel.KINDLED)
                    && !Copperline.has(sp, SolarThermalContent.SOLAR_KINDLED)) {
                Copperline.record(sp, SolarThermalContent.SOLAR_KINDLED);
                Copperline.say(sp, "Skyfire focused · Your Solar Heat Receiver reached Kindled heat for Brass and Diamond work.");
                Copperline.ring(sl, pos, 1.25f);
            }
            sp.displayClientMessage(summary.formatLine("Solar Mirror Array"), true);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }
}
