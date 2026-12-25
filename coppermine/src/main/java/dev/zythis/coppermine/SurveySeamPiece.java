package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/** The last piece of every survey site: joins fences and panes to other buildings and to the rock around them (#573). */
final class SurveySeamPiece extends StructurePiece {
    SurveySeamPiece(BoundingBox buildings) { super(SurveyStructure.SEAMS.get(), 0, buildings); }
    SurveySeamPiece(CompoundTag tag) { super(SurveyStructure.SEAMS.get(), tag); }

    @Override protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {}

    @Override public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator,
                                      RandomSource random, BoundingBox clip, ChunkPos chunk, BlockPos pivot) {
        BlockConnections.joinPieces(level, boundingBox, clip);
    }
}
