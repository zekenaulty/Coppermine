package dev.mycraft.copperline;

import com.mojang.serialization.MapCodec;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/**
 * Multi-domain Copperline Conduit block.
 * Non-ticking passive nodes form a graph-pooled bus with per-face Create Wrench isolation.
 */
public final class CopperlineConduitBlock extends BaseEntityBlock implements ConduitConnectable, IWrenchable {
    /** What a face shows: nothing, a plain arm to another conduit node, or an arm ending in a brass port. */
    public enum Link implements StringRepresentable {
        NONE("none"), CONDUIT("conduit"), INSERT("insert"), EXTRACT("extract");
        private final String id;
        Link(String id) { this.id = id; }
        @Override public String getSerializedName() { return id; }
    }
    // New names rather than the old boolean ones: a saved conduit loads bare and redraws itself on its first tick.
    public static final EnumProperty<Link> NORTH = EnumProperty.create("north_link", Link.class);
    public static final EnumProperty<Link> EAST = EnumProperty.create("east_link", Link.class);
    public static final EnumProperty<Link> SOUTH = EnumProperty.create("south_link", Link.class);
    public static final EnumProperty<Link> WEST = EnumProperty.create("west_link", Link.class);
    public static final EnumProperty<Link> UP = EnumProperty.create("up_link", Link.class);
    public static final EnumProperty<Link> DOWN = EnumProperty.create("down_link", Link.class);
    public static final Map<Direction, EnumProperty<Link>> ARM_BY_DIR = Map.of(Direction.NORTH, NORTH, Direction.EAST, EAST,
            Direction.SOUTH, SOUTH, Direction.WEST, WEST, Direction.UP, UP, Direction.DOWN, DOWN);

    public static boolean connected(BlockState state, Direction side) {
        return state.getValue(ARM_BY_DIR.get(side)) != Link.NONE;
    }

    private static final MapCodec<CopperlineConduitBlock> CODEC = simpleCodec(CopperlineConduitBlock::new);
    private static final VoxelShape CORE = Block.box(5.0, 5.0, 5.0, 11.0, 11.0, 11.0);
    private static final VoxelShape[] ARM_SHAPES = {
            Block.box(5.5, 0.0, 5.5, 10.5, 5.0, 10.5),   // DOWN
            Block.box(5.5, 11.0, 5.5, 10.5, 16.0, 10.5), // UP
            Block.box(5.5, 5.5, 0.0, 10.5, 10.5, 5.0),   // NORTH
            Block.box(5.5, 5.5, 11.0, 10.5, 10.5, 16.0), // SOUTH
            Block.box(0.0, 5.5, 5.5, 5.0, 10.5, 10.5),   // WEST
            Block.box(11.0, 5.5, 5.5, 16.0, 10.5, 10.5)  // EAST
    };
    private static final VoxelShape[] SHAPES = buildShapes();

    private static VoxelShape[] buildShapes() {
        VoxelShape[] out = new VoxelShape[64];
        Direction[] dirs = Direction.values();
        for (int mask = 0; mask < 64; mask++) {
            VoxelShape shape = CORE;
            for (int i = 0; i < dirs.length; i++) {
                if ((mask & (1 << i)) != 0) shape = Shapes.or(shape, ARM_SHAPES[i]);
            }
            out[mask] = shape;
        }
        return out;
    }

    public CopperlineConduitBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any()
                .setValue(NORTH, Link.NONE).setValue(EAST, Link.NONE)
                .setValue(SOUTH, Link.NONE).setValue(WEST, Link.NONE)
                .setValue(UP, Link.NONE).setValue(DOWN, Link.NONE));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(NORTH, EAST, SOUTH, WEST, UP, DOWN);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CopperlineConduitEntity(pos, state);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        int mask = 0;
        for (Direction d : Direction.values()) {
            if (connected(state, d)) mask |= (1 << d.ordinal());
        }
        return SHAPES[mask];
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, SolarThermalContent.CONDUIT_ENTITY.get(), CopperlineConduitEntity::serverTick);
    }

    @Override
    public boolean canConnectConduit(BlockGetter level, BlockPos pos, BlockState state, Direction side, ConduitDomain domain) {
        if (level.getBlockEntity(pos) instanceof CopperlineConduitEntity be) {
            return be.supportsDomain(domain) && !be.isSideClosed(side);
        }
        return domain == ConduitDomain.HEAT;
    }

    public BlockState computeArms(BlockGetter level, BlockPos pos, BlockState base) {
        CopperlineConduitEntity self = level.getBlockEntity(pos) instanceof CopperlineConduitEntity ce ? ce : null;
        BlockState next = base;
        for (Direction dir : Direction.values()) {
            Link link = Link.NONE;
            if (self == null || !self.isSideClosed(dir)) {
                BlockPos otherPos = pos.relative(dir);
                BlockState otherState = level.getBlockState(otherPos);
                var mode = self == null ? CopperlineConduitEntity.ItemMode.OFF : self.itemMode(dir);
                if (mode != CopperlineConduitEntity.ItemMode.OFF && level instanceof Level real && real.hasChunkAt(otherPos)
                        && real.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, otherPos, dir.getOpposite()) != null)
                    link = mode.extracts() ? Link.EXTRACT : Link.INSERT;
                else if (self != null && self.supportsDomain(ConduitDomain.ENERGY) && !(otherState.getBlock() instanceof ConduitConnectable)
                        && level instanceof Level real && real.hasChunkAt(otherPos)
                        && real.getCapability(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK, otherPos, dir.getOpposite()) != null)
                    link = Link.CONDUIT;
                else if (otherState.getBlock() instanceof ConduitConnectable target) {
                    for (ConduitDomain domain : ConduitDomain.values()) {
                        if ((self != null ? self.supportsDomain(domain) : domain == ConduitDomain.HEAT)
                                && target.canConnectConduit(level, otherPos, otherState, dir.getOpposite(), domain)) {
                            link = Link.CONDUIT;
                            break;
                        }
                    }
                }
            }
            next = next.setValue(ARM_BY_DIR.get(dir), link);
        }
        return next;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return computeArms(ctx.getLevel(), ctx.getClickedPos(), defaultBlockState());
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState neighborState, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (!level.isClientSide() && level instanceof Level realLevel) {
            SolarThermalNetwork.markDirty(realLevel, pos);
        }
        return computeArms(level, pos, state);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide && !state.is(oldState.getBlock())) {
            level.scheduleTick(pos, this, 1);
            SolarThermalNetwork.markDirty(level, pos);
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        BlockState updated = computeArms(level, pos, state);
        if (updated != state) {
            level.setBlock(pos, updated, Block.UPDATE_ALL);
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

    private static Direction resolveWrenchedSide(BlockPos pos, Vec3 hitLocation, Direction clickedFace) {
        double lx = hitLocation.x - pos.getX();
        double ly = hitLocation.y - pos.getY();
        double lz = hitLocation.z - pos.getZ();
        double low = 5.0 / 16.0, high = 11.0 / 16.0;
        if (lx < low) return Direction.WEST;
        if (lx > high) return Direction.EAST;
        if (ly < low) return Direction.DOWN;
        if (ly > high) return Direction.UP;
        if (lz < low) return Direction.NORTH;
        if (lz > high) return Direction.SOUTH;
        return clickedFace;
    }

    @Override
    public InteractionResult onWrenched(BlockState state, UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        if (!(level.getBlockEntity(pos) instanceof CopperlineConduitEntity be)) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) return InteractionResult.SUCCESS;
        Direction side = resolveWrenchedSide(pos, context.getClickLocation(), context.getClickedFace());
        boolean nowClosed = be.toggleSideClosed(side);
        BlockPos neighborPos = pos.relative(side);
        if (level.getBlockEntity(neighborPos) instanceof CopperlineConduitEntity neighborBe) {
            neighborBe.setSideClosed(side.getOpposite(), nowClosed);
            BlockState ns = level.getBlockState(neighborPos);
            if (ns.getBlock() instanceof CopperlineConduitBlock nBlock) {
                level.setBlock(neighborPos, nBlock.computeArms(level, neighborPos, ns), Block.UPDATE_ALL);
            }
        }
        level.setBlock(pos, computeArms(level, pos, state), Block.UPDATE_ALL);
        SolarThermalNetwork.markDirty(level, pos);
        IWrenchable.playRotateSound(level, pos);
        if (context.getPlayer() instanceof ServerPlayer sp) {
            sp.displayClientMessage(net.minecraft.network.chat.Component.literal(
                    "Conduit " + side.getName() + " face " + (nowClosed ? "closed." : "opened.")), true);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty()) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (player instanceof ServerPlayer sp && level instanceof ServerLevel sl) {
            if(!Copperline.canUse(sp,pos,net.minecraft.world.InteractionHand.MAIN_HAND))return InteractionResult.FAIL;
            if(player.isShiftKeyDown() && level.getBlockEntity(pos) instanceof CopperlineConduitEntity ce){
                // The face is the arm or port under the crosshair, as with the wrench.
                Direction side = resolveWrenchedSide(pos, hit.getLocation(), hit.getDirection());
                if (sl.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, pos.relative(side), side.getOpposite()) == null
                        && ce.itemMode(side) == CopperlineConduitEntity.ItemMode.OFF) {
                    sp.displayClientMessage(net.minecraft.network.chat.Component.literal("No inventory on the " + side.getName() + " face"), true);
                    return InteractionResult.CONSUME;
                }
                var mode = ce.cycleItemMode(side);
                level.setBlock(pos,computeArms(level,pos,state),Block.UPDATE_ALL);
                sp.displayClientMessage(net.minecraft.network.chat.Component.literal("Items " + side.getName() + " · " + mode.label()),true);
                return InteractionResult.CONSUME;
            }

            String domains = level.getBlockEntity(pos) instanceof CopperlineConduitEntity ce ? ce.domainSummary() : "Heat";
            var summary = SolarThermalNetwork.inspect(sl, pos);
            if (!sp.getAbilities().instabuild && !sp.isSpectator()
                    && summary.deliveredLevel().isAtLeast(com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel.KINDLED)
                    && !Copperline.has(sp, SolarThermalContent.SOLAR_KINDLED)) {
                Copperline.record(sp, SolarThermalContent.SOLAR_KINDLED);
                Copperline.say(sp, "Skyfire focused · Your Solar Heat Receiver reached Kindled heat for Brass and Diamond work.");
                Copperline.ring(sl, pos, 1.25f);
            }
            sp.displayClientMessage(summary.formatLine("Copperline Conduit [" + domains + "]"), true);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }
}
