package dev.zythis.coppermine;

import static dev.zythis.coppermine.ConduitDomain.ITEM;
import static net.minecraft.core.Direction.DOWN;
import static net.minecraft.core.Direction.UP;

import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;

/** One scheduled upper-barrel offer. A source callback can change the rack before the Chamber accepts. */
record WashFeed(ServerLevel level, WorkshopLot lot, CopperlineConduitEntity node, ConduitPort pull,
                ConduitPort send, HydraulicWashingChamberEntity washer, RandomizableContainerBlockEntity source,
                ItemStack sample, int limit) {

    static WashFeed check(ServerLevel level, CopperlineConduitEntity node, ConduitPort pull,
                          ConduitRoutes.Receiver receiver, ItemStack offered, boolean stage) {
        if (receiver.distance() != 0 || receiver.face() != DOWN || receiver.port().target != UP
                || !receiver.conduit().equals(node.getBlockPos()) || node.port(ITEM, UP) != pull
                || !(level.getBlockEntity(receiver.pos()) instanceof HydraulicWashingChamberEntity washer)) return null;
        var lot = WorkshopSpecialists.assayLot(washer);
        if (lot == null) return null;
        var source = WashOrderGuide.open(level, node.getBlockPos().above());
        // The fallback is one item per scheduled pull. An extraction stage's extra turn adds nothing to it.
        int limit = source == null ? 0 : bulk(level, lot, node, pull, receiver.port(), washer) ? pull.itemBatch() : stage ? 0 : 1;
        return new WashFeed(level, lot, node, pull, receiver.port(), washer, source, offered, limit);
    }

    /** Keep the old single-item fallback on the authored V inlet. The conduit still owns the clock. */
    private static boolean bulk(ServerLevel level, WorkshopLot lot, CopperlineConduitEntity node,
                                ConduitPort pull, ConduitPort send, HydraulicWashingChamberEntity washer) {
        if (!washer.workingDrive() || !AssayRecovery.completeRack(level, lot)
                || WashOrderGuide.open(level, lot.local(1, 5, 7)) == null
                || WashOrderGuide.open(level, lot.local(2, 5, 6)) == null
                || node.hasAdditionalRoutes(ITEM, UP) || node.hasAdditionalRoutes(ITEM, DOWN)
                || !WorkshopSpecialists.active(washer)) return false;
        var state = MillUpgrade.registered(level, lot.local(3, 1, 2)).getCompound(WorkshopSetup.KEY);
        var learned = state.getCompound("Learned").getCompound("wash.bulk");
        if (!learned.contains("At", Tag.TAG_LONG) || learned.getLong("At") != node.getBlockPos().asLong()) return false;
        var order = WashHouseJobs.find(state.getString("Job"));
        if (order == null || order.rewash() || order.dough()) return false;
        return WorkshopConnections.equivalent(pull, WashTower.stockFace(order).settings())
            && WorkshopConnections.equivalent(send, WashTower.inletFace(order).settings());
    }

    boolean accepts(ItemStack paid) {
        var at = node.getBlockPos();
        return ItemStack.isSameItemSameComponents(sample, paid) && paid.getCount() <= limit && paid.getCount() <= pull.itemBatch()
            && level.hasChunkAt(at) && level.getBlockEntity(at) == node && level.getBlockEntity(at.below()) == washer
            && WashOrderGuide.open(level, at.above()) == source && lot.equals(WorkshopSpecialists.assayLot(washer))
            && node.port(ITEM, UP) == pull && node.port(ITEM, DOWN) == send && pull.extract && send.insert
            && pull.extractChannel == send.insertChannel && !node.isSideClosed(UP) && !node.isSideClosed(DOWN)
            && !node.fitted(UP) && !node.fitted(DOWN) && node.allows(level, pull)
            && pull.extractFilter.test(paid) && send.insertFilter.test(paid)
            && (limit <= 1 || bulk(level, lot, node, pull, send, washer));
    }
}
