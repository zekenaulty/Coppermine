package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** Same island generator as nearby villages, exercised only in disposable review worlds. */
final class FortTownReview {
    static int survey(net.minecraft.server.level.ServerPlayer player,int index) {
        boolean ocean=(index&1)==1;
        var dimension=net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
            Copperline.id(ocean?"home_ocean":"home_sky"));
        var level=player.server.getLevel(dimension);
        boolean town=index<2 || index==6 || index==7;
        var target=new BlockPos(3500+index*1536,70,5600);
        var pos=ExplorationSites.nearest(level,target,town?ExplorationSites.Type.VILLAGE:ExplorationSites.Type.LANDFORM)
            .orElseThrow();
        if(index>=12) {
            var survey=(SurveyStructure)level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE)
                .getOrThrow(ExplorationSites.STRUCTURE);
            var want=java.util.List.of("corsair","blackwake","balloon","beacon","underworks","underworks","signal","reef").get(index-12);
            var set=level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE_SET)
                .getOrThrow(ExplorationSites.SET);
            var placement=(net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement)set.placement();
            var state=level.getChunkSource().getGeneratorState();
            for(int i=0;i<1024;i++){
                var cp=placement.getPotentialStructureChunk(state.getLevelSeed(),200+(i%32)*placement.spacing(),400+(i/32)*placement.spacing());
                var site=survey.describe(ocean?WorldStarts.Kind.OCEAN:WorldStarts.Kind.SKY,level.getSeed(),cp);
                if(site!=null && SurveyStructure.discovery(site).contains(want) && placement.isStructureChunk(state,cp.x,cp.z)
                        && ExplorationSites.spaced(site.environment(),level.getSeed(),cp,placement)){
                    pos=site.center();
                    break;
                }
            }
        }
        var chunk=level.getChunkAt(pos);
        var structure=level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE)
            .getOrThrow(ExplorationSites.STRUCTURE);
        var start=chunk.getStartForStructure(structure);
        if (start==null || !start.isValid()) throw new IllegalStateException("Missing native survey start");
        var terrain=(SurveyTerrainPiece)start.getPieces().getFirst();
        long lots=start.getPieces().stream().filter(p -> p instanceof net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece part
            && part.getElement().toString().contains("coppermine:astra/")).count();
        if(town && lots==0) throw new IllegalStateException("Missing Astra estate");
        player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
        level.setDayTime(3000);
        if(index>=12) player.teleportTo(level,pos.getX()-14,pos.getY()+29,pos.getZ()+34,-158,36);
        else player.teleportTo(level,pos.getX()-36,pos.getY()+(town?133:74),pos.getZ()+(town?110:75),-159,town?49:38);
        Copperline.say(player,"Survey review "+index+" "+AstraIsland.choose(terrain.site()).name()+" "+SurveyStructure.discovery(terrain.site())+" estates "+lots+" at "+pos);
        return 1;
    }

    // Dedicated creative review fixture only. Use native survey assembly and chunk clips.
    static int island(net.minecraft.server.level.ServerPlayer player,int index) {
        var level=player.serverLevel();
        boolean town=index>=6;
        boolean ocean=town?index==7:index>=3;
        var at=new BlockPos(5208+index*512,96,1032);
        var site=new ExplorationSites.Site(town?ExplorationSites.Type.VILLAGE:ExplorationSites.Type.LANDFORM,
            at,2,20261215L+index,ocean?WorldStarts.Kind.OCEAN:WorldStarts.Kind.SKY,
            new SurveyTerrainProfile(SurveyTerrainProfile.Form.values()[index%3],19,6));
        var pieces=new net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder();
        SurveyStructure.compose(level.getStructureManager(),level.registryAccess(),pieces,site);
        var structure=level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE)
            .getOrThrow(ExplorationSites.STRUCTURE);
        var start=new net.minecraft.world.level.levelgen.structure.StructureStart(structure,new ChunkPos(at),0,pieces.build());
        var bounds=start.getBoundingBox();
        var marker=at.below(42);
        if(level.isEmptyBlock(marker)) {
            for(int x=bounds.minX()>>4;x<=bounds.maxX()>>4;x++) for(int z=bounds.minZ()>>4;z<=bounds.maxZ()>>4;z++){
                var chunk=new ChunkPos(x,z);
                level.getChunk(x,z);
                var clip=new BoundingBox(x*16,bounds.minY(),z*16,x*16+15,bounds.maxY(),z*16+15);
                start.placeInChunk(level,level.structureManager(),level.getChunkSource().getGenerator(),
                    RandomSource.create(site.seed()^chunk.toLong()),clip,chunk);
            }
            level.setBlock(marker,net.minecraft.world.level.block.Blocks.BEDROCK.defaultBlockState(),2);
        }
        player.getAbilities().flying=true;
        player.onUpdateAbilities();
        level.setDayTime(3000);
        player.teleportTo(level,at.getX()-45,at.getY()+(town?140:71),at.getZ()+(town?138:89),-162,town?45:34);
        Copperline.say(player,"Island review "+index+" "+AstraIsland.choose(site).name());
        return 1;
    }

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
