package dev.zythis.coppermine.worldedit.server;

import dev.zythis.coppermine.CopperlineConfig;
import dev.zythis.coppermine.worldedit.common.selection.SelectionState;
import dev.zythis.coppermine.worldedit.server.pattern.BlockMask;
import dev.zythis.coppermine.worldedit.server.pattern.BlockPattern;
import dev.zythis.coppermine.worldedit.server.undo.EditOperation;
import dev.zythis.coppermine.worldedit.server.undo.EditSession;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Bounded, chunk-safe fill, recursive fill, drain, and region-wide smooth operations (#397).
 * Every traversal checks {@link ServerLevel#hasChunkAt(BlockPos)} before reading blocks and aborts atomically
 * if an unloaded chunk is reached.
 */
public final class WorldEditTerrainOps {
    private static final long MIN_HORIZONTAL = -30_000_000L;
    private static final long MAX_HORIZONTAL = 29_999_999L;
    private static final int NONE = Integer.MIN_VALUE;
    private static final Direction[] HORIZONTAL = {
        Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST
    };

    /** Outcome of a bounded radial operation; when {@code hitUnloadedChunk} is true, nothing was committed. */
    public record OpResult(@Nullable EditOperation operation, boolean hitUnloadedChunk) {
    }

    private WorldEditTerrainOps() {
    }

    private static boolean isFillable(ServerLevel level, BlockPos pos, BlockState state) {
        return (state.isAir() || state.canBeReplaced()) && level.getBlockEntity(pos) == null;
    }

    private static boolean isDrainable(BlockState state, boolean waterlogged) {
        if (state.getBlock() instanceof LiquidBlock || state.is(Blocks.BUBBLE_COLUMN)) {
            return true;
        }
        if (!waterlogged) {
            return false;
        }
        if (state.hasProperty(BlockStateProperties.WATERLOGGED)
                && state.getValue(BlockStateProperties.WATERLOGGED)) {
            return true;
        }
        return state.is(Blocks.KELP)
                || state.is(Blocks.KELP_PLANT)
                || state.is(Blocks.SEAGRASS)
                || state.is(Blocks.TALL_SEAGRASS);
    }

    private static boolean isHorizontalInBounds(long x, long z) {
        return x >= MIN_HORIZONTAL && x <= MAX_HORIZONTAL
                && z >= MIN_HORIZONTAL && z <= MAX_HORIZONTAL;
    }

    /**
     * Fills a basin starting at {@code origin}. When {@code recursive} is {@code false}, spreads horizontally at
     * {@code origin.getY()} and fills straight down up to {@code depth} blocks (does not enter overhangs). When
     * {@code recursive} is {@code true}, performs a 3D BFS downward and sideways up to {@code depth} blocks.
     */
    public static OpResult fill(
            ServerLevel level,
            BlockPos origin,
            BlockPattern pattern,
            int radius,
            int depth,
            RandomSource random,
            boolean recursive) {
        if (radius < 1) {
            throw new IllegalArgumentException("Radius must be >= 1.");
        }
        if (depth < 1) {
            throw new IllegalArgumentException("Depth must be >= 1.");
        }
        if (level.isOutsideBuildHeight(origin) || !level.getWorldBorder().isWithinBounds(origin)) {
            return new OpResult(new EditOperation(level.dimension(), List.of()), false);
        }
        if (!level.hasChunkAt(origin)) {
            return new OpResult(null, true);
        }
        if (!isFillable(level, origin, level.getBlockState(origin))) {
            return new OpResult(new EditOperation(level.dimension(), List.of()), false);
        }

        long maxRadiusSq = (long) radius * radius;
        long ox = origin.getX();
        int oy = origin.getY();
        long oz = origin.getZ();
        int minY = (int) Math.max((long) level.getMinBuildHeight(), (long) oy - (long) depth + 1L);
        int maxVisited = Math.max(1, CopperlineConfig.worldEditMaxBlocks());

        EditSession session = EditSession.fill(level);
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> visited = new HashSet<>();
        BlockPos start = origin.immutable();
        visited.add(start);
        queue.add(start);

        if (!recursive) {
            while (!queue.isEmpty()) {
                BlockPos cur = queue.removeFirst();
                for (int y = oy; y >= minY; y--) {
                    if (session.size() >= maxVisited) {
                        break;
                    }
                    BlockPos col = new BlockPos(cur.getX(), y, cur.getZ());
                    if (!isFillable(level, col, level.getBlockState(col))) {
                        break;
                    }
                    session.set(col, pattern.pick(random));
                }
                for (Direction dir : HORIZONTAL) {
                    long nx = (long) cur.getX() + dir.getStepX();
                    long nz = (long) cur.getZ() + dir.getStepZ();
                    if (!isHorizontalInBounds(nx, nz)) {
                        continue;
                    }
                    long dx = nx - ox;
                    long dz = nz - oz;
                    if (dx * dx + dz * dz > maxRadiusSq) {
                        continue;
                    }
                    BlockPos next = new BlockPos((int) nx, oy, (int) nz);
                    if (!level.getWorldBorder().isWithinBounds(next) || visited.contains(next)) {
                        continue;
                    }
                    if (!level.hasChunkAt(next)) {
                        return new OpResult(null, true);
                    }
                    visited.add(next);
                    if (visited.size() <= maxVisited && isFillable(level, next, level.getBlockState(next))) {
                        queue.addLast(next);
                    }
                }
            }
        } else {
            while (!queue.isEmpty()) {
                BlockPos cur = queue.removeFirst();
                if (session.size() >= maxVisited) {
                    break;
                }
                session.set(cur, pattern.pick(random));
                for (Direction dir : Direction.values()) {
                    long nx = (long) cur.getX() + dir.getStepX();
                    long ny = (long) cur.getY() + dir.getStepY();
                    long nz = (long) cur.getZ() + dir.getStepZ();
                    if (ny < minY || ny > oy || !isHorizontalInBounds(nx, nz)) {
                        continue;
                    }
                    long dx = nx - ox;
                    long dz = nz - oz;
                    if (dx * dx + dz * dz > maxRadiusSq) {
                        continue;
                    }
                    BlockPos next = new BlockPos((int) nx, (int) ny, (int) nz);
                    if (!level.getWorldBorder().isWithinBounds(next) || visited.contains(next)) {
                        continue;
                    }
                    if (!level.hasChunkAt(next)) {
                        return new OpResult(null, true);
                    }
                    visited.add(next);
                    if (visited.size() <= maxVisited && isFillable(level, next, level.getBlockState(next))) {
                        queue.addLast(next);
                    }
                }
            }
        }

        return new OpResult(session.commit(), false);
    }

    /**
     * Removes connected liquid blocks (and bubble columns) within {@code radius} of {@code origin}.
     * When {@code waterlogged} is true, also clears waterlogged flags (preserving block entities) and aquatic plants.
     */
    public static OpResult drain(ServerLevel level, BlockPos origin, int radius, boolean waterlogged) {
        if (radius < 1) {
            throw new IllegalArgumentException("Radius must be >= 1.");
        }
        if (!level.hasChunkAt(origin)) {
            return new OpResult(null, true);
        }

        long maxRadiusSq = (long) radius * radius;
        long ox = origin.getX();
        long oy = origin.getY();
        long oz = origin.getZ();
        int maxVisited = Math.max(1, CopperlineConfig.worldEditMaxBlocks());

        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> visited = new HashSet<>();

        if (!level.isOutsideBuildHeight(origin)
                && level.getWorldBorder().isWithinBounds(origin)
                && isDrainable(level.getBlockState(origin), waterlogged)) {
            BlockPos start = origin.immutable();
            visited.add(start);
            queue.addLast(start);
        } else {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        if ((long) dx * dx + (long) dy * dy + (long) dz * dz > maxRadiusSq) {
                            continue;
                        }
                        long nx = ox + dx;
                        long ny = oy + dy;
                        long nz = oz + dz;
                        if (!isHorizontalInBounds(nx, nz)) {
                            continue;
                        }
                        BlockPos seed = new BlockPos((int) nx, (int) ny, (int) nz);
                        if (level.isOutsideBuildHeight(seed) || !level.getWorldBorder().isWithinBounds(seed)) {
                            continue;
                        }
                        if (!level.hasChunkAt(seed)) {
                            return new OpResult(null, true);
                        }
                        visited.add(seed);
                        if (isDrainable(level.getBlockState(seed), waterlogged)) {
                            queue.addLast(seed);
                        }
                    }
                }
            }
        }

        if (queue.isEmpty()) {
            return new OpResult(new EditOperation(level.dimension(), List.of()), false);
        }

        EditSession session = EditSession.copy(level);
        while (!queue.isEmpty()) {
            BlockPos cur = queue.removeFirst();
            if (session.size() >= maxVisited) {
                break;
            }
            BlockState state = level.getBlockState(cur);
            if (state.hasProperty(BlockStateProperties.WATERLOGGED)
                    && state.getValue(BlockStateProperties.WATERLOGGED)) {
                BlockEntity be = level.getBlockEntity(cur);
                session.set(cur, state.setValue(BlockStateProperties.WATERLOGGED, false),
                        be == null ? null : EditSession.capture(be));
            } else {
                session.set(cur, Blocks.AIR.defaultBlockState());
            }

            for (Direction dir : Direction.values()) {
                long nx = (long) cur.getX() + dir.getStepX();
                long ny = (long) cur.getY() + dir.getStepY();
                long nz = (long) cur.getZ() + dir.getStepZ();
                if (!isHorizontalInBounds(nx, nz)) {
                    continue;
                }
                long dx = nx - ox;
                long dy = ny - oy;
                long dz = nz - oz;
                if (dx * dx + dy * dy + dz * dz > maxRadiusSq) {
                    continue;
                }
                BlockPos next = new BlockPos((int) nx, (int) ny, (int) nz);
                if (level.isOutsideBuildHeight(next)
                        || !level.getWorldBorder().isWithinBounds(next)
                        || visited.contains(next)) {
                    continue;
                }
                if (!level.hasChunkAt(next)) {
                    return new OpResult(null, true);
                }
                visited.add(next);
                if (visited.size() <= maxVisited && isDrainable(level.getBlockState(next), waterlogged)) {
                    queue.addLast(next);
                }
            }
        }

        return new OpResult(session.commit(), false);
    }

    /**
     * Smooths terrain heights across {@code selection} using {@code iterations} 3x3 box-blur passes.
     * Columns carrying logs or block entities are left unchanged while still contributing their ground height.
     */
    public static EditOperation smooth(
            ServerLevel level,
            SelectionState selection,
            int iterations,
            @Nullable BlockMask mask) {
        if (iterations < 1) {
            throw new IllegalArgumentException("Iterations must be >= 1.");
        }
        if (!WorldEditRegionOps.areSelectionChunksLoaded(level, selection)) {
            throw new IllegalStateException("Selection spans unloaded chunks.");
        }

        BlockPos min = selection.getMin();
        BlockPos max = selection.getMax();
        int minY = Math.max(min.getY(), level.getMinBuildHeight());
        int maxY = Math.min(max.getY(), level.getMaxBuildHeight() - 1);
        if (minY > maxY) {
            return new EditOperation(level.dimension(), List.of());
        }

        long widthLong = (long) max.getX() - min.getX() + 1L;
        long depthLong = (long) max.getZ() - min.getZ() + 1L;
        int maxBlocks = Math.max(1, CopperlineConfig.worldEditMaxBlocks());
        if (widthLong <= 0 || depthLong <= 0 || widthLong > maxBlocks || depthLong > maxBlocks
                || widthLong * depthLong > maxBlocks) {
            throw new IllegalStateException("Selection footprint exceeds worldEdit.maxBlocks.");
        }

        int width = (int) widthLong;
        int depth = (int) depthLong;
        int[][] height = new int[width][depth];
        boolean[][] locked = new boolean[width][depth];
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        for (int i = 0; i < width; i++) {
            int x = min.getX() + i;
            for (int j = 0; j < depth; j++) {
                int z = min.getZ() + j;
                height[i][j] = NONE;
                for (int y = maxY; y >= minY; y--) {
                    pos.set(x, y, z);
                    if (!selection.contains(pos)) {
                        continue;
                    }
                    BlockState state = level.getBlockState(pos);
                    if (level.getBlockEntity(pos) != null || state.is(BlockTags.LOGS)) {
                        locked[i][j] = true;
                        continue;
                    }
                    if (isSmoothGround(level, pos, state)) {
                        height[i][j] = y;
                        break;
                    }
                }
            }
        }

        int[][] smoothed = height;
        for (int pass = 0; pass < iterations; pass++) {
            int[][] next = new int[width][depth];
            for (int i = 0; i < width; i++) {
                for (int j = 0; j < depth; j++) {
                    if (smoothed[i][j] == NONE) {
                        next[i][j] = NONE;
                        continue;
                    }
                    long sum = 0;
                    int count = 0;
                    for (int a = -1; a <= 1; a++) {
                        int nx = i + a;
                        if (nx < 0 || nx >= width) {
                            continue;
                        }
                        for (int b = -1; b <= 1; b++) {
                            int nz = j + b;
                            if (nz < 0 || nz >= depth || smoothed[nx][nz] == NONE) {
                                continue;
                            }
                            sum += smoothed[nx][nz];
                            count++;
                        }
                    }
                    next[i][j] = (int) Math.round((double) sum / count);
                }
            }
            smoothed = next;
        }

        EditSession session = EditSession.copy(level);
        for (int i = 0; i < width; i++) {
            int x = min.getX() + i;
            for (int j = 0; j < depth; j++) {
                int from = height[i][j];
                int to = smoothed[i][j];
                if (from == NONE || locked[i][j] || from == to) {
                    continue;
                }
                int z = min.getZ() + j;
                BlockPos surfacePos = new BlockPos(x, from, z);
                BlockState surfaceState = level.getBlockState(surfacePos);
                if (mask != null && !mask.test(surfaceState)) {
                    continue;
                }
                if (from + 1 < level.getMaxBuildHeight()
                        && isProtectedSmoothBlock(level, new BlockPos(x, from + 1, z))) {
                    continue;
                }
                BlockState fill = surfaceState;
                if (from - 1 >= level.getMinBuildHeight()) {
                    BlockPos belowPos = new BlockPos(x, from - 1, z);
                    BlockState belowState = level.getBlockState(belowPos);
                    if (isSmoothGround(level, belowPos, belowState)) {
                        fill = belowState;
                    }
                }

                if (to < from) {
                    boolean blocked = false;
                    for (int y = to; y <= from; y++) {
                        pos.set(x, y, z);
                        if (!selection.contains(pos) || isProtectedSmoothBlock(level, pos)) {
                            blocked = true;
                            break;
                        }
                    }
                    if (blocked) {
                        continue;
                    }
                    for (int y = to + 1; y <= from; y++) {
                        session.set(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
                    }
                    if (from + 1 <= maxY) {
                        BlockPos abovePos = new BlockPos(x, from + 1, z);
                        if (selection.contains(abovePos)
                                && !isProtectedSmoothBlock(level, abovePos)
                                && level.getBlockState(abovePos).canBeReplaced()) {
                            session.set(abovePos, Blocks.AIR.defaultBlockState());
                        }
                    }
                    session.set(new BlockPos(x, to, z), surfaceState);
                } else {
                    boolean blocked = false;
                    for (int y = from + 1; y <= to; y++) {
                        pos.set(x, y, z);
                        if (!selection.contains(pos) || isProtectedSmoothBlock(level, pos)) {
                            blocked = true;
                            break;
                        }
                    }
                    if (blocked) {
                        continue;
                    }
                    session.set(surfacePos, fill);
                    for (int y = from + 1; y <= to; y++) {
                        session.set(new BlockPos(x, y, z), y == to ? surfaceState : fill);
                    }
                }
            }
        }

        return session.commit();
    }

    private static boolean isProtectedSmoothBlock(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) != null || level.getBlockState(pos).is(BlockTags.LOGS);
    }

    private static boolean isSmoothGround(ServerLevel level, BlockPos pos, BlockState state) {
        return !state.isAir()
                && state.getFluidState().isEmpty()
                && !state.canBeReplaced()
                && !state.is(BlockTags.LEAVES)
                && !state.is(BlockTags.LOGS)
                && level.getBlockEntity(pos) == null;
    }
}
