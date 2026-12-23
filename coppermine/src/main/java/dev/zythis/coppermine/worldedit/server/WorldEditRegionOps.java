package dev.zythis.coppermine.worldedit.server;

import dev.zythis.coppermine.worldedit.common.selection.SelectionState;
import dev.zythis.coppermine.worldedit.server.pattern.BlockMask;
import dev.zythis.coppermine.worldedit.server.pattern.BlockPattern;
import dev.zythis.coppermine.worldedit.server.undo.EditSession;
import dev.zythis.coppermine.worldedit.server.undo.EditOperation;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class WorldEditRegionOps {
    private WorldEditRegionOps() {
    }

    public static EditOperation setBlocks(
            ServerLevel level,
            SelectionState selection,
            BlockPattern pattern,
            RandomSource random) {
        return replaceBlocks(level, selection, BlockMask.ANY, pattern, random);
    }

    public static EditOperation replaceBlocks(
            ServerLevel level,
            SelectionState selection,
            BlockMask mask,
            BlockPattern pattern,
            RandomSource random) {
        BlockPos min = selection.getMin();
        BlockPos max = selection.getMax();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        EditSession changes = EditSession.fill(level);

        for (int y = min.getY(); y <= max.getY(); y++) {
            for (int z = min.getZ(); z <= max.getZ(); z++) {
                for (int x = min.getX(); x <= max.getX(); x++) {
                    pos.set(x, y, z);
                    if (!selection.contains(pos)) {
                        continue;
                    }
                    BlockState current = level.getBlockState(pos);
                    if (mask != null && !mask.test(current)) {
                        continue;
                    }
                    changes.set(pos, pattern.pick(random));
                }
            }
        }

        return changes.commit();
    }

    public static EditOperation walls(
            ServerLevel level,
            SelectionState selection,
            BlockPattern pattern,
            RandomSource random) {
        BlockPos min = selection.getMin();
        BlockPos max = selection.getMax();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos neighbor = new BlockPos.MutableBlockPos();
        EditSession changes = EditSession.fill(level);

        for (int y = min.getY(); y <= max.getY(); y++) {
            for (int z = min.getZ(); z <= max.getZ(); z++) {
                for (int x = min.getX(); x <= max.getX(); x++) {
                    if (!contains(selection, pos, x, y, z)) {
                        continue;
                    }
                    if (!isHorizontalBoundary(selection, neighbor, x, y, z)) {
                        continue;
                    }
                    pos.set(x, y, z);
                    applyPattern(level, pos, pattern, random, changes);
                }
            }
        }

        return changes.commit();
    }

    public static EditOperation faces(
            ServerLevel level,
            SelectionState selection,
            BlockPattern pattern,
            RandomSource random) {
        BlockPos min = selection.getMin();
        BlockPos max = selection.getMax();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos neighbor = new BlockPos.MutableBlockPos();
        EditSession changes = EditSession.fill(level);

        for (int y = min.getY(); y <= max.getY(); y++) {
            for (int z = min.getZ(); z <= max.getZ(); z++) {
                for (int x = min.getX(); x <= max.getX(); x++) {
                    if (!contains(selection, pos, x, y, z)) {
                        continue;
                    }
                    if (!isBoundary(selection, neighbor, x, y, z)) {
                        continue;
                    }
                    pos.set(x, y, z);
                    applyPattern(level, pos, pattern, random, changes);
                }
            }
        }

        return changes.commit();
    }

    public static EditOperation outline(
            ServerLevel level,
            SelectionState selection,
            BlockPattern pattern,
            RandomSource random) {
        BlockPos min = selection.getMin();
        BlockPos max = selection.getMax();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos neighbor = new BlockPos.MutableBlockPos();
        EditSession changes = EditSession.fill(level);

        for (int y = min.getY(); y <= max.getY(); y++) {
            for (int z = min.getZ(); z <= max.getZ(); z++) {
                for (int x = min.getX(); x <= max.getX(); x++) {
                    if (!contains(selection, pos, x, y, z)) {
                        continue;
                    }
                    int boundaryCount = boundaryCount(selection, neighbor, x, y, z);
                    if (boundaryCount < 2) {
                        continue;
                    }
                    pos.set(x, y, z);
                    applyPattern(level, pos, pattern, random, changes);
                }
            }
        }

        return changes.commit();
    }

    public static EditOperation hollow(
            ServerLevel level,
            SelectionState selection,
            BlockPattern shellPattern,
            BlockPattern airPattern,
            RandomSource random) {
        BlockPos min = selection.getMin();
        BlockPos max = selection.getMax();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos neighbor = new BlockPos.MutableBlockPos();
        EditSession changes = EditSession.fill(level);

        for (int y = min.getY(); y <= max.getY(); y++) {
            for (int z = min.getZ(); z <= max.getZ(); z++) {
                for (int x = min.getX(); x <= max.getX(); x++) {
                    pos.set(x, y, z);
                    if (!selection.contains(pos)) {
                        continue;
                    }
                    if (isBoundary(selection, neighbor, x, y, z)) {
                        applyPattern(level, pos, shellPattern, random, changes);
                    } else {
                        applyPattern(level, pos, airPattern, random, changes);
                    }
                }
            }
        }

        return changes.commit();
    }

    public static EditOperation overlay(
            ServerLevel level,
            SelectionState selection,
            BlockPattern pattern,
            RandomSource random) {
        BlockPos min = selection.getMin();
        BlockPos max = selection.getMax();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
        EditSession changes = EditSession.fill(level);

        for (int z = min.getZ(); z <= max.getZ(); z++) {
            for (int x = min.getX(); x <= max.getX(); x++) {
                if (!contains(selection, probe, x, min.getY(), z)) {
                    continue;
                }
                for (int y = max.getY(); y >= min.getY(); y--) {
                    pos.set(x, y, z);
                    BlockState current = level.getBlockState(pos);
                    if (current.isAir()) {
                        continue;
                    }
                    applyPattern(level, pos, pattern, random, changes);
                    break;
                }
            }
        }

        return changes.commit();
    }

    public static EditOperation stack(
            ServerLevel level,
            SelectionState selection,
            Direction direction,
            int count) {
        if (count <= 0) {
            return new EditOperation(level.dimension(), List.of());
        }

        BlockPos min = selection.getMin();
        BlockPos max = selection.getMax();
        List<SnapshotBlock> snapshot = snapshotSelection(level, selection);

        int width = max.getX() - min.getX() + 1;
        int height = max.getY() - min.getY() + 1;
        int depth = max.getZ() - min.getZ() + 1;

        int step = switch (direction.getAxis()) {
            case X -> width;
            case Y -> height;
            case Z -> depth;
        };

        EditSession changes = EditSession.copy(level);
        for (int i = 1; i <= count; i++) {
            int dx = direction.getStepX() * step * i;
            int dy = direction.getStepY() * step * i;
            int dz = direction.getStepZ() * step * i;
            for (SnapshotBlock block : snapshot) {
                BlockPos target = min.offset(block.offset()).offset(dx, dy, dz);
                changes.set(target, block.state(), block.data());
            }
        }

        return changes.commit();
    }

    public static EditOperation move(
            ServerLevel level,
            SelectionState selection,
            Direction direction,
            int distance,
            boolean leaveAir) {
        if (distance <= 0) {
            return new EditOperation(level.dimension(), List.of());
        }

        BlockPos min = selection.getMin();
        BlockPos max = selection.getMax();
        List<SnapshotBlock> snapshot = snapshotSelection(level, selection);
        EditSession changes = EditSession.copy(level);

        if (!leaveAir) {
            BlockState air = Blocks.AIR.defaultBlockState();
            for (SnapshotBlock block : snapshot) {
                BlockPos source = min.offset(block.offset());
                changes.set(source, air);
            }
        }

        int dx = direction.getStepX() * distance;
        int dy = direction.getStepY() * distance;
        int dz = direction.getStepZ() * distance;
        for (SnapshotBlock block : snapshot) {
            BlockPos target = min.offset(block.offset()).offset(dx, dy, dz);
            changes.set(target, block.state(), block.data());
        }

        return changes.commit();
    }

    /**
     * Returns true when every chunk intersecting {@code selection} at a valid build height is already loaded,
     * avoiding synchronous chunk loads (#397).
     */
    public static boolean areSelectionChunksLoaded(ServerLevel level, SelectionState selection) {
        BlockPos min = selection.getMin();
        BlockPos max = selection.getMax();
        if (max.getY() < level.getMinBuildHeight() || min.getY() >= level.getMaxBuildHeight()) {
            return true;
        }
        return level.hasChunksAt(min.getX(), min.getZ(), max.getX(), max.getZ());
    }

    /** Bounding dimensions and block counts for a selection (#397). */
    public record RegionStats(long width, long height, long depth, long totalBlocks, long nonAirBlocks) {
    }

    /** Per-block count entry returned by {@link #distribution} (#397). */
    public record BlockCount(ResourceLocation blockId, long count) {
    }

    /** Measures bounding dimensions, total interior blocks, and non-air blocks for any selection mode (#397). */
    public static RegionStats measure(ServerLevel level, SelectionState selection) {
        if (!areSelectionChunksLoaded(level, selection)) {
            throw new IllegalStateException("Selection spans unloaded chunks.");
        }
        BlockPos min = selection.getMin();
        BlockPos max = selection.getMax();
        long width = (long) max.getX() - min.getX() + 1L;
        long height = (long) max.getY() - min.getY() + 1L;
        long depth = (long) max.getZ() - min.getZ() + 1L;
        long total = 0;
        long nonAir = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (long y = min.getY(); y <= max.getY(); y++) {
            for (long z = min.getZ(); z <= max.getZ(); z++) {
                for (long x = min.getX(); x <= max.getX(); x++) {
                    pos.set((int) x, (int) y, (int) z);
                    if (!selection.contains(pos)) {
                        continue;
                    }
                    total++;
                    if (!level.getBlockState(pos).isAir()) {
                        nonAir++;
                    }
                }
            }
        }
        return new RegionStats(width, height, depth, total, nonAir);
    }

    /** Counts blocks inside {@code selection} matching {@code mask} (#397). */
    public static long count(ServerLevel level, SelectionState selection, BlockMask mask) {
        if (!areSelectionChunksLoaded(level, selection)) {
            throw new IllegalStateException("Selection spans unloaded chunks.");
        }
        BlockPos min = selection.getMin();
        BlockPos max = selection.getMax();
        long matched = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (long y = min.getY(); y <= max.getY(); y++) {
            for (long z = min.getZ(); z <= max.getZ(); z++) {
                for (long x = min.getX(); x <= max.getX(); x++) {
                    pos.set((int) x, (int) y, (int) z);
                    if (!selection.contains(pos)) {
                        continue;
                    }
                    if (mask == null || mask.test(level.getBlockState(pos))) {
                        matched++;
                    }
                }
            }
        }
        return matched;
    }

    /** Returns block counts inside {@code selection}, sorted by descending count then block id (#397). */
    public static List<BlockCount> distribution(ServerLevel level, SelectionState selection) {
        if (!areSelectionChunksLoaded(level, selection)) {
            throw new IllegalStateException("Selection spans unloaded chunks.");
        }
        BlockPos min = selection.getMin();
        BlockPos max = selection.getMax();
        Map<ResourceLocation, Long> counts = new HashMap<>();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (long y = min.getY(); y <= max.getY(); y++) {
            for (long z = min.getZ(); z <= max.getZ(); z++) {
                for (long x = min.getX(); x <= max.getX(); x++) {
                    pos.set((int) x, (int) y, (int) z);
                    if (!selection.contains(pos)) {
                        continue;
                    }
                    ResourceLocation id = BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock());
                    counts.merge(id, 1L, Long::sum);
                }
            }
        }
        List<BlockCount> result = new ArrayList<>(counts.size());
        for (Map.Entry<ResourceLocation, Long> entry : counts.entrySet()) {
            result.add(new BlockCount(entry.getKey(), entry.getValue()));
        }
        result.sort(Comparator.comparingLong(BlockCount::count).reversed().thenComparing(BlockCount::blockId));
        return result;
    }

    /**
     * Exact center cell(s) of a bounding box (1–8 blocks depending on odd/even axes), overflow-safe on negative and
     * extreme coordinates (#397).
     */
    public static List<BlockPos> centerCells(BlockPos min, BlockPos max) {
        long sumX = (long) min.getX() + max.getX();
        long sumY = (long) min.getY() + max.getY();
        long sumZ = (long) min.getZ() + max.getZ();
        long x0 = Math.floorDiv(sumX, 2L);
        long x1 = Math.floorDiv(sumX + 1L, 2L);
        long y0 = Math.floorDiv(sumY, 2L);
        long y1 = Math.floorDiv(sumY + 1L, 2L);
        long z0 = Math.floorDiv(sumZ, 2L);
        long z1 = Math.floorDiv(sumZ + 1L, 2L);
        List<BlockPos> cells = new ArrayList<>(8);
        for (long y = y0; y <= y1; y++) {
            for (long z = z0; z <= z1; z++) {
                for (long x = x0; x <= x1; x++) {
                    cells.add(new BlockPos((int) x, (int) y, (int) z));
                }
            }
        }
        return cells;
    }

    /** Places {@code pattern} at the exact center cell(s) of {@code selection}'s bounding box (#397). */
    public static EditOperation center(
            ServerLevel level,
            SelectionState selection,
            BlockPattern pattern,
            RandomSource random) {
        if (!areSelectionChunksLoaded(level, selection)) {
            throw new IllegalStateException("Selection spans unloaded chunks.");
        }
        EditSession changes = EditSession.fill(level);
        for (BlockPos cell : centerCells(selection.getMin(), selection.getMax())) {
            changes.set(cell, pattern.pick(random));
        }
        return changes.commit();
    }

    private static void applyPattern(
            ServerLevel level,
            BlockPos.MutableBlockPos pos,
            BlockPattern pattern,
            RandomSource random,
            EditSession changes) {
        changes.set(pos, pattern.pick(random));
    }

    private static List<SnapshotBlock> snapshotSelection(ServerLevel level, SelectionState selection) {
        BlockPos min = selection.getMin();
        BlockPos max = selection.getMax();
        List<SnapshotBlock> snapshot = new ArrayList<>();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = min.getY(); y <= max.getY(); y++) {
            for (int z = min.getZ(); z <= max.getZ(); z++) {
                for (int x = min.getX(); x <= max.getX(); x++) {
                    pos.set(x, y, z);
                    if (!selection.contains(pos)) {
                        continue;
                    }
                    BlockState state = level.getBlockState(pos);
                    BlockPos offset = new BlockPos(x - min.getX(), y - min.getY(), z - min.getZ());
                    var blockEntity = level.getBlockEntity(pos);
                    snapshot.add(new SnapshotBlock(offset, state, blockEntity == null ? null : EditSession.capture(blockEntity)));
                }
            }
        }
        return snapshot;
    }

    private static boolean contains(SelectionState selection, BlockPos.MutableBlockPos pos, int x, int y, int z) {
        pos.set(x, y, z);
        return selection.contains(pos);
    }

    private static boolean isHorizontalBoundary(SelectionState selection, BlockPos.MutableBlockPos pos, int x, int y, int z) {
        return !contains(selection, pos, x + 1, y, z)
                || !contains(selection, pos, x - 1, y, z)
                || !contains(selection, pos, x, y, z + 1)
                || !contains(selection, pos, x, y, z - 1);
    }

    private static boolean isBoundary(SelectionState selection, BlockPos.MutableBlockPos pos, int x, int y, int z) {
        return !contains(selection, pos, x + 1, y, z)
                || !contains(selection, pos, x - 1, y, z)
                || !contains(selection, pos, x, y + 1, z)
                || !contains(selection, pos, x, y - 1, z)
                || !contains(selection, pos, x, y, z + 1)
                || !contains(selection, pos, x, y, z - 1);
    }

    private static int boundaryCount(SelectionState selection, BlockPos.MutableBlockPos pos, int x, int y, int z) {
        int count = 0;
        if (!contains(selection, pos, x + 1, y, z)) {
            count++;
        }
        if (!contains(selection, pos, x - 1, y, z)) {
            count++;
        }
        if (!contains(selection, pos, x, y + 1, z)) {
            count++;
        }
        if (!contains(selection, pos, x, y - 1, z)) {
            count++;
        }
        if (!contains(selection, pos, x, y, z + 1)) {
            count++;
        }
        if (!contains(selection, pos, x, y, z - 1)) {
            count++;
        }
        return count;
    }

    private record SnapshotBlock(BlockPos offset, BlockState state, @javax.annotation.Nullable net.minecraft.nbt.CompoundTag data) {
    }
}
