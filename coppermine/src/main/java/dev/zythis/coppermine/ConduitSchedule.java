package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;

/** One physical arm and transport. Rebuild only on setting changes or load, never on traffic. */
final class ConduitSchedule {
    private final List<Channel> channels = new ArrayList<>();
    private final ConduitDomain domain;
    // A fast fallback in one color can otherwise take every turn when its slower sibling isn't due.
    // Separate the coincident opportunities only where a color actually mixes polling intervals.
    private List<Channel> tens, twenties;

    private ConduitSchedule(ConduitDomain domain) { this.domain = domain; }

    /** An equivalent copy keeps its address for editing and observation, but gets no extra attempt. */
    private static final class Rule {
        final ConduitPort port;
        final List<ConduitPort> copies = new ArrayList<>();

        Rule(ConduitPort port) { this.port = port; }

        boolean samePull(ConduitPort other) {
            if (port.target != other.target || port.speed != other.speed || port.control != other.control) return false;
            if ((port.control == ConduitPort.Control.WITH_SIGNAL || port.control == ConduitPort.Control.WITHOUT_SIGNAL)
                    && port.signalChannel != other.signalChannel) return false;
            return port.domain == ConduitDomain.ENERGY || (port.selfFeed == other.selfFeed
                    && port.roundRobin == other.roundRobin && port.extractFilter.equivalent(other.extractFilter, port.domain));
        }

        int move(ServerLevel level, CopperlineConduitEntity node, Direction side, long time, int remaining) {
            boolean item = port.domain == ConduitDomain.ITEM;
            if (item && Math.floorMod(time, port.itemInterval()) != 0) return 0;
            boolean enabled = node.allows(level, port);
            ConduitObservation.Pulse pulse = null;
            if (item) {
                pulse = ConduitObservation.begin(level, node.getBlockPos(), side, port, enabled);
                for (int i = 0; i < copies.size(); i++) {
                    var duplicate = ConduitObservation.begin(level, node.getBlockPos(), side, copies.get(i), enabled);
                    if (duplicate != null) duplicate.defer();
                }
            }
            if (!enabled) return 0;
            if (remaining == 0) {
                if (pulse != null) pulse.defer();
                return 0;
            }
            return switch (port.domain) {
                case ITEM -> ConduitTransfer.items(level, node, side, port, pulse, Math.min(remaining, port.itemBatch()));
                case FLUID -> ConduitTransfer.fluids(level, node, side, port,
                        Math.min(remaining, port.rate() * ConduitPort.FLUID_INTERVAL));
                case ENERGY -> ConduitTransfer.energy(level, node, side, port);
                default -> throw new IllegalStateException("Unsupported extraction domain");
            };
        }

        void remember(int channelRank, int ruleRank, int cursor) {
            port.channelRank = channelRank;
            port.ruleRank = ruleRank;
            port.cursor = cursor;
            for (int i = 0; i < copies.size(); i++) {
                var copy = copies.get(i);
                copy.channelRank = channelRank;
                copy.ruleRank = ruleRank;
                copy.cursor = cursor;
            }
        }
    }

    private static final class Channel {
        final int id;
        final List<Rule> rules = new ArrayList<>();
        int rank;
        int cursor;

        Channel(int id) { this.id = id; }

        void add(ConduitPort p) {
            if (rules.isEmpty()) {
                cursor = p.cursor;
                rank = p.channelRank;
            }
            for (var r : rules) {
                if (r.samePull(p)) {
                    r.port.ruleRank = Math.max(r.port.ruleRank, p.ruleRank);
                    r.copies.add(p);
                    return;
                }
            }
            rules.add(new Rule(p));
        }

        /** The previous schedule owns the destination's turns even if a paste recreated its ports. */
        void restore(Channel previous) {
            cursor = previous.cursor;
            rank = previous.rank;
            for (var rule : rules) {
                int place = 0;
                for (int i = 0; i < previous.rules.size(); i++) {
                    var old = previous.rules.get(i);
                    if (old.port.target == rule.port.target && old.port.rule == rule.port.rule
                            || old.samePull(rule.port)) place = i;
                }
                rule.port.ruleRank = place;
            }
        }

        boolean mixesAt(int interval) {
            boolean due = false, faster = false;
            for (var rule : rules) {
                int t = rule.port.itemInterval();
                if (t == interval) due = true;
                if (t < interval) faster = true;
            }
            return due && faster;
        }

        int move(ServerLevel level, CopperlineConduitEntity node, Direction side, long time, int remaining) {
            int moved = 0, winner = -1;
            for (int i = 0; i < rules.size(); i++) {
                var rule = rules.get(i);
                int n = rule.move(level, node, side, time, moved == 0 ? remaining : 0);
                if (n > 0) {
                    moved = n;
                    if (rule.port.roundRobin) cursor = rule.port.cursor;
                    winner = i;
                }
            }
            if (winner >= 0 && winner < rules.size() - 1) rules.add(rules.remove(winner));
            return moved;
        }

        void remember() {
            for (int j = 0; j < rules.size(); j++) rules.get(j).remember(rank, j, cursor);
        }
    }

    /** Build one queue per channel, retaining only the ordering encoded on the live ports. */
    static boolean configure(List<ConduitPort> ports) {
        var primary = ports.getFirst();
        ConduitSchedule schedule = null;
        for (var p : ports) {
            if (!p.extract) continue;
            if (schedule == null) schedule = new ConduitSchedule(primary.domain);
            int color = primary.domain == ConduitDomain.ENERGY ? 0 : p.extractChannel;
            var channel = schedule.find(color);
            if (channel == null) {
                channel = new Channel(color);
                schedule.channels.add(channel);
            }
            channel.add(p);
        }
        var previous = primary.schedule;
        primary.schedule = schedule;
        if (schedule == null) return false;
        boolean ten = false, twenty = false;
        for (var channel : schedule.channels) {
            var old = previous == null ? null : previous.find(channel.id);
            if (old != null) channel.restore(old);
            channel.rules.sort(Comparator.comparingInt(r -> r.port.ruleRank));
            channel.remember();
            if (primary.domain == ConduitDomain.ITEM) {
                ten |= channel.mixesAt(10);
                twenty |= channel.mixesAt(20);
            }
        }
        // Each order has at most 16 entries, so three four-bit ranks suffice per color.
        schedule.channels.sort(Comparator.comparingInt(c -> c.rank & 15));
        if (ten) schedule.tens = schedule.order(4);
        if (twenty) schedule.twenties = schedule.order(8);
        return true;
    }

    private Channel find(int color) {
        for (var channel : channels) if (channel.id == color) return channel;
        return null;
    }

    private List<Channel> order(int shift) {
        var copy = new ArrayList<>(channels);
        copy.sort(Comparator.comparingInt(c -> (c.rank >> shift) & 15));
        return copy;
    }

    void pull(ServerLevel level, CopperlineConduitEntity node, Direction side, long time) {
        int remaining = switch (domain) {
            case ITEM -> 64;
            case FLUID -> ConduitPort.FLUID_RATES[ConduitPort.FLUID_RATES.length - 1] * ConduitPort.FLUID_INTERVAL;
            case ENERGY -> ConduitPort.ENERGY_RATES[ConduitPort.ENERGY_RATES.length - 1] * FeNetwork.STEP;
            default -> throw new IllegalStateException("Unsupported extraction domain");
        };
        int shift = twenties != null && Math.floorMod(time, 20) == 0 ? 8
                : tens != null && Math.floorMod(time, 10) == 0 ? 4 : 0;
        var queue = shift == 8 ? twenties : shift == 4 ? tens : channels;
        boolean delivered = false;
        // Each original entry runs once. Move every successful color behind those still waiting,
        // including colors that took a partial turn after a smaller offer.
        for (int n = queue.size(), index = 0; n > 0; n--) {
            var channel = queue.get(index);
            int moved = channel.move(level, node, side, time, remaining);
            if (moved == 0) {
                index++;
                continue;
            }
            remaining -= moved;
            delivered = true;
            if (index < queue.size() - 1) queue.add(queue.remove(index));
        }
        if (!delivered) return;
        for (int i = 0; i < queue.size(); i++) {
            var channel = queue.get(i);
            channel.rank = (channel.rank & ~(15 << shift)) | i << shift;
            channel.remember();
        }
        if (domain == ConduitDomain.ENERGY) node.setChanged();
    }
}
