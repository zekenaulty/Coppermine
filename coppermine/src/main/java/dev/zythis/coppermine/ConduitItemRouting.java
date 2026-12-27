package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;

/** Item receivers of a conduit network. Sources are a precision inlet or a conduit's own extracting face. */
final class ConduitItemRouting {
    /** A receiving inventory, seen through its face's insert filter. */
    record Target(BlockPos pos, IItemHandler handler, int priority, ConduitRoutes.Receiver receiver) {
        Target(BlockPos pos, IItemHandler handler) { this(pos, handler, 0, null); }
        Target(BlockPos pos, IItemHandler handler, int priority) { this(pos, handler, priority, null); }

        ConduitRoutes.Route route() { return receiver == null ? null : receiver.route(); }

        /** How many of {@code s} the filter lets in now; the inventory may still have less room. */
        int room(ItemStack s) {
            return handler instanceof Filtered f ? f.filter.room(f.inner, s) : s.getCount();
        }
    }

    /** Every inserting face on any channel, for a precision inlet. */
    static List<Target> targets(ServerLevel l, BlockPos start, BlockPos extractor, BlockPos source) {
        return targets(l, start, -1, extractor, source);
    }

    static List<Target> targets(ServerLevel l, BlockPos start, int channel, BlockPos... skip) {
        return targets(l, ConduitRoutes.receivers(l, start, ConduitDomain.ITEM, channel, ConduitTraffic.collect(l, start), skip));
    }

    static List<Target> targets(ServerLevel l, List<ConduitRoutes.Receiver> receivers) {
        var result = new ArrayList<Target>();
        for (var r : receivers) {
            if (!l.hasChunkAt(r.pos())) continue;
            var target = resolve(l, r);
            if (target != null) result.add(target);
        }
        return result;
    }

    static Target resolve(ServerLevel level, ConduitRoutes.Receiver receiver) {
        var port = receiver.port();
        var h = level.getCapability(Capabilities.ItemHandler.BLOCK, receiver.pos(), port.target);
        if (h == null) return null;
        var filter = port.insertFilter;
        return new Target(receiver.pos(), filter.isDefault() ? h : new Filtered(h, filter), port.priority, receiver);
    }

    /** An inventory that only accepts what the face's insert filter allows, up to its stock levels. */
    static final class Filtered implements IItemHandler {
        final IItemHandler inner;
        final ConduitFilter filter;

        Filtered(IItemHandler inner, ConduitFilter filter) {
            this.inner = inner;
            this.filter = filter;
        }

        @Override public int getSlots() { return inner.getSlots(); }
        @Override public ItemStack getStackInSlot(int slot) { return inner.getStackInSlot(slot); }
        @Override public int getSlotLimit(int slot) { return inner.getSlotLimit(slot); }
        @Override public boolean isItemValid(int slot, ItemStack s) { return filter.test(s) && inner.isItemValid(slot, s); }
        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) { return inner.extractItem(slot, amount, simulate); }

        @Override public ItemStack insertItem(int slot, ItemStack s, boolean simulate) {
            if (s.isEmpty()) return s;
            int room = filter.room(inner, s);
            if (room <= 0) return s;
            if (room >= s.getCount()) return inner.insertItem(slot, s, simulate);
            var rest = inner.insertItem(slot, s.copyWithCount(room), simulate);
            return s.copyWithCount(s.getCount() - room + rest.getCount());
        }
    }
}
