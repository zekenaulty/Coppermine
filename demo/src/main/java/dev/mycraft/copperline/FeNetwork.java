package dev.mycraft.copperline;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

/**
 * Forge Energy over Copperline Conduits (their ENERGY channel) and blocks that touch a source directly.
 * A source pushes: machines and lights are served first, batteries take what is left. A battery that
 * discharges serves only consumers, so batteries never shuffle charge between themselves.
 * Routes are cached per source and dropped whenever a conduit or power block changes.
 */
public final class FeNetwork {
    /** Sources push every STEP ticks; storage rates are stated per tick and allowed STEP ticks' worth per push. */
    public static final int STEP = 5;
    private static final int MAX_CARRIERS = 2048;

    /** Marks a storage, so sources fill it only after the consumers and it never feeds another storage. */
    public interface Storage {}

    record Endpoint(BlockPos pos, Direction side) {}

    private static final Map<Level, Map<BlockPos, List<Endpoint>>> ROUTES = new WeakHashMap<>();

    private FeNetwork() {}

    /** Any conduit, wire or power block changed: rebuild routes on the next push. */
    public static void invalidate(Level level) {
        if (level instanceof ServerLevel) ROUTES.remove(level);
    }

    /** Conduits and red alloy wire carry energy along themselves; everything else with an energy port is an endpoint. */
    static boolean isCarrier(net.minecraft.world.level.block.Block block) {
        return block instanceof CopperlineConduitBlock || block instanceof RedAlloyWireBlock;
    }
    static boolean carries(ServerLevel level, BlockPos pos, Direction from) {
        var state = level.getBlockState(pos);
        return isCarrier(state.getBlock()) && ((ConduitConnectable) state.getBlock()).canConnectConduit(level, pos, state, from, ConduitDomain.ENERGY);
    }

    private static boolean sourceOpens(ServerLevel level, BlockPos origin, Direction side) {
        var state = level.getBlockState(origin);
        if (isCarrier(state.getBlock())) return true;
        return !(state.getBlock() instanceof ConduitConnectable c) || c.canConnectConduit(level, origin, state, side, ConduitDomain.ENERGY);
    }

    static List<Endpoint> endpoints(ServerLevel level, BlockPos origin) {
        var cached = ROUTES.computeIfAbsent(level, k -> new HashMap<>()).get(origin);
        if (cached != null) return cached;
        var found = new ArrayList<Endpoint>();
        var seenEndpoints = new LongOpenHashSet();
        var visited = new LongOpenHashSet();
        var queue = new ArrayDeque<BlockPos>();
        seenEndpoints.add(origin.asLong());
        visited.add(origin.asLong());
        boolean originCarries = isCarrier(level.getBlockState(origin).getBlock());
        if (originCarries) queue.add(origin);
        else for (var d : Direction.values()) {
            if (!sourceOpens(level, origin, d)) continue;
            visit(level, null, origin.relative(d), d.getOpposite(), visited, seenEndpoints, queue, found, true);
        }
        while (!queue.isEmpty() && visited.size() < MAX_CARRIERS) {
            var at = queue.poll();
            var state = level.getBlockState(at);
            var conduit = (ConduitConnectable) state.getBlock();
            for (var d : Direction.values()) {
                if (!conduit.canConnectConduit(level, at, state, d, ConduitDomain.ENERGY)) continue;
                // A conduit face with its energy insert switched off still carries on to other conduits and wire.
                boolean delivers = !(level.getBlockEntity(at) instanceof CopperlineConduitEntity ce) || ce.port(ConduitDomain.ENERGY, d).insert;
                visit(level, state, at.relative(d), d.getOpposite(), visited, seenEndpoints, queue, found, delivers);
            }
        }
        var result = List.copyOf(found);
        ROUTES.get(level).put(origin.immutable(), result);
        return result;
    }

    private static void visit(ServerLevel level, net.minecraft.world.level.block.state.BlockState fromState, BlockPos next, Direction from, LongOpenHashSet visited, LongOpenHashSet seenEndpoints,
            ArrayDeque<BlockPos> queue, List<Endpoint> found, boolean delivers) {
        if (!level.isLoaded(next)) return;
        var nextState = level.getBlockState(next);
        if (isCarrier(nextState.getBlock())) {
            // Wire meets wire only where both lie in a common plane.
            boolean wired = fromState != null && fromState.getBlock() instanceof RedAlloyWireBlock && nextState.getBlock() instanceof RedAlloyWireBlock;
            if (wired && !RedAlloyWireBlock.wiresJoin(fromState, nextState, from.getOpposite())) return;
            if (carries(level, next, from) && visited.add(next.asLong())) queue.add(next.immutable());
            return;
        }
        if (delivers && seenEndpoints.add(next.asLong()) && level.getCapability(Capabilities.EnergyStorage.BLOCK, next, from) != null)
            found.add(new Endpoint(next.immutable(), from));
    }

    /**
     * Delivers up to {@code amount} FE from the block at {@code origin} and returns what was accepted.
     * With {@code fromStorage} only consumers are served.
     */
    public static int push(ServerLevel level, BlockPos origin, int amount, boolean fromStorage) {
        return push(level, origin, amount, fromStorage, null);
    }

    /** As {@link #push(ServerLevel, BlockPos, int, boolean)}, never delivering to {@code exclude}: a conduit's own source. */
    public static int push(ServerLevel level, BlockPos origin, int amount, boolean fromStorage, BlockPos exclude) {
        if (amount <= 0) return 0;
        var consumers = new ArrayList<IEnergyStorage>();
        var storages = new ArrayList<IEnergyStorage>();
        for (var e : endpoints(level, origin)) {
            if (!level.isLoaded(e.pos()) || e.pos().equals(exclude)) continue;
            var cap = level.getCapability(Capabilities.EnergyStorage.BLOCK, e.pos(), e.side());
            if (cap == null || !cap.canReceive()) continue;
            (cap instanceof Storage ? storages : consumers).add(cap);
        }
        int given = share(consumers, amount);
        if (!fromStorage && given < amount) given += share(storages, amount - given);
        return given;
    }

    /** Splits evenly; a receiver that fills up drops out and its share goes round again. */
    static int share(List<IEnergyStorage> receivers, int amount) {
        var open = new ArrayList<>(receivers);
        int given = 0;
        while (given < amount && !open.isEmpty()) {
            int share = Math.max(1, (amount - given) / open.size());
            boolean progress = false;
            for (var it = open.iterator(); it.hasNext() && given < amount; ) {
                var r = it.next();
                int want = Math.min(share, amount - given);
                int got = r.receiveEnergy(want, false);
                given += got;
                if (got > 0) progress = true;
                if (got < want) it.remove();
            }
            if (!progress) break;
        }
        return given;
    }

    public static String fe(long amount) {
        if (amount >= 1_000_000) return String.format(java.util.Locale.ROOT, "%.1fM", amount / 1_000_000.0);
        if (amount >= 10_000) return String.format(java.util.Locale.ROOT, "%.0fk", amount / 1000.0);
        return String.format(java.util.Locale.ROOT, "%,d", amount);
    }
}
