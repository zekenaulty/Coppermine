package dev.zythis.coppermine;

import java.util.HashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class DungeonCompassGameTests {
    @GameTest(template="test_room", batch="dungeon_compass", timeoutTicks=600)
    public static void oldEmptyCourtsAreSkippedOnlyAfterEveryChunkIsAvailable(GameTestHelper h) {
        var level = h.getLevel();
        var layout = new DungeonLayout(level.getSeed());
        BlockPos available = null;
        // A bounded remote fixture avoids both the test grid and other world-start fixtures, including reruns.
        for (int attempt = 0; attempt < 8; attempt++) {
            var home = DungeonContent.plot(16384 + attempt * 32);
            var center = layout.firstVault(Math.floorDiv(home.getX(), DungeonLayout.ROOM), Math.floorDiv(home.getZ(), DungeonLayout.ROOM));
            if (loadedChunks(level, center) == 0) { available = center; break; }
        }
        h.assertTrue(available != null, "no unloaded remote court fixture among eight bounded candidates");
        var center = available;
        var min = new ChunkPos(Math.floorDiv(center.getX(), DungeonLayout.ROOM) * 4,
            Math.floorDiv(center.getZ(), DungeonLayout.ROOM) * 4);
        Set<ChunkPos> owned = new HashSet<>();
        Map<BlockPos, BlockState> replaced = new HashMap<>();
        h.testInfo.addListener(new GameTestListener() {
            private void release() {
                replaced.forEach((pos,state)->{
                    if(level.getChunkSource().getChunkNow(pos.getX() >> 4,pos.getZ() >> 4)!=null)level.setBlockAndUpdate(pos,state);
                });
                replaced.clear();
                for (var chunk : owned) TestChunkHolds.release(level, chunk.x, chunk.z);
                owned.clear();
            }
            @Override public void testStructureLoaded(GameTestInfo info) {}
            @Override public void testPassed(GameTestInfo info, GameTestRunner runner) { release(); }
            @Override public void testFailed(GameTestInfo info, GameTestRunner runner) { release(); }
            @Override public void testAddedForRerun(GameTestInfo previous, GameTestInfo next, GameTestRunner runner) { release(); }
        });

        h.assertTrue(layout.nearestVault(center).orElseThrow().equals(center), "fixture is not a predicted first court");
        h.assertTrue(!SurveyCompass.knownEmptyDungeonVault(level, center), "missing chunks were treated as an empty court");
        h.assertTrue(SurveyCompass.nearestDungeonVault(level, center).orElseThrow().equals(center), "missing court lost its predicted bearing");
        h.assertTrue(loadedChunks(level, center) == 0, "reading a predicted bearing loaded a missing court");
        load(level, min, owned);
        // Generate the terrain entity ticking needs now, before the uncapped server spends the tick budget (#275).
        TestChunkHolds.prepareEntityTerrain(level, owned);

        h.startSequence().thenWaitUntil(() -> ready(h, min)).thenExecute(() -> {
            int loaded = loadedChunks(level, center);
            h.assertTrue(loaded > 0 && loaded < 16, "partial fixture unexpectedly has " + loaded + " available chunks");
            h.assertTrue(!SurveyCompass.knownEmptyDungeonVault(level, center), "a partially loaded empty court was discarded");
            h.assertTrue(SurveyCompass.nearestDungeonVault(level, center).orElseThrow().equals(center), "partial court lost its predicted bearing");
            h.assertTrue(loadedChunks(level, center) == loaded, "bearing lookup loaded the missing part of a court");
            for (int z = min.z; z < min.z + 4; z++) for (int x = min.x; x < min.x + 4; x++)
                load(level, new ChunkPos(x, z), owned);
            TestChunkHolds.prepareEntityTerrain(level, owned);
        }).thenWaitUntil(() -> {
            for (int z = min.z; z < min.z + 4; z++) for (int x = min.x; x < min.x + 4; x++)
                ready(h, new ChunkPos(x, z));
        }).thenExecute(() -> {
            h.assertTrue(loadedChunks(level, center) == 16, "full fixture is missing a chunk");
            h.assertTrue(SurveyCompass.knownEmptyDungeonVault(level, center), "fully loaded old ordinary room was still predicted as a court");
            assertOtherBearing(h, center);
            h.assertTrue(layout.nearestVault(center).orElseThrow().equals(center), "loaded terrain changed the pure layout query");
            h.assertTrue(layout.nearestVault(center, candidate -> false).isEmpty(), "candidate rejection did not apply inside the layout search");

            // The last chunk and an off-center position ensure this examines the complete cell, not a predicted seal spot.
            var corner = new BlockPos(min.getMinBlockX() + 63, center.getY() + 6, min.getMinBlockZ() + 63);
            // Ordinary terrain at the corner depends on the test seed. Preserve both blocks around the injected seals.
            var seal = BlockPos.betweenClosedStream(corner.offset(-15,0,-15),corner)
                .filter(pos->!level.getBlockState(pos).hasBlockEntity()&&!level.getBlockState(pos.above(DungeonLayout.DECK)).hasBlockEntity())
                .findFirst().orElseThrow().immutable();
            replaced.put(seal,level.getBlockState(seal));
            level.setBlockAndUpdate(seal, ExpeditionContent.VAULT.get().defaultBlockState());
            // Legacy seals may have no trial configuration or usable block-entity data; the block itself is authoritative.
            level.getChunkSource().getChunkNow(seal.getX() >> 4, seal.getZ() >> 4).removeBlockEntity(seal);
            h.assertTrue(!SurveyCompass.knownEmptyDungeonVault(level, center), "a legacy seal without block-entity data was ignored");
            h.assertTrue(SurveyCompass.nearestDungeonVault(level, center).orElseThrow().equals(center), "a real current-deck seal did not restore its bearing");

            level.setBlockAndUpdate(seal, Blocks.BARREL.defaultBlockState());
            h.assertTrue(SurveyCompass.knownEmptyDungeonVault(level, center), "a claimed barrel or stale palette entry still counted as a seal");
            assertOtherBearing(h, center);
            var upstairs = seal.above(DungeonLayout.DECK);
            replaced.put(upstairs,level.getBlockState(upstairs));
            level.setBlockAndUpdate(upstairs, ExpeditionContent.VAULT.get().defaultBlockState());
            h.assertTrue(SurveyCompass.knownEmptyDungeonVault(level, center), "a seal on another deck kept an empty bearing alive");
            assertOtherBearing(h, center);
        }).thenSucceed();
    }

    private static void assertOtherBearing(GameTestHelper h, BlockPos center) {
        var next = SurveyCompass.nearestDungeonVault(h.getLevel(), center);
        h.assertTrue(next.isPresent() && !next.get().equals(center), "the compass did not continue to another unverified court");
        var at = next.orElseThrow();
        h.assertTrue(at.getY() == center.getY()
            && Math.abs(Math.floorDiv(at.getX(), DungeonLayout.ROOM) - Math.floorDiv(center.getX(), DungeonLayout.ROOM)) <= DungeonLayout.BEARING_RADIUS
            && Math.abs(Math.floorDiv(at.getZ(), DungeonLayout.ROOM) - Math.floorDiv(center.getZ(), DungeonLayout.ROOM)) <= DungeonLayout.BEARING_RADIUS,
            "filtered compass query left its deck or bounded search");
    }

    private static int loadedChunks(ServerLevel level, BlockPos center) {
        int minX = Math.floorDiv(center.getX(), DungeonLayout.ROOM) * 4;
        int minZ = Math.floorDiv(center.getZ(), DungeonLayout.ROOM) * 4;
        int count = 0;
        for (int z = minZ; z < minZ + 4; z++) for (int x = minX; x < minX + 4; x++)
            if (level.getChunkSource().getChunkNow(x, z) != null) count++;
        return count;
    }

    private static void load(ServerLevel level, ChunkPos chunk, Set<ChunkPos> owned) {
        if (owned.add(chunk)) TestChunkHolds.hold(level, chunk.x, chunk.z);
        level.getChunk(chunk.x, chunk.z);
    }

    private static void ready(GameTestHelper h, ChunkPos chunk) {
        var level = h.getLevel();
        TestChunkHolds.assertEntitiesReady(h, level, chunk);
        h.assertTrue(level.getChunkSource().getChunkNow(chunk.x, chunk.z) != null,
            "waiting for remote compass fixture chunk " + chunk);
    }
}
