package dev.zythis.coppermine;

import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import static dev.zythis.coppermine.ConduitOrder.*;
import static dev.zythis.coppermine.ConduitPrecision.Mode;

/** One scheduled turn. Only the order persists. Resolve routes and handlers anew after writes. */
final class ConduitOrderTransfer {
    private final ServerLevel level;
    private final CopperlineConduitEntity node;
    private final Direction arm;
    private final BlockPos pos, sourcePos;
    private final ConduitPort port;
    private final ConduitOrder order;
    private final ConduitPrecision settings;
    private final ConduitObservation.Pulse observation;
    private final ConduitRoutes.Pull routes;
    private final int budget;
    private final long revision;
    private final Object topology;
    private int taken, delivered, advance, selectedSlot;
    private boolean available, found;

    ConduitOrderTransfer(ServerLevel level, CopperlineConduitEntity node, Direction arm, ConduitPort port,
                         ConduitObservation.Pulse observation, int budget, ConduitRoutes.Pull routes) {
        this.level = level;
        this.node = node;
        this.arm = arm;
        this.pos = node.getBlockPos();
        this.sourcePos = pos.relative(arm);
        this.port = port;
        this.order = port.order;
        this.settings = port.precision();
        this.observation = observation;
        this.routes = routes;
        this.budget = budget;
        this.revision = node.portRevision();
        this.topology = ConduitRedstone.topology(level);
    }

    int run() {
        if (order.moving) return 0;
        order.moving = true;
        try {
            boolean starting = order.parts.isEmpty();
            var parts = starting ? select() : order.parts;
            if (parts.isEmpty()) return 0;
            available = true;
            if (observation != null) {
                observation.stock = true;
                for (var part : parts) {
                    observation.offered = Math.min(budget, observation.offered + part.remaining);
                    if (!settings.waitForBatch()) break;
                }
            }
            var destination = choose(parts);
            if (destination == null || !live()) return 0;
            if (starting) {
                order.parts.addAll(parts);
                order.receiver = new ConduitObservation.Endpoint(destination.conduit(), destination.face(),
                        destination.port().target, destination.port().rule, port.extractChannel);
            }
            if (routes != null) routes.beforeWrite();
            collect();
            if (starting) {
                if (taken == 0) {
                    order.parts.clear();
                    order.receiver = null;
                    return 0;
                }
                order.pending = false;
                if (port.roundRobin) port.cursor += advance;
            }
            if (live()) dispatch(destination);
            // The same goods can cross both boundaries this turn. Neither boundary exceeds its share.
            return Math.max(taken, delivered);
        } finally {
            order.moving = false;
            if (observation != null) observation.finish(budget, delivered, available, found);
            if (level.hasChunkAt(pos) && level.getBlockEntity(pos) != node) order.release(level, pos);
            else if (taken + delivered > 0) {
                node.setChanged();
                if (delivered > 0) node.extracted(level, arm, port.itemInterval());
            }
        }
    }

    private boolean live() {
        return !node.isRemoved() && node.portRevision() == revision && ConduitRedstone.topology(level) == topology
                && level.hasChunkAt(sourcePos) && !node.isSideClosed(arm) && port.extract;
    }

    private IItemHandler source() {
        return level.hasChunkAt(sourcePos) ? level.getCapability(Capabilities.ItemHandler.BLOCK, sourcePos, port.target) : null;
    }

    private static boolean same(ItemStack a, ItemStack b) {
        return !a.isEmpty() && !b.isEmpty() && ItemStack.isSameItemSameComponents(a, b);
    }

    private Deque<Part> select() {
        var parts = new ArrayDeque<Part>();
        var src = source();
        order.status = Status.SHORT;
        if (src == null) return parts;
        available = true;
        var filter = port.extractFilter;
        if (settings.mode() == Mode.RECIPE_RATIO) {
            if (filter.emptyItems() || filter.deny) {
                order.status = Status.FILTER;
                return parts;
            }
            for (int i = 0; i < filter.items.length; i++) {
                if (!filter.items[i].isEmpty()) parts.add(new Part(filter.items[i], settings.count(i)));
            }
            if (!supplied(src, parts)) parts.clear();
        } else {
            int slots = src.getSlots();
            int start = settings.mode() == Mode.SLOT_ROUND_ROBIN ? order.slot : 0;
            boolean afterLast = false;
            boolean byItem = settings.mode() == Mode.ITEM_ROUND_ROBIN;
            // Visit distinct types in first-appearance order. A repeated stack cannot buy another turn.
            var types = byItem ? net.minecraft.world.item.ItemStackLinkedSet.createTypeAndComponentsSet() : null;
            for (int i = 0; i < slots; i++) {
                int slot = Math.floorMod(start + i, slots);
                var sample = src.extractItem(slot, settings.amount(), true);
                if (sample.isEmpty()) continue;
                if (observation != null) observation.stock = true;
                int count = Math.min(budget, filter.spare(src, sample));
                if (count == 0) continue;
                if (byItem && !types.add(sample)) continue;
                if (parts.isEmpty() || afterLast) {
                    parts.clear();
                    parts.add(new Part(sample, count));
                    selectedSlot = slot;
                    if (!byItem || afterLast) break;
                }
                afterLast = same(order.last, sample);
            }
        }
        return parts;
    }

    /** Simulate the whole recipe before the first debit. Repeated samples share stock and reserve. */
    private boolean supplied(IItemHandler src, Deque<Part> parts) {
        for (var part : parts) {
            int exact = 0, matching = 0;
            for (var earlier : parts) {
                if (same(earlier.sample, part.sample)) exact += earlier.remaining;
                if (port.extractFilter.matchComponents ? same(earlier.sample, part.sample)
                        : ItemStack.isSameItem(earlier.sample, part.sample)) matching += earlier.remaining;
                if (earlier == part) break;
            }
            int reserve = port.extractFilter.level(part.sample);
            if (reserve >= 0 && port.extractFilter.held(src, part.sample) < reserve + matching) return false;
            for (int i = 0; i < src.getSlots() && exact > 0; i++) {
                var stack = src.extractItem(i, Math.min(64, exact), true);
                if (!stack.isEmpty() && observation != null) observation.stock = true;
                if (same(stack, part.sample)) exact -= src instanceof TieredStoragePort
                        ? TieredStoragePort.quantity(src, i, stack) : stack.getCount();
            }
            if (exact > 0) return false;
            if (!settings.waitForBatch()) break;
        }
        return true;
    }

    private int room(ConduitItemRouting.Target target, ItemStack sample, int count) {
        if (settings.cap() != 0) {
            int space = settings.cap();
            var h = target.handler();
            for (int i = 0; i < h.getSlots() && space > 0; i++) {
                var stack = h.getStackInSlot(i);
                if (same(sample, stack)) space -= TieredStoragePort.quantity(h, i, stack);
            }
            count = Math.min(count, space);
        }
        if (count <= 0) return 0;
        return target.room(sample.copyWithCount(Math.min(sample.getMaxStackSize(), count)));
    }

    private ConduitRoutes.Receiver choose(Deque<Part> parts) {
        var receivers = ConduitRoutes.Pull.find(routes, level, pos, sourcePos, port);
        if (order.receiver != null) {
            order.status = Status.LOCKED;
            for (var r : receivers) {
                if (order.receiver.matches(r, port.extractChannel)) {
                    if (!level.hasChunkAt(r.pos()) || ConduitItemRouting.resolve(level, r) == null) return null;
                    if (parts.stream().anyMatch(p -> !r.port().insertFilter.test(p.sample))) {
                        order.status = Status.ROUTE;
                        return null;
                    }
                    found = true;
                    return r;
                }
            }
            return null;
        }
        order.status = Status.ROUTE;
        int rank = 0, prior = 0;
        for (var r : ConduitRoutes.order(receivers, v -> v.port().priority, port.cursor, port.roundRobin)) {
            rank = prior == r.port().priority ? rank + 1 : 1;
            prior = r.port().priority;
            if (!live()) return null;
            if (!level.hasChunkAt(r.pos()) || parts.stream().anyMatch(p -> !r.port().insertFilter.test(p.sample))) continue;
            var target = ConduitItemRouting.resolve(level, r);
            if (target == null) continue;
            found = true;
            for (var part : parts) {
                int n = room(target, part.sample, Math.min(part.remaining, budget));
                if (n > 0 && ItemHandlerHelper.insertItemStacked(target.handler(), part.sample.copyWithCount(n), true).getCount() < n) {
                    advance = rank;
                    return r;
                }
                if (observation != null) observation.offer(r, n, 0, 0);
                if (!settings.waitForBatch()) break;
            }
            order.status = Status.FULL;
        }
        return null;
    }

    private void collect() {
        boolean ratio = settings.mode() == Mode.RECIPE_RATIO;
        available = true;
        for (var part : order.parts) {
            while (part.needed() > 0 && live()) {
                if (taken >= budget) { order.status = Status.COLLECTING; return; }
                var src = source();
                available = src != null;
                order.status = Status.SHORT;
                if (src == null) return;
                int slot = ratio || part.paid > 0 ? 0 : selectedSlot;
                int count = 0;
                for (; slot < src.getSlots(); slot++) {
                    var sample = src.extractItem(slot, Math.min(budget - taken, part.needed()), true);
                    if (same(sample, part.sample)) count = port.extractFilter.spare(src, sample);
                    if (count > 0 || !ratio && part.paid == 0) break;
                }
                if (count == 0 || !live()) return;
                var stack = src.extractItem(slot, count, false);
                if (stack.isEmpty()) return;
                if (!same(stack, part.sample)) {
                    var back = source();
                    var rest = back == null ? stack : ItemHandlerHelper.insertItemStacked(back, stack, false);
                    if (!rest.isEmpty()) Block.popResource(level, pos, rest);
                    return;
                }
                part.paid += stack.getCount();
                taken += stack.getCount();
                if (!ratio) {
                    order.slot = slot + 1;
                    order.last = part.sample;
                }
            }
            if (!settings.waitForBatch()) break;
        }
    }

    private void dispatch(ConduitRoutes.Receiver receiver) {
        if (settings.waitForBatch() && order.parts.stream().anyMatch(part -> part.needed() > 0)) return;
        // A capped ingredient can need a different paid ingredient to start the machine and free space.
        // Only a prepaid order can pass a blocked part. Streamed orders keep strict ingredient order.
        var pending = order.parts.iterator();
        while (pending.hasNext() && delivered < budget && live()) {
            var part = pending.next();
            if (part.needed() > 0) return;
            if (!level.hasChunkAt(receiver.pos())) { order.status = Status.LOCKED; return; }
            var target = ConduitItemRouting.resolve(level, receiver);
            if (target == null) { order.status = Status.LOCKED; return; }
            int n = room(target, part.sample, Math.min(part.paid, budget - delivered));
            int accepted = n == 0 ? 0 : n - ItemHandlerHelper.insertItemStacked(target.handler(), part.sample.copyWithCount(n), true).getCount();
            order.status = Status.FULL;
            if (!live()) return;
            if (accepted == 0) {
                if (!settings.waitForBatch()) return;
                continue;
            }
            var rest = ItemHandlerHelper.insertItemStacked(target.handler(), part.sample.copyWithCount(accepted), false);
            int moved = accepted - rest.getCount();
            if (observation != null) observation.offer(receiver, n, accepted, moved, part.sample.getItem());
            if (moved <= 0) return;
            delivered += moved;
            part.paid -= moved;
            part.remaining -= moved;
            if (part.remaining == 0) pending.remove();
            order.status = Status.SENDING;
            ConduitTraffic.moved(level, receiver.route(), arm, part.sample.getItem());
            if (moved < accepted || !settings.waitForBatch()) break;
        }
        if (order.parts.isEmpty()) {
            order.receiver = null;
            order.status = Status.DONE;
        }
    }
}
