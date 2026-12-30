package dev.zythis.coppermine;

import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.press.MechanicalPressBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import static dev.zythis.coppermine.ConduitDomain.ITEM;

/** A local press supplying a ledger. A missing or ambiguous observation never authorizes an extraction. */
record WorkshopPressSupply(BlockPos depot, WorkshopPlanner.Producer recipe, String reason) {
    private static final int MAX_NODES = 32, MAX_PORTS = 64;
    private record End(CopperlineConduitEntity node, Direction arm, BlockPos at, ConduitPort port) {}

    static boolean ledger(ItemStack target) { return target.is(CoordinatorContent.LEDGER.get()); }

    // The destination may be another workshop or temporarily disconnected. An attached
    // extractor still marks a press Depot as working stock, not loose brass within reach.
    static boolean protectedInput(ServerLevel level, BlockPos pos, ItemStack item) {
        if (!AllItems.BRASS_INGOT.isIn(item) && !AllItems.BRASS_SHEET.isIn(item)) return false;
        if (!level.hasChunkAt(pos)) return true;
        if (!(level.getBlockEntity(pos) instanceof DepotBlockEntity)
                || !(level.getBlockEntity(pos.above(2)) instanceof MechanicalPressBlockEntity)) return false;
        for (Direction side : Direction.values()) {
            var next = pos.relative(side);
            if (!level.hasChunkAt(next)) return true;
            var face = side.getOpposite();
            if (level.getBlockEntity(next) instanceof CopperlineConduitEntity node && node.supportsDomain(ITEM)
                    && node.routes(ITEM, face).stream().anyMatch(rule -> rule.extract)) return true;
        }
        return false;
    }

    static int sheets(List<Ingredient> missing) {
        var sheet = AllItems.BRASS_SHEET.asStack();
        return (int)missing.stream().filter(i -> i.test(sheet)).count();
    }

    String status(int count) {
        return "Need " + count + " Brass Sheet" + (count == 1 ? "" : "s") + " · " + reason;
    }

    private static WorkshopPressSupply hold(String why) { return new WorkshopPressSupply(null, null, why); }

    // Walk back from real table inputs. Read only local item edges, never a remote pair or an
    // arbitrary inventory. Keep separate networks separate even if their channels are identical.
    static WorkshopPressSupply find(ServerLevel level, ProjectTableEntity table) {
        BlockPos dest = table.getBlockPos();
        var seen = new HashSet<BlockPos>();
        WorkshopPressSupply found = null;
        for (Direction side : Direction.values()) {
            BlockPos first = dest.relative(side);
            if (!level.hasChunkAt(first)) return hold("Supply line partly unloaded");
            if (!(level.getBlockEntity(first) instanceof CopperlineConduitEntity start)
                    || !open(start, side.getOpposite()) || start.fitted(side.getOpposite())
                    || start.routes(ITEM, side.getOpposite()).stream().noneMatch(p -> p.insert)
                    || !seen.add(first)) continue;
            var line = inspect(level, dest, first, seen);
            if (line == null) continue;
            if (found != null) return hold("Check shared press lines");
            found = line;
        }
        return found;
    }

    private static boolean open(CopperlineConduitEntity c, Direction side) {
        return c.supportsDomain(ITEM) && !c.isSideClosed(side);
    }

    private static WorkshopPressSupply inspect(ServerLevel level, BlockPos dest, BlockPos first, HashSet<BlockPos> seen) {
        var queue = new ArrayDeque<BlockPos>();
        queue.add(first);
        var sinks = new ArrayList<End>();
        End source = null;
        var sheet = AllItems.BRASS_SHEET.asStack();
        var ingot = AllItems.BRASS_INGOT.asStack();
        int ports = 0;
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
                    if (rule.insert) sinks.add(new End(node, arm, at, rule));
                    if (rule.extract && adjacent instanceof DepotBlockEntity
                            && level.getBlockEntity(at.above(2)) instanceof MechanicalPressBlockEntity) {
                        if (source != null) return hold("Check shared press lines");
                        source = new End(node, arm, at, rule);
                    }
                }
            }
        }
        if (source == null) return null;
        // A second extractor can share the Depot without sharing the item network.
        for (Direction side : Direction.values()) {
            var pos = source.at.relative(side);
            if (!level.hasChunkAt(pos)) return hold("Supply line partly unloaded");
            if (level.getBlockEntity(pos) instanceof CopperlineConduitEntity other
                    && other.supportsDomain(ITEM) && other != source.node
                    && other.routes(ITEM, side.getOpposite()).stream().anyMatch(rule -> rule.extract))
                return hold("Check shared Depot");
        }
        var depot = (DepotBlockEntity)level.getBlockEntity(source.at);
        var press = (MechanicalPressBlockEntity)level.getBlockEntity(source.at.above(2));
        var recipe = press.getRecipe(ingot).orElse(null);
        if (recipe == null) return null;
        var producer = WorkshopPlanner.producer(level, recipe.id());
        if (producer == null || !producer.fluids().isEmpty() || producer.inputs().size() != 1 || !producer.inputs().getFirst().test(ingot)
                || recipe.value().getRollableResults().size() != 1 || producer.outputs().size() != 1
                || !ItemStack.matches(producer.outputs().getFirst(), sheet)) return null;
        var from = source.port;
        if (!from.extractFilter.test(sheet) || from.extractFilter.test(ingot) || from.extractFilter.level(sheet) > 0)
            return hold("Check Depot extract filter");
        if (level.getCapability(Capabilities.ItemHandler.BLOCK, source.at, from.target) == null)
            return hold("Check Depot face");
        boolean channel = false, accepts = false;
        for (var sink : sinks) {
            if (sink.port.insertChannel != from.extractChannel) continue;
            if (!sink.at.equals(dest)) {
                if ((from.selfFeed || !sink.at.equals(source.at)) && sink.port.insertFilter.test(sheet))
                    return hold("Check shared press route");
                continue;
            }
            channel = true;
            var receiver = new ConduitRoutes.Receiver(sink.node.getBlockPos(), sink.arm, dest, sink.port, 0, null);
            var target = ConduitItemRouting.resolve(level, receiver);
            if (target != null && target.room(sheet) > 0
                    && ItemHandlerHelper.insertItemStacked(target.handler(), sheet.copy(), true).isEmpty()) accepts = true;
        }
        if (!channel) return hold("Match item channels");
        if (!accepts) return hold("Check table filter or space");
        String reason;
        var held = depot.getHeldItem();
        // Do not traverse a second signal network to diagnose an item route. Even a
        // vanilla redstone probe can read past the immediate neighbour at a chunk edge.
        if (from.control == ConduitPort.Control.NEVER) reason = "Depot extraction off";
        else if (from.control != ConduitPort.Control.ALWAYS && from.signalChannel < 0
                && ConduitRedstone.signalAreaLoaded(level, source.node.getBlockPos())
                && !source.node.allows(level, from)) reason = "Depot extraction off";
        else if (AllItems.BRASS_SHEET.isIn(held)) reason = "Awaiting conduit delivery";
        else if (!level.isEmptyBlock(source.at.above())) reason = "Clear below press";
        else if (press.getSpeed() == 0) reason = "Press stopped";
        else if (held.isEmpty()) reason = "Feed press Brass Ingots";
        else if (!AllItems.BRASS_INGOT.isIn(held)) reason = "Check Depot input";
        else reason = "Waiting for press";
        return new WorkshopPressSupply(source.at, producer, reason);
    }
}
