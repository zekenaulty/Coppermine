package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/** Furnish only newly generated meeting squares. No load-time search, terrain replacement or retrofits. */
public final class VillageBoards {
    private VillageBoards() {}

    public static void furnish(WorldGenLevel level, StructureStart start, BoundingBox clip) {
        var pieces = start.getPieces();
        if (pieces.isEmpty()) return;
        BoundingBox square;
        if (pieces.getFirst() instanceof SurveyTerrainPiece terrain) {
            if (terrain.site().type() != ExplorationSites.Type.VILLAGE || terrain.site().environment() != WorldStarts.Kind.STONE
                || pieces.size() < 2) return;
            // ExplorationSettlements always places the square before its streets.
            square = pieces.get(1).getBoundingBox();
        } else {
            if (level.getLevel().dimension() != WildsContent.WILDS ||
                    !level.registryAccess().registryOrThrow(Registries.STRUCTURE).wrapAsHolder(start.getStructure()).is(StructureTags.VILLAGE)) return;
            square = pieces.getFirst().getBoundingBox();
        }
        furnishSquare(level, square, clip);
    }

    static boolean furnishSquare(WorldGenLevel level, BoundingBox square, BoundingBox clip) {
        if (!square.intersects(clip) || square.getXSpan() > 32 || square.getZSpan() > 32 || square.getYSpan() > 24) return false;
        // Read and write only the intersection owned by this generation call. The bell may hang above the path.
        var low = new BlockPos(Math.max(square.minX(), clip.minX()), Math.max(square.minY(), clip.minY()), Math.max(square.minZ(), clip.minZ()));
        var high = new BlockPos(Math.min(square.maxX(), clip.maxX()), Math.min(square.maxY(), clip.maxY()), Math.min(square.maxZ(), clip.maxZ()));
        BlockPos bell = null;
        for (var pos : BlockPos.betweenClosed(low, high)) {
            var block = level.getBlockState(pos);
            if (block.is(VillageBoardContent.BOARD.get())) return false;
            if (bell == null && block.is(Blocks.BELL)) bell = pos.immutable();
        }
        if (bell == null) return false;
        for (int ring = 2; ring <= 5; ring++) {
            for (int dx = -ring; dx <= ring; dx++) for (int dz = -ring; dz <= ring; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                var facing = Direction.getNearest(-dx, 0, -dz);
                for (int down = 0; down <= 5; down++) {
                    var at = bell.offset(dx, -down, dz);
                    var front = at.relative(facing);
                    if (!square.isInside(at) || !square.isInside(front)
                        || !clip.isInside(at.below()) || !clip.isInside(at.above())
                        || !clip.isInside(front.below()) || !clip.isInside(front.above())) continue;
                    if (!space(level, at) || !space(level, front)) continue;
                    return level.setBlock(at, VillageBoardContent.BOARD.get().defaultBlockState()
                        .setValue(BlockStateProperties.HORIZONTAL_FACING, facing), Block.UPDATE_CLIENTS);
                }
            }
        }
        return false;
    }

    private static boolean space(WorldGenLevel level, BlockPos pos) {
        var floor = pos.below();
        var state = level.getBlockState(floor);
        return level.isEmptyBlock(pos) && level.isEmptyBlock(pos.above()) && !state.hasBlockEntity()
            && state.getFluidState().isEmpty() && (state.is(Blocks.DIRT_PATH) || state.isFaceSturdy(level, floor, Direction.UP));
    }
}
