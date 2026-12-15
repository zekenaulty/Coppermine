package dev.mycraft.copperline;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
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
 * An electric light. Powered with FE it lights itself and, like a Feral Flare Lantern, fills its radius with
 * invisible light so no spot inside stays dark. A redstone signal switches it off.
 */
public final class ElectricLightBlock extends BaseEntityBlock implements ConduitConnectable {
    public enum Kind {
        LAMP(16, 8), LANTERN(12, 4), SIMPLE_LAMP(8, 2), TORCH(6, 1);
        public final int radius, fePerTick;
        Kind(int radius, int fePerTick) { this.radius = radius; this.fePerTick = fePerTick; }
    }

    public static final BooleanProperty LIT = BlockStateProperties.LIT, HANGING = BlockStateProperties.HANGING;
    private static final VoxelShape LANTERN_STANDING = Shapes.or(Block.box(5, 0, 5, 11, 7, 11), Block.box(6, 7, 6, 10, 9, 10));
    private static final VoxelShape LANTERN_HANGING = Shapes.or(Block.box(5, 1, 5, 11, 8, 11), Block.box(6, 8, 6, 10, 10, 10));
    private static final VoxelShape SIMPLE = Block.box(4, 0, 4, 12, 6, 12), TORCH = Block.box(6, 0, 6, 10, 10, 10);
    public final Kind kind;

    public ElectricLightBlock(Properties properties, Kind kind) {
        super(properties);
        this.kind = kind;
        registerDefaultState(stateDefinition.any().setValue(LIT, false).setValue(HANGING, false));
    }

    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return simpleCodec(p -> new ElectricLightBlock(p, kind)); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(LIT, HANGING); }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new ElectricLightEntity(pos, state); }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return switch (kind) {
            case LAMP -> Shapes.block();
            case LANTERN -> s.getValue(HANGING) ? LANTERN_HANGING : LANTERN_STANDING;
            case SIMPLE_LAMP -> SIMPLE;
            case TORCH -> TORCH;
        };
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, LightingContent.LIGHT_ENTITY.get(), ElectricLightEntity::serverTick);
    }

    @Override
    public boolean canConnectConduit(BlockGetter level, BlockPos pos, BlockState state, Direction side, ConduitDomain domain) {
        return domain == ConduitDomain.ENERGY;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        if (kind == Kind.LAMP) return true;
        var toward = kind == Kind.LANTERN && state.getValue(HANGING) ? Direction.UP : Direction.DOWN;
        return Block.canSupportCenter(level, pos.relative(toward), toward.getOpposite());
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        var state = defaultBlockState();
        if (kind == Kind.LANTERN) {
            state = state.setValue(HANGING, ctx.getClickedFace() == Direction.DOWN);
            if (!canSurvive(state, ctx.getLevel(), ctx.getClickedPos())) state = state.setValue(HANGING, !state.getValue(HANGING));
        }
        return canSurvive(state, ctx.getLevel(), ctx.getClickedPos()) ? state : null;
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (level instanceof Level real) FeNetwork.invalidate(real);
        return canSurvive(state, level, pos) ? state : Blocks.AIR.defaultBlockState();
    }

    @Override protected void onPlace(BlockState s, Level l, BlockPos p, BlockState old, boolean moved) {
        super.onPlace(s, l, p, old, moved);
        if (!s.is(old.getBlock())) FeNetwork.invalidate(l);
    }

    @Override
    protected void onRemove(BlockState s, Level l, BlockPos p, BlockState next, boolean moved) {
        if (!s.is(next.getBlock())) {
            if (l.getBlockEntity(p) instanceof ElectricLightEntity be) be.clearGlows();
            FeNetwork.invalidate(l);
        }
        super.onRemove(s, l, p, next, moved);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isShiftKeyDown()) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp && level.getBlockEntity(pos) instanceof ElectricLightEntity be) {
            sp.displayClientMessage(be.status(), true);
            if (be.lit())
                PowerQuests.witness(sp, PowerQuests.FIRST_LIGHT, "First light · Wire carried the current, and nothing will spawn inside its glow.");
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
