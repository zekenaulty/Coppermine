package dev.zythis.coppermine;

import dev.zythis.coppermine.ConduitObservation.Endpoint;
import dev.zythis.coppermine.StationExplorer.*;
import dev.zythis.coppermine.StationExplorerEdit.Identity;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** One opt-in reading attached to a station's current physical view. No routing or inventory queries. */
public final class StationExplorerSupply {
    private static final int TICKS = 100, MAX_SOURCES = 16;

    /** Indices in an already authorized snapshot, never client coordinates. Attempt distinguishes replays. */
    public record Focus(int node, int rule, int attempt) {
        static final StreamCodec<RegistryFriendlyByteBuf, Focus> CODEC = StreamCodec.of(
                (b, f) -> b.writeByte(f.node).writeByte(f.rule).writeInt(f.attempt),
                b -> new Focus(b.readByte(), b.readByte(), b.readInt()));
    }

    /** Only aggregates for the named sources. Never send a stack, absolute address or competing destination. */
    public record Row(BlockPos offset, Direction arm, Direction target, int number, int channel, int pulses,
                      int signalBlocked, int deferred, int unavailable, int empty, int excluded, int noRoute, int limit,
                      int offered, int attempted, int accepted, int elsewhere, int fullPulses, int receiverExcluded, int refused) {
        static Row of(BlockPos origin, ConduitObservation.Flow flow) {
            var e = flow.source();
            return new Row(e.conduit().subtract(origin), e.arm(), e.target(), e.rule(), e.channel(),
                    flow.pulses(), flow.signalBlocked(), flow.deferred(), flow.unavailable(), flow.empty(), flow.excluded(),
                    flow.noRoute(), flow.limit(), flow.offered(), flow.attempted(), flow.accepted(), flow.elsewhere(),
                    flow.fullPulses(), flow.receiverExcluded(), flow.refused());
        }

        private void write(FriendlyByteBuf b) {
            b.writeByte(offset.getX()).writeByte(offset.getY()).writeByte(offset.getZ());
            b.writeEnum(arm);
            b.writeEnum(target);
            b.writeByte(number).writeByte(channel);
            b.writeInt(pulses).writeInt(signalBlocked).writeInt(deferred).writeInt(unavailable).writeInt(empty).writeInt(excluded)
                    .writeInt(noRoute).writeInt(limit).writeInt(offered).writeInt(attempted).writeInt(accepted)
                    .writeInt(elsewhere).writeInt(fullPulses).writeInt(receiverExcluded).writeInt(refused);
        }

        private static Row read(FriendlyByteBuf b) {
            return new Row(new BlockPos(b.readByte(), b.readByte(), b.readByte()), b.readEnum(Direction.class),
                    b.readEnum(Direction.class), b.readByte(), b.readByte(), b.readInt(), b.readInt(), b.readInt(),
                    b.readInt(), b.readInt(), b.readInt(), b.readInt(), b.readInt(), b.readInt(), b.readInt(),
                    b.readInt(), b.readInt(), b.readInt(), b.readInt(), b.readInt());
        }
    }

    /** A source's budget includes other receivers. Silence alone never identifies a bottleneck. */
    public static String finding(Row r, int input, boolean complete) {
        if (r.channel() != input) return "mismatch";
        if (r.pulses() == 0) return "quiet";
        boolean full = complete && r.pulses() >= 2 && r.fullPulses() == r.pulses() && r.limit() > 0
                && (long) r.accepted() + r.elsewhere() == r.limit();
        // An input can reject a byproduct and still take every available unit of the budget.
        if (full && r.elsewhere() == 0) return "limit";
        // A fallback receiver can consume a full batch after this input refused it.
        if (r.receiverExcluded() > 0) return "receiver_filter";
        if (r.refused() > 0) return "refused";
        if (full) return "shared_limit";
        if (r.deferred() > 0) return "deferred";
        if (r.signalBlocked() > 0) return "signal";
        if (r.excluded() > 0) return "source_filter";
        if (r.unavailable() > 0) return "unavailable";
        if (r.empty() > 0) return "empty";
        if (r.noRoute() > 0) return "route";
        if (r.elsewhere() > 0) return "shared";
        return r.accepted() > 0 ? "arrived" : "unknown";
    }

    /** Closing a specific reading needs no scan. A delayed close must never cancel Again. */
    public record Cancel(int menuId, long cursor, Focus focus) implements CustomPacketPayload {
        static final Type<Cancel> TYPE = new Type<>(Copperline.id("station_supply_cancel"));
        static final StreamCodec<RegistryFriendlyByteBuf, Cancel> CODEC = StreamCodec.of(
                (b, c) -> {
                    b.writeVarInt(c.menuId).writeLong(c.cursor);
                    Focus.CODEC.encode(b, c.focus);
                },
                b -> new Cancel(b.readVarInt(), b.readLong(), Focus.CODEC.decode(b)));

        @Override public Type<Cancel> type() { return TYPE; }
        static void handle(Cancel c, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if (ctx.player().containerMenu instanceof ProjectTableMenu menu && menu.containerId == c.menuId)
                    menu.explorer.edits.cancelSupply(c);
            });
        }
    }

    public enum Status { AVAILABLE, BUSY, INACTIVE, CHANGED }

    /** At most 16 × 67 bytes plus header, separate from the scene packet. */
    public record Report(int menuId, long cursor, Focus focus, int ticks, boolean complete, boolean partial,
                         Status status, List<Row> sources) implements CustomPacketPayload {
        public Report {
            sources = List.copyOf(sources);
            if (sources.size() > MAX_SOURCES || ticks < 0 || ticks > TICKS)
                throw new IllegalArgumentException("Invalid station supply counts");
        }

        static final Type<Report> TYPE = new Type<>(Copperline.id("station_supply"));
        static final StreamCodec<RegistryFriendlyByteBuf, Report> CODEC = StreamCodec.of(
                (b, r) -> {
                    b.writeVarInt(r.menuId).writeLong(r.cursor);
                    Focus.CODEC.encode(b, r.focus);
                    b.writeByte(r.ticks).writeBoolean(r.complete).writeBoolean(r.partial).writeEnum(r.status);
                    b.writeCollection(r.sources, (buf, row) -> row.write(buf));
                },
                b -> new Report(b.readVarInt(), b.readLong(), Focus.CODEC.decode(b), b.readUnsignedByte(),
                        b.readBoolean(), b.readBoolean(), b.readEnum(Status.class), b.readCollection(n -> {
                            if (n < 0 || n > MAX_SOURCES) throw new IllegalArgumentException("Invalid supply length");
                            return new ArrayList<>(n);
                        }, Row::read)));

        @Override public Type<Report> type() { return TYPE; }

        static void handle(Report r, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if (ctx.player().containerMenu instanceof ProjectTableMenu menu && menu.containerId == r.menuId)
                    menu.explorer.supply = r;
            });
        }
    }

    // The only sources retained across a page turn are extract rules actually shown on path conduits.
    // Store no machine/level references here. Recheck the off-screen contacts on every reporting read.
    private List<Endpoint> earlier = List.of();
    private List<Endpoint> watched = List.of();
    private List<Identity> machines = List.of();
    private ConduitObservation.Window window;
    private Report report;

    Report report() { return report; }

    void cancel(Cancel c) {
        if (report != null && c.menuId == report.menuId && c.cursor == report.cursor && c.focus.equals(report.focus))
            stop();
    }

    void stop() {
        if (window != null) window.close();
        window = null;
        report = null;
        watched = List.of();
        machines = List.of();
    }

    void reset() {
        stop();
        earlier = List.of();
    }

    private static Endpoint endpoint(BlockPos origin, Node node, Rule rule, int channel) {
        if (node.kind() != Kind.CONDUIT || rule.domain() != ConduitDomain.ITEM || channel < 0 || channel > 15
                || rule.number() < 0 || rule.number() > 15) return null;
        return new Endpoint(origin.offset(node.offset()), rule.arm(), rule.target(), rule.number(), channel);
    }

    private static Endpoint selected(BlockPos origin, Scene scene, Focus f) {
        if (f.node < 0 || f.node >= scene.nodes().size()) return null;
        var node = scene.nodes().get(f.node);
        if (f.rule < 0 || f.rule >= node.rules().size()) return null;
        var rule = node.rules().get(f.rule);
        return endpoint(origin, node, rule, rule.insert());
    }

    private void carry(BlockPos origin, Scene previous, List<BlockPos> path) {
        var held = new ArrayList<>(earlier);
        // The last conduit is still visible on the destination page.
        for (var node : previous.nodes()) {
            if (held.size() >= MAX_SOURCES) break;
            if (node.offset().equals(path.getLast()) || !path.contains(node.offset())) continue;
            for (var rule : node.rules()) {
                var e = endpoint(origin, node, rule, rule.extract());
                if (e != null && !held.contains(e)) held.add(e);
                if (held.size() == MAX_SOURCES) break;
            }
        }
        earlier = List.copyOf(held);
    }

    private static BlockPos machine(Endpoint e) { return e.conduit().relative(e.arm()); }

    private static boolean usable(ServerLevel level, Endpoint e) {
        if (!(level.getBlockEntity(e.conduit()) instanceof CopperlineConduitEntity pipe)) return false;
        return pipe.supportsDomain(ConduitDomain.ITEM) && !pipe.fitted(e.arm()) && !pipe.isSideClosed(e.arm())
                && CopperlineConduitBlock.connected(pipe.getBlockState(), e.arm());
    }

    private static boolean stillVisible(ServerPlayer player, Endpoint e, Predicate<BlockPos> tracked) {
        var level = player.serverLevel();
        // The conduit itself belongs to the revalidated prefix. Its machine may now be outside tracking.
        if (StationExplorer.access(level, machine(e), tracked,
                pos -> Copperline.canUse(player, pos, InteractionHand.MAIN_HAND)) != Stop.COMPLETE) return false;
        var state = level.getBlockState(machine(e));
        if (state.isAir() || state.getBlock() instanceof CopperlineConduitBlock || !usable(level, e)
                || !(level.getBlockEntity(e.conduit()) instanceof CopperlineConduitEntity pipe)) return false;
        for (var port : pipe.routes(ConduitDomain.ITEM, e.arm())) {
            if (port.extract && port.rule == e.rule() && port.target == e.target() && port.extractChannel == e.channel())
                return true;
        }
        return false;
    }

    private boolean unchanged(List<Endpoint> sources, List<Identity> identities) {
        if (!watched.equals(sources)) return false;
        for (int i = 0; i < machines.size(); i++) if (!machines.get(i).matches(identities.get(i))) return false;
        return true;
    }

    void update(ServerPlayer player, BlockPos origin, Predicate<BlockPos> tracked, Snapshot previous,
                Snapshot page, List<BlockPos> path) {
        var request = page.request();
        var f = request.focus();
        if (!page.scene().continued()) earlier = List.of();
        else if (previous != null && request.via() >= 0 && request.cursor() == previous.cursor())
            carry(origin, previous.scene(), path);
        if (f == null || f.attempt <= 0 || request.via() != -1 || page.cursor() != request.cursor()) {
            stop();
            return;
        }
        var receiver = selected(origin, page.scene(), f);
        var level = player.serverLevel();
        if (receiver == null) {
            stop();
            return;
        }
        if (!usable(level, receiver)) {
            // A world fitting can displace a configured item rule on a visible, permitted arm.
            stop();
            report = new Report(request.menuId(), page.cursor(), f, 0, false, true, Status.INACTIVE, List.of());
            return;
        }

        boolean partial = page.scene().continued() || page.scene().stop() != Stop.COMPLETE;
        // Filter before applying the cap. A receiver with many reverse rules must not hide a real source.
        var sources = new ArrayList<Endpoint>();
        var identities = new ArrayList<Identity>();
        Predicate<Endpoint> admit = e -> {
            if (e == null || machine(e).equals(machine(receiver)) || sources.contains(e) || !usable(level, e))
                return true;
            if (sources.size() == MAX_SOURCES) return false;
            var pos = machine(e);
            var be = level.getBlockEntity(pos);
            if (be == null ? level.getBlockState(pos).hasBlockEntity() : be.isRemoved()) return false;
            sources.add(e);
            identities.add(Identity.of(level, pos, be));
            return true;
        };
        for (var node : page.scene().nodes()) {
            if (node.clipped()) partial = true;
            for (var rule : node.rules()) {
                if (!admit.test(endpoint(origin, node, rule, rule.extract()))) partial = true;
                if (partial && sources.size() >= MAX_SOURCES) break;
            }
            if (partial && sources.size() >= MAX_SOURCES) break;
        }
        for (var e : earlier) {
            if (sources.size() >= MAX_SOURCES) break;
            if (stillVisible(player, e, tracked)) admit.test(e);
        }
        boolean continuing = report != null && report.cursor == page.cursor() && report.focus.equals(f);
        // Earlier machines are outside the page identity. Never restart or reassign this attempt
        // after a replacement, even if its position, source key and projection still match.
        if (continuing && (report.status == Status.CHANGED || !unchanged(sources, identities))) {
            stop();
            report = new Report(request.menuId(), page.cursor(), f, 0, false, true, Status.CHANGED, List.of());
            return;
        }
        if (!continuing) {
            stop();
            watched = List.copyOf(sources);
            machines = List.copyOf(identities);
            if (!watched.isEmpty()) window = ConduitObservation.watch(level, receiver, watched, TICKS);
        }
        var reading = window == null ? null : window.read(level);
        if (reading == null) {
            report = new Report(request.menuId(), page.cursor(), f, 0, false, partial,
                    watched.isEmpty() ? Status.AVAILABLE : Status.BUSY, List.of());
            return;
        }
        var rows = reading.sources().stream().map(flow -> Row.of(origin, flow)).toList();
        report = new Report(request.menuId(), page.cursor(), f, reading.ticks(), reading.complete(),
                partial || rows.size() != watched.size(), Status.AVAILABLE, rows);
    }
}
