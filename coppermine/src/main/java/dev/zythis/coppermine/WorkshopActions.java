package dev.zythis.coppermine;

import static dev.zythis.coppermine.BuildingSession.Action.*;
import static dev.zythis.coppermine.ConduitDomain.ITEM;

import dev.zythis.coppermine.BuildingSession.Action;
import dev.zythis.coppermine.WorkshopConnections.Node;
import dev.zythis.coppermine.WorkshopRoutes.Face;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** All indices refer to the last server view. A confirmation can only repeat its bound proposal. */
final class WorkshopActions {
    private WorkshopActions() {}
    record Change(Action action, int index) {}
    record Result(String note, Change preview) {
        Result(String note) { this(note, null); }
    }
    private record Selection(Node node, Face face) {}

    private static Selection select(WorkshopSetup setup, Change change) {
        int index = change.index;
        if (index < 0) return null;
        for (var node : setup.line.nodes) {
            if (change.action == PASTE && index-- == 0) return new Selection(node, null);
            if (change.action == REPAIR) for (var face : node.target().faces())
                if (index-- == 0) return new Selection(node, face);
        }
        return null;
    }

    static Result run(ServerPlayer player, WorkshopSetup setup, Change change, boolean confirmed) {
        if (change.action == SERVICE) return new Result("");
        if (change.action == REISSUE && !setup.trained())
            return new Result(WorkshopCommission.supply(player, setup, true, true));
        if (!setup.unsafe().isEmpty()) return new Result(setup.unsafe());
        if (!setup.allowed(player)) return new Result("Check permission at each connection.");
        if (change.action == PASTE || change.action == REPAIR) {
            var selected = select(setup, change);
            if (selected == null || change.action == REPAIR && !setup.trained()) return new Result("Refresh the connection list.");
            var node = selected.node;
            if (node.ready() && change.action == PASTE) return new Result("This connection is already set.");
            if (!setup.order.busy.isEmpty()) return new Result(setup.order.busy);
            if (!confirmed && (node.state().equals("changed") || change.action == REPAIR || !setup.order.change.isEmpty())) {
                String recipe = setup.trained() ? "" : setup.order.change;
                if (!recipe.isEmpty() && setup.site.plan().family() == VillageBlueprint.MIX_HOUSE)
                    recipe = "On the last paste · " + recipe;
                return new Result(describeRoute(node, selected.face, change.action == PASTE)
                    + (recipe.isEmpty() ? "" : " " + recipe), change);
            }
            nodeWrite(player, setup, selected);
        } else if (change.action == JOB || change.action == RESTORE) {
            if (!setup.trained()) return new Result("Finish the new connections individually first.");
            var target = setup;
            if (change.action == JOB) {
                if (change.index < 0 || change.index >= setup.jobs.size()) return new Result("Choose an installed job.");
                var key = setup.jobs.get(change.index).key();
                target = WorkshopSetup.read(setup.level, setup.site, key);
                if (target == null || !target.trained()) return new Result("Check the job and its new connections.");
                if (!target.unsafe().isEmpty()) return new Result(target.unsafe());
                if (!target.allowed(player)) return new Result("Check the job's work stations.");
            }
            if (!setup.order.busy.isEmpty()) return new Result(setup.order.busy);
            if (!target.order.busy.isEmpty()) return new Result(target.order.busy);
            if (!confirmed) return new Result(target.site.plan().family() == VillageBlueprint.SAWMILL
                ? SawmillOrders.preview(setup, target, change.action == RESTORE)
                : preview(target, change.action == RESTORE), change);
            if (!target.order.apply()) return new Result("Check the recipe selector before changing the route.");
            for (var node : target.line.nodes)
                if (change.action == RESTORE || !node.ready()) target.line.write(node, null, false, change.action == JOB, target.state);
            target.remember();
        } else return new Result("Refresh the workshop.");
        var actual = WorkshopSetup.read(setup.level, setup.site, null);
        if (actual == null) return new Result("Recheck installed jobs.");
        if (actual.ready()) {
            actual.finish(player);
            return new Result(actual.job.product() + " · Settings checked. Plans filed at the plaque.");
        }
        if (!actual.trained()) WorkshopCommission.supply(player, actual, false);
        return new Result(actual.unsafe().isEmpty() ? "Connection checked. Inspect the remaining settings." : actual.unsafe());
    }

    private static void nodeWrite(ServerPlayer player, WorkshopSetup setup, Selection selected) {
        if (setup.trained()) {
            // A conduit paste fixes only its outstanding routes. Only an explicit single
            // repair or restore can reset a working customization.
            setup.line.write(selected.node, selected.face, false, selected.face == null, setup.state);
            setup.remember();
            return;
        }
        // During the first lesson save the selected settings with flow off. Arm only those exact
        // saved faces when the last connection is ready. Working alternatives are never rewritten.
        setup.line.write(selected.node, null, true, true, setup.state);
        setup.remember();
        var prepared = WorkshopSetup.read(player.serverLevel(), setup.site, null);
        if (prepared == null || !prepared.line.configured() || !prepared.unsafe().isEmpty()
                || !prepared.order.busy.isEmpty() || !prepared.order.apply()) return;
        var staged = prepared.state.getCompound("Staged");
        for (var node : prepared.line.nodes)
            if (node.actual().equals(staged.get(node.target().key())))
                prepared.line.write(node, null, false, true, prepared.state);
        prepared.state.put("Learned", prepared.line.shape);
        prepared.remember();
    }

    private static String preview(WorkshopSetup target, boolean restore) {
        var text = new StringBuilder(restore ? "Restore defaults for " : "Switch to ").append(target.job.product()).append(". ");
        if (!target.order.change.isEmpty()) text.append(target.order.change).append(" ");
        for (var node : target.line.nodes)
            if (restore || !node.ready()) text.append("\n").append(describeRoute(node, null, !restore));
        return text.toString().strip();
    }

    static String describeRoute(Node node, Face single) {
        return describeRoute(node, single, false);
    }

    private static String neighbor(Node node, Face face) {
        var pipe = node.pipe();
        var at = node.target().pos().relative(face.arm());
        if (pipe == null || !node.actual().contains(face.key()) || !pipe.getLevel().hasChunkAt(at)) return "neighbor";
        return pipe.getLevel().getBlockState(at).getBlock().getName().getString();
    }

    // A connection can take ingredients and return products. Only name the flow of this rule.
    static String purpose(Node node, Face face) {
        if (face == null) return node.target().purpose();
        var block = neighbor(node, face);
        var port = face.settings();
        if (!port.active()) return "Park rule at " + block;
        String take = port.extract ? "Take" + samples(port.extractFilter) + " from " + block : "";
        String send = port.insert ? "Send" + samples(port.insertFilter) + " to " + block : "";
        return take.isEmpty() ? send : send.isEmpty() ? take : take + " · " + send;
    }

    private static String describeRoute(Node node, Face single, boolean preserve) {
        boolean mixer = node.target().key().startsWith("mix.") || node.target().key().startsWith("saw.");
        var text = new StringBuilder(purpose(node, single));
        if (single == null) text.append(" → ").append(node.target().destination());
        var pipe = node.pipe();
        if (pipe != null && (pipe.cover() != null || pipe.facade() != null)) text.append(" (covered)");
        for (var face : node.target().faces()) {
            if (single != null && face != single) continue;
            // Repeat the neighbor on each rule. The preceding rule may be on another page.
            text.append("\n").append(face.arm().getName()).append(" arm → ").append(neighbor(node, face))
                .append(" ").append(node.target().pos().relative(face.arm()).toShortString()).append("\n")
                .append(face.target().getName()).append(" face, rule ").append(face.rule() + 1).append(" · ");
            if (pipe != null) {
                var current = face.read(pipe);
                var registry = pipe.getLevel().registryAccess();
                if (!current.save(registry).equals(face.settings().save(registry))) {
                    if (preserve && WorkshopConnections.equivalent(current, face.settings())) {
                        text.append("keep ").append(settings(current));
                        continue;
                    }
                    if (single != null || !current.isDefault(registry))
                        text.append(mixer || current.isDefault(registry) ? "now " : "custom ").append(settings(current))
                            .append(single == null ? " → " : "\nPlan · ");
                }
            }
            text.append(settings(face.settings()));
        }
        if (single != null) text.append("\nConnection · ").append(node.target().purpose())
            .append(" → ").append(node.target().destination());
        if (single == null && !node.shafts().isEmpty()) text.append("\nLink shafts ").append(node.shafts()).append(".");
        return text.toString().strip();
    }

    private static String settings(ConduitPort port) {
        var text = new StringBuilder();
        var batch = port.precision();
        boolean ratio = batch.mode() == ConduitPrecision.Mode.RECIPE_RATIO;
        if (!port.insert && !port.extract) text.append("parked");
        if (port.extract || !port.extractFilter.isDefault() || port.extractChannel != 0
                || !batch.equals(ConduitPrecision.OFF) || port.speed != ConduitPort.defaultSpeed(ITEM)
                || port.control != ConduitPort.Control.WITHOUT_SIGNAL || port.signalChannel >= 0
                || !port.roundRobin || port.selfFeed) {
            if (!text.isEmpty()) text.append("\n");
            text.append(port.extract ? "take " : "stored take (off) ").append(channel(port.extractChannel));
            var filter = port.extractFilter;
            if (ratio) {
                text.append(filter.deny ? " except" : " recipe");
                var parts = new java.util.ArrayList<String>();
                for (int i = 0; i < filter.items.length; i++) {
                    var sample = filter.items[i];
                    if (!sample.isEmpty()) parts.add(batch.count(i) + " × " + sample.getHoverName().getString()
                        + (filter.limit ? " (keep " + sample.getCount() + ")" : ""));
                }
                text.append(" ").append(parts.isEmpty() ? "no samples" : String.join(", ", parts))
                    .append(batch.waitForBatch() ? " · Wait for all" : " · Stream parts");
            } else {
                text.append(samples(filter));
                if (batch.mode() != ConduitPrecision.Mode.OFF)
                    text.append(" ").append(batch.mode()).append(" batch ").append(batch.amount());
            }
            if (filter.matchComponents) text.append(" · match components");
            if (batch.cap() > 0) text.append(" · cap ").append(batch.cap());
            if (batch.pulse()) text.append(" · pulse");
            text.append(" · ").append(ConduitPort.ITEM_RATES[port.speed]).append("/s ").append(port.control.label());
            if (port.signalChannel >= 0) text.append(" on ").append(channel(port.signalChannel));
            if (!port.roundRobin) text.append(" · round robin off");
            if (port.selfFeed) text.append(" · self feed");
        }
        if (port.insert || !port.insertFilter.isDefault() || port.insertChannel != 0 || port.priority != 0) {
            if (!text.isEmpty()) text.append("\n");
            text.append(port.insert ? "send " : "stored send (off) ").append(channel(port.insertChannel)).append(samples(port.insertFilter));
            if (port.insertFilter.matchComponents) text.append(" · match components");
            if (port.insert || port.priority != 0) text.append(" priority ").append(port.priority);
        }
        return text.toString().strip();
    }

    private static String channel(int value) {
        return ConduitPort.channelName(value) + " #" + (value + 1);
    }

    private static String samples(ConduitFilter filter) {
        var names = new java.util.LinkedHashSet<String>();
        for (ItemStack sample : filter.items) if (!sample.isEmpty()) names.add(sample.getHoverName().getString()
            + (filter.limit ? " ×" + sample.getCount() : ""));
        return names.isEmpty() ? " any" : (filter.deny ? " except " : " ") + String.join(", ", names);
    }
}
