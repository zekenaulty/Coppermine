package dev.mycraft.copperline;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.capabilities.Capabilities;

/**
 * Flat red alloy wire that carries FE to lights and small machines. Like glow lichen, one block can hold wire on
 * any of its six faces, so it lies on floors, climbs walls and runs across ceilings; faces in the same block are
 * joined smoothly. Wire-to-wire runs stay a uniform ribbon without intermediate dots; terminal nodes appear only
 * where the wire meets an actual energy port or conduit.
 */
public final class RedAlloyWireBlock extends Block implements ConduitConnectable, net.minecraft.world.level.block.EntityBlock {
    /** Connection kind toward a neighbor: unconnected, smooth wire continuation, or terminal node at an FE port/conduit. */
    public enum WireLink implements StringRepresentable {
        NONE, WIRE, NODE;
        @Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    /** Where wire lies: the face of this block that rests against its support. */
    public static final Map<Direction, BooleanProperty> FACES = new EnumMap<>(Direction.class);
    /** Whether and how the wire reaches something toward each side. */
    public static final Map<Direction, EnumProperty<WireLink>> LINKS = new EnumMap<>(Direction.class);
    static {
        for (var d : Direction.values()) {
            FACES.put(d, BooleanProperty.create("face_" + d.getName()));
            LINKS.put(d, EnumProperty.create(d.getName(), WireLink.class));
        }
    }
    public static final EnumProperty<WireLink> NORTH = LINKS.get(Direction.NORTH), EAST = LINKS.get(Direction.EAST),
            SOUTH = LINKS.get(Direction.SOUTH), WEST = LINKS.get(Direction.WEST),
            UP = LINKS.get(Direction.UP), DOWN = LINKS.get(Direction.DOWN);
    private static final Map<Direction, VoxelShape> PLATES = new EnumMap<>(Direction.class);
    static {
        PLATES.put(Direction.DOWN, Block.box(0, 0, 0, 16, 1, 16));
        PLATES.put(Direction.UP, Block.box(0, 15, 0, 16, 16, 16));
        PLATES.put(Direction.NORTH, Block.box(0, 0, 0, 16, 16, 1));
        PLATES.put(Direction.SOUTH, Block.box(0, 0, 15, 16, 16, 16));
        PLATES.put(Direction.WEST, Block.box(0, 0, 0, 1, 16, 16));
        PLATES.put(Direction.EAST, Block.box(15, 0, 0, 16, 16, 16));
    }

    public RedAlloyWireBlock(Properties properties) {
        super(properties);
        var state = stateDefinition.any();
        for (var d : Direction.values()) state = state.setValue(FACES.get(d), false).setValue(LINKS.get(d), WireLink.NONE);
        // Wire laid before it could climb was floor wire: keep it on the floor.
        registerDefaultState(state.setValue(FACES.get(Direction.DOWN), true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        for (var d : Direction.values()) b.add(FACES.get(d), LINKS.get(d));
    }

    public static boolean hasFace(BlockState state, Direction face) {
        return state.getBlock() instanceof RedAlloyWireBlock && state.getValue(FACES.get(face));
    }

    public static boolean isLinked(BlockState state, Direction side) {
        return state.getBlock() instanceof RedAlloyWireBlock && state.getValue(LINKS.get(side)) != WireLink.NONE;
    }

    private static int faceCount(BlockState state) {
        int n = 0;
        for (var d : Direction.values()) if (state.getValue(FACES.get(d))) n++;
        return n;
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        var shape = Shapes.empty();
        for (var d : Direction.values()) if (s.getValue(FACES.get(d))) shape = Shapes.or(shape, PLATES.get(d));
        return shape.isEmpty() ? PLATES.get(Direction.DOWN) : shape;
    }
    @Override protected VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return Shapes.empty(); }

    /** The wire in this block reaches toward {@code side}: its support lies there, or one of its faces runs that way. */
    static boolean reaches(BlockState state, Direction side) {
        if (state.getValue(FACES.get(side))) return true;
        for (var f : Direction.values()) if (f.getAxis() != side.getAxis() && state.getValue(FACES.get(f))) return true;
        return false;
    }

    /** Two neighboring wires join when some face of both runs along the step between them. */
    static boolean wiresJoin(BlockState a, BlockState b, Direction step) {
        for (var f : Direction.values())
            if (f.getAxis() != step.getAxis() && a.getValue(FACES.get(f)) && b.getValue(FACES.get(f))) return true;
        return false;
    }

    @Override
    public boolean canConnectConduit(BlockGetter level, BlockPos pos, BlockState state, Direction side, ConduitDomain domain) {
        return (domain == ConduitDomain.ENERGY || domain == ConduitDomain.REDSTONE) && reaches(state, side);
    }

    private static boolean supports(LevelReader level, BlockPos pos, Direction face) {
        var at = pos.relative(face);
        return level.getBlockState(at).isFaceSturdy(level, at, face.getOpposite());
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        for (var d : Direction.values()) if (state.getValue(FACES.get(d)) && supports(level, pos, d)) return true;
        return false;
    }

    static WireLink linkToward(BlockGetter level, BlockPos pos, BlockState self, Direction dir) {
        if (!reaches(self, dir)) return WireLink.NONE;
        var other = pos.relative(dir);
        var state = level.getBlockState(other);
        if (state.getBlock() instanceof RedAlloyWireBlock) {
            return wiresJoin(self, state, dir) ? WireLink.WIRE : WireLink.NONE;
        }
        if (state.getBlock() instanceof ConduitConnectable c) {
            return c.canConnectConduit(level, other, state, dir.getOpposite(), ConduitDomain.ENERGY)
                    ? WireLink.NODE : WireLink.NONE;
        }
        if (state.isSignalSource() || state.is(Blocks.REDSTONE_LAMP)) return WireLink.NODE;
        return level instanceof Level real && real.hasChunkAt(other)
                && real.getCapability(Capabilities.EnergyStorage.BLOCK, other, dir.getOpposite()) != null
                ? WireLink.NODE : WireLink.NONE;
    }

    static boolean joins(BlockGetter level, BlockPos pos, BlockState self, Direction dir) {
        return linkToward(level, pos, self, dir) != WireLink.NONE;
    }

    private BlockState linked(BlockGetter level, BlockPos pos, BlockState state) {
        for (var d : Direction.values()) state = state.setValue(LINKS.get(d), linkToward(level, pos, state, d));
        return state;
    }

    private BlockState emptyState() {
        var state = defaultBlockState();
        for (var d : Direction.values()) state = state.setValue(FACES.get(d), false);
        return state;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        var level = ctx.getLevel();
        var pos = ctx.getClickedPos();
        var existing = level.getBlockState(pos);
        var base = existing.is(this) ? existing : emptyState();
        // Prefer the face that was clicked, then wherever the player is looking.
        var first = ctx.getClickedFace().getOpposite();
        if (!base.getValue(FACES.get(first)) && supports(level, pos, first)) return linked(level, pos, base.setValue(FACES.get(first), true));
        for (var d : ctx.getNearestLookingDirections())
            if (!base.getValue(FACES.get(d)) && supports(level, pos, d)) return linked(level, pos, base.setValue(FACES.get(d), true));
        return null;
    }

    @Override
    protected boolean canBeReplaced(BlockState state, BlockPlaceContext ctx) {
        if (!ctx.getItemInHand().is(asItem()) || faceCount(state) == 6) return false;
        for (var d : Direction.values()) if (!state.getValue(FACES.get(d)) && supports(ctx.getLevel(), ctx.getClickedPos(), d)) return true;
        return false;
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (level instanceof Level real) FeNetwork.invalidate(real);
        if (state.getValue(FACES.get(dir)) && !supports(level, pos, dir)) {
            state = state.setValue(FACES.get(dir), false);
            if (faceCount(state) == 0) return Blocks.AIR.defaultBlockState();
            if (level instanceof Level real && !real.isClientSide) Block.popResource(real, pos, new net.minecraft.world.item.ItemStack(asItem()));
            return linked(level, pos, state);
        }
        return state.setValue(LINKS.get(dir), linkToward(level, pos, state, dir));
    }

    @Override protected void onPlace(BlockState s, Level l, BlockPos p, BlockState old, boolean moved) {
        super.onPlace(s, l, p, old, moved);
        FeNetwork.invalidate(l);
        // A new face changes which sides this block reaches; a wire set directly also learns its neighbors here.
        if (!l.isClientSide) {
            l.scheduleTick(p, this, 1);
            var relinked = linked(l, p, s);
            if (relinked != s) l.setBlock(p, relinked, Block.UPDATE_ALL);
        }
    }
    @Override public RedAlloyWireEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RedAlloyWireEntity(pos, state);
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level,
            BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return CableCover.use(stack, level, pos, player, hand);
    }

    @Override protected List<ItemStack> getDrops(BlockState state, LootParams.Builder context) {
        return CableCover.drops(super.getDrops(state, context), context);
    }

    @Override protected boolean isSignalSource(BlockState state) { return true; }

    @Override protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return reaches(state, direction.getOpposite()) && level.getBlockEntity(pos) instanceof RedAlloyWireEntity wire
                ? wire.signal : 0;
    }

    @Override protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moved) {
        if (!level.isClientSide) level.scheduleTick(pos, this, 1);
    }

    @Override protected void tick(BlockState state, net.minecraft.server.level.ServerLevel level, BlockPos pos,
                                  net.minecraft.util.RandomSource random) {
        if (!(level.getBlockEntity(pos) instanceof RedAlloyWireEntity wire)) return;
        int power = 0;
        for (var d : Direction.values()) {
            var at = pos.relative(d);
            if (!reaches(state, d) || !level.hasChunkAt(at)) continue;
            var other = level.getBlockState(at);
            if (other.is(this) && (!wiresJoin(state, other, d)
                    || !(level.getBlockEntity(at) instanceof RedAlloyWireEntity adjacent)
                    || adjacent.cover() != wire.cover())) continue;
            // Scheduled wire ticks can run before the conduit refresh after a jacket swap.
            if (wire.cover() != null && level.getBlockEntity(at) instanceof CopperlineConduitEntity conduit
                    && !wire.acceptsChannel(conduit.emittedChannel(d.getOpposite()))) continue;
            int loss = other.is(this) || other.is(Blocks.REDSTONE_WIRE) ? 1 : 0;
            power = Math.max(power, level.getSignal(at, d) - loss);
        }
        if (power != wire.signal) {
            wire.signal = power;
            level.updateNeighborsAt(pos, this);
        }
    }

    @Override protected void onRemove(BlockState s, Level l, BlockPos p, BlockState next, boolean moved) {
        super.onRemove(s, l, p, next, moved);
        FeNetwork.invalidate(l);
    }
}
