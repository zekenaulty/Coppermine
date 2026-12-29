package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BuiltinStructureSets;
import net.minecraft.world.level.levelgen.structure.StructureCheckResult;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class VillageSpacingGameTests {
    private static final long SEED = 672941L;

    @GameTest(template="test_room", batch="village_spacing")
    public static void configuredGapStartsAtTheEdgeAndCoversDiagonals(GameTestHelper h) {
        h.assertTrue(CopperlineConfig.VILLAGE_GAP_CHUNKS.getDefault() == 40, "unexpected default village gap");
        h.assertTrue(VillageSpacing.tooClose(54, 0, 15, 40) && !VillageSpacing.tooClose(55, 0, 15, 40)
            && VillageSpacing.tooClose(0, -56, 17, 40) && !VillageSpacing.tooClose(0, -57, 17, 40),
            "spacing counted the footprints as clear chunks");
        h.assertTrue(VillageSpacing.tooClose(-39, 46, 15, 40) && !VillageSpacing.tooClose(-39, 47, 15, 40),
            "diagonal spacing did not measure between nearest corners");
        h.assertTrue(!VillageSpacing.tooClose(19, 0, 15, 4) && VillageSpacing.tooClose(19, 0, 15, 5),
            "the former four-chunk gap is not configurable");
        for (int home : new int[]{-256, 0, 256}) {
            h.assertTrue(VillageSpacing.nearStarter(new ChunkPos(home - 68, home), 17, 40)
                && !VillageSpacing.nearStarter(new ChunkPos(home + 69, home), 17, 40),
                "did not reserve room for a village twelve chunks from the starter");
        }
        h.succeed();
    }

    @GameTest(template="test_room", batch="village_spacing", timeoutTicks=100)
    public static void surveyVillagesLeaveRoomWithoutMovingOtherSites(GameTestHelper h) {
        var access = h.getLevel().registryAccess();
        var survey = (SurveyStructure)access.registryOrThrow(Registries.STRUCTURE).getOrThrow(ExplorationSites.STRUCTURE);
        var grid = (RandomSpreadStructurePlacement)access.registryOrThrow(Registries.STRUCTURE_SET)
            .getOrThrow(ExplorationSites.SET).placement();
        for (var kind : List.of(WorldStarts.Kind.SKY, WorldStarts.Kind.OCEAN, WorldStarts.Kind.STONE)) {
            int span = kind == WorldStarts.Kind.STONE ? 17 : 15;
            var kept = new ArrayList<ChunkPos>();
            int suppressed = 0;
            for (int z=-16; z<=16; z++) for (int x=-16; x<=16; x++) {
                var pos = grid.getPotentialStructureChunk(SEED, x*grid.spacing(), z*grid.spacing());
                var site = survey.describe(kind, SEED, pos);
                if (site == null) continue;
                boolean original = ExplorationSites.spaced(kind, SEED, pos, grid);
                boolean allowed = VillageSpacing.allowsSurvey(survey, site, SEED, pos, grid, 40);
                h.assertTrue(original == VillageSpacing.allowsSurvey(survey, site, SEED, pos, grid, 0),
                    "zero gap did not recover original placement");
                if (site.type() != ExplorationSites.Type.VILLAGE) {
                    h.assertTrue(allowed == original, "non-village changed");
                } else if (allowed) {
                    h.assertTrue(original && !VillageSpacing.nearStarter(pos, span, 40), "invalid village start");
                    for (var other : kept) assertGap(h, pos, other, span, 40);
                    kept.add(pos);
                } else if (original) suppressed++;
            }
            h.assertTrue(kept.size() >= 5 && suppressed > 0, "lost all villages or skipped no villages in " + kind);
        }
        h.succeed();
    }

    @GameTest(template="test_room", batch="village_spacing")
    public static void wildsAndOverworldUseTheNativeVillageRestriction(GameTestHelper h) {
        var sets = h.getLevel().registryAccess().registryOrThrow(Registries.STRUCTURE_SET);
        var grid = (RandomSpreadStructurePlacement)sets.getOrThrow(BuiltinStructureSets.VILLAGES).placement();
        var other = sets.getOrThrow(BuiltinStructureSets.DESERT_PYRAMIDS).placement();
        var kept = new ArrayList<ChunkPos>();
        int gap = CopperlineConfig.villageGapChunks();
        for (int z=-10; z<=10; z++) for (int x=-10; x<=10; x++) {
            var pos = grid.getPotentialStructureChunk(SEED, x*grid.spacing(), z*grid.spacing());
            boolean allowed = grid.applyAdditionalChunkRestrictions(pos.x, pos.z, SEED);
            h.assertTrue(allowed == VillageSpacing.selected(grid, SEED, pos, 15, gap, p -> true),
                "native village hook disagrees with planner at " + pos);
            h.assertTrue(other.applyAdditionalChunkRestrictions(pos.x, pos.z, SEED), "changed desert pyramids");
            if (!allowed) continue;
            for (var previous : kept) assertGap(h, pos, previous, 15, gap);
            kept.add(pos);
        }
        h.assertTrue(!kept.isEmpty() && (gap != 40 || kept.size() < 441), "native grid was empty or unfiltered");
        h.succeed();
    }

    @GameTest(template="test_room", batch="village_spacing")
    public static void originalOceanPairAndSavedCompassBearings(GameTestHelper h) {
        var access = h.getLevel().registryAccess();
        var survey = (SurveyStructure)access.registryOrThrow(Registries.STRUCTURE).getOrThrow(ExplorationSites.STRUCTURE);
        var grid = (RandomSpreadStructurePlacement)access.registryOrThrow(Registries.STRUCTURE_SET)
            .getOrThrow(ExplorationSites.SET).placement();
        int kept = 0;
        for (int x : new int[]{607, 626}) {
            var pos = new ChunkPos(x, -1011);
            var site = survey.describe(WorldStarts.Kind.OCEAN, SEED, pos);
            h.assertTrue(site != null && site.type() == ExplorationSites.Type.VILLAGE && site.size() == 2
                && VillageSpacing.allowsSurvey(survey, site, SEED, pos, grid, 0), "lost the original large island fixture");
            boolean allowed = VillageSpacing.allowsSurvey(survey, site, SEED, pos, grid, 40);
            if (allowed) kept++;
            h.assertTrue(ExplorationSites.bearingAvailable(StructureCheckResult.START_PRESENT, allowed)
                && !ExplorationSites.bearingAvailable(StructureCheckResult.START_NOT_PRESENT, allowed)
                && ExplorationSites.bearingAvailable(StructureCheckResult.CHUNK_LOAD_NEEDED, allowed) == allowed,
                "compass lost an existing start or predicted a suppressed village");
        }
        h.assertTrue(kept <= 1, "both villages with only four chunks of water survived");
        h.succeed();
    }

    private static void assertGap(GameTestHelper h, ChunkPos a, ChunkPos b, int span, int gap) {
        int dx = Math.max(0, Math.abs(a.x-b.x)-span);
        int dz = Math.max(0, Math.abs(a.z-b.z)-span);
        h.assertTrue(dx*dx + dz*dz >= gap*gap, "two selected village edges are too close");
    }
}
