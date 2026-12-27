package dev.zythis.coppermine;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** Bound each search by the largest possible neighbor. A stalled machine keeps its reservation. */
final class IndustrialClearance {
    private IndustrialClearance() {}

    static BoundingBox foundry(BlockPos center, Direction front) {
        return BoundingBox.fromCorners(FoundryStructure.support(center, front, true).below().relative(front),
                FoundryStructure.support(center, front, false).above().relative(front.getOpposite()));
    }

    static BoundingBox hall(BlockPos center, Direction front) {
        return BoundingBox.fromCorners(FoundryStructure.support(center, front, true),
                FoundryStructure.support(center, front, false).above().relative(front.getOpposite()));
    }

    /** Both machines reach two cells sideways and one vertically. Never load chunks or recurse. */
    @Nullable static FoundryStructure.Fault overlap(ServerLevel level, BlockPos center, BoundingBox box) {
        int x0 = box.minX() - 2, x1 = box.maxX() + 2, z0 = box.minZ() - 2, z1 = box.maxZ() + 2;
        for (int cx = x0 >> 4; cx <= x1 >> 4; cx++) {
            for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) {
                var chunk = level.getChunkSource().getChunkNow(cx, cz);
                int x = Math.max(x0, cx << 4), z = Math.max(z0, cz << 4);
                if (chunk == null) return new FoundryStructure.Fault(new BlockPos(x, center.getY(), z),
                        "Cannot check neighboring machines");
                for (var pos : BlockPos.betweenClosed(x, box.minY() - 1, z,
                        Math.min(x1, (cx << 4) + 15), box.maxY() + 1, Math.min(z1, (cz << 4) + 15))) {
                    if (pos.equals(center)) continue;
                    var state = chunk.getBlockState(pos);
                    if (state.is(FoundryContent.FOUNDRY.get())
                            && foundry(pos, state.getValue(FoundryBlock.FACING)).intersects(box)
                            && level.getBlockEntity(pos.immutable()) instanceof FoundryEntity other && other.formed())
                        return new FoundryStructure.Fault(pos, "Overlaps a formed Foundry");
                    if (state.is(AdvancedWorksContent.REFINERY.get())
                            && level.getBlockEntity(pos.immutable()) instanceof AdvancedRefineryEntity plant
                            && plant.hall.formed() && hall(pos, plant.hall.front()).intersects(box))
                        return new FoundryStructure.Fault(pos, "Overlaps a formed Refinery Hall");
                }
            }
        }
        return null;
    }
}
