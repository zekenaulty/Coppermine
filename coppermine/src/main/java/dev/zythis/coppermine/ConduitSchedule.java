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
            // A new copy should not jump ahead of an existing competitor after a settings change.
            if (rules.isEmpty() || p.channelRank > rank || p.ruleRank > 0) cursor = p.cursor;
            rank = Math.max(rank, p.channelRank);
            for (var r : rules) {
                if (r.samePull(p)) {
                    r.port.ruleRank = Math.max(r.port.ruleRank, p.ruleRank);
                    r.copies.add(p);
                    return;
                }
            }
            rules.add(new Rule(p));
        }

        int move(ServerLevel level, CopperlineConduitEntity node, Direction side, long time, int remaining) {
            int moved = 0, winner = -1;
            for (int i = 0; i < rules.size(); i++) {
                var rule = rules.get(i);
                int n = rule.move(level, node, side, time, moved == 0 ? remaining : 0);
                if (n > 0) {
                    moved = n;
                    cursor = rule.port.cursor;
                    winner = i;
                }
            }
            if (winner >= 0 && winner < rules.size() - 1) rules.add(rules.remove(winner));
            return moved;
        }

        void remember(int index) {
            for (int j = 0; j < rules.size(); j++) rules.get(j).remember(index, j, cursor);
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
            schedule.channel(color).add(p);
        }
        primary.schedule = schedule;
        if (schedule == null) return false;
        schedule.channels.sort(Comparator.comparingInt(c -> c.rank));
        for (var channel : schedule.channels)
            channel.rules.sort(Comparator.comparingInt(r -> r.port.ruleRank));
        schedule.remember();
        return true;
    }

    private Channel channel(int color) {
        for (var channel : channels) if (channel.id == color) return channel;
        var channel = new Channel(color);
        channels.add(channel);
        return channel;
    }

    private void remember() {
        for (int i = 0; i < channels.size(); i++) channels.get(i).remember(i);
    }

    void pull(ServerLevel level, CopperlineConduitEntity node, Direction side, long time) {
        int remaining = switch (domain) {
            case ITEM -> 64;
            case FLUID -> ConduitPort.FLUID_RATES[ConduitPort.FLUID_RATES.length - 1] * ConduitPort.FLUID_INTERVAL;
            case ENERGY -> ConduitPort.ENERGY_RATES[ConduitPort.ENERGY_RATES.length - 1] * FeNetwork.STEP;
            default -> throw new IllegalStateException("Unsupported extraction domain");
        };
        int first = -1;
        for (int i = 0; i < channels.size(); i++) {
            int moved = channels.get(i).move(level, node, side, time, remaining);
            if (moved > 0 && first < 0) first = i;
            remaining -= moved;
        }
        // Rotate only the first delivery. Advancing past the last partial can starve an intermittent
        // channel whose due time always coincides with another channel's turn.
        if (first < 0) return;
        if (first < channels.size() - 1) channels.add(channels.remove(first));
        remember();
        node.setChanged();
    }
}
