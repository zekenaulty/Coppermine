package dev.mycraft.copperline;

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

/**
 * Sixteen colour channels per connected conduit network. An input face reads the signal of the block beside it
 * into its channel; a channel's level is the strongest input. An output face emits its channel into the block
 * beside it. Networks are rebuilt after any conduit change and read at most once a tick.
 */
public final class ConduitRedstone {
    static final int LIMIT = 1024;

    private static final class Net {
        final List<BlockPos> members = new ArrayList<>();
        final int[] levels = new int[16];
        long stamp = Long.MIN_VALUE;
    }

    private static final Map<Level, Map<BlockPos, Net>> NETS = new WeakHashMap<>();

    private ConduitRedstone() {}

    public static void invalidate(Level level) {
        if (level instanceof ServerLevel) NETS.remove(level);
    }

    private static Net net(ServerLevel l, BlockPos pos) {
        var byPos = NETS.computeIfAbsent(l, k -> new HashMap<>());
        var net = byPos.get(pos);
        if (net != null) return net;
        net = new Net();
        var todo = new ArrayDeque<BlockPos>();
        todo.add(pos.immutable());
        byPos.put(pos.immutable(), net);
        while (!todo.isEmpty() && net.members.size() < LIMIT) {
            var p = todo.poll();
            if (!(l.getBlockEntity(p) instanceof CopperlineConduitEntity c) || !c.supportsDomain(ConduitDomain.REDSTONE)) continue;
            net.members.add(p);
            var remote = RemotePair.peer(c);
            if (remote != null && byPos.putIfAbsent(remote, net) == null) todo.add(remote);
            for (var d : Direction.values()) {
                if (c.isSideClosed(d)) continue;
                var next = p.relative(d);
                if (byPos.containsKey(next) || !l.isLoaded(next)) continue;
                if (l.getBlockEntity(next) instanceof CopperlineConduitEntity o && o.supportsDomain(ConduitDomain.REDSTONE) && !o.isSideClosed(d.getOpposite())) {
                    byPos.put(next.immutable(), net);
                    todo.add(next.immutable());
                }
            }
        }
        return net;
    }

    /** A channel's level on the network of the conduit at {@code pos}. */
    public static int level(ServerLevel l, BlockPos pos, int channel) {
        var net = net(l, pos);
        refresh(l, net);
        return net.levels[channel & 15];
    }

    /** Called each tick by conduits with a redstone port; the first call in a tick does the work. */
    static void refresh(ServerLevel l, BlockPos pos) {
        refresh(l, net(l, pos));
    }

    private static void refresh(ServerLevel l, Net net) {
        long now = l.getGameTime();
        if (net.stamp == now) return;
        net.stamp = now;
        int[] next = new int[16];
        for (var p : net.members) {
            if (!(l.getBlockEntity(p) instanceof CopperlineConduitEntity c)) continue;
            for (var d : Direction.values()) for (var port : c.routes(ConduitDomain.REDSTONE, d)) {
                // A face that outputs does not also read, so it cannot latch on its own signal.
                if (!port.extract || port.insert || c.isSideClosed(d)) continue;
                var at = p.relative(d);
                if (!l.isLoaded(at) || l.getBlockEntity(at) instanceof CopperlineConduitEntity) continue;
                // A channel source names its own colors, so one face can read several at once.
                var state = l.getBlockState(at);
                if (state.getBlock() instanceof ChannelSource source) {
                    for (int ch = 0; ch < 16; ch++) next[ch] = Math.max(next[ch], source.channelSignal(l, at, state, ch));
                    continue;
                }
                if (l.getBlockEntity(at) instanceof RedAlloyWireEntity wire && !wire.acceptsChannel(port.extractChannel)) continue;
                int s = l.getSignal(at, port.target.getOpposite());
                if (s > next[port.extractChannel]) next[port.extractChannel] = s;
            }
        }
        System.arraycopy(next, 0, net.levels, 0, 16);
        for (var p : net.members) {
            if (l.getBlockEntity(p) instanceof CopperlineConduitEntity c) c.emitChannels(next);
        }
    }
}
