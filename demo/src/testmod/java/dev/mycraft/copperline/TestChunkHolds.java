package dev.mycraft.copperline;

import java.util.HashMap;
import java.util.Map;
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

    static void release(ServerLevel level, int x, int z) {
        var key = new Key(level.dimension(), ChunkPos.asLong(x, z));
        var hold = HOLDS.get(key);
        if (hold == null || --hold.count > 0) return;
        HOLDS.remove(key);
        if (hold.ours) level.setChunkForced(x, z, false);
    }
}
