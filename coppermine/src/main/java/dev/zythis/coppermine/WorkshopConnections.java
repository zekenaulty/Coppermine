package dev.zythis.coppermine;

import static dev.zythis.coppermine.ConduitDomain.ITEM;
import static dev.zythis.coppermine.WorkshopRoutes.*;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;

/** Inspects authored item rules at their physical addresses. Neither a decorative cable nor a paste counter proves a route. */
final class WorkshopConnections {
    record Node(Target target, CopperlineConduitEntity pipe, Set<Direction> shafts,
                String state, String fault, CompoundTag actual) {
        boolean ready() { return state.equals("ready"); }
        boolean missing() { return state.equals("missing"); }
    }

    final ServerLevel level;
    final List<Node> nodes = new ArrayList<>();
    final List<ConduitObservation.Endpoint> sources = new ArrayList<>();
    final List<ConduitObservation.Endpoint> sinks = new ArrayList<>();
    private final Map<BlockPos, Node> byPos = new HashMap<>();
    private final Map<ConduitObservation.Endpoint, ConduitPort> settings = new HashMap<>();
    private final CompoundTag staged, learned;
    final CompoundTag shape = new CompoundTag();
    // Plan learning is a set of installed addresses. A service offer also binds
    // their order because the client's paste and repair requests carry row indices.
    final ListTag snapshot = new ListTag();
    String fault = "";
    boolean busy;

    WorkshopConnections(ServerLevel level, WorkshopLot lot, List<Target> targets,
                        Map<String, Set<Direction>> shafts, CompoundTag state) {
        this.level = level;
        this.staged = state.getCompound("Staged");
        this.learned = state.getCompound("Learned");
        if (targets.isEmpty() || targets.size() > 64) {
            fault = "No complete route for this equipment.";
            return;
        }
        for (var target : targets) {
            if (target.key().isBlank() || shape.contains(target.key()) || byPos.containsKey(target.pos())
                    || !lot.bounds().isInside(target.pos())) {
                fault = "Check the workshop drawing for overlapping connections.";
                return;
            }
            var ends = shafts.getOrDefault(target.key(), Set.of());
            var identity = new CompoundTag();
            identity.putLong("At", target.pos().asLong());
            for (var face : target.faces()) {
                if (identity.contains(face.key())) {
                    fault = "Duplicate workshop rule on " + face.arm().getName() + " at " + target.pos().toShortString();
                    return;
                }
                identity.putBoolean(face.key(), true);
            }
            for (var arm : ends) identity.putBoolean("shaft_" + arm.getName(), true);
            shape.put(target.key(), identity);
            var node = inspect(lot, target, ends);
            nodes.add(node);
            byPos.put(target.pos(), node);
            var row = new CompoundTag();
            row.putString("Key", target.key());
            row.put("Settings", node.actual());
            var order = new ListTag();
            for (var face : target.faces()) order.add(StringTag.valueOf(face.key()));
            row.put("Order", order);
            snapshot.add(row);
            if (node.missing() && fault.isEmpty()) fault = node.fault();
        }
        if (fault.isEmpty()) fault = routes();
    }

    private Node inspect(WorkshopLot lot, Target target, Set<Direction> shafts) {
        var pos = target.pos();
        var actual = new CompoundTag();
        actual.putLong("At", pos.asLong());
        if (!level.hasChunkAt(pos) || !(level.getBlockEntity(pos) instanceof CopperlineConduitEntity pipe)
                || !pipe.supportsDomain(ITEM))
            return new Node(target, null, shafts, "missing", "Fit the conduit at " + pos.toShortString(), actual);
        busy |= pipe.hasPrecisionWork();
        boolean correct = true, changed = false, parked = true;
        var problem = "";
        int mask = 0;
        for (var d : Direction.values()) {
            if (pipe.shaftCoupled(d)) mask |= 1 << d.ordinal();
            if (!shafts.contains(d)) continue;
            if (!pipe.shaftOpen(d)) correct = false;
            if (pipe.fitted(d) || pipe.isSideClosed(d)) problem = "Check shaft access";
        }
        if (!shafts.isEmpty()) {
            actual.putInt("Shaft", mask);
            changed = !correct && mask != 0;
        }
        var seen = new HashSet<Direction>();
        for (var face : target.faces()) {
            var arm = face.arm();
            var expected = face.settings();
            parked &= !expected.extract && !expected.insert;
            var at = pos.relative(arm);
            if (!lot.bounds().isInside(at) || !level.hasChunkAt(at) || pipe.isSideClosed(arm) || pipe.fitted(arm)) {
                problem = "Check the " + arm.getName() + " arm";
                continue;
            }
            if (seen.add(arm)) for (var other : pipe.routes(ITEM, arm)) {
                if (other.active() && target.faces().stream().noneMatch(f -> f.matches(arm, other))) {
                    problem = "Check the " + arm.getName() + " arm and its other rules. Move or disable the extra "
                        + other.target.getName() + " face, rule " + (other.rule + 1) + " in Configure block (Faces)";
                }
            }
            var port = face.read(pipe);
            if (expected.active() && !compatible(level, at, face))
                problem = "Check the " + arm.getName() + " neighbor at " + at.toShortString() + ". Its "
                    + face.target().getName() + " face, rule " + (face.rule() + 1) + " needs "
                    + (expected.extract ? "a working output" : "a compatible input") + ". Check the machine sides";
            var now = port.save(level.registryAccess());
            actual.put(face.key(), now);
            if (!equivalent(port, expected)) correct = false;
            if (!port.isDefault(level.registryAccess()) && !now.equals(expected.save(level.registryAccess()))) changed = true;
            if (expected.extract) {
                var source = face.endpoint(pos, expected.extractChannel);
                sources.add(source);
                settings.put(source, expected);
            }
            if (expected.insert) {
                var sink = face.endpoint(pos, expected.insertChannel);
                sinks.add(sink);
                settings.put(sink, expected);
            }
        }
        if (!problem.isEmpty()) return new Node(target, pipe, shafts, "missing", problem + " at " + pos.toShortString(), actual);
        // A pending paste only arms its own saved settings. A replacement or edit breaks the match.
        // A blank parked arm alone is not proof of first setup.
        if (parked && shafts.isEmpty() && !shape.get(target.key()).equals(learned.get(target.key()))) correct = false;
        if (actual.equals(staged.get(target.key()))) correct = true;
        else if (correct) staged.remove(target.key());
        return new Node(target, pipe, shafts, correct ? "ready" : changed ? "changed" : "pending", "", actual);
    }

    private static boolean compatible(ServerLevel level, BlockPos at, Face face) {
        var handler = level.getCapability(Capabilities.ItemHandler.BLOCK, at, face.target());
        if (handler == null) return false;
        // Even a disabled kiln side can expose a handler. Test its role and allowed input
        // without simulating extraction or requiring a free slot in a running machine.
        if (!(level.getBlockEntity(at) instanceof IntegratedKilnEntity kiln)) return true;
        var mode = kiln.sideMode(face.target());
        var port = face.settings();
        if (port.extract && mode != MachineItemSides.Mode.OUTPUT) return false;
        if (!port.insert) return true;
        if (mode != MachineItemSides.Mode.INTAKE && mode != MachineItemSides.Mode.FUEL) return false;
        if (!port.insertFilter.deny) for (var sample : port.insertFilter.items)
            if (!sample.isEmpty() && !handler.isItemValid(0, sample)) return false;
        return true;
    }

    /** A working rate or priority can differ. Counts, reserve, exact samples and safe exits cannot. */
    static boolean equivalent(ConduitPort live, ConduitPort plan) {
        return live.insert == plan.insert && live.extract == plan.extract
            && (!plan.insert || live.insertChannel == plan.insertChannel && live.insertFilter.equivalent(plan.insertFilter, ITEM))
            && (!plan.extract || live.extractChannel == plan.extractChannel && live.selfFeed == plan.selfFeed
                && live.control == plan.control && live.signalChannel == plan.signalChannel
                && live.precision().equals(plan.precision())
                && (plan.precision().equals(ConduitPrecision.OFF) ? live.extractFilter.equivalent(plan.extractFilter, ITEM)
                    : exact(live.extractFilter, plan.extractFilter)));
    }

    private static boolean exact(ConduitFilter a, ConduitFilter b) {
        if (!a.equivalent(b, ITEM)) return false;
        for (int i = 0; i < a.items.length; i++) if (!ItemStack.matches(a.items[i], b.items[i])) return false;
        return true;
    }

    // Trace the proposed edges before enabling any pull. Never traverse a missing chunk.
    private String routes() {
        if (sources.isEmpty() || sinks.isEmpty()) return "A working feed and collection route are required.";
        var reached = new HashSet<ConduitObservation.Endpoint>();
        for (var source : sources) {
            var connected = new HashSet<BlockPos>();
            var todo = new ArrayDeque<BlockPos>();
            todo.add(source.conduit());
            while (!todo.isEmpty()) {
                var at = todo.remove();
                if (!connected.add(at)) continue;
                var pipe = byPos.get(at).pipe();
                for (var arm : Direction.values()) {
                    var next = byPos.get(at.relative(arm));
                    if (next != null && !pipe.isSideClosed(arm) && !next.pipe().isSideClosed(arm.getOpposite())
                            && !connected.contains(next.target().pos())) todo.add(next.target().pos());
                }
            }
            boolean found = false;
            for (var sink : sinks) {
                if (source.channel() != sink.channel() || !connected.contains(sink.conduit())
                        || source.conduit().relative(source.arm()).equals(sink.conduit().relative(sink.arm()))
                        && !settings.get(source).selfFeed) continue;
                if (!overlap(settings.get(source).extractFilter, settings.get(sink).insertFilter)) continue;
                reached.add(sink);
                found = true;
            }
            if (!found) return "Reconnect " + byPos.get(source.conduit()).target().purpose() + " to its destination.";
            for (var receiver : ConduitRoutes.receivers(level, source.conduit(), ITEM, source.channel())) {
                var other = byPos.get(receiver.conduit());
                if (other != null && other.target().faces().stream().anyMatch(f -> f.matches(receiver.face(), receiver.port()))) continue;
                if (overlap(settings.get(source).extractFilter, receiver.port().insertFilter))
                    return "Another destination shares the channel at " + receiver.pos().toShortString() + ". Separate the routes.";
            }
        }
        return reached.containsAll(sinks) ? "" : "Reconnect the isolated receiving conduit.";
    }

    private static boolean overlap(ConduitFilter a, ConduitFilter b) {
        if (!a.deny && !a.emptyItems()) {
            for (var stack : a.items) if (!stack.isEmpty() && b.test(stack)) return true;
            return false;
        }
        if (!b.deny && !b.emptyItems()) return overlap(b, a);
        return true;
    }

    /** Read only this product's supplies. A return on the Depot or goods in another bay are not stock. */
    String shortage(Job job) {
        for (var target : job.targets()) for (var face : target.faces()) {
            var port = face.settings();
            var at = target.pos().relative(face.arm());
            if (!port.extract || job.work().contains(at)) continue;
            var node = byPos.get(target.pos());
            if (node == null || node.missing()) return "Check the supply at " + at.toShortString();
            var handler = level.getCapability(Capabilities.ItemHandler.BLOCK, at, face.target());
            if (handler == null) return "Check the supply at " + at.toShortString();
            var filter = port.extractFilter;
            boolean ratio = port.precision().mode() == ConduitPrecision.Mode.RECIPE_RATIO;
            boolean supplied = false;
            for (int i = 0; i < filter.items.length; i++) {
                var sample = filter.items[i];
                if (sample.isEmpty()) continue;
                int need = ratio ? port.precision().count(i) : 1;
                int have = filter.held(handler, sample) - Math.max(0, filter.level(sample));
                if (have >= need) supplied = true;
                else if (ratio) return "Supply " + (need - Math.max(0, have)) + " × "
                    + sample.getHoverName().getString() + " above reserve at " + at.toShortString();
            }
            if (!supplied) return "Stock " + job.product() + " ingredients at " + at.toShortString();
        }
        return "";
    }

    boolean configured() { return fault.isEmpty() && nodes.stream().allMatch(Node::ready); }

    boolean permitted(ServerPlayer player) {
        for (var node : nodes) {
            var at = node.target().pos();
            if (!Blueprints.access(player, at) || !Copperline.canUse(player, at, InteractionHand.MAIN_HAND)) return false;
            for (var face : node.target().faces()) {
                var neighbor = at.relative(face.arm());
                if (!Blueprints.access(player, neighbor) || !Copperline.canUse(player, neighbor, InteractionHand.MAIN_HAND)) return false;
            }
        }
        return true;
    }

    void write(Node node, Face single, boolean prepare, boolean preserve, CompoundTag state) {
        var pipe = node.pipe();
        if (single == null) for (var arm : node.shafts()) if (!pipe.shaftOpen(arm)) pipe.toggleShaft(arm, false);
        var saved = node.actual().copy();
        if (!node.shafts().isEmpty()) {
            int mask = 0;
            for (var d : Direction.values()) if (pipe.shaftCoupled(d)) mask |= 1 << d.ordinal();
            saved.putInt("Shaft", mask);
        }
        for (var face : node.target().faces()) {
            if (single != null && single != face) continue;
            var expected = face.settings();
            if (preserve && equivalent(face.read(pipe), expected)) continue;
            var port = pipe.rule(ITEM, face.arm(), face.target(), face.rule());
            var tag = expected.save(level.registryAccess());
            if (prepare) {
                tag.putBoolean("Extract", false);
                tag.putBoolean("Insert", false);
            }
            int cursor = port.cursor;
            port.load(tag, level.registryAccess());
            port.cursor = cursor;
            saved.put(face.key(), port.save(level.registryAccess()));
        }
        if (prepare) Copperline.child(state, "Staged").put(node.target().key(), saved);
        else state.getCompound("Staged").remove(node.target().key());
        pipe.portsChanged();
    }
}
