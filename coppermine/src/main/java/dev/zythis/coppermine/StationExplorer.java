package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.WeakHashMap;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** One viewer's bounded projection. No block targets, NBT or routes are accepted from the client. */
public final class StationExplorer {
    static final int MAX_NODES = 32, MAX_RULES = 24, MAX_HOPS = 64;
    private static final Direction[] SIDES = Direction.values();
    private static final WeakHashMap<MinecraftServer, Budget> BUDGETS = new WeakHashMap<>();
    private long nextScan;
    private int serial;
    private int supplyAttempt;
    private Snapshot received;
    StationExplorerSupply.Report supply;
    public StationExplorerSupply.Report receivedSupply() { return supply; }
    // A menu may open the Explorer more than once with the same page and rule.
    public StationExplorerSupply.Focus focus(int node, int rule) {
        supply = null;
        return new StationExplorerSupply.Focus(node, rule, ++supplyAttempt);
    }
    public final StationExplorerEdit edits = new StationExplorerEdit();

    // Server thread only. Discard excess work instead of building a queue of obsolete snapshots.
    private static final class Budget {
        int tick, scans;
        boolean allow(int now) {
            if (tick != now) { tick = now; scans = 0; }
            return scans++ < 4;
        }
    }

    public Request request(ProjectTableMenu menu, Direction branch, long cursor, int via, StationExplorerSupply.Focus focus) {
        received = null;
        if (focus == null) supply = null;
        return new Request(menu.containerId, ++serial, menu.front(), branch, cursor, via, focus);
    }

    public Snapshot received() { return received; }

    /** Zero cursor starts at the station. Otherwise renew the page (-1) or follow a marked conduit index. */
    public record Request(int menuId, int serial, Direction front, Direction branch, long cursor, int via,
                          StationExplorerSupply.Focus focus)
            implements CustomPacketPayload {
        Request(int menuId, int serial, Direction front, Direction branch, long cursor, int via) {
            this(menuId, serial, front, branch, cursor, via, null);
        }
        Request(int menuId, int serial, Direction front, Direction branch) {
            this(menuId, serial, front, branch, 0, -1);
        }
        static final Type<Request> TYPE = new Type<>(Copperline.id("station_explore"));
        static final StreamCodec<RegistryFriendlyByteBuf, Request> CODEC = StreamCodec.of(
            (b, r) -> {
                b.writeVarInt(r.menuId).writeInt(r.serial);
                b.writeEnum(r.front);
                b.writeEnum(r.branch);
                b.writeLong(r.cursor).writeByte(r.via);
                b.writeBoolean(r.focus != null);
                if (r.focus != null) StationExplorerSupply.Focus.CODEC.encode(b, r.focus);
            },
            b -> new Request(b.readVarInt(), b.readInt(), b.readEnum(Direction.class), b.readEnum(Direction.class),
                    b.readLong(), b.readByte(), b.readBoolean() ? StationExplorerSupply.Focus.CODEC.decode(b) : null));
        @Override public Type<Request> type() { return TYPE; }

        static void handle(Request r, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if (!(ctx.player() instanceof ServerPlayer player)
                        || !(player.containerMenu instanceof ProjectTableMenu menu) || menu.containerId != r.menuId) return;
                var level = player.serverLevel();
                // A delayed page retry must never interrupt an accepted exchange.
                if (menu.explorer.edits.upgrades.running() || menu.explorer.nextScan > level.getGameTime()) return;
                menu.explorer.nextScan = level.getGameTime() + 10;
                if (!menu.canExplore(player) || menu.front() != r.front) {
                    menu.explorer.edits.invalidate();
                    ctx.reply(new Snapshot(r, Scene.empty(Stop.UNAVAILABLE)));
                    return;
                }
                if (!allow(level.getServer())) {
                    menu.explorer.edits.cancelEdit();
                    ctx.reply(new Snapshot(r, Scene.empty(Stop.BUSY)));
                    return;
                }
                ctx.reply(menu.explorer.edits.open(player, menu, r, tracked(player)));
                var report = menu.explorer.edits.report();
                if (report != null) ctx.reply(report);
            });
        }
    }

    static boolean allow(MinecraftServer server) {
        return BUDGETS.computeIfAbsent(server, key -> new Budget()).allow(server.getTickCount());
    }

    static Predicate<BlockPos> tracked(ServerPlayer player) {
        return pos -> player.getChunkTrackingView().contains(pos.getX() >> 4, pos.getZ() >> 4)
                && !player.connection.chunkSender.isPending(ChunkPos.asLong(pos));
    }

    public enum Stop { COMPLETE, UNAVAILABLE, UNLOADED, LIMIT, DEPTH, BUSY, DISCONNECTED }
    public enum Kind { STATION, CONDUIT, ENDPOINT }
    public enum Filter {
        NONE, ALLOW, DENY, STOCK;
        private static final Filter[] VALUES = values();
        static Filter of(ConduitDomain domain, ConduitFilter filter) {
            boolean used = domain == ConduitDomain.ITEM && !filter.emptyItems()
                    || domain == ConduitDomain.FLUID && !filter.emptyFluids();
            return !used ? NONE : filter.deny ? DENY : filter.limit ? STOCK : ALLOW;
        }
    }

    /** A physical arm may address several different faces on the same machine. -1 means disabled. */
    public record Rule(Direction arm, ConduitDomain domain, Direction target, int number,
                       int insert, Filter inFilter, int extract, Filter outFilter, int priority,
                       boolean roundRobin, boolean routingBlocked) {
        private static final int ROUND_ROBIN = 1 << 4;
        private static final int ROUTING_BLOCKED = 1 << 5;

        private static boolean transport(ConduitDomain domain) {
            return domain == ConduitDomain.ITEM || domain == ConduitDomain.FLUID;
        }

        public boolean supportsRouting() { return extract >= 0 && transport(domain) && !routingBlocked; }

        static Rule of(Direction arm, ConduitPort port) {
            return of(arm, port, false);
        }

        static Rule of(Direction arm, ConduitPort port, boolean nozzleFeed) {
            boolean extract = port.extract && !(port.domain == ConduitDomain.REDSTONE && port.insert);
            boolean transfer = transport(port.domain);
            return new Rule(arm, port.domain, port.target, port.rule,
                    port.insert ? port.insertChannel : -1, Filter.of(port.domain, port.insertFilter),
                    extract ? port.extractChannel : -1, Filter.of(port.domain, port.extractFilter),
                    transfer && port.insert ? port.priority : 0, transfer && extract && port.roundRobin,
                    nozzleFeed && extract && port.domain == ConduitDomain.ITEM);
        }

        // Two bits per filter, then routing mode and availability. The receiver cursor stays server-side.
        private static void write(FriendlyByteBuf out, Rule rule) {
            out.writeEnum(rule.arm);
            out.writeEnum(rule.domain);
            out.writeEnum(rule.target);
            out.writeByte(rule.number).writeByte(rule.insert).writeByte(rule.extract);
            out.writeByte(rule.inFilter.ordinal() | rule.outFilter.ordinal() << 2
                    | (rule.roundRobin ? ROUND_ROBIN : 0) | (rule.routingBlocked ? ROUTING_BLOCKED : 0))
                    .writeByte(rule.priority);
        }

        private static Rule read(FriendlyByteBuf in) {
            var arm = in.readEnum(Direction.class);
            var domain = in.readEnum(ConduitDomain.class);
            var target = in.readEnum(Direction.class);
            int number = in.readByte(), insert = in.readByte(), extract = in.readByte();
            int flags = in.readUnsignedByte(), priority = in.readByte();
            boolean roundRobin = (flags & ROUND_ROBIN) != 0;
            boolean blocked = (flags & ROUTING_BLOCKED) != 0;
            if (flags > 63 || roundRobin && (extract < 0 || !transport(domain))
                    || blocked && (extract < 0 || domain != ConduitDomain.ITEM)
                    || priority < ConduitPort.MIN_PRIORITY || priority > ConduitPort.MAX_PRIORITY)
                throw new IllegalArgumentException("Invalid station rule settings");
            return new Rule(arm, domain, target, number, insert, Filter.VALUES[flags & 3],
                    extract, Filter.VALUES[(flags >>> 2) & 3], priority, roundRobin, blocked);
        }
    }

    public record Node(BlockPos offset, BlockState model, Kind kind, int links, int closed, int boundary,
                       List<Rule> rules, boolean clipped) {
        public Node { rules = List.copyOf(rules); }
        public boolean linked(Direction side) { return (links & bit(side)) != 0; }
        public boolean closed(Direction side) { return (closed & bit(side)) != 0; }
        public boolean boundary(Direction side) { return (boundary & bit(side)) != 0; }
    }

    /** Exits are conduits with neighbours omitted by the page budget. Never advertise denied arms as exits. */
    public record Scene(List<Node> nodes, Stop stop, int exits) {
        public Scene {
            nodes = List.copyOf(nodes);
            if (nodes.size() < MAX_NODES && exits >>> nodes.size() != 0)
                throw new IllegalArgumentException("Invalid station scene exits");
        }
        public Scene(List<Node> nodes, Stop stop) { this(nodes, stop, 0); }
        public boolean continued() { return !nodes.isEmpty() && nodes.getFirst().kind == Kind.CONDUIT; }
        static Scene empty(Stop stop) { return new Scene(List.of(), stop); }
        public Node at(BlockPos pos) {
            for (var node : nodes) if (node.offset.equals(pos)) return node;
            return null;
        }
    }

    /** One bit per visible rule. A maximum of 32 * (20 + 24 * 8) bytes plus the header. */
    public record Snapshot(Request request, Scene scene, long cursor, long view, List<Integer> editable)
            implements CustomPacketPayload {
        Snapshot(Request request, Scene scene) { this(request, scene, 0, 0, List.of()); }
        public Snapshot { editable = List.copyOf(editable); }
        public boolean canEdit(int node, int rule) {
            return view != 0 && node >= 0 && node < editable.size() && rule >= 0 && rule < MAX_RULES
                    && (editable.get(node) & (1 << rule)) != 0;
        }
        static final Type<Snapshot> TYPE = new Type<>(Copperline.id("station_scene"));
        static final StreamCodec<RegistryFriendlyByteBuf, Snapshot> CODEC = StreamCodec.of(
            (b, s) -> {
                Request.CODEC.encode(b, s.request);
                b.writeEnum(s.scene.stop);
                b.writeCollection(s.scene.nodes, (buf, node) -> {
                    buf.writeByte(node.offset.getX()).writeByte(node.offset.getY()).writeByte(node.offset.getZ());
                    buf.writeVarInt(Block.getId(node.model));
                    buf.writeEnum(node.kind);
                    buf.writeByte(node.links).writeByte(node.closed).writeByte(node.boundary).writeBoolean(node.clipped);
                    buf.writeCollection(node.rules, Rule::write);
                });
                b.writeInt(s.scene.exits).writeLong(s.cursor).writeLong(s.view);
                if (s.view != 0) for (int mask : s.editable) b.writeInt(mask);
            },
            b -> {
                var request = Request.CODEC.decode(b);
                var stop = b.readEnum(Stop.class);
                List<Node> nodes = b.readCollection(n -> bounded(n, MAX_NODES), buf -> {
                    var pos = new BlockPos(buf.readByte(), buf.readByte(), buf.readByte());
                    var model = Block.stateById(buf.readVarInt());
                    var kind = buf.readEnum(Kind.class);
                    int links = buf.readByte(), closed = buf.readByte(), boundary = buf.readByte();
                    boolean clipped = buf.readBoolean();
                    List<Rule> rules = buf.readCollection(n -> bounded(n, MAX_RULES), Rule::read);
                    return new Node(pos, model, kind, links, closed, boundary, rules, clipped);
                });
                int exits = b.readInt();
                long cursor = b.readLong(), view = b.readLong();
                var masks = new ArrayList<Integer>();
                if (view != 0) for (int i = 0; i < nodes.size(); i++) masks.add(b.readInt());
                return new Snapshot(request, new Scene(nodes, stop, exits), cursor, view, masks);
            });

        private static <T> ArrayList<T> bounded(int count, int max) {
            if (count < 0 || count > max) throw new IllegalArgumentException("Invalid station scene count");
            return new ArrayList<>(count);
        }

        @Override public Type<Snapshot> type() { return TYPE; }
        static void handle(Snapshot s, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if (ctx.player().containerMenu instanceof ProjectTableMenu menu
                        && menu.containerId == s.request.menuId && menu.explorer.serial == s.request.serial)
                    menu.explorer.received = s;
            });
        }
    }

    private static int bit(Direction side) { return 1 << side.ordinal(); }

    static boolean loaded(ServerLevel level, BlockPos pos) {
        // A ticket for a chunk still being prepared is insufficient. Never wait for it to become readable.
        return level.hasChunkAt(pos) && level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null;
    }

    static Stop access(ServerLevel level, BlockPos pos, Predicate<BlockPos> tracked, Predicate<BlockPos> permitted) {
        if (level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos) || !tracked.test(pos))
            return Stop.UNAVAILABLE;
        if (!loaded(level, pos)) return Stop.UNLOADED;
        return permitted.test(pos) ? Stop.COMPLETE : Stop.UNAVAILABLE;
    }

    // Expose orientation, never inventory-dependent properties such as fullness, power or machine progress.
    private static BlockState model(BlockState state) {
        var safe = state.getBlock().defaultBlockState();
        for (var property : List.of(BlockStateProperties.FACING, BlockStateProperties.HORIZONTAL_FACING))
            if (state.hasProperty(property)) safe = safe.setValue(property, state.getValue(property));
        if (state.hasProperty(BlockStateProperties.AXIS))
            safe = safe.setValue(BlockStateProperties.AXIS, state.getValue(BlockStateProperties.AXIS));
        return safe;
    }

    /** Extend the path using only reciprocal links in the previous projection. Keep the last conduit on
     * both pages so that even a machine just outside the node budget has its rule card. */
    static List<BlockPos> follow(List<BlockPos> path, Scene scene, int via) {
        if (via < 0 || via >= scene.nodes.size() || (scene.exits & (1 << via)) == 0) return List.of();
        var target = scene.nodes.get(via);
        var start = scene.at(path.getLast());
        if (start == null || target == start || target.kind != Kind.CONDUIT) return List.of();
        var parent = new HashMap<BlockPos, BlockPos>();
        var queue = new ArrayList<Node>();
        queue.add(start);
        parent.put(start.offset, start.offset);
        for (int i = 0; i < queue.size(); i++) {
            var node = queue.get(i);
            if (node == target) {
                var result = new ArrayList<>(path);
                for (var p = node.offset; !p.equals(start.offset); p = parent.get(p))
                    result.add(path.size(), p);
                return result.size() < MAX_HOPS ? List.copyOf(result) : List.of();
            }
            for (var side : SIDES) {
                if (!node.linked(side)) continue;
                var next = scene.at(node.offset.relative(side));
                if (next != null && next.kind == Kind.CONDUIT && next.linked(side.getOpposite())
                        && parent.putIfAbsent(next.offset, node.offset) == null) queue.add(next);
            }
        }
        return List.of();
    }

    static Scene scan(ServerLevel level, BlockPos station, Direction branch,
                      Predicate<BlockPos> tracked, Predicate<BlockPos> permitted) {
        return scan(level, station, List.of(BlockPos.ZERO.relative(branch)), tracked, permitted, null);
    }

    static boolean open(CopperlineConduitEntity conduit, Direction side) {
        return !conduit.isRemoved() && !conduit.isSideClosed(side)
                && CopperlineConduitBlock.connected(conduit.getBlockState(), side);
    }

    /** Verify the hidden prefix first, then walk one bounded page. Never cross a machine or wireless link. */
    static Scene scan(ServerLevel level, BlockPos station, List<BlockPos> path,
                      Predicate<BlockPos> tracked, Predicate<BlockPos> permitted, ServerPlayer viewer) {
        var host = access(level, station, tracked, permitted);
        if (host != Stop.COMPLETE) return Scene.empty(host);
        boolean continued = path.size() > 1;
        var hidden = new HashSet<BlockPos>();
        var first = station;
        CopperlineConduitEntity root = null;
        for (var offset : path) {
            var pos = station.offset(offset);
            var stop = access(level, pos, tracked, permitted);
            if (stop != Stop.COMPLETE) return Scene.empty(stop);
            var step = Direction.fromDelta(pos.getX() - first.getX(), pos.getY() - first.getY(), pos.getZ() - first.getZ());
            if (step == null || root != null && !open(root, step)
                    || !(level.getBlockEntity(pos) instanceof CopperlineConduitEntity conduit)
                    || !open(conduit, step.getOpposite())) return Scene.empty(Stop.DISCONNECTED);
            if (continued) hidden.add(first);
            first = pos;
            root = conduit;
        }

        var nodes = new ArrayList<Node>();
        var distance = new HashMap<BlockPos, Integer>();
        if (!continued) {
            var exit = path.getFirst();
            var branch = Direction.fromDelta(exit.getX(), exit.getY(), exit.getZ());
            nodes.add(new Node(BlockPos.ZERO, model(level.getBlockState(station)), Kind.STATION,
                    bit(branch), 0, 0, List.of(), false));
            distance.put(station, 0);
        }
        distance.put(first, path.size());
        var queue = new ArrayList<CopperlineConduitEntity>();
        queue.add(root);
        var stop = Stop.COMPLETE;
        int exits = 0;
        for (int i = 0; i < queue.size(); i++) {
            var conduit = queue.get(i);
            var pos = conduit.getBlockPos();
            int depth = distance.get(pos);
            var state = conduit.getBlockState();
            var shape = state.getBlock().defaultBlockState();
            var rules = new ArrayList<Rule>();
            boolean clipped = false, more = false;
            int links = 0, closed = 0, boundary = 0;
            for (var arm : SIDES) {
                if (conduit.isSideClosed(arm)) { closed |= bit(arm); continue; }
                if (!CopperlineConduitBlock.connected(state, arm)) continue;
                var next = pos.relative(arm);
                if (hidden.contains(next)) { boundary |= bit(arm); continue; }
                if (next.equals(station) && conduit != root) continue;
                // The final contact counts, even when a different arm reached that machine earlier.
                boolean seen = distance.containsKey(next);
                var end = Stop.COMPLETE;
                if (depth >= MAX_HOPS && !(seen && level.getBlockState(next).getBlock() instanceof CopperlineConduitBlock))
                    end = Stop.DEPTH;
                else if (!seen) {
                    end = access(level, next, tracked, permitted);
                    if (end == Stop.COMPLETE && distance.size() >= MAX_NODES) end = Stop.LIMIT;
                }
                if (end != Stop.COMPLETE) {
                    if (end == Stop.LIMIT) more = true;
                    boundary |= bit(arm);
                    if (stop.ordinal() < end.ordinal()) stop = end;
                    continue;
                }
                var other = level.getBlockState(next);
                if (other.isAir()) continue;
                if (other.getBlock() instanceof CopperlineConduitBlock) {
                    var reverse = arm.getOpposite();
                    if (!(level.getBlockEntity(next) instanceof CopperlineConduitEntity peer)
                            || peer.isSideClosed(reverse) || !CopperlineConduitBlock.connected(other, reverse)) continue;
                    if (distance.putIfAbsent(next, depth + 1) == null) queue.add(peer);
                } else {
                    if (distance.putIfAbsent(next, depth + 1) == null)
                        nodes.add(new Node(next.subtract(station), model(other), Kind.ENDPOINT, 0, 0, 0, List.of(), false));
                    // Only the owner can edit this feed. Don't advertise a hidden fitting to anyone else.
                    var opposite = conduit.fittings.get(arm.getOpposite());
                    boolean feed = viewer != null && opposite != null && opposite.eject && opposite.ownedBy(viewer);
                    for (var domain : CopperlineConduitEntity.PORTS) {
                        for (var port : conduit.routes(domain, arm)) {
                            if (!port.active()) continue;
                            if (rules.size() == MAX_RULES) { clipped = true; break; }
                            rules.add(Rule.of(arm, port, feed));
                        }
                    }
                }
                links |= bit(arm);
                var property = CopperlineConduitBlock.ARM_BY_DIR.get(arm);
                shape = shape.setValue(property, state.getValue(property));
            }
            var facade = conduit.facade();
            int index = continued && conduit == root ? 0 : nodes.size();
            if (more) exits |= 1 << index;
            nodes.add(index, new Node(pos.subtract(station), facade == null ? shape : model(facade),
                    Kind.CONDUIT, links, closed, boundary, rules, clipped));
        }
        return new Scene(nodes, stop, exits);
    }
}
