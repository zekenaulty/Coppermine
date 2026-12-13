package dev.mycraft.copperline.worldedit.server.brush;

import dev.mycraft.copperline.worldedit.server.undo.BlockChange;
import dev.mycraft.copperline.worldedit.server.undo.EditOperation;
import dev.mycraft.copperline.worldedit.server.undo.EditSession;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.AbstractHugeMushroomFeature;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.HugeFungusFeature;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.stream.Stream;

/**
 * Grows the game's own trees, or any configured feature, through its generator. Generators write straight to the world,
 * so each growth snapshots the space a tree can reach and records the difference as one undo step.
 */
public final class WorldEditTrees {
    /** Room around a base that the largest vanilla trees (mega jungle and spruce, mangrove roots) can reach. */
    static final int SPREAD = 12, BELOW = 8, ABOVE = 40;

    private WorldEditTrees() {
    }

    public static long reach(int radius) {
        long side = 2L * (radius + SPREAD) + 1;
        return side * side * (BELOW + ABOVE + 1L + 2L * radius);
    }

    /** The snapshot a forest across a box takes. */
    public static long reach(BlockPos min, BlockPos max) {
        return (long) (max.getX() - min.getX() + 1 + 2 * SPREAD) * (max.getZ() - min.getZ() + 1 + 2 * SPREAD)
            * (max.getY() - min.getY() + 1 + BELOW + ABOVE);
    }

    /** Configured features that are trees, huge mushrooms or nether fungi: the ones worth suggesting. */
    public static Stream<ResourceLocation> trees(ServerLevel level) {
        return level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).entrySet().stream()
            .filter(e -> e.getValue().feature() instanceof TreeFeature || e.getValue().feature() instanceof HugeFungusFeature
                || e.getValue().feature() instanceof AbstractHugeMushroomFeature)
            .map(e -> e.getKey().location());
    }

    public static EditOperation grow(ServerLevel level, Holder<ConfiguredFeature<?, ?>> feature, List<BlockPos> bases, RandomSource random) {
        if (bases.isEmpty()) return new EditOperation(level.dimension(), List.of());
        var box = BoundingBox.encapsulatingPositions(bases).orElseThrow().inflatedBy(SPREAD);
        box = new BoundingBox(box.minX(), Math.max(level.getMinBuildHeight(), box.minY() - BELOW + SPREAD), box.minZ(),
            box.maxX(), Math.min(level.getMaxBuildHeight() - 1, box.maxY() + ABOVE - SPREAD), box.maxZ());
        int sx = box.getXSpan(), sy = box.getYSpan(), sz = box.getZSpan();
        var before = new BlockState[sx * sy * sz];
        var beforeData = new HashMap<BlockPos, CompoundTag>();
        var pos = new BlockPos.MutableBlockPos();
        for (int y = 0; y < sy; y++)
            for (int z = 0; z < sz; z++)
                for (int x = 0; x < sx; x++) {
                    var state = level.getBlockState(pos.set(box.minX() + x, box.minY() + y, box.minZ() + z));
                    before[(y * sz + z) * sx + x] = state;
                    if (state.hasBlockEntity()) {
                        var entity = level.getBlockEntity(pos);
                        if (entity != null) beforeData.put(pos.immutable(), EditSession.capture(entity));
                    }
                }
        var generator = level.getChunkSource().getGenerator();
        for (var base : bases) feature.value().place(level, generator, random, base);
        List<BlockChange> changes = new ArrayList<>();
        for (int y = 0; y < sy; y++)
            for (int z = 0; z < sz; z++)
                for (int x = 0; x < sx; x++) {
                    var old = before[(y * sz + z) * sx + x];
                    var after = level.getBlockState(pos.set(box.minX() + x, box.minY() + y, box.minZ() + z));
                    if (after == old) continue;
                    var at = pos.immutable();
                    var entity = after.hasBlockEntity() ? level.getBlockEntity(at) : null;
                    changes.add(new BlockChange(at, old, after, beforeData.get(at), entity == null ? null : EditSession.capture(entity)));
                }
        return new EditOperation(level.dimension(), changes);
    }
}
