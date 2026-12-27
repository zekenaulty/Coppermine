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

/**
 * Loaded-only, bounded walk from a conduit to the inserting faces of one domain. Receivers come highest priority
 * first, then nearest first. Closed faces and conduits without the domain stop the walk. It never loads chunks.
 */
final class ConduitRoutes {
    static final int LIMIT = 256;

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
     * Scratch space for one synchronous pull from one physical arm in one transport. Share
     * geometry across read-only attempts. Never retain handlers or a stock/room decision.
     * A commit, even one refused at execution, can change the graph through callbacks.
     */
    static final class Pull {
        private Map<Integer, List<Receiver>> byChannel;
        private final boolean shareFirst;
        private boolean selfFeed, direct;
        private int reads;

        Pull(boolean shareFirst) { this.shareFirst = shareFirst; }

        boolean repeated() { return reads > 1; }

        // Once writes start, many small successful rules can follow. Rebuilding all colors
        // for each of those writes costs more than the original single-channel search.
        void beforeWrite() {
            byChannel = null;
            direct = true;
        }

        static List<Receiver> find(Pull pull, ServerLevel level, BlockPos start, BlockPos source, ConduitPort port) {
            if (pull != null && !pull.direct) pull.reads++;
            if (pull != null && pull.byChannel != null && pull.selfFeed == port.selfFeed)
                return pull.byChannel.getOrDefault(port.extractChannel, List.of());
            var skip = port.selfFeed ? new BlockPos[0] : new BlockPos[]{source};
            boolean trace = port.domain == ConduitDomain.FLUID || ConduitTraffic.collect(level, start);
            // A successful first attempt commonly fills the arm. Only build all colors after
            // repeated read-only discovery on this pull or the previous one.
            if (pull == null || pull.direct || !pull.shareFirst && !pull.repeated())
                return receivers(level, start, port.domain, port.extractChannel, trace, skip);
            pull.selfFeed = port.selfFeed;
            pull.byChannel = new HashMap<>();
            for (var r : receivers(level, start, port.domain, -1, trace, skip))
                pull.byChannel.computeIfAbsent(r.port().insertChannel, k -> new ArrayList<>()).add(r);
            return pull.byChannel.getOrDefault(port.extractChannel, List.of());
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
            if (!l.hasChunkAt(p) || !(l.getBlockEntity(p) instanceof CopperlineConduitEntity c) || !c.supportsDomain(domain)) continue;
            var remote = RemotePair.peer(c);
            if (remote != null && !skipped(remote, skip) && !depth.containsKey(remote)) {
                depth.put(remote, d0 + 1);
                if (parents != null) parents.put(remote, p);
                todo.add(remote);
            }
            for (var d : Direction.values()) {
                if (c.isSideClosed(d)) continue;
                var next = p.relative(d);
                if (!l.hasChunkAt(next) || skipped(next, skip)) continue;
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
