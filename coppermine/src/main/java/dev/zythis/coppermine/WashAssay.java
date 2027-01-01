package dev.zythis.coppermine;

import static dev.zythis.coppermine.ConduitDomain.ITEM;
import static net.minecraft.core.Direction.UP;

import java.util.Deque;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/** The ordinary outlet cannot see a reserved head. Offer it only on the commissioned split's turn. */
final class WashAssay {
    private WashAssay() {}

    /** Negative means proceed with the ordinary (unreserved) capability. Zero holds the same head. */
    static int move(HydraulicWashingChamberEntity washer, Deque<ItemStack> queue, CopperlineConduitEntity split,
                    ConduitPort pull, ConduitObservation.Pulse pulse, int batch, ConduitRoutes.Pull routes) {
        var head = queue.peekFirst();
        if (head == null) return -1;
        var lot = WorkshopSpecialists.assayLot(washer);
        if (!AssayRecovery.holds(washer, lot, head)) return -1;
        var level = (ServerLevel) washer.getLevel();
        var bin = destination(level, lot, head);
        if (bin == null || !washer.workingDrive() || !split.getBlockPos().equals(washer.getBlockPos().below())
                || !primary(split, pull) || !pull.extractFilter.test(head) || !split.allows(level, pull)
                || !WorkshopSpecialists.active(washer)) return 0;

        var state = MillUpgrade.registered(level, lot.local(3, 1, 2)).getCompound(WorkshopSetup.KEY);
        var job = WashHouseJobs.find(state.getString("Job"));
        if (job == null || !job.mixed()) return 0;
        var outlet = bin.below();
        var direction = Direction.fromDelta(outlet.getX() - split.getBlockPos().getX(), 0,
            outlet.getZ() - split.getBlockPos().getZ());
        if (direction == null || split.isSideClosed(direction)
                || !(level.getBlockEntity(outlet) instanceof CopperlineConduitEntity node)
                || node.isSideClosed(direction.getOpposite()) || WashOrderGuide.open(level, bin) == null) return 0;
        var insert = node.port(ITEM, UP);
        if (!primary(node, insert) || !insert.insertFilter.test(head)) return 0;
        var key = outlet.equals(lot.local(1, 4, 7)) ? "wash.tails" : "wash.metals";
        var learned = state.getCompound("Learned");
        if (!split.getBlockPos().equals(BlockPos.of(learned.getCompound("wash.charge").getLong("At")))
                || !outlet.equals(BlockPos.of(learned.getCompound(key).getLong("At")))) return 0;
        var expected = WashTower.outletFaces(level, lot, job, key);
        if (!WorkshopConnections.equivalent(pull, expected.pull())
                || !WorkshopConnections.equivalent(insert, expected.insert())) return 0;

        var offered = head.copyWithCount(Math.min(batch, head.getCount()));
        if (pulse != null) {
            pulse.stock = true;
            pulse.offered += offered.getCount();
        }
        for (var receiver : ConduitRoutes.Pull.find(routes, level, split.getBlockPos(), washer.getBlockPos(), pull)) {
            if (receiver.port() != insert || receiver.distance() != 1 || receiver.face() != UP
                    || !receiver.conduit().equals(outlet) || !receiver.pos().equals(bin)) continue;
            var target = ConduitItemRouting.resolve(level, receiver);
            if (target == null) return 0;
            int room = target.room(offered);
            int accepted = room - ItemHandlerHelper.insertItemStacked(target.handler(), offered.copyWithCount(room), true).getCount();
            if (accepted <= 0) {
                if (pulse != null) pulse.offer(receiver, room, 0, 0);
                return 0;
            }
            if (routes != null) routes.beforeWrite();
            // Debit before the native bin can notify its neighbors. Retain the unpaid tail in the saved FIFO.
            var portion = head.split(accepted);
            var left = ItemHandlerHelper.insertItemStacked(target.handler(), portion, false);
            head.grow(left.getCount());
            if (head.isEmpty()) queue.removeFirst();
            int moved = accepted - left.getCount();
            if (pulse != null) pulse.offer(receiver, room, accepted, moved, offered.getItem());
            if (moved > 0) ConduitTraffic.moved(level, target.route(), UP, offered.getItem());
            return moved;
        }
        return 0;
    }

    private static BlockPos destination(ServerLevel level, WorkshopLot lot, ItemStack head) {
        if (!level.hasChunkAt(lot.local(1, 5, 7)) || !level.hasChunkAt(lot.local(2, 5, 6))) return null;
        boolean rear = head.is(net.minecraft.world.item.Items.FLINT) || head.is(net.minecraft.world.item.Items.CLAY_BALL);
        if (!WashTower.upright(level, lot, rear)) return null;
        return rear ? lot.local(1, 5, 7) : lot.local(2, 5, 6);
    }

    private static boolean primary(CopperlineConduitEntity node, ConduitPort port) {
        return node.port(ITEM, UP) == port && !node.isRemoved() && !node.fitted(UP)
            && !node.isSideClosed(UP) && !node.hasAdditionalRoutes(ITEM, UP);
    }
}
