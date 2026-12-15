package dev.mycraft.copperline;

import com.simibubi.create.content.kinetics.base.KineticBlock;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.LevelReader;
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
 * Both also turn a Create shaft out of their bottom while they make power.
 */
public final class PowerGeneratorBlock extends KineticBlock implements IBE<PowerGeneratorEntity>, ConduitConnectable {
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

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { super.createBlockStateDefinition(b); b.add(LIT); }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return glowstone ? Shapes.block() : PANEL; }
    @Override public Direction.Axis getRotationAxis(BlockState state) { return Direction.Axis.Y; }
    @Override public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction face) { return face == Direction.DOWN; }
    @Override public Class<PowerGeneratorEntity> getBlockEntityClass() { return PowerGeneratorEntity.class; }
    @Override public BlockEntityType<? extends PowerGeneratorEntity> getBlockEntityType() { return PowerContent.GENERATOR_ENTITY.get(); }

    @Override
    public boolean canConnectConduit(BlockGetter level, BlockPos pos, BlockState state, Direction side, ConduitDomain domain) {
        // A panel keeps its face to the sky; the bottom carries the shaft.
        return domain == ConduitDomain.ENERGY && side != Direction.DOWN && (glowstone || side != Direction.UP);
    }

    /** Output at this moment: full rate for a glowstone core, the panel's share of the sun otherwise. */
    public int output(Level level, BlockPos pos) {
        if (glowstone) return fePerTick;
        if (!SolarThermalNetwork.panelSeesSky(level, pos)) return 0;
        return Math.round(fePerTick * SolarThermalNetwork.solarFactor(level));
    }

    @Override public void onPlace(BlockState s, Level l, BlockPos p, BlockState old, boolean moved) {
        super.onPlace(s, l, p, old, moved);
        if (!s.is(old.getBlock())) FeNetwork.invalidate(l);
    }
    @Override public void onRemove(BlockState s, Level l, BlockPos p, BlockState next, boolean moved) {
        IBE.onRemove(s, l, p, next);
        if (!s.is(next.getBlock())) FeNetwork.invalidate(l);
    }
    @Override protected void neighborChanged(BlockState s, Level l, BlockPos p, Block b, BlockPos from, boolean moved) {
        super.neighborChanged(s, l, p, b, from, moved);
        FeNetwork.invalidate(l);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isShiftKeyDown()) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp && level.getBlockEntity(pos) instanceof PowerGeneratorEntity be) {
            sp.displayClientMessage(be.status(), true);
            if (be.getSpeed() != 0 && level.getBlockEntity(pos.below()) instanceof com.simibubi.create.content.kinetics.base.KineticBlockEntity shaft
                    && shaft.getSpeed() != 0)
                PowerQuests.witness(sp, PowerQuests.TURNED_SHAFT, "Sunlit shaft · Your generator is turning the line below it while it makes FE.");
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
