package dev.mycraft.copperline;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

/**
 * Counted chunk holds for GameTests. {@code setChunkForced} keeps one flag per chunk. So a test that unforces the chunks
 * it forced also unloads them under any concurrent test that found them already forced, and that test then waits
 * until it times out. Here each hold is counted. A chunk is unforced only when its last holder releases it, and only
 * if a test forced it, never one the game had forced already.
 *
 * <p>Hold a chunk once per test and release it once. Tests run on the server thread, so no locking is needed.
 */
final class TestChunkHolds {
    private TestChunkHolds() {}

    private record Key(ResourceKey<Level> dimension, long chunk) {}
    private static final class Hold { int count; boolean ours; }
    private static final Map<Key, Hold> HOLDS = new HashMap<>();

    static void hold(ServerLevel level, int x, int z) {
        var hold = HOLDS.computeIfAbsent(new Key(level.dimension(), ChunkPos.asLong(x, z)), k -> new Hold());
        if (hold.count++ == 0) hold.ours = level.setChunkForced(x, z, true);
    }

    /**
     * ChunkMap.prepareEntityTickingChunk needs a full radius-two square of terrain.
     * Resolve only those dependencies during setup, before an uncapped test spends
     * its tick budget. The outer ring gets no force flags. Entity IO still needs real ticks.
     */
    static void prepareEntityTerrain(ServerLevel level, Iterable<ChunkPos> held) {
        var terrain = new HashSet<ChunkPos>();
        for (var chunk : held) ChunkPos.rangeClosed(chunk, 2).forEach(terrain::add);
        for (var chunk : terrain) level.getChunk(chunk.x, chunk.z);
    }

    /**
     * Use in thenWaitUntil, once per held chunk. A FULL chunk can tick blocks while the extra
     * neighbours required for entity ticking are still being promoted. GameTestServer runs
     * uncapped and can spend the entire tick budget before polling this dimension's chunk queue.
     * Give that queue a bounded slice on the server thread. Leave entity IO integration to the
     * next real level tick, never waiting synchronously for areEntitiesLoaded().
     */
    static void assertEntitiesReady(GameTestHelper h, ServerLevel level, ChunkPos chunk) {
        var source = level.getChunkSource();
        var pos = chunk.getMiddleBlockPosition(level.getMinBuildHeight());
        long key = chunk.toLong();
        if (!level.isPositionEntityTicking(pos)) {
            long start = System.nanoTime();
            for (int work = 0; work < 64 && System.nanoTime() - start < 2_000_000L; work++) {
                if (!source.pollTask() || level.isPositionEntityTicking(pos)) break;
            }
        }
        boolean entities = level.areEntitiesLoaded(key);
        boolean blocks = source.isPositionTicking(key);
        boolean ticking = level.isPositionEntityTicking(pos);
        if (!entities || !blocks || !ticking)
            h.fail("waiting for " + level.dimension().location() + " chunk " + chunk
                + ": entitiesLoaded=" + entities + ", blocksTicking=" + blocks + ", entitiesTicking=" + ticking
                + ", forced=" + level.getForcedChunks().contains(key));
    }

    static void release(ServerLevel level, int x, int z) {
        var key = new Key(level.dimension(), ChunkPos.asLong(x, z));
        var hold = HOLDS.get(key);
        if (hold == null || --hold.count > 0) return;
        HOLDS.remove(key);
        if (hold.ours) level.setChunkForced(x, z, false);
    }
}
