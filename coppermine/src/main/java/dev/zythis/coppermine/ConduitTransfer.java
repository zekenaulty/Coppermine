package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.minecraft.world.item.ItemStack;
import java.util.function.UnaryOperator;

/**
 * What an extracting conduit face does when its turn comes. Nothing is buffered in the conduit: a move only
 * happens once a receiver has said it will take it, and anything a receiver hands back returns to the source.
 */
final class ConduitTransfer {
    private ConduitTransfer() {}

    // Receiver order is fixed for a pull. Advancing per slot or tank can skip the same receiver forever.
    private static void delivered(ServerLevel level, CopperlineConduitEntity be, Direction side, ConduitPort port,
                                  int interval, int advance) {
        if (port.roundRobin) port.cursor += advance;
        be.setChanged();
        be.extracted(level, side, interval);
    }

    /** Moves up to the face's batch of items, each slot to the first receiver in turn that takes it. */
    static void items(ServerLevel l, CopperlineConduitEntity be, Direction side, ConduitPort port) {
        items(l, be, side, port, null, port.itemBatch(), null);
    }

    static int items(ServerLevel l, CopperlineConduitEntity be, Direction side, ConduitPort port,
                     ConduitObservation.Pulse pulse, int batch, ConduitRoutes.Pull routes) {
        var pos = be.getBlockPos();
        var sourcePos = pos.relative(side);
        var source = l.getCapability(Capabilities.ItemHandler.BLOCK, sourcePos, port.target);
        if (source == null) {
            if (pulse != null) pulse.finish(batch, 0, false, false);
            return 0;
        }
        // Poll once, and share one receiver order across all eligible offers in this pull.
        List<ConduitItemRouting.Target> ordered = null;
        ConduitItemRouting.Space space = null;
        boolean canInspect = true;
        int advance = 1;
        int budget = batch;
        var host = batch > 64 ? l.getBlockEntity(sourcePos) : null;
        long revision = be.portRevision();
        slots:
        for (int slot = 0; slot < source.getSlots() && budget > 0; slot++) {
            var offered = source.extractItem(slot, Math.min(64, budget), true);
            if (offered.isEmpty()) continue;
            if (pulse != null) pulse.stock = true;
            int spare = port.extractFilter.spare(source, offered);
            if (spare <= 0) continue;
            if (spare < offered.getCount()) offered = offered.copyWithCount(spare);
            if (pulse != null) pulse.offered += offered.getCount();
            if (ordered == null) {
                var targets = ConduitItemRouting.targets(l, ConduitRoutes.Pull.find(routes, l, pos, sourcePos, port));
                if (targets.isEmpty()) break;
                ordered = ConduitRoutes.order(targets, ConduitItemRouting.Target::priority, port.cursor, port.roundRobin);
            }
            // If a filtered receiver declines, resume after the first actual recipient in its tier.
            int rank = 0, prior = 0;
            for (int index = 0; index < ordered.size(); index++) {
                var t = ordered.get(index);
                rank = t.priority() == prior ? rank + 1 : 1;
                prior = t.priority();
                int room = t.room(offered);
                int accepted = 0;
                if (room > 0 && (space == null || !space.excludes(index, offered))) {
                    accepted = room - ItemHandlerHelper.insertItemStacked(t.handler(), offered.copyWithCount(room), true).getCount();
                    if (accepted <= 0) {
                        if (canInspect) {
                            canInspect = false;
                            space = ConduitItemRouting.Space.inspect(l, sourcePos, source, ordered);
                        }
                        if (space != null && !space.refused(index, t.handler())) space = null;
                    }
                }
                if (accepted <= 0) {
                    if (pulse != null) pulse.offer(t.receiver(), room, accepted, 0);
                    continue;
                }
                space = null;
                canInspect = false;
                var sample = offered.getItem();
                var sink = batch > 64 ? l.getBlockEntity(t.pos()) : null;
                if (routes != null) routes.beforeWrite();
                int moved = commit(l, pos, source, slot, accepted, t.handler(), rest -> ItemHandlerHelper.insertItemStacked(source, rest, false), pulse);
                if (pulse != null) pulse.offer(t.receiver(), room, accepted, moved);
                if (moved < 0) break;
                if (moved > 0 && budget == batch) advance = rank;
                budget -= moved;
                if (moved > 0) ConduitTraffic.moved(l, t.route(), side, sample);
                if (batch > 64 && budget > 0) {
                    // A write can synchronously replace either endpoint or withdraw a stage.
                    if (be.isRemoved() || revision != be.portRevision()
                            || !l.hasChunkAt(sourcePos) || l.getBlockEntity(sourcePos) != host
                            || !l.hasChunkAt(t.pos()) || l.getBlockEntity(t.pos()) != sink) break slots;
                    // Only a full stack earns another probe. The remaining budget bounds retries.
                    if (moved == 64) slot--;
                }
                break;
            }
        }
        if (pulse != null) pulse.finish(batch, batch - budget, true, ordered != null);
        if (budget < batch) delivered(l, be, side, port, port.itemInterval(), advance);
        return batch - budget;
    }

    /**
     * Takes up to {@code count} from the source slot and hands it to the receiver. A receiver that changed its mind
     * between the check and the move hands the rest back through {@code giveBack}; anything that still will not fit
     * drops at {@code pos}, so nothing is lost. Returns how many arrived, or -1 when the source gave nothing.
     * Direct station faces (#159) move through the same step as conduits.
     */
    static int commit(ServerLevel l, BlockPos pos, IItemHandler source, int slot, int count, IItemHandler target,
                      UnaryOperator<ItemStack> giveBack) {
        return commit(l, pos, source, slot, count, target, giveBack, null);
    }

    private static int commit(ServerLevel l, BlockPos pos, IItemHandler source, int slot, int count, IItemHandler target,
                              UnaryOperator<ItemStack> giveBack, ConduitObservation.Pulse pulse) {
        var taken = source.extractItem(slot, count, false);
        if (taken.isEmpty()) return -1;
        int extracted = taken.getCount();
        var actual = taken.getItem();
        var rest = ItemHandlerHelper.insertItemStacked(target, taken, false);
        int moved = extracted - rest.getCount();
        if (pulse != null && moved > 0) pulse.delivered(actual, moved);
        if (!rest.isEmpty()) rest = giveBack.apply(rest);
        if (!rest.isEmpty()) Block.popResource(l, pos, rest);
        return moved;
    }

    // A remote hop has no physical pipe between its endpoints.
    private static Direction step(BlockPos at, BlockPos other) {
        return at.distManhattan(other) == 1 ? Direction.fromDelta(other.getX() - at.getX(),
                other.getY() - at.getY(), other.getZ() - at.getZ()) : null;
    }

    record FluidTarget(IFluidHandler handler, ConduitFilter filter, int priority, ConduitRoutes.Route route) {}

    /** Moves up to the face's rate of fluid, tank by tank, to the first receiver in turn that takes it. */
    static void fluids(ServerLevel l, CopperlineConduitEntity be, Direction side, ConduitPort port) {
        fluids(l, be, side, port, port.rate() * ConduitPort.FLUID_INTERVAL, null);
    }

    static int fluids(ServerLevel l, CopperlineConduitEntity be, Direction side, ConduitPort port, int batch,
                      ConduitRoutes.Pull routes) {
        var pos = be.getBlockPos();
        var sourcePos = pos.relative(side);
        var source = l.getCapability(Capabilities.FluidHandler.BLOCK, sourcePos, port.target);
        if (source == null) return 0;
        // A nonempty tank may refuse extraction. Wait for a simulated drain before walking.
        List<FluidTarget> ordered = null;
        int advance = 1;
        int budget = batch;
        // Emptying a pooled entry shifts later types down, even if a new fill slot hides the change.
        // Keep each original type once. All reserve checks and typed drains still use the live port.
        List<FluidStack> types = source instanceof WorkshopFluidPort workshop ? workshop.compactingOffers() : List.of();
        for (int tank = 0; budget > 0 && tank < (types.isEmpty() ? source.getTanks() : types.size()); tank++) {
            var inTank = types.isEmpty() ? source.getFluidInTank(tank) : types.get(tank);
            if (inTank.isEmpty()) continue;
            int spare = port.extractFilter.spare(source, inTank.copyWithAmount(Math.min(budget, inTank.getAmount())));
            if (spare <= 0) continue;
            var offered = source.drain(inTank.copyWithAmount(spare), IFluidHandler.FluidAction.SIMULATE);
            if (offered.isEmpty()) continue;
            if (ordered == null) {
                var targets = new ArrayList<FluidTarget>();
                for (var r : ConduitRoutes.Pull.find(routes, l, pos, sourcePos, port)) {
                    if (!l.hasChunkAt(r.pos())) continue;
                    var h = l.getCapability(Capabilities.FluidHandler.BLOCK, r.pos(), r.port().target);
                    if (h != null) targets.add(new FluidTarget(h, r.port().insertFilter, r.port().priority, r.route()));
                }
                if (targets.isEmpty()) return 0;
                ordered = ConduitRoutes.order(targets, FluidTarget::priority, port.cursor, port.roundRobin);
            }
            int rank = 0, prior = 0;
            for (var t : ordered) {
                rank = t.priority() == prior ? rank + 1 : 1;
                prior = t.priority();
                int room = t.filter().room(t.handler(), offered);
                if (room <= 0) continue;
                int fits = t.handler().fill(offered.copyWithAmount(room), IFluidHandler.FluidAction.SIMULATE);
                if (fits <= 0) continue;
                if (routes != null) routes.beforeWrite();
                var drained = source.drain(offered.copyWithAmount(fits), IFluidHandler.FluidAction.EXECUTE);
                if (drained.isEmpty()) break;
                int filled = t.handler().fill(drained, IFluidHandler.FluidAction.EXECUTE);
                if (filled < drained.getAmount()) source.fill(drained.copyWithAmount(drained.getAmount() - filled), IFluidHandler.FluidAction.EXECUTE);
                if (filled > 0 && budget == batch) advance = rank;
                budget -= filled;
                if (filled > 0) {
                    var path = t.route().blocks();
                    for (int i = 0; i < path.size(); i++) {
                        var at = path.get(i);
                        if (!l.hasChunkAt(at) || !(l.getBlockEntity(at) instanceof CopperlineConduitEntity c)) continue;
                        var in = i == 0 ? side : step(at, path.get(i - 1));
                        var out = i + 1 == path.size() ? t.route().exit() : step(at, path.get(i + 1));
                        c.fluidMoved(drained.getFluid(), filled, in, out);
                    }
                }
                break;
            }
        }
        if (budget < batch) delivered(l, be, side, port, ConduitPort.FLUID_INTERVAL, advance);
        return batch - budget;
    }

    /**
     * Draws FE from the block beside the face into the network. Energy from a Copperline battery serves only
     * machines, as a battery's own push does; energy from anything else may also fill batteries.
     */
    static int energy(ServerLevel l, CopperlineConduitEntity be, Direction side, ConduitPort port) {
        var sourcePos = be.getBlockPos().relative(side);
        var cap = l.getCapability(Capabilities.EnergyStorage.BLOCK, sourcePos, port.target);
        if (cap == null || !cap.canExtract()) return 0;
        int available = cap.extractEnergy(port.rate() * FeNetwork.STEP, true);
        if (available <= 0) return 0;
        int given = FeNetwork.push(l, be.getBlockPos(), available, cap instanceof FeNetwork.Storage, sourcePos);
        if (given > 0 && cap.extractEnergy(given, false) > 0) be.extracted(l, side, FeNetwork.STEP);
        return given;
    }
}
