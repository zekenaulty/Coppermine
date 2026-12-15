package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/** Last generation pass in every survey village. Vanilla rigid templates that start at floor level carve their
 * bottom air padding into the deck; this restores the grass and dirt beneath and around them, never the buildings. */
final class SurveyFoundationPiece extends StructurePiece {
    private final int floor;
    SurveyFoundationPiece(BoundingBox footprint,int floor){
        super(SurveyStructure.FOUNDATIONS.get(),0,new BoundingBox(footprint.minX(),floor-3,footprint.minZ(),footprint.maxX(),floor,footprint.maxZ()));
        this.floor=floor;
    }
    SurveyFoundationPiece(CompoundTag tag){super(SurveyStructure.FOUNDATIONS.get(),tag);floor=tag.getInt("Floor");}
    @Override protected void addAdditionalSaveData(StructurePieceSerializationContext ctx,CompoundTag tag){tag.putInt("Floor",floor);}
    @Override public void postProcess(WorldGenLevel level,StructureManager structures,ChunkGenerator generator,RandomSource random,BoundingBox clip,ChunkPos chunk,BlockPos pivot){
        support(level,boundingBox,floor,clip);
    }
    static int support(LevelAccessor level,BoundingBox footprint,int floor,BoundingBox clip){
        int placed=0;var at=new BlockPos.MutableBlockPos();
        for(int x=Math.max(footprint.minX(),clip.minX());x<=Math.min(footprint.maxX(),clip.maxX());x++)
            for(int z=Math.max(footprint.minZ(),clip.minZ());z<=Math.min(footprint.maxZ(),clip.maxZ());z++){
                boolean covered=!level.getBlockState(at.set(x,floor+1,z)).isAir();
                for(int y=floor;y>=floor-3;y--){
                    at.set(x,y,z);if(!clip.isInside(at)||!level.getBlockState(at).isAir())continue;
                    level.setBlock(at,(y==floor&&!covered?Blocks.GRASS_BLOCK:Blocks.DIRT).defaultBlockState(),Block.UPDATE_CLIENTS);placed++;
                }
            }
        return placed;
    }
}
