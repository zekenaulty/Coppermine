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
    // A hint about how much to search for. No route, capability or stock survives a pull.
    private boolean repeatedSearch;
    private int serviceSpan;
    private boolean mixedCapacity;
    // A fast fallback in one color can otherwise take every turn when its slower sibling isn't due.
    // Separate the coincident opportunities only where a color actually mixes polling intervals.
    private List<Channel> tens, twenties;

    private ConduitSchedule(ConduitDomain domain) { this.domain = domain; }

    /** An equivalent copy keeps its address for editing and observation, but gets no extra attempt. */
    private static final class Rule {
        final ConduitPort port;
        final List<ConduitPort> copies = new ArrayList<>();
        int bonus;

        Rule(ConduitPort port) { this.port = port; }

        boolean samePull(ConduitPort other) {
            if (port.target != other.target || port.speed != other.speed || port.control != other.control) return false;
            if ((port.control == ConduitPort.Control.WITH_SIGNAL || port.control == ConduitPort.Control.WITHOUT_SIGNAL)
                    && port.signalChannel != other.signalChannel) return false;
            return port.domain == ConduitDomain.ENERGY || (port.selfFeed == other.selfFeed
                    && port.roundRobin == other.roundRobin && port.extractFilter.equivalent(other.extractFilter, port.domain));
        }

        int move(ServerLevel level, CopperlineConduitEntity node, Direction side, long time, int remaining, ConduitRoutes.Pull routes) {
            boolean item = port.domain == ConduitDomain.ITEM;
            if (item && Math.floorMod(time, port.itemInterval()) != 0) return 0;
            // The first network signal read can emit outputs and synchronously notify neighbors.
            if (routes != null && port.signalChannel >= 0 && (port.control == ConduitPort.Control.WITH_SIGNAL
                    || port.control == ConduitPort.Control.WITHOUT_SIGNAL)) routes.beforeWrite();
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
                case ITEM -> ConduitTransfer.items(level, node, side, port, pulse, Math.min(remaining, port.itemBatch() + bonus), routes);
                case FLUID -> ConduitTransfer.fluids(level, node, side, port,
                        Math.min(remaining, port.rate() * ConduitPort.FLUID_INTERVAL), routes);
                case ENERGY -> ConduitTransfer.energy(level, node, side, port);
                default -> throw new IllegalStateException("Unsupported extraction domain");
            };
        }

        void remember(int channelRank, int ruleRank, int cursor) {
            port.channelRank = channelRank;
            port.ruleRank = ruleRank;
            port.cursor = cursor;
            port.recentService = null;
            for (int i = 0; i < copies.size(); i++) {
                var copy = copies.get(i);
                copy.recentService = null;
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
        int[] service;
        int paid;
        boolean fallback;

        Channel(int id) { this.id = id; }

        void add(ConduitPort p) {
            if (p.recentService != null) service = p.recentService;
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
            service = previous.service;
            for (var rule : rules) {
                int place = 0;
                for (int i = 0; i < previous.rules.size(); i++) {
                    var old = previous.rules.get(i);
                    // A fitted collector can advance the live port between scheduled pulls. Keep that
                    // turn only if the same port survived on this channel, even if it is now a copy.
                    if (old.port.cursor != previous.cursor && (old.port == rule.port || rule.copies.contains(old.port)))
                        cursor = old.port.cursor;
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

        int move(ServerLevel level, CopperlineConduitEntity node, Direction side, long time, int remaining, ConduitRoutes.Pull routes) {
            int moved = 0, winner = -1;
            paid = 0;
            for (int i = 0; i < rules.size(); i++) {
                var rule = rules.get(i);
                int n = rule.move(level, node, side, time, moved == 0 ? remaining + rule.bonus : 0, routes);
                if (n > 0) {
                    moved = n;
                    paid = Math.min(n, rule.bonus);
                    if (rule.port.roundRobin) cursor = rule.port.cursor;
                    winner = i;
                }
            }
            fallback = winner > 0;
            if (winner >= 0 && winner < rules.size() - 1) rules.add(rules.remove(winner));
            return moved;
        }

        void remember() {
            for (int j = 0; j < rules.size(); j++) rules.get(j).remember(rank, j, cursor);
            // Persist one copy per channel, even on a face with many aliases.
            rules.getFirst().port.recentService = service;
        }
    }

    /** Build one queue per channel, retaining only the ordering encoded on the live ports. */
    static boolean configure(List<ConduitPort> ports, Direction side, ConduitHardware hardware) {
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
            else if (previous != null) {
                // Recoloring a live rule cannot lend its previous color's service history to a new one.
                channel.rank = channel.cursor = 0;
                channel.service = null;
                for (var rule : channel.rules) rule.port.ruleRank = 0;
            }
            if (schedule.channels.size() > 1) {
                if (channel.service == null) channel.service = new int[3];
            } else channel.service = null;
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
        schedule.fit(side, hardware);
        return true;
    }

    /** Only maximum-speed item rules can use this color's stages. Refit without resetting the live order. */
    void fit(Direction side, ConduitHardware hardware) {
        int first = domain == ConduitDomain.ITEM ? -1 : 0;
        mixedCapacity = false;
        if (domain == ConduitDomain.ITEM) {
            for (var channel : channels) {
                int stages = hardware == ConduitHardware.EMPTY ? 0
                        : hardware.count(new ConduitHardware.Key(side, domain, channel.id));
                for (var rule : channel.rules) {
                    rule.bonus = rule.port.speed == ConduitPort.ITEM_RATES.length - 1 ? stages * allowance() : 0;
                    // Compare rules too: a slow sibling needs a base turn even when every color has stages.
                    if (first < 0) first = rule.bonus;
                    else if (first != rule.bonus) mixedCapacity = true;
                }
            }
        }
        serviceSpan = allowance() + (mixedCapacity ? 0 : first);
        for (var channel : channels) if (channel.service != null) {
            for (int i = 0; i < channel.service.length; i++)
                channel.service[i] = Math.clamp(channel.service[i], 0, serviceSpan);
        }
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

    private int allowance() {
        return switch (domain) {
            case ITEM -> 64;
            case FLUID -> ConduitPort.FLUID_RATES[ConduitPort.FLUID_RATES.length - 1] * ConduitPort.FLUID_INTERVAL;
            case ENERGY -> ConduitPort.ENERGY_RATES[ConduitPort.ENERGY_RATES.length - 1] * FeNetwork.STEP;
            default -> throw new IllegalStateException("Unsupported extraction domain");
        };
    }

    private int shift(long time) {
        return twenties != null && Math.floorMod(time, 20) == 0 ? 8
                : tens != null && Math.floorMod(time, 10) == 0 ? 4 : 0;
    }

    private List<Channel> queue(int shift) {
        return shift == 8 ? twenties : shift == 4 ? tens : channels;
    }

    /** First scheduled candidate after this tick. No signal read, inventory probe or grant of a turn. */
    ConduitPort nextItem(long time) {
        if (domain != ConduitDomain.ITEM) return null;
        long next = time - Math.floorMod(time, 5);
        for (int i = 0; i < 4; i++) {
            next += 5;
            for (var channel : queue(shift(next))) for (var rule : channel.rules) {
                if (rule.port.control != ConduitPort.Control.NEVER
                        && Math.floorMod(next, rule.port.itemInterval()) == 0) return rule.port;
            }
        }
        return null;
    }

    void pull(ServerLevel level, CopperlineConduitEntity node, Direction side, long time) {
        int base = allowance(), remaining = base;
        int shift = shift(time);
        var queue = queue(shift);
        int opportunity = shift / 4;
        int waiting = 0, peak = 0;
        boolean missedAfterDelivery = false, fallback = false, spentStages = false;
        var routes = domain != ConduitDomain.ENERGY && (queue.size() > 1 || queue.getFirst().rules.size() > 1)
                ? new ConduitRoutes.Pull(repeatedSearch) : null;
        // Each original entry runs once. Move every successful color behind those still waiting,
        // including colors that took a partial turn after a smaller offer.
        for (int n = queue.size(); n > 0; n--) {
            var channel = queue.get(waiting);
            int moved = channel.move(level, node, side, time, remaining, routes);
            if (moved == 0) {
                if (waiting < queue.size() - n) missedAfterDelivery = true;
                waiting++;
                continue;
            }
            // Spend private units first. At equal tiers balance actual deliveries. At mixed tiers
            // count a turn even for a single scarce item, but preserve rank on bonus-only overflow.
            int charge = !mixedCapacity ? moved : remaining > 0 ? Math.min(base, moved) : 0;
            remaining -= moved - channel.paid;
            spentStages |= channel.paid != 0;
            if (charge == 0) {
                waiting++;
                continue;
            }
            if (channel.service != null) {
                fallback |= channel.fallback;
                channel.service[opportunity] += charge;
                peak = Math.max(peak, channel.service[opportunity]);
            }
            if (waiting < queue.size() - 1) queue.add(queue.remove(waiting));
        }
        if (routes != null) repeatedSearch = routes.repeated();
        if (waiting == queue.size()) return;
        // If all contenders took something, rotate first choice of a scarce material too.
        boolean rotate = !missedAfterDelivery && queue.size() - waiting > 1;
        if (rotate) queue.add(queue.remove(waiting));
        // A large fallback can disguise losing first choice of a scarce item on every pull.
        // Keep that rotation for one turn, still trimming the service history.
        if (queue.size() > 1) balance(queue, opportunity, Math.max(0, peak - serviceSpan), rotate && spentStages && fallback);
        for (int i = 0; i < queue.size(); i++) {
            var channel = queue.get(i);
            channel.rank = (channel.rank & ~(15 << shift)) | i << shift;
            channel.remember();
        }
        if (domain == ConduitDomain.ENERGY) node.setChanged();
    }

    /** Prefer the color with the smallest recent delivery total. Bound the gap to one batch and preserve order on ties.
     *  This affects ordering only. An idle color never banks units to spend on a later pull. */
    private static void balance(List<Channel> queue, int opportunity, int trim, boolean keepOrder) {
        for (int i = 0; i < queue.size(); i++) {
            var c = queue.get(i);
            int served = Math.max(0, c.service[opportunity] - trim);
            c.service[opportunity] = served;
            if (keepOrder) continue;
            int j = i;
            while (j > 0 && queue.get(j - 1).service[opportunity] > served) {
                queue.set(j, queue.get(j - 1));
                j--;
            }
            queue.set(j, c);
        }
    }
}
