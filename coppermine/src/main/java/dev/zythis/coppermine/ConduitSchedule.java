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
    private final ConduitRoutes.Known routes = new ConduitRoutes.Known();
    // A fast fallback in one color can otherwise take every turn when its slower sibling isn't due.
    // Separate the coincident opportunities only where a color actually mixes polling intervals.
    private List<Channel> tens, twenties;

    private ConduitSchedule(ConduitDomain domain) { this.domain = domain; }

    /** An equivalent copy keeps its address for editing and observation, but gets no extra attempt. */
    private static final class Rule {
        ConduitPort port;
        final List<ConduitPort> copies = new ArrayList<>();

        Rule(ConduitPort port) { this.port = port; }

        boolean samePull(ConduitPort other) {
            if (port.target != other.target || port.speed != other.speed || !port.precision().equals(other.precision())) return false;
            if (!port.precision().pulse()) {
                if (port.control != other.control) return false;
                if ((port.control == ConduitPort.Control.WITH_SIGNAL || port.control == ConduitPort.Control.WITHOUT_SIGNAL)
                        && port.signalChannel != other.signalChannel) return false;
            }
            if (port.order != null) {
                if (port.precision().pulse() && port.signalChannel != other.signalChannel) return false;
                if (port.precision().mode() == ConduitPrecision.Mode.RECIPE_RATIO)
                    for (int i = 0; i < ConduitFilter.SIZE; i++)
                        if (!net.minecraft.world.item.ItemStack.matches(port.extractFilter.items[i], other.extractFilter.items[i])) return false;
            }
            return port.domain == ConduitDomain.ENERGY || (port.selfFeed == other.selfFeed
                    && port.roundRobin == other.roundRobin && port.extractFilter.equivalent(other.extractFilter, port.domain));
        }

        int move(ServerLevel level, CopperlineConduitEntity node, Direction side, long time, int remaining, ConduitRoutes.Known routes, boolean paid) {
            boolean item = port.domain == ConduitDomain.ITEM;
            // A stage never overrides a slower rate the player chose.
            if (paid ? port.speed != ConduitPort.ITEM_RATES.length - 1
                    : item && Math.floorMod(time, port.itemInterval()) != 0) return 0;
            boolean enabled = port.precision().pulse() ? port.order.busy() || port.order.pending : node.allows(level, port);
            if (!enabled && port.order != null) {
                port.order.status = port.precision().pulse() ? ConduitOrder.Status.PULSE : switch (port.control) {
                    case WITHOUT_SIGNAL -> ConduitOrder.Status.POWERED;
                    case NEVER -> ConduitOrder.Status.PAUSED;
                    default -> ConduitOrder.Status.SIGNAL;
                };
            }
            // A previous attempt or signal notification can close the source during this pull.
            if (node.isRemoved() || node.isSideClosed(side) || !port.extract) return 0;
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
            if (port.order != null) {
                int moved = new ConduitOrderTransfer(level, node, side, port, pulse, Math.min(remaining, port.itemBatch()), routes).run();
                if (port.order != null && port.precision().pulse())
                    for (var copy : copies) if (copy.order != null) copy.order.pending = port.order.pending;
                return moved;
            }
            return switch (port.domain) {
                case ITEM -> ConduitTransfer.items(level, node, side, port, pulse, Math.min(remaining, port.itemBatch()), routes, paid);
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
        int stages;
        // Transient. Only the last base pull can arm extra turns, so nothing accrues while idle or unloaded.
        boolean armed;

        Channel(int id) { this.id = id; }

        void add(ConduitPort p) {
            if (p.recentService != null) service = p.recentService;
            if (rules.isEmpty()) {
                cursor = p.cursor;
                rank = p.channelRank;
            }
            for (var r : rules) {
                if (r.samePull(p)) {
                    // A previously distinct rule can become an alias. Never bury a paid order behind a fresh copy.
                    if (p.precisionBusy()) {
                        if (r.port.precisionBusy()) continue;
                        r.copies.add(r.port);
                        r.port = p;
                        return;
                    }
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

        int move(ServerLevel level, CopperlineConduitEntity node, Direction side, long time, int remaining, ConduitRoutes.Known routes, boolean paid) {
            int moved = 0, winner = -1;
            for (int i = 0; i < rules.size(); i++) {
                var rule = rules.get(i);
                int n = rule.move(level, node, side, time, moved == 0 ? remaining : 0, routes, paid);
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
            // Persist one copy per channel, even on a face with many aliases.
            rules.getFirst().port.recentService = service;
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
            else if (previous != null) {
                // Recoloring a live rule cannot lend its previous color's service history to a new one.
                channel.rank = channel.cursor = 0;
                channel.service = null;
                for (var rule : channel.rules) rule.port.ruleRank = 0;
            }
            if (schedule.channels.size() > 1) {
                if (channel.service == null) channel.service = new int[3];
                for (int i = 0; i < channel.service.length; i++)
                    channel.service[i] = Math.clamp(channel.service[i], 0, schedule.allowance());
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

    private int allowance() {
        return switch (domain) {
            case ITEM -> 64;
            case FLUID -> ConduitPort.FLUID_RATES[ConduitPort.FLUID_RATES.length - 1] * ConduitPort.FLUID_INTERVAL;
            case ENERGY -> ConduitPort.ENERGY_RATES[ConduitPort.ENERGY_RATES.length - 1] * FeNetwork.STEP;
            default -> throw new IllegalStateException("Unsupported extraction domain");
        };
    }

    void pull(ServerLevel level, CopperlineConduitEntity node, Direction side, long time) {
        int base = allowance(), remaining = base;
        int shift = twenties != null && Math.floorMod(time, 20) == 0 ? 8
                : tens != null && Math.floorMod(time, 10) == 0 ? 4 : 0;
        var queue = shift == 8 ? twenties : shift == 4 ? tens : channels;
        int opportunity = shift / 4;
        int waiting = 0, peak = 0;
        boolean missedAfterDelivery = false;
        // Each original entry runs once. Move every successful color behind those still waiting,
        // including colors that took a partial turn after a smaller offer.
        for (int n = queue.size(); n > 0; n--) {
            var channel = queue.get(waiting);
            int moved = channel.move(level, node, side, time, remaining, routes, false);
            if (moved == 0) {
                if (remaining < base) missedAfterDelivery = true;
                waiting++;
                continue;
            }
            remaining -= moved;
            if (channel.service != null) {
                channel.service[opportunity] += moved;
                peak = Math.max(peak, channel.service[opportunity]);
            }
            if (waiting < queue.size() - 1) queue.add(queue.remove(waiting));
        }
        boolean more = waiting < queue.size() && (remaining == 0 || queue.size() == 1);
        for (var channel : queue) channel.armed = more && channel.stages > 0;
        if (waiting == queue.size()) return;
        // If all contenders took something, rotate first choice of a scarce material too.
        if (!missedAfterDelivery && queue.size() - waiting > 1) queue.add(queue.remove(waiting));
        if (queue.size() > 1) balance(queue, opportunity, Math.max(0, peak - base));
        for (int i = 0; i < queue.size(); i++) {
            var channel = queue.get(i);
            channel.rank = (channel.rank & ~(15 << shift)) | i << shift;
            channel.remember();
        }
        if (domain == ConduitDomain.ENERGY) node.setChanged();
    }

    /** What a fitted extraction stage does. Each is one more 64-item turn per base pull, for its own channel. */
    enum Stages { OFF, TOGETHER, SPREAD }

    /** The owner chose larger pulls over faster polling (#638). Only the isolated trials change this. */
    static Stages stages = Stages.TOGETHER;

    /** Refit after a hardware change without rebuilding the live order. Returns whether any channel has a stage. */
    boolean fit(Direction side, ConduitHardware hardware) {
        boolean any = false;
        for (var channel : channels) {
            channel.stages = domain != ConduitDomain.ITEM || stages == Stages.OFF ? 0
                    : hardware.count(new ConduitHardware.Key(side, domain, channel.id));
            if (channel.stages == 0) channel.armed = false;
            any |= channel.stages > 0;
        }
        return any;
    }

    /**
     * Extra turns due this tick. SPREAD places them between base pulls: 2, then 1 and 3, 1 to 3, 1 to 4.
     * Competing colors always take them right after the shared pull. Polling between pulls would hand a fitted
     * color the scarce arrivals its neighbors also need, whenever some common filler kept its turns full.
     */
    private int due(int count, int phase) {
        if (stages == Stages.TOGETHER || channels.size() > 1) return phase == 0 ? count : 0;
        if (stages == Stages.OFF || phase == 0) return 0;
        return switch (count) {
            case 1 -> phase == 2 ? 1 : 0;
            case 2 -> phase == 1 || phase == 3 ? 1 : 0;
            case 3 -> phase <= 3 ? 1 : 0;
            case 4 -> 1;
            default -> 0;
        };
    }

    /**
     * Turns bought by this arm's stages. They never touch the shared allowance or the order between colors.
     * With competing colors they follow only a pull that used the whole allowance, and stop at the first partial
     * turn. Alone on the arm they continue while anything moves, so a machine can refill as soon as it has room.
     */
    void extra(ServerLevel level, CopperlineConduitEntity node, Direction side, long time) {
        int phase = Math.floorMod(time, 5);
        for (var channel : channels) {
            for (int n = channel.armed ? due(channel.stages, phase) : 0; n > 0 && channel.armed; n--) {
                int moved = channel.move(level, node, side, time, allowance(), routes, true);
                channel.armed &= channels.size() == 1 ? moved > 0 : moved == allowance();
                // A write can edit this arm. Its replacement schedule owns the saved turns now.
                if (node.isRemoved() || node.port(domain, side).schedule != this) return;
                if (moved > 0) channel.remember();
            }
        }
    }

    /** Prefer the color with the smallest recent delivery total. Bound the gap to one batch and preserve order on ties.
     *  This affects ordering only. An idle color never banks units to spend on a later pull. */
    private static void balance(List<Channel> queue, int opportunity, int trim) {
        for (int i = 0; i < queue.size(); i++) {
            var c = queue.get(i);
            int served = Math.max(0, c.service[opportunity] - trim);
            c.service[opportunity] = served;
            int j = i;
            while (j > 0 && queue.get(j - 1).service[opportunity] > served) {
                queue.set(j, queue.get(j - 1));
                j--;
            }
            queue.set(j, c);
        }
    }
}
