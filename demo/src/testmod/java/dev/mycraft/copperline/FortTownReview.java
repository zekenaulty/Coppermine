package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** Same island generator as nearby villages, exercised only in disposable review worlds. */
final class FortTownReview {
    static SurveyTerrainPiece terrain(BlockPos at, int index) {
        int age = index % 4 + 1;
        var center = at.offset(97,0,97);
        var kind = index/4==1 ? WorldStarts.Kind.OCEAN : WorldStarts.Kind.SKY;
        var profile = new SurveyTerrainProfile(SurveyTerrainProfile.Form.values()[index/4],14,2);
        var site = new ExplorationSites.Site(ExplorationSites.Type.VILLAGE,center,0,1939L+index/4,kind,profile);
        var footprint = switch(age) {
            case 1 -> new BoundingBox(at.getX()+13,66,at.getZ()+74,at.getX()+181,110,at.getZ()+118);
            case 2 -> new BoundingBox(at.getX()+13,66,at.getZ()+14,at.getX()+181,110,at.getZ()+134);
            default -> new BoundingBox(at.getX(),66,at.getZ(),at.getX()+194,110,at.getZ()+194);
        };
        return new SurveyTerrainPiece(site,footprint);
    }

    static void land(ServerLevel level,BlockPos at,int index) {
        var terrain = terrain(at,index);
        var box = terrain.getBoundingBox();
        for (int x=box.minX()>>4;x<=box.maxX()>>4;x++) for (int z=box.minZ()>>4;z<=box.maxZ()>>4;z++) {
            var chunk = new ChunkPos(x,z);
            var clip = new BoundingBox(x*16,box.minY(),z*16,x*16+15,box.maxY(),z*16+15);
            terrain.postProcess(level,level.structureManager(),level.getChunkSource().getGenerator(),
                    RandomSource.create(index),clip,chunk,at);
        }
    }
}
