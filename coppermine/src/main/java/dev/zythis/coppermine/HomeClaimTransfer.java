package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.data.ClaimedChunkImpl;
import dev.ftb.mods.ftbchunks.data.ClaimedChunkManagerImpl;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** One server-thread exchange. Both the move and its undo must be able to protect the new site first. */
final class HomeClaimTransfer implements AutoCloseable {
    private final CommandSourceStack source;
    private final Map<ChunkDimPos, ClaimedChunkImpl> transfers = new LinkedHashMap<>();
    private final List<ClaimedChunkImpl> acquired = new ArrayList<>();
    private final List<ClaimedChunkImpl> released = new ArrayList<>();
    private boolean committed;

    HomeClaimTransfer(ServerLevel level) {
        source = level.getServer().createCommandSourceStack().withLevel(level).withSuppressedOutput();
    }

    private static String forceLoaded(ChunkDimPos pos) {
        return "turn off force loading for " + pos.chunkPos() + " before moving this claim";
    }

    static Optional<String> forceLoaded(ServerLevel level, BlockPos min, BlockPos max) {
        if (!FTBChunksAPI.api().isManagerLoaded()) return Optional.empty();
        for (var chunk : HomeRelocation.chunks(min, max)) {
            var pos = new ChunkDimPos(level.dimension(), chunk);
            var claim = FTBChunksAPI.api().getManager().getChunk(pos);
            if (claim != null && claim.isForceLoaded()) return Optional.of(forceLoaded(pos));
        }
        return Optional.empty();
    }

    Optional<String> apply(HomeRelocation.Record record, boolean reverse) {
        if (!FTBChunksAPI.api().isManagerLoaded() || !FTBTeamsAPI.api().isManagerLoaded()
                || !(FTBChunksAPI.api().getManager() instanceof ClaimedChunkManagerImpl manager))
            return Optional.of("the claim manager is unavailable");
        var original = new ArrayList<Long>();
        var level = source.getLevel();
        int dx = record.shift.getX() >> 4, dz = record.shift.getZ() >> 4;
        for (var chunk : HomeRelocation.chunks(record.min, record.max)) {
            var old = new ChunkDimPos(level.dimension(), chunk);
            var moved = new ChunkDimPos(level.dimension(), chunk.x + dx, chunk.z + dz);
            var from = reverse ? moved : old;
            var to = reverse ? old : moved;
            if (!from.equals(to) && manager.getChunk(to) != null)
                return Optional.of("the destination includes claimed land at " + to.chunkPos());
            var claim = manager.getChunk(from);
            if (claim == null) continue;
            if (!record.owner.equals(claim.getTeamData().getTeam().getId()))
                return Optional.of("another team's claim overlaps the base at " + from.chunkPos());
            original.add(chunk.toLong());
            if (from.equals(to)) continue;
            if (claim.isForceLoaded())
                return Optional.of(forceLoaded(from));
            transfers.put(to, claim);
        }
        var positions = original.stream().mapToLong(Long::longValue).toArray();
        if (reverse && !Arrays.equals(positions, record.claims))
            return Optional.of("the base claims have changed since the move. Restore the previous claim footprint first");
        if (!reverse) record.claims = positions;
        try {
            return exchange(manager);
        } catch (RuntimeException failure) {
            LogUtils.getLogger().error("Home claim transfer callback failed for {}", record.owner, failure);
            return Optional.of("a claim callback failed");
        }
    }

    private Optional<String> exchange(ClaimedChunkManagerImpl manager) {
        for (var entry : transfers.entrySet()) {
            var original = entry.getValue();
            var data = original.getTeamData();
            if (!data.unclaim(source, original.getPos(), true, false).isSuccess())
                return Optional.of("the team cannot release " + original.getPos().chunkPos());
            if (!data.claim(source, entry.getKey(), true).isSuccess())
                return Optional.of("the team cannot claim " + entry.getKey().chunkPos() + ". Check permissions and free claim slots");
        }
        // Never temporarily unprotect a home to make room in a team's quota. Recheck each callback.
        for (var entry : transfers.entrySet()) {
            var at = entry.getKey();
            var data = entry.getValue().getTeamData();
            if (manager.getChunk(at) != null) return Optional.of("the destination was just claimed");
            try {
                var result = data.claim(source, at, false);
                if (!result.isSuccess() || manager.getChunk(at) != result)
                    return Optional.of("could not secure " + at.chunkPos() + ". Check permissions and free claim slots");
            } finally {
                // AFTER_CLAIM may throw after FTB has registered the new claim.
                var actual = manager.getChunk(at);
                if (actual != null && actual.getTeamData() == data) acquired.add(actual);
            }
        }
        for (var original : transfers.values()) {
            var at = original.getPos();
            if (manager.getChunk(at) != original || original.isForceLoaded())
                return Optional.of("a source claim changed during the move");
            released.add(original);
            if (!original.getTeamData().unclaim(source, at, false, false).isSuccess() || manager.getChunk(at) != null)
                return Optional.of("could not release " + at.chunkPos());
        }
        if (acquired.size() != transfers.size() || acquired.stream().anyMatch(c -> manager.getChunk(c.getPos()) != c))
            return Optional.of("destination protection changed during the move");
        return Optional.empty();
    }

    void commit() {
        committed = true;
    }

    @Override public void close() {
        if (committed) return;
        // Restore the exact native claim, including its age, even if a second claim would be vetoed.
        for (var original : released) {
            var data = original.getTeamData();
            var manager = data.getManager();
            var at = original.getPos();
            if (manager.getChunk(at) != null) continue;
            manager.registerClaim(at, original);
            data.clearClaimCaches();
            data.markDirty();
            try {
                original.sendUpdateToAll();
            } catch (RuntimeException failure) {
                LogUtils.getLogger().warn("Could not refresh the restored home claim on the map at {}", at, failure);
            }
        }
        for (var claim : acquired) {
            if (claim.getTeamData().getManager().getChunk(claim.getPos()) == claim)
                ServerClaims.undoNewClaim(source, claim);
        }
    }
}
