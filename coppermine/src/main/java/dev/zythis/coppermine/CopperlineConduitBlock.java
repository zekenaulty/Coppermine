package dev.zythis.coppermine;

import com.mojang.serialization.MapCodec;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.content.kinetics.base.IRotate;
import net.minecraft.world.level.LevelReader;
import java.util.Map;
import java.util.List;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.BlockHitResult;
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
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.neoforged.neoforge.capabilities.Capabilities;

/**
 * Multi-domain Copperline Conduit block. Segments form one bus for heat, items, fluids, energy and redstone.
 * Use an Omni Tool on a face to open its ports. Shift-use has three regions. The part of an arm that would retract
 * disconnects it, a disconnected end only reconnects, and the permanent center switches the network casing.
 */
public final class CopperlineConduitBlock extends BaseEntityBlock implements ConduitConnectable, IRotate {
    /**
     * What a face shows: nothing, a smooth conduit-to-conduit span, an external machine/energy/heat coupling node,
     * or an active brass port (a cog extracts, a flange inserts).
     */
    public enum Link implements StringRepresentable {
        NONE("none"), CONDUIT("conduit"), ENDPOINT("endpoint"), INSERT("insert"), EXTRACT("extract");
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
    public static final BooleanProperty TRANSPARENT = BooleanProperty.create("transparent");
    public static final Map<Direction, EnumProperty<Link>> ARM_BY_DIR = Map.of(Direction.NORTH, NORTH, Direction.EAST, EAST,
            Direction.SOUTH, SOUTH, Direction.WEST, WEST, Direction.UP, UP, Direction.DOWN, DOWN);

    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level,
            BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return CableCover.use(stack, level, pos, player, hand);
    }

    @Override protected List<ItemStack> getDrops(BlockState state, LootParams.Builder context) {
        var drops = new java.util.ArrayList<>(ConduitFacade.drops(CableCover.drops(super.getDrops(state, context), context), context));
        if (context.getOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY)
                instanceof CopperlineConduitEntity be)
            for (var fitting : be.fittings.values()) drops.add(fitting.part());
        return drops;
    }

    /** A Cover Tool cover makes the conduit a full block. The shape therefore reads the block entity. */
    @Override public boolean hasDynamicShape() { return true; }

    /** Light passes as it did before covers existed, so light data never depends on the block entity. */
    @Override protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) { return true; }

    @Override public net.minecraft.world.level.block.SoundType getSoundType(BlockState state, net.minecraft.world.level.LevelReader level,
            BlockPos pos, net.minecraft.world.entity.Entity entity) {
        var facade = ConduitFacade.at(level, pos);
        return facade != null ? facade.getSoundType(level, pos, entity) : super.getSoundType(state, level, pos, entity);
    }

    public static boolean connected(BlockState state, Direction side) {
        return state.getValue(ARM_BY_DIR.get(side)) != Link.NONE;
    }

    private static final MapCodec<CopperlineConduitBlock> CODEC = simpleCodec(CopperlineConduitBlock::new);
    public static final float JUNCTION_RADIUS = 5.55f;
    public static final float BUNDLE_RADIUS = 4.25f;
    private static final double LOW = 8 - BUNDLE_RADIUS, HIGH = 8 + BUNDLE_RADIUS;
    public static final float ITEM_RADIUS = 2.4f;
    private static final VoxelShape[] SHAPES = buildShapes();

    private static VoxelShape[] buildShapes() {
        var out = new VoxelShape[64];
        for (int mask = 0; mask < out.length; mask++) {
            var shape = Shapes.empty();
            int axes = Integer.bitCount((mask | (mask >> 1)) & 0b010101);
            for (var axis : Direction.Axis.values()) {
                int min = 1 << Direction.fromAxisAndDirection(axis, Direction.AxisDirection.NEGATIVE).ordinal();
                int max = 1 << Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE).ordinal();
                if ((mask & (min | max)) == 0 && !(mask == 0 && axis == Direction.Axis.X)) continue;
                double radius = axes > 1 ? BUNDLE_RADIUS : ITEM_RADIUS;
                double start = (mask & min) != 0 ? 0 : 8 - radius;
                double end = (mask & max) != 0 ? 16 : 8 + radius;
                shape = Shapes.or(shape, switch (axis) {
                    case X -> Block.box(start, LOW, LOW, end, HIGH, HIGH);
                    case Y -> Block.box(LOW, start, LOW, HIGH, end, HIGH);
                    case Z -> Block.box(LOW, LOW, start, HIGH, HIGH, end);
                });
            }
            if (axes > 1) {
                // Round shoulders extend past the straight hit box on unoccupied faces.
                double a = 8 - JUNCTION_RADIUS, b = 8 + JUNCTION_RADIUS;
                shape = Shapes.or(shape, Block.box(a, 5.5, 5.5, b, 10.5, 10.5),
                        Block.box(5.5, a, 5.5, 10.5, b, 10.5), Block.box(5.5, 5.5, a, 10.5, 10.5, b));
            }
            out[mask] = shape;
        }
        return out;
    }

    /** Never a redstone conductor, even under a full-block cover: a lever on a cover does not power through it. */
    public CopperlineConduitBlock(Properties properties) {
        super(properties.isRedstoneConductor((state, level, pos) -> false));
        registerDefaultState(stateDefinition.any()
                .setValue(NORTH, Link.NONE).setValue(EAST, Link.NONE)
                .setValue(SOUTH, Link.NONE).setValue(WEST, Link.NONE)
                .setValue(UP, Link.NONE).setValue(DOWN, Link.NONE).setValue(TRANSPARENT, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(NORTH, EAST, SOUTH, WEST, UP, DOWN, TRANSPARENT);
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
        if (ConduitFacade.at(level, pos) != null) return Shapes.block();
        int mask = 0;
        for (Direction d : Direction.values()) {
            if (connected(state, d)) mask |= (1 << d.ordinal());
        }
        return SHAPES[mask];
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, SolarThermalContent.CONDUIT_ENTITY.get(), (world, pos, block, entity) -> entity.tick());
    }

    @Override public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction face) {
        return level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof CopperlineConduitEntity c && c.shaftOpen(face);
    }

    /** Create's state-only preview has no access to face configuration. The actual shaft test above
     * and the renderer always use the block entity, including at a crossing with several arm pairs. */
    @Override public Direction.Axis getRotationAxis(BlockState state) {
        for (Direction d : Direction.values())
            if (connected(state, d) && connected(state, d.getOpposite())) return d.getAxis();
        for (Direction d : Direction.values()) if (connected(state, d)) return d.getAxis();
        return Direction.Axis.Y;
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
                // Retain the saved arm at an unloaded boundary until the adjoining chunk returns.
                if (level instanceof Level real && !real.hasChunkAt(pos.relative(dir))) continue;
                link = openLink(level, pos, self, dir);
            }
            next = next.setValue(ARM_BY_DIR.get(dir), link);
        }
        return next;
    }

    /** What an open face shows. The caller checks that the neighbour is loaded and whether the face is closed. */
    private static Link openLink(BlockGetter level, BlockPos pos, CopperlineConduitEntity self, Direction dir) {
        Link link = Link.NONE;
        BlockPos otherPos = pos.relative(dir);
        BlockState otherState = level.getBlockState(otherPos);
        boolean conduit = otherState.getBlock() instanceof CopperlineConduitBlock;
        boolean insert = false, extract = false, energy = false;
        if (self != null && !conduit && level instanceof Level real) {
            if (self.fitted(dir)) {
                insert = self.nozzle(dir);
                extract = !insert;
            } else for (var item : self.routes(ConduitDomain.ITEM, dir)) if (item.active() && real.getCapability(Capabilities.ItemHandler.BLOCK, otherPos, item.target) != null) {
                insert |= item.insert;
                extract |= item.extract;
            }
            for (var fluid : self.routes(ConduitDomain.FLUID, dir)) if (fluid.active() && real.getCapability(Capabilities.FluidHandler.BLOCK, otherPos, fluid.target) != null) {
                insert |= fluid.insert;
                extract |= fluid.extract;
            }
            for (var port : self.routes(ConduitDomain.ENERGY, dir)) {
                if (real.getCapability(Capabilities.EnergyStorage.BLOCK, otherPos, port.target) == null) continue;
                energy = true;
                extract |= port.extract;
            }
            for (var redstone : self.routes(ConduitDomain.REDSTONE, dir)) if (redstone.active() && !otherState.isAir()) {
                insert |= redstone.insert;
                extract |= redstone.extract;
            }
        }
        if (extract) link = Link.EXTRACT;
        else if (insert) link = Link.INSERT;
        else if (!conduit && self != null && self.shaftCoupled(dir) && level instanceof LevelReader world
                && otherState.getBlock() instanceof IRotate shaft
                && shaft.hasShaftTowards(world, otherPos, otherState, dir.getOpposite())) link = Link.ENDPOINT;
        // Precision outlets push into this face directly, without exposing an item capability.
        else if (otherState.getBlock() instanceof PrecisionExtractorBlock
                && otherState.getValue(PrecisionExtractorBlock.FACING) == dir.getOpposite()) link = Link.ENDPOINT;
        else if (energy && !(otherState.getBlock() instanceof ConduitConnectable)) link = Link.ENDPOINT;
        else if (otherState.getBlock() instanceof ConduitConnectable target) {
            for (ConduitDomain domain : ConduitDomain.values()) {
                if ((self != null ? self.supportsDomain(domain) : domain == ConduitDomain.HEAT)
                        && target.canConnectConduit(level, otherPos, otherState, dir.getOpposite(), domain)) {
                    link = conduit ? Link.CONDUIT : Link.ENDPOINT;
                    break;
                }
            }
        }
        return link;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return computeArms(ctx.getLevel(), ctx.getClickedPos(), defaultBlockState());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, net.minecraft.world.entity.LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (placer instanceof Player && !level.isClientSide && level.getBlockEntity(pos) instanceof CopperlineConduitEntity conduit)
            conduit.awaitShaft();
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState neighborState, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (!level.isClientSide() && level instanceof Level realLevel) {
            SolarThermalNetwork.markDirty(realLevel, pos);
            if (realLevel.getBlockEntity(pos) instanceof CopperlineConduitEntity conduit && conduit.awaitingShaft())
                realLevel.scheduleTick(pos, this, 1);
        }
        return computeArms(level, pos, state);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide && !state.is(oldState.getBlock())) {
            level.scheduleTick(pos, this, 1);
            SolarThermalNetwork.markDirty(level, pos);
            ConduitRedstone.invalidate(level);
            if (level instanceof ServerLevel sl) ConduitVisualization.changed(sl, pos);
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockEntity(pos) instanceof CopperlineConduitEntity conduit) conduit.fitAdjacentShaft(level);
        state = level.getBlockState(pos);
        if (!state.is(this)) return;
        BlockState updated = computeArms(level, pos, state);
        if (updated != state) {
            level.setBlock(pos, updated, Block.UPDATE_ALL);
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        // Loot can be previewed or skipped entirely. Only a real replacement releases paid stages.
        if (level instanceof ServerLevel server && !state.is(newState.getBlock())
                && level.getBlockEntity(pos) instanceof CopperlineConduitEntity conduit)
            conduit.releaseHardware(server);
        super.onRemove(state, level, pos, newState, movedByPiston);
        if (!level.isClientSide && !state.is(newState.getBlock())) {
            SolarThermalNetwork.markDirty(level, pos);
            ConduitRedstone.invalidate(level);
            if (level instanceof ServerLevel sl) ConduitVisualization.changed(sl, pos);
        }
    }

    @Override
    public boolean canHarvestBlock(BlockState state, BlockGetter view, BlockPos pos, Player player) {
        return true;
    }

    /** What a click on a conduit means. Only the arm that would retract can disconnect, a gap can only reconnect. */
    enum Part { ARM, GAP, HUB }
    record Region(Part part, Direction side) {}

    /** How far the body still reaches along an arm's axis, in pixels from the center, once that arm has retracted. */
    private static double reachWithout(BlockState state, Direction arm) {
        int axes = 0;
        for (var side : Direction.values()) if (side != arm && connected(state, side)) axes |= 1 << side.getAxis().ordinal();
        // The same rules as SHAPES: a straight run ends short, a junction or a crossing run keeps its full width.
        // With nothing left, the bare body lies along X.
        int own = 1 << arm.getAxis().ordinal();
        return axes == own || axes == 0 && arm.getAxis() == Direction.Axis.X ? ITEM_RADIUS : BUNDLE_RADIUS;
    }

    /**
     * Sorts a hit into the three regions. An arm is exactly the part that disappears when it disconnects.
     * A gap is a clicked face whose connection is closed on either half. Everything else is the permanent center.
     */
    static Region region(Level level, BlockPos pos, CopperlineConduitEntity be, Vec3 hit, Direction clicked) {
        // A neighbor can change a tick before the stored arms follow. Sort by what is connected now.
        var state = level.getBlockState(pos);
        if (state.getBlock() instanceof CopperlineConduitBlock block) state = block.computeArms(level, pos, state);
        return region(level, pos, be, state, hit, clicked);
    }

    static Region region(Level level, BlockPos pos, CopperlineConduitEntity be, BlockState state, Vec3 hit, Direction clicked) {
        // A cover hides the arms, so its faces stand for them.
        if (be.facade() != null) {
            if (connected(state, clicked)) return new Region(Part.ARM, clicked);
        } else {
            Direction arm = null;
            double furthest = 0;
            for (var side : Direction.values()) {
                if (!connected(state, side)) continue;
                double along = 16 * ((hit.x - pos.getX() - .5) * side.getStepX() + (hit.y - pos.getY() - .5) * side.getStepY()
                        + (hit.z - pos.getZ() - .5) * side.getStepZ());
                if (along > reachWithout(state, side) + 1e-4 && along > furthest) {
                    arm = side;
                    furthest = along;
                }
            }
            if (arm != null) return new Region(Part.ARM, arm);
        }
        return new Region(gap(level, pos, be, clicked) ? Part.GAP : Part.HUB, clicked);
    }

    /** A closed connection to another conduit, or to something this face would join. An unloaded neighbor might be either. */
    private static boolean gap(Level level, BlockPos pos, CopperlineConduitEntity be, Direction side) {
        boolean closed = be.isSideClosed(side);
        var other = pos.relative(side);
        if (!level.hasChunkAt(other)) return closed;
        if (level.getBlockState(other).getBlock() instanceof CopperlineConduitBlock)
            return closed || level.getBlockEntity(other) instanceof CopperlineConduitEntity neighbor
                    && neighbor.isSideClosed(side.getOpposite());
        return closed && openLink(level, pos, be, side) != Link.NONE;
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return level.getBlockEntity(pos) instanceof CopperlineConduitEntity ce ? ce.emit(direction.getOpposite()) : 0;
    }

    @Override
    protected int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return level.getBlockEntity(pos) instanceof CopperlineConduitEntity ce ? ce.strongEmit(direction.getOpposite()) : 0;
    }

    /** Closes or opens a face on this conduit and, where it meets one, the neighbouring conduit's facing side. */
    static boolean toggleFace(Level level, BlockPos pos, Direction side) {
        if (!(level.getBlockEntity(pos) instanceof CopperlineConduitEntity be)
                || !(level.getBlockState(pos).getBlock() instanceof CopperlineConduitBlock block)) return false;
        return setFace(level, pos, be, block, side, !be.isSideClosed(side));
    }

    private static boolean setFace(Level level, BlockPos pos, CopperlineConduitEntity be, CopperlineConduitBlock block,
            Direction side, boolean nowClosed) {
        if (!nowClosed && level instanceof ServerLevel sl && level.hasChunkAt(pos.relative(side))
                && level.getBlockEntity(pos.relative(side)) instanceof CopperlineConduitEntity other)
            ConduitVisualization.join(sl, be, other, side);
        be.setSideClosed(side, nowClosed);
        BlockPos neighborPos = pos.relative(side);
        if (level.hasChunkAt(neighborPos) && level.getBlockEntity(neighborPos) instanceof CopperlineConduitEntity neighborBe) {
            neighborBe.setSideClosed(side.getOpposite(), nowClosed);
            BlockState ns = level.getBlockState(neighborPos);
            if (ns.getBlock() instanceof CopperlineConduitBlock nBlock) {
                level.setBlock(neighborPos, nBlock.computeArms(level, neighborPos, ns), Block.UPDATE_ALL);
            }
        }
        // Opening the last end between incompatible live drives can break this block synchronously.
        BlockState current = level.getBlockState(pos);
        if (current.is(block)) level.setBlock(pos, block.computeArms(level, pos, current), Block.UPDATE_ALL);
        SolarThermalNetwork.markDirty(level, pos);
        return nowClosed;
    }

    private static InteractionResult reconnect(ServerPlayer player, BlockPos pos, CopperlineConduitEntity be, Direction side,
            InteractionHand hand) {
        var level = player.serverLevel();
        var other = pos.relative(side);
        if (!level.hasChunkAt(other)) {
            player.displayClientMessage(net.minecraft.network.chat.Component.literal(
                    "The block past this face isn't loaded. Move closer to reconnect it."), true);
            return InteractionResult.FAIL;
        }
        // Reopening joins what lies on both sides, so it needs access to both.
        if (!player.isAlive() || !player.canInteractWithBlock(pos, 4)
                || !Copperline.canUse(player, pos, hand) || !Copperline.canUse(player, other, hand)
                || !(level.getBlockState(pos).getBlock() instanceof CopperlineConduitBlock block)) return InteractionResult.FAIL;
        setFace(level, pos, be, block, side, false);
        return turned(player, pos, side, false);
    }

    private static InteractionResult turned(ServerPlayer player, BlockPos pos, Direction side, boolean closed) {
        IWrenchable.playRotateSound(player.serverLevel(), pos);
        player.displayClientMessage(net.minecraft.network.chat.Component.literal(
                "Conduit " + side.getName() + " face " + (closed ? "closed." : "opened.")), true);
        return InteractionResult.SUCCESS;
    }

    /** The shared tool gesture. Casing changes only from the center, and only while crouching. */
    private static InteractionResult work(ServerPlayer player, BlockPos pos, CopperlineConduitEntity be, UseOnContext context) {
        var level = player.serverLevel();
        var region = region(level, pos, be, context.getClickLocation(), context.getClickedFace());
        var side = region.side();
        if (!Copperline.canUse(player, pos, context.getHand())) return InteractionResult.FAIL;
        return switch (region.part()) {
            case ARM -> {
                if (!(level.getBlockState(pos).getBlock() instanceof CopperlineConduitBlock block)) yield InteractionResult.FAIL;
                setFace(level, pos, be, block, side, true);
                yield turned(player, pos, side, true);
            }
            case GAP -> reconnect(player, pos, be, side, context.getHand());
            case HUB -> {
                if (player.isShiftKeyDown() && be.facade() == null) {
                    if (!ConduitVisualization.toggle(player, pos, context.getHand())) yield InteractionResult.FAIL;
                    IWrenchable.playRotateSound(level, pos);
                    yield InteractionResult.SUCCESS;
                }
                // A closed face with nothing beside it can still be cleared for a later connection.
                if (!player.isShiftKeyDown() && be.isSideClosed(side)) yield reconnect(player, pos, be, side, context.getHand());
                player.displayClientMessage(net.minecraft.network.chat.Component.literal(be.facade() != null
                        ? "Nothing connects on this side. Change the casing in the port screen."
                        : "Aim at an arm to disconnect it. Crouch and use the center to change the casing."), true);
                yield InteractionResult.SUCCESS;
            }
        };
    }

    @Override
    public InteractionResult onWrenched(BlockState state, UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        if (!(level.getBlockEntity(pos) instanceof CopperlineConduitEntity be)) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        return context.getPlayer() instanceof ServerPlayer player ? work(player, pos, be, context) : InteractionResult.PASS;
    }

    @Override
    public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) {
        return onWrenched(state, context);
    }

    /**
     * The Omni Tool, in any mode: use opens the ports. Shift-use follows the three regions of {@link #region}.
     * Opening also reads the heat network.
     */
    public static InteractionResult omniUse(UseOnContext ctx) {
        Level level = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        if (!(level.getBlockEntity(pos) instanceof CopperlineConduitEntity ce) || ctx.getPlayer() == null) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(ctx.getPlayer() instanceof ServerPlayer sp) || !(level instanceof ServerLevel sl)) return InteractionResult.PASS;
        if (!Copperline.canUse(sp, pos, ctx.getHand())) return InteractionResult.FAIL;
        if (sp.isShiftKeyDown()) return work(sp, pos, ce, ctx);
        Direction side = region(level, pos, ce, ctx.getClickLocation(), ctx.getClickedFace()).side();
        var summary = SolarThermalNetwork.inspect(sl, pos);
        ce.applyNetworkSummary(summary);
        if (!sp.getAbilities().instabuild && !sp.isSpectator() && !HubContent.exhibit(sl, pos) // Hub conduits sign nothing (#387)
                && summary.deliveredLevel().isAtLeast(com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel.KINDLED)
                && !Copperline.has(sp, SolarThermalContent.SOLAR_KINDLED)) {
            Copperline.record(sp, SolarThermalContent.SOLAR_KINDLED);
            Copperline.say(sp, "Skyfire focused · Your Solar Heat Receiver reached Kindled heat for Brass and Diamond work.");
            Copperline.ring(sl, pos, 1.25f);
        }
        ConduitMenu.open(sp, ce, side);
        return InteractionResult.SUCCESS;
    }
}
