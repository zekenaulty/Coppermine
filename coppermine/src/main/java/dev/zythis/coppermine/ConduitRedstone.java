package dev.zythis.coppermine;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

/**
 * Sixteen colour channels per connected conduit network. An input face reads the signal of the block beside it
 * into its channel; a channel's level is the strongest input. An output face emits its channel into the block
 * beside it. Networks are rebuilt after any conduit change and read at most once a tick.
 *
 * <p>Placed stations are sources too (#171). Each station beside the network drives sixteen channels per touching
 * face, needing no port setting, and counts as one source however many of its faces touch. A station observes the
 * strongest source other than itself, so it never reads its own output back. A network never extends through a
 * station: two faces of one station on separate networks stay separate.
 */
public final class ConduitRedstone {
    static final int LIMIT = 1024;
    // Bound each additional menu read, including on a full 64-key order.
    private static final int MAX_CHECKS = 64;

    private record Input(BlockPos at, int color, Direction target) {}

    private static final class Net {
        final List<BlockPos> members = new ArrayList<>();
        final int[] levels = new int[16];
        long stamp = Long.MIN_VALUE;
        /** Stations beside the network, with the world side each one touches it through. */
        final List<BlockPos> stations = new ArrayList<>();
        final List<Direction> stationSides = new ArrayList<>();
        /** Whether any member has a redstone port, so the conduits keep the network current every tick. */
        boolean ports;
        // Topology only. Do not cache a world, block entity or power value between menu reads.
        boolean incomplete;
        final List<Input> inputs = new ArrayList<>();
        List<BlockPos> chunks;
        /** Whether any channel was on at the last refresh, so one more refresh is due when it ends. */
        boolean live;
        /** Inputs other than stations; the strongest station and its level; the runner-up station's level. */
        final int[] external = new int[16], first = new int[16], second = new int[16];
        final long[] firstStation = new long[16];
    }

    /**
     * Everything derived from one arrangement of conduits. An invalidation drops it whole, so kept item and fluid
     * searches live here and not on their arms. An idle arm then holds nothing from an older arrangement.
     */
    private record Topology(Map<BlockPos, Net> nets, Map<ConduitRoutes.Known, ConduitRoutes.Walks> routes) {}

    private static final Map<Level, Topology> NETS = new WeakHashMap<>();

    private ConduitRedstone() {}

    public static void invalidate(Level level) {
        if (level instanceof ServerLevel) NETS.remove(level);
    }

    // The map is replaced on conduit edits, closures, pair changes and unloads.
    // Only compare its identity across a synchronous callback. Never retain it across ticks.
    static Object topology(ServerLevel level) { return current(level); }

    /** An arm's kept searches for the current arrangement only. Do not hold the result past this call chain. */
    static ConduitRoutes.Walks routes(ServerLevel level, ConduitRoutes.Known arm) {
        return current(level).routes.computeIfAbsent(arm, k -> new ConduitRoutes.Walks());
    }

    static boolean keepsRoutes(ServerLevel level, ConduitRoutes.Known arm) {
        return current(level).routes.containsKey(arm);
    }

    private static Topology current(ServerLevel level) {
        return NETS.computeIfAbsent(level, k -> new Topology(new HashMap<>(), new HashMap<>()));
    }

    private static Map<BlockPos, Net> networks(ServerLevel level) {
        return current(level).nets;
    }

    private static Net net(ServerLevel l, BlockPos pos) {
        var byPos = networks(l);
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
            if (remote != null) {
                var known = byPos.putIfAbsent(remote, net);
                if (known == null) todo.add(remote);
                else if (known != net) net.incomplete = true;
            }
            for (var d : Direction.values()) {
                for (var port : c.routes(ConduitDomain.REDSTONE, d)) {
                    if (port.active()) net.ports = true;
                    if (port.extract && !port.insert && !c.isSideClosed(d) && net.inputs.size() <= MAX_CHECKS)
                        net.inputs.add(new Input(p.relative(d), port.extractChannel, port.target));
                }
                if (c.isSideClosed(d)) continue;
                var next = p.relative(d);
                var known = byPos.get(next);
                if (known == net || !l.isLoaded(next)) continue;
                var be = l.getBlockEntity(next);
                if (known != null) {
                    // A second search can reach the fringe queued by a LIMIT-sized search.
                    if (be instanceof CopperlineConduitEntity o && o.supportsDomain(ConduitDomain.REDSTONE)
                            && !o.isSideClosed(d.getOpposite())) net.incomplete = true;
                    continue;
                }
                if (be instanceof CopperlineConduitEntity o && o.supportsDomain(ConduitDomain.REDSTONE) && !o.isSideClosed(d.getOpposite())) {
                    byPos.put(next.immutable(), net);
                    todo.add(next.immutable());
                } else if (StationChannels.of(be) != null) {
                    net.stations.add(next.immutable());
                    net.stationSides.add(d.getOpposite());
                }
            }
        }
        if (!todo.isEmpty()) net.incomplete = true;
        return net;
    }

    /** A direct signal can look through a conducting neighbour one more cell.
     * For a world fitting, an unknown signal must not count as an unpowered one. */
    static boolean signalAreaLoaded(ServerLevel level, BlockPos pos) {
        return Postmark.loaded(level, pos.offset(-2, 0, -2)) && Postmark.loaded(level, pos.offset(-2, 0, 2))
                && Postmark.loaded(level, pos.offset(2, 0, -2)) && Postmark.loaded(level, pos.offset(2, 0, 2));
    }

    static boolean channelLoaded(ServerLevel level, BlockPos pos) {
        var net = net(level, pos);
        for (var member : net.members) if (!signalAreaLoaded(level, member)) return false;
        return true;
    }

    /** Read for a stage exchange only. A current stamp fixes the poll time, not the inputs:
     * a switch may have changed since the start of this tick. Never refresh or emit here. */
    static int sampledLevel(ServerLevel level, BlockPos pos, int channel) {
        var net = net(level, pos);
        if (net.incomplete || net.members.isEmpty() || net.inputs.size() + net.stations.size() > MAX_CHECKS) return -1;
        boolean current = net.stamp == level.getGameTime();
        if (net.ports && !current) return -1;
        if (net.chunks == null) net.chunks = signalChunks(net);
        if (net.chunks.size() > MAX_CHECKS) return -1;
        for (var point : net.chunks) if (!Postmark.loaded(level, point)) return -1;
        channel &= 15;
        int peak = 0;
        for (var input : net.inputs) {
            int value = checkInput(level, input, channel);
            if (value < 0) return -1;
            peak = Math.max(peak, value);
        }
        for (int i = 0; i < net.stations.size(); i++) {
            var at = net.stations.get(i);
            var side = net.stationSides.get(i);
            var be = level.getBlockEntity(at);
            var station = StationChannels.of(be);
            if (station == null) {
                // The table may have been mined since the topology was built.
                if (be instanceof StationSignalHost || be instanceof AdvancedRefineryEntity
                        || be == null && level.getBlockState(at).hasBlockEntity()) return -1;
                continue;
            }
            if (!(level.getBlockEntity(at.relative(side)) instanceof CopperlineConduitEntity c)
                    || c.isRemoved() || c.isSideClosed(side.getOpposite())) return -1;
            int drive = station.checkedDrive(station.face(side), channel);
            if (drive < 0) return -1;
            peak = Math.max(peak, drive);
        }
        // Stations publish even when an otherwise idle network is between extraction polls.
        return !current || net.levels[channel] == peak ? peak : -1;
    }

    // Same four corners as signalAreaLoaded. Recheck availability, once per distinct chunk.
    private static List<BlockPos> signalChunks(Net net) {
        var chunks = new HashMap<Long, BlockPos>();
        for (var p : net.members) {
            for (int x = -2; x <= 2; x += 4) for (int z = -2; z <= 2; z += 4) {
                var corner = p.offset(x, 0, z);
                chunks.putIfAbsent(ChunkPos.asLong(corner), corner);
            }
            if (chunks.size() > MAX_CHECKS) break;
        }
        return List.copyOf(chunks.values());
    }

    /** Mirror refresh on one channel. Never call an unknown provider a second time from a menu. */
    private static int checkInput(ServerLevel level, Input input, int channel) {
        var at = input.at();
        var be = level.getBlockEntity(at);
        if (be instanceof CopperlineConduitEntity || StationChannels.of(be) != null) return 0;
        var state = level.getBlockState(at);
        if (state.getBlock() instanceof ChannelSwitchBlock)
            return be instanceof ChannelSwitchEntity panel && !panel.isRemoved() ? panel.level(channel) : -1;
        if (state.getBlock() instanceof ChannelSource) return -1;
        if (input.color() != channel) return 0;
        // A virtual output may occupy an air cell. Use the same query face as refresh.
        if (state.getBlock() instanceof RedAlloyWireBlock) {
            if (!(be instanceof RedAlloyWireEntity wire) || wire.isRemoved()) return -1;
            if (!wire.acceptsChannel(channel)) return 0;
        } else if (!state.is(Blocks.AIR) && !state.is(Blocks.CAVE_AIR) && !state.is(Blocks.VOID_AIR)
                && !state.is(Blocks.LEVER) && !state.is(Blocks.REDSTONE_BLOCK)
                && !(state.getBlock() instanceof LogicBlock)) return -1;
        return level.getSignal(at, input.target().getOpposite());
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

    /**
     * What a station sees on the network of the conduit beside it: per channel, the strongest source that is not the
     * station itself, written into {@code out} from {@code offset}. A network with no ports, no station driving and
     * nothing on is not read at all, so an idle station costs one lookup per face.
     */
    static void observe(ServerLevel l, BlockPos conduit, BlockPos station, boolean driving, byte[] out, int offset) {
        var net = net(l, conduit);
        if (driving || net.ports || net.live) refresh(l, net);
        long self = station.asLong();
        for (int ch = 0; ch < 16; ch++) {
            int other = net.firstStation[ch] == self ? net.second[ch] : net.first[ch];
            out[offset + ch] = (byte) Math.max(net.external[ch], other);
        }
    }

    /** The game time of the network's last refresh, for tests; {@link Long#MIN_VALUE} if never. */
    static long refreshedAt(ServerLevel l, BlockPos pos) {
        return net(l, pos).stamp;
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
                if (!l.isLoaded(at)) continue;
                var be = l.getBlockEntity(at);
                // A station drives all sixteen channels itself, below, whatever the port beside it says.
                if (be instanceof CopperlineConduitEntity || StationChannels.of(be) != null) continue;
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
        System.arraycopy(next, 0, net.external, 0, 16);
        stations(l, net);
        boolean live = false;
        for (int ch = 0; ch < 16; ch++) {
            next[ch] = Math.max(next[ch], net.first[ch]);
            live |= next[ch] > 0;
        }
        net.live = live;
        System.arraycopy(next, 0, net.levels, 0, 16);
        for (var p : net.members) {
            if (l.getBlockEntity(p) instanceof CopperlineConduitEntity c) c.emitChannels(next);
        }
    }

    /** Each station's drive, one source per station, kept as the strongest and runner-up level per channel. */
    private static void stations(ServerLevel l, Net net) {
        Arrays.fill(net.first, 0);
        Arrays.fill(net.second, 0);
        Arrays.fill(net.firstStation, Long.MIN_VALUE);
        if (net.stations.isEmpty()) return;
        var drives = new HashMap<Long, int[]>();
        for (int i = 0; i < net.stations.size(); i++) {
            var at = net.stations.get(i);
            var side = net.stationSides.get(i);
            if (!l.isLoaded(at)) continue;
            var channels = StationChannels.of(l.getBlockEntity(at));
            // The conduit may have closed this side since the network was built.
            if (channels == null || !(l.getBlockEntity(at.relative(side)) instanceof CopperlineConduitEntity c)
                    || c.isSideClosed(side.getOpposite())) continue;
            channels.contribute(channels.face(side), drives.computeIfAbsent(at.asLong(), k -> new int[16]));
        }
        for (var e : drives.entrySet()) {
            var levels = e.getValue();
            for (int ch = 0; ch < 16; ch++) {
                int v = levels[ch];
                if (v > net.first[ch]) {
                    net.second[ch] = net.first[ch];
                    net.first[ch] = v;
                    net.firstStation[ch] = e.getKey();
                } else if (v > net.second[ch]) net.second[ch] = v;
            }
        }
    }
}
