package dev.zythis.coppermine;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.ObjIntConsumer;
import net.minecraft.world.item.Item;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;

/**
 * Short, server-thread-only readings of scheduled item pulls. The station owns authorization and
 * validates the endpoint identities before exposing a reading. Neither stacks nor handlers are retained.
 */
final class ConduitObservation {
    private static final int MAX_WINDOWS = 16, MAX_SOURCES = 16, MAX_TICKS = 200;
    private static final Map<ServerLevel, Book> ACTIVE = new WeakHashMap<>();

    private ConduitObservation() {}

    record Endpoint(BlockPos conduit, Direction arm, Direction target, int rule, int channel) {
        Endpoint {
            conduit = conduit.immutable();
            if (arm == null || target == null || rule < 0 || rule >= 16 || channel < 0 || channel >= 16)
                throw new IllegalArgumentException("Invalid item endpoint");
        }

        boolean matches(ConduitRoutes.Receiver receiver, int transferChannel) {
            return channel == transferChannel && arm == receiver.face() && conduit.equals(receiver.conduit())
                    && target == receiver.port().target && rule == receiver.port().rule;
        }
    }

    /** Counts are pulses, except limit through elsewhere (items) and the final two (target offers). */
    record Flow(Endpoint source, int pulses, int signalBlocked, int deferred, int unavailable,
                int empty, int excluded, int noRoute, int limit, int offered,
                int attempted, int accepted, int elsewhere, int fullPulses,
                int receiverExcluded, int refused) {}

    record Reading(int ticks, boolean complete, List<Flow> sources) {}

    /** Begin on the next game tick. Decline excess work instead of evicting an active viewer. */
    static Window watch(ServerLevel level, Endpoint receiver, List<Endpoint> sources, int ticks) {
        return ticks < 1 || ticks > MAX_TICKS ? null : collect(level, receiver, sources, ticks);
    }

    /** A slow press needs four strokes for one table order. Same constant space and shared slot cap. */
    static Window watchShipment(ServerLevel level, Endpoint receiver, List<Endpoint> sources) {
        return collect(level, receiver, sources, 1200);
    }

    private static Window collect(ServerLevel level, Endpoint receiver, List<Endpoint> sources, int ticks) {
        if (receiver == null || sources.isEmpty() || sources.size() > MAX_SOURCES
                || sources.stream().anyMatch(java.util.Objects::isNull)
                || sources.stream().distinct().count() != sources.size()) return null;
        long now = level.getGameTime();
        var book = ACTIVE.computeIfAbsent(level, ignored -> new Book());
        book.expire(now);
        if (book.windows.size() >= MAX_WINDOWS) return null;
        var window = new Window(level, receiver, sources, now, ticks);
        book.windows.add(window);
        book.index(window);
        return window;
    }

    static final class Window implements AutoCloseable {
        private final WeakReference<ServerLevel> owner;
        private final long opened;
        private final int length;
        private final List<Counter> counters;

        private Window(ServerLevel level, Endpoint receiver, List<Endpoint> sources, long now, int ticks) {
            owner = new WeakReference<>(level);
            opened = now;
            length = ticks;
            counters = sources.stream().map(source -> new Counter(source, receiver, now)).toList();
        }

        // Internal, synchronous recipe boundary only. The aggregate UI still reads whole ticks.
        void onAccepted(ObjIntConsumer<Item> listener) {
            for (var counter : counters) counter.listener = listener;
        }

        /** Only report whole ticks, even if the caller runs after some conduits and before others. */
        Reading read(ServerLevel level) {
            if (level == null || owner.get() != level) return null;
            long now = level.getGameTime();
            int ticks = Math.clamp(now - opened - 1, 0, length);
            return new Reading(ticks, ticks == length, counters.stream().map(c -> c.read(now)).toList());
        }

        @Override public void close() {
            var level = owner.get();
            owner.clear();
            if (level == null) return;
            var book = ACTIVE.get(level);
            if (book == null) return;
            if (book.windows.remove(this)) book.rebuild();
            if (book.windows.isEmpty()) ACTIVE.remove(level);
        }
    }

    /** Bounded by active views. No strong reference back to the level, even for abandoned windows. */
    private static final class Book {
        final List<Window> windows = new ArrayList<>();
        final Map<Endpoint, List<Counter>> sources = new HashMap<>();
        long checked = Long.MIN_VALUE;

        void index(Window w) {
            for (var c : w.counters) sources.computeIfAbsent(c.source, k -> new ArrayList<>()).add(c);
        }

        void rebuild() {
            sources.clear();
            windows.forEach(this::index);
        }

        void expire(long now) {
            if (checked == now) return;
            checked = now;
            if (windows.removeIf(w -> now > w.opened + w.length)) rebuild();
        }
    }

    private static final class Counter {
        final Endpoint source, receiver;
        final long opened;
        long last;
        Flow prior;
        ObjIntConsumer<Item> listener;
        int pulses, signalBlocked, deferred, unavailable, empty, excluded, noRoute, limit, offered,
                attempted, accepted, elsewhere, fullPulses, receiverExcluded, refused;

        Counter(Endpoint source, Endpoint receiver, long opened) {
            this.source = source;
            this.receiver = receiver;
            this.opened = opened;
            last = Long.MIN_VALUE;
        }

        Flow read(long now) {
            return last == now ? prior : new Flow(source, pulses, signalBlocked, deferred, unavailable, empty,
                    excluded, noRoute, limit, offered, attempted, accepted, elsewhere, fullPulses,
                    receiverExcluded, refused);
        }
    }

    /** One transient collector for a watched source. No bookkeeping allocated for an unwatched level. */
    static Pulse begin(ServerLevel level, BlockPos conduit, Direction arm, ConduitPort port, boolean enabled) {
        if (ACTIVE.isEmpty()) return null;
        var book = ACTIVE.get(level);
        if (book == null) return null;
        long now = level.getGameTime();
        book.expire(now);
        if (book.windows.isEmpty()) {
            ACTIVE.remove(level);
            return null;
        }
        var counters = book.sources.get(new Endpoint(conduit, arm, port.target, port.rule, port.extractChannel));
        if (counters == null) return null;
        Pulse pulse = null;
        for (var c : counters) {
            if (now <= c.opened) continue;
            if (c.last != now) {
                c.prior = c.read(now);
                c.last = now;
            }
            c.pulses++;
            if (!enabled) {
                c.signalBlocked++;
                continue;
            }
            if (pulse == null) pulse = new Pulse();
            pulse.counters.add(c);
        }
        return pulse;
    }

    static final class Pulse {
        private final List<Counter> counters = new ArrayList<>();
        boolean stock;
        int offered;

        /** This enabled rule was due but had no turn. Its stock and route are unknown. */
        void defer() {
            for (var c : counters) c.deferred++;
        }

        void offer(ConduitRoutes.Receiver receiver, int room, int simulated, int moved) {
            offer(receiver, room, simulated, moved, null);
        }

        void offer(ConduitRoutes.Receiver receiver, int room, int simulated, int moved, Item item) {
            for (var c : counters) {
                if (c.receiver.matches(receiver, c.source.channel())) {
                    if (room == 0) c.receiverExcluded++;
                    else {
                        c.attempted += room;
                        if (simulated <= 0 || moved == 0) c.refused++;
                        if (moved > 0) {
                            c.accepted += moved;
                            if (c.listener != null && item != null) c.listener.accept(item, moved);
                        }
                    }
                } else if (moved > 0) c.elsewhere += moved;
            }
        }

        void finish(int batch, int moved, boolean available, boolean routes) {
            for (var c : counters) {
                c.limit += batch;
                c.offered += offered;
                if (!available) c.unavailable++;
                else if (!stock) c.empty++;
                else if (offered == 0) c.excluded++;
                else if (!routes) c.noRoute++;
                if (batch > 0 && moved == batch) c.fullPulses++;
            }
        }
    }
}
