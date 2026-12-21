package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class SurveyPlacementGameTests {
    private static final java.util.List<WorldStarts.Kind> SURVEY_STARTS = java.util.List.of(
            WorldStarts.Kind.SKY, WorldStarts.Kind.STONE, WorldStarts.Kind.OCEAN);
    @GameTest(template="test_room",timeoutTicks=25)
    public static void everyFutureHomeHasGenerationClearance(GameTestHelper h){
        var level=h.getLevel();var registry=level.registryAccess();
        var survey=(SurveyStructure)registry.registryOrThrow(Registries.STRUCTURE).getOrThrow(ExplorationSites.STRUCTURE);
        for(var kind:SURVEY_STARTS)for(int index: new int[]{0,1,30,31,32,1024,8193}){
            var home=HubContent.plot(index);
            for(int dz=-7;dz<=7;dz++)for(int dx=-7;dx<=7;dx++){
                var candidate=new ChunkPos(home.offset(dx*16,0,dz*16));
                h.assertTrue(survey.describe(kind,672941,candidate)==null,"a candidate could cover future home "+index+" at "+candidate);
            }
        }
        var presets=registry.registryOrThrow(Registries.WORLD_PRESET);
        for(String id:new String[]{"sky_island","ocean_world","stone_block","hub"}){
            var dims=presets.getOrThrow(ResourceKey.create(Registries.WORLD_PRESET,Copperline.id(id))).createWorldDimensions().dimensions();
            for(var e:dims.entrySet()){
                var dimension=ResourceKey.create(Registries.DIMENSION,e.getKey().location());
                var kind=ExplorationSites.environment(e.getValue().generator());
                var home=HubContent.Home.of(dimension);
                boolean expected=e.getKey()==LevelStem.OVERWORLD?!id.equals("hub"):home!=null&&home!=HubContent.Home.WILDS;
                h.assertTrue(ExplorationSites.permittedDimension(dimension,kind)==expected,"survey eligibility "+id+" "+dimension.location());
            }
        }
        h.assertTrue(!ExplorationSites.permittedDimension(Level.NETHER,WorldStarts.Kind.SKY),"nether survey eligibility");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=25)
    public static void terrainEnvelopeSurvivesStructureSerialization(GameTestHelper h){
        var registry=h.getLevel().registryAccess();
        var survey=(SurveyStructure)registry.registryOrThrow(Registries.STRUCTURE).getOrThrow(ExplorationSites.STRUCTURE);
        for(var kind:SURVEY_STARTS){
            var site=survey.describe(kind,672941,new ChunkPos(27,33));var o=site.center();
            var built=new BoundingBox(o.getX()-38,o.getY()-1,o.getZ()-8,o.getX()+18,o.getY()+14,o.getZ()+33);
            var original=new SurveyTerrainPiece(site,built);
            var copy=new SurveyTerrainPiece(original.createTag(StructurePieceSerializationContext.fromLevel(h.getLevel())));
            h.assertTrue(original.getBoundingBox().equals(copy.getBoundingBox())&&site.equals(copy.site()),"lost protected footprint or seeded identity");
            h.assertTrue(copy.containsVisitor(o.above())&&!copy.containsVisitor(o.above(80)),"underwater/void/overflight must be distinct from an actual visit");
        }
        h.succeed();
    }
}
