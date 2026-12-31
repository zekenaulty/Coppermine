package dev.zythis.coppermine;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import static dev.zythis.coppermine.ConduitDomain.ITEM;

/** A missing part, its local supplier and a reason to wait. Only an unambiguous
 * observation carries a recipe that the player can ask the Artisan to run instead. */
record WorkshopSupply(BlockPos source, WorkshopPlanner.Producer recipe, int missing, String status) {
    private static final int MAX_NODES = 32, MAX_PORTS = 64;
    private record End(CopperlineConduitEntity node, Direction arm, BlockPos at, ConduitPort port) {}
    private static WorkshopSupply hold(String why) { return new WorkshopSupply(null, null, 0, why); }

    private static boolean open(CopperlineConduitEntity c, Direction side) {
        return c.supportsDomain(ITEM) && !c.isSideClosed(side);
    }

    // Avoid planning a supply check on stations with no item inlet.
    static boolean connected(ServerLevel level, ProjectTableEntity table) {
        for (Direction side : Direction.values()) {
            var pos = table.getBlockPos().relative(side);
            if (!level.hasChunkAt(pos) || inlet(level, pos, side.getOpposite())) return true;
        }
        return false;
    }

    private static boolean inlet(ServerLevel level, BlockPos pos, Direction arm) {
        return level.getBlockEntity(pos) instanceof CopperlineConduitEntity start
                && open(start, arm) && !start.fitted(arm)
                && start.routes(ITEM, arm).stream().anyMatch(p -> p.insert);
    }

    static WorkshopSupply find(ServerLevel level, ProjectTableEntity table, List<Ingredient> missing) {
        if (missing.isEmpty() || !WorkshopSupplier.relevant(level, missing, false)) return null;
        BlockPos dest = table.getBlockPos();
        var seen = new HashSet<BlockPos>();
        WorkshopSupply found = null;
        int ports = 0;
        for (Direction side : Direction.values()) {
            var first = dest.relative(side);
            if (!level.hasChunkAt(first)) return hold("Supply line partly unloaded");
            if (!inlet(level, first, side.getOpposite()) || !seen.add(first)) continue;
            if (seen.size() > MAX_NODES) return hold("Check long supply line");
            // Separate networks with the same colour cannot feed each other's receivers.
            var queue = new ArrayDeque<BlockPos>();
            queue.add(first);
            var sinks = new ArrayList<End>();
            End source = null;
            WorkshopSupplier supplier = null;
            while (!queue.isEmpty()) {
                var pos = queue.remove();
                var node = (CopperlineConduitEntity)level.getBlockEntity(pos);
                if (node.peer != null) return hold("Check remote supply line");
                for (Direction arm : Direction.values()) {
                    if (node.isSideClosed(arm)) continue;
                    var at = pos.relative(arm);
                    if (!level.hasChunkAt(at)) return hold("Supply line partly unloaded");
                    var adjacent = level.getBlockEntity(at);
                    if (adjacent instanceof CopperlineConduitEntity other) {
                        if (open(other, arm.getOpposite()) && seen.add(at)) {
                            if (seen.size() > MAX_NODES) return hold("Check long supply line");
                            queue.add(at);
                        }
                        continue;
                    }
                    if (node.fitted(arm)) continue;
                    for (var rule : node.routes(ITEM, arm)) {
                        if (!rule.insert && !rule.extract) continue;
                        if (++ports > MAX_PORTS) return hold("Check complex supply line");
                        var end = new End(node, arm, at, rule);
                        if (rule.insert) sinks.add(end);
                        if (!rule.extract) continue;
                        var match = WorkshopSupplier.match(level, adjacent, missing, rule.extractFilter);
                        if (match == null) continue;
                        if (match.product().isEmpty()) return hold(match.reason());
                        if (found != null || source != null) return hold("Check shared supply lines");
                        source = end;
                        supplier = match;
                    }
                }
            }
            if (source != null) found = check(level, dest, source, supplier, sinks, missing);
        }
        return found;
    }

    private static WorkshopSupply check(ServerLevel level, BlockPos dest, End source, WorkshopSupplier supplier,
                                        List<End> sinks, List<Ingredient> missing) {
        // A conduit can deliver a cut one item at a time. Probe one unit and use only
        // the live, unreserved shortage for the order, even when another worker just paid.
        var product = supplier.product();
        int count = (int)missing.stream().filter(i -> i.test(product)).count();
        String plural = count == 1 || product.is(ItemTags.PLANKS) ? "" : "s";
        String need = "Need " + count + " " + product.getHoverName().getString() + plural + " · ";
        // Another network can drain the same source without sharing any conduit nodes.
        for (Direction side : Direction.values()) {
            var pos = source.at.relative(side);
            if (!level.hasChunkAt(pos)) return hold(need + "Supply line partly unloaded");
            if (level.getBlockEntity(pos) instanceof CopperlineConduitEntity other && other.supportsDomain(ITEM)
                    && other.routes(ITEM, side.getOpposite()).stream().anyMatch(r -> r != source.port && r.extract))
                return hold(need + "Check shared " + supplier.store());
        }
        var from = source.port;
        int kept = from.extractFilter.level(product);
        if (kept > 0 && product.is(ItemTags.PLANKS)) return hold(need + "Barrel keeps " + kept);
        if (!from.extractFilter.test(product) || kept > 0
                || supplier.exposesInput() && java.util.Arrays.stream(supplier.alternative().inputs().getFirst().getItems())
                        .anyMatch(from.extractFilter::test))
            return hold(need + "Check " + supplier.store() + " extract filter");
        if (level.getCapability(Capabilities.ItemHandler.BLOCK, source.at, from.target) == null)
            return hold(need + "Check extraction face");
        boolean channel = false, accepts = false;
        for (var sink : sinks) {
            if (sink.port.insertChannel != from.extractChannel) continue;
            if (!sink.at.equals(dest)) {
                if ((from.selfFeed || !sink.at.equals(source.at)) && sink.port.insertFilter.test(product))
                    return hold(need + "Check shared route");
                continue;
            }
            channel = true;
            var receiver = new ConduitRoutes.Receiver(sink.node.getBlockPos(), sink.arm, dest, sink.port, 0, null);
            var target = ConduitItemRouting.resolve(level, receiver);
            if (target != null && target.room(product) > 0
                    && ItemHandlerHelper.insertItemStacked(target.handler(), product.copy(), true).isEmpty()) accepts = true;
        }
        if (!channel) return hold(need + "Match item channels");
        if (!accepts) return hold(need + "Check table filter or space");
        // No second network walk to diagnose a channel signal. A vanilla probe needs a two-cell margin.
        boolean off = from.control == ConduitPort.Control.NEVER
                || from.control != ConduitPort.Control.ALWAYS && from.signalChannel < 0
                && ConduitRedstone.signalAreaLoaded(level, source.node.getBlockPos()) && !source.node.allows(level, from);
        String why = off ? supplier.store() + " extraction off" : supplier.reason();
        return new WorkshopSupply(source.at, supplier.alternative(), count, need + why);
    }
}
