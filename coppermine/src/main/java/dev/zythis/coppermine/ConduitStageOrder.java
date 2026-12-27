package dev.zythis.coppermine;

import java.util.ArrayList;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntity;

import static dev.zythis.coppermine.ConduitDomain.ITEM;

/** A single bounded sample on the selected local arm. The menu owns authority and lifetime. */
final class ConduitStageOrder implements AutoCloseable {
    private static final int LIMIT = 16;
    private final CopperlineConduitEntity node;
    private final BlockEntity source;
    private final Direction arm, products;
    private final long revision, start;
    private final int color, slot, initial;
    private final ConduitObservation.Product product;
    private final ConduitObservation.Window window;

    record Report(int ticks, int armDelivered, int colorDelivered, int full, int deferred,
                  Item item, int initial, int stocked, int delivered, int lastTick,
                  int nextColor, Direction nextTarget, int nextRule, boolean fullProducts) {
        boolean trySplit() {
            return item != null && stocked > 0 && delivered == 0 && armDelivered > 0 && fullProducts;
        }
    }

    private ConduitStageOrder(ServerLevel level, CopperlineConduitEntity node, BlockEntity source,
                              ConduitHardware.Key key, Direction products, int slot, int initial, ConduitObservation.Product product,
                              ConduitObservation.Window window) {
        this.node = node;
        this.source = source;
        arm = key.arm();
        color = key.color();
        revision = node.portRevision();
        start = level.getGameTime();
        this.products = products;
        this.slot = slot;
        this.initial = initial;
        this.product = product;
        this.window = window;
    }

    private static boolean allowed(ServerPlayer actor, CopperlineConduitEntity node, Direction arm) {
        var level = actor.serverLevel();
        var from = node.getBlockPos().relative(arm);
        if (node.getLevel() != level || !actor.canInteractWithBlock(from, 4)
                || !ConduitWorldAccess.permitted(actor, from)) return false;
        var table = ProjectTableEntity.at(level, from);
        return table == null || StorageTransfer.tableUnlocked(actor, table);
    }

    static ConduitStageOrder open(ServerPlayer actor, CopperlineConduitEntity node, ConduitHardware.Key key, int ticks) {
        var level = actor.serverLevel();
        var arm = key.arm();
        var pos = node.getBlockPos();
        var from = pos.relative(arm);
        if (key.domain() != ITEM || node.isSideClosed(arm) || node.fitted(arm) || !allowed(actor, node, arm))
            return null;
        var source = level.getBlockEntity(from);
        var endpoints = new ArrayList<ConduitObservation.Endpoint>();
        Direction products = null;
        int rules = 0;
        for (var p : node.routes(ITEM, arm)) {
            if (!p.extract) continue;
            if (endpoints.size() == LIMIT) return null;
            endpoints.add(new ConduitObservation.Endpoint(pos, arm, p.target, p.rule, p.extractChannel));
            if (p.extractChannel == key.color() && p.control != ConduitPort.Control.NEVER
                    && p.speed == ConduitPort.ITEM_RATES.length - 1
                    && source instanceof AdvancedRefineryEntity refinery
                    && refinery.table().sideMode(p.target) == ProjectTableEntity.PortMode.PRODUCTS
                    && (products == null || products == p.target)) {
                products = p.target;
                rules |= 1 << p.rule;
            }
        }
        // Sample a later, distinct drawer group. Stock is no guarantee of eligibility or demand.
        // Inspect only the first page of this native store. Never probe an unknown handler for a hint.
        int slot = -1, initial = 0;
        ConduitObservation.Product product = null;
        if (products != null && source instanceof AdvancedRefineryEntity refinery) {
            var table = refinery.table();
            Item first = null;
            for (int i = 0; i < Math.min(ProjectTableEntity.PAGE, table.drawerSlots()); i++) {
                int physical = ProjectTableEntity.GRID + i;
                var stack = table.drawerPreview(physical);
                if (stack.isEmpty()) continue;
                if (first == null) first = stack.getItem();
                else if (!stack.is(first)) {
                    slot = physical;
                    initial = table.drawerCount(slot);
                    product = new ConduitObservation.Product(stack.getItem(), key.color(), products, rules,
                            64 * (1 + node.hardware().count(key)));
                    break;
                }
            }
        }
        var window = ConduitObservation.arm(level, endpoints, ticks, product);
        return window == null ? null : new ConduitStageOrder(level, node, source, key, products, slot, initial, product, window);
    }

    /** Report only a complete window. A replacement, moved interface or changed configuration invalidates it. */
    Report read(ServerPlayer actor) {
        var level = actor.serverLevel();
        var pos = node.getBlockPos();
        var from = pos.relative(arm);
        if (node.isRemoved() || node.getLevel() != level || node.portRevision() != revision
                || !Postmark.loaded(level, pos) || level.getBlockEntity(pos) != node
                || !allowed(actor, node, arm) || level.getBlockEntity(from) != source) return null;
        var reading = window.read(level);
        if (reading == null || !reading.complete() || level.getGameTime() - start > reading.ticks() + 3) return null;
        int total = 0, selected = 0, full = 0, deferred = 0;
        for (var flow : reading.sources()) {
            total += flow.accepted();
            if (flow.source().channel() == color) {
                selected += flow.accepted();
                full += flow.fullPulses();
                deferred += flow.deferred();
            }
        }
        int stocked = 0;
        if (product != null && source instanceof AdvancedRefineryEntity refinery) {
            var table = refinery.table();
            if (table.sideMode(products) != ProjectTableEntity.PortMode.PRODUCTS
                    || slot - ProjectTableEntity.GRID >= table.drawerSlots()) return null;
            var stack = table.drawerPreview(slot);
            if (!stack.isEmpty() && !stack.is(product.item)) return null;
            stocked = table.drawerCount(slot);
        }
        var schedule = node.port(ITEM, arm).schedule;
        var next = schedule == null ? null : schedule.nextItem(level.getGameTime() + pos.asLong());
        return new Report(reading.ticks(), total, selected, full, deferred,
                product == null ? null : product.item, initial, stocked, product == null ? 0 : product.delivered,
                product == null || product.delivered == 0 ? -1 : (int) (product.last - start),
                next == null ? -1 : next.extractChannel, next == null ? null : next.target, next == null ? -1 : next.rule,
                product != null && product.full);
    }

    @Override public void close() { window.close(); }
}
