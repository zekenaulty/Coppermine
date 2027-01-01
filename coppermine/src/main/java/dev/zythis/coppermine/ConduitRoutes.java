package dev.zythis.coppermine;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

/**
 * Loaded-only, bounded walk from a conduit to the inserting faces of one domain. Receivers come highest priority
 * first, then nearest first. Closed faces and conduits without the domain stop the walk. It never loads chunks.
 */
final class ConduitRoutes {
    static final int LIMIT = 256;
    /** Graph searches since start, for measurement. */
    static long walks;

    record Receiver(BlockPos conduit, Direction face, BlockPos pos, ConduitPort port, int distance, Route route) {}

    /** Shared BFS parents for fluid directions and sampled item movement; reconstruct after acceptance. */
    record Route(BlockPos start, BlockPos end, Direction exit, Map<BlockPos, BlockPos> parents) {
        List<BlockPos> blocks() {
            var path = new ArrayList<BlockPos>();
            var cursor = end;
            while (cursor != null && path.size() < LIMIT) { path.add(cursor); cursor = parents.get(cursor); }
            if (path.isEmpty() || !path.getLast().equals(start)) return List.of();
            Collections.reverse(path);
            return path;
        }
    }

    private ConduitRoutes() {}

    /**
     * The receivers one physical arm can reach, kept between pulls. A walk reads only conduits, their settings
     * and links, and which chunks are loaded. Conduit changes replace {@link ConduitRedstone#topology}. Chunks are
     * compared here, so a gap that unloads and returns cannot leave a stale route. Addresses only: resolve
     * handlers, filters, stock and room again on every attempt.
     */
    static final class Known {
        private record Walk(Map<Integer, List<Receiver>> byChannel, Map<Long, Boolean> chunks) {
            boolean current(ServerLevel level) {
                for (var e : chunks.entrySet())
                    if (level.hasChunk(ChunkPos.getX(e.getKey()), ChunkPos.getZ(e.getKey())) != e.getValue()) return false;
                return true;
            }
        }

        private Object topology;
        private Walk plain, selfFed;

        static List<Receiver> find(Known known, ServerLevel level, BlockPos start, BlockPos source, ConduitPort port) {
            var skip = port.selfFeed ? new BlockPos[0] : new BlockPos[]{source};
            boolean fluid = port.domain == ConduitDomain.FLUID;
            // A sampled item delivery needs its path. Those walks have their own small budget.
            boolean trace = fluid || ConduitTraffic.collect(level, start);
            if (known == null || trace && !fluid)
                return receivers(level, start, port.domain, port.extractChannel, trace, skip);
            var now = ConduitRedstone.topology(level);
            if (known.topology != now) {
                known.plain = known.selfFed = null;
                known.topology = now;
            }
            var walk = port.selfFeed ? known.selfFed : known.plain;
            if (walk == null || !walk.current(level)) {
                walk = new Walk(new HashMap<>(), new HashMap<>());
                for (var r : receivers(level, start, port.domain, -1, fluid, walk.chunks, skip))
                    walk.byChannel.computeIfAbsent(r.port().insertChannel, k -> new ArrayList<>()).add(r);
                if (port.selfFeed) known.selfFed = walk;
                else known.plain = walk;
            }
            return walk.byChannel.getOrDefault(port.extractChannel, List.of());
        }
    }

    /**
     * @param channel the extracting face's channel, or -1 for any (a precision inlet has none)
     * @param skip    positions that never receive: the extractor itself and, without self-feed, the source
     */
    static List<Receiver> receivers(ServerLevel l, BlockPos start, ConduitDomain domain, int channel, BlockPos... skip) {
        return receivers(l, start, domain, channel, false, skip);
    }

    static List<Receiver> receivers(ServerLevel l, BlockPos start, ConduitDomain domain, int channel, boolean trace, BlockPos... skip) {
        return receivers(l, start, domain, channel, trace, null, skip);
    }

    private static boolean loaded(ServerLevel l, BlockPos pos, Map<Long, Boolean> chunks) {
        boolean loaded = l.hasChunkAt(pos);
        if (chunks != null) chunks.put(ChunkPos.asLong(pos), loaded);
        return loaded;
    }

    /** @param chunks if present, collects every chunk consulted and whether it was loaded */
    private static List<Receiver> receivers(ServerLevel l, BlockPos start, ConduitDomain domain, int channel, boolean trace,
                                            Map<Long, Boolean> chunks, BlockPos... skip) {
        walks++;
        var depth = new HashMap<BlockPos, Integer>();
        Map<BlockPos, BlockPos> parents = trace ? new HashMap<>() : null;
        var todo = new ArrayDeque<BlockPos>();
        todo.add(start);
        depth.put(start, 0);
        record Endpoint(BlockPos pos, Direction face, int rule, int channel) {}
        var endpoints = new HashSet<Endpoint>();
        var out = new ArrayList<Receiver>();
        while (!todo.isEmpty() && depth.size() < LIMIT) {
            var p = todo.poll();
            int d0 = depth.get(p);
            if (!loaded(l, p, chunks) || !(l.getBlockEntity(p) instanceof CopperlineConduitEntity c) || !c.supportsDomain(domain)) continue;
            // An unloaded partner has no edge yet. Notice when it returns.
            var partner = RemotePair.target(c);
            if (partner != null) loaded(l, partner, chunks);
            var remote = RemotePair.peer(c);
            if (remote != null && !skipped(remote, skip) && !depth.containsKey(remote)) {
                depth.put(remote, d0 + 1);
                if (parents != null) parents.put(remote, p);
                todo.add(remote);
            }
            for (var d : Direction.values()) {
                if (c.isSideClosed(d)) continue;
                var next = p.relative(d);
                if (!loaded(l, next, chunks) || skipped(next, skip)) continue;
                if (l.getBlockEntity(next) instanceof CopperlineConduitEntity other) {
                    if (other.supportsDomain(domain) && !other.isSideClosed(d.getOpposite()) && !depth.containsKey(next)) {
                        depth.put(next, d0 + 1);
                        if (parents != null) parents.put(next, p);
                        todo.add(next);
                    }
                    continue;
                }
                if (domain == ConduitDomain.ITEM && c.fitted(d)) continue;
                for (var port : c.routes(domain, d)) {
                    if (!port.insert || channel >= 0 && port.insertChannel != channel) continue;
                    if (endpoints.add(new Endpoint(next, port.target, port.rule, port.insertChannel)))
                        out.add(new Receiver(p, d, next, port, d0, parents == null ? null : new Route(start, p, d, parents)));
                }
            }
        }
        out.sort(Comparator.comparingInt((Receiver r) -> -r.port().priority).thenComparingInt(Receiver::distance));
        return out;
    }

    private static boolean skipped(BlockPos p, BlockPos[] skip) {
        for (var s : skip) if (p.equals(s)) return true;
        return false;
    }

    /**
     * The order to offer receivers in: priority groups stay in order, and with round robin each group starts
     * at the cursor, so equal receivers take turns.
     */
    static <T> List<T> order(List<T> sorted, ToIntFunction<T> priority, int cursor, boolean roundRobin) {
        if (!roundRobin || sorted.size() < 2) return sorted;
        var out = new ArrayList<T>(sorted.size());
        int i = 0;
        while (i < sorted.size()) {
            int j = i;
            int p = priority.applyAsInt(sorted.get(i));
            while (j < sorted.size() && priority.applyAsInt(sorted.get(j)) == p) j++;
            int n = j - i;
            for (int k = 0; k < n; k++) out.add(sorted.get(i + Math.floorMod(cursor + k, n)));
            i = j;
        }
        return out;
    }
}
