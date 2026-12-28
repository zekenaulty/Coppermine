package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.wrapper.InvWrapper;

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

    /**
     * A negative result for one rule, only before its first attempted write. A simulation on an
     * unfamiliar source or peer could open space as a side effect. Require exact native stores
     * throughout, with no pending loot. Never carry the answer across pulls or between colors.
     */
    static final class Space {
        private final ItemStack[] only;

        private Space(int size) { only = new ItemStack[size]; }

        static Space inspect(ServerLevel level, BlockPos pos, IItemHandler source, List<Target> targets) {
            if (!nativeStore(level, pos, source)) return null;
            for (var t : targets) if (!nativeStore(level, t.pos(), t.handler())) return null;
            return new Space(targets.size());
        }

        private static boolean nativeStore(ServerLevel level, BlockPos pos, IItemHandler handler) {
            if (handler instanceof Filtered f) handler = f.inner;
            if (handler.getClass() != InvWrapper.class
                    && !(handler instanceof TieredStoragePort.Ordinary ordinary && ordinary.live())) return false;
            return ((InvWrapper) handler).getInv() instanceof TieredStorageEntity store && !store.isRemoved()
                    && !store.protectedStock() && store.getLootTable() == null
                    && level.hasChunkAt(pos) && level.getBlockEntity(pos) == store;
        }

        boolean excludes(int index, ItemStack offered) {
            var shape = only[index];
            return shape != null && (shape.isEmpty() || !ItemStack.isSameItemSameComponents(shape, offered));
        }

        // Unseen receivers have a null entry. EMPTY means full. Otherwise the recorded stack
        // is the only kind with room. Stop using this shortcut on any more general layout.
        boolean refused(int index, IItemHandler handler) {
            if (only[index] != null) return true;
            ItemStack shape = ItemStack.EMPTY;
            for (int i = 0; i < handler.getSlots(); i++) {
                var in = handler.getStackInSlot(i);
                if (in.isEmpty()) return false;
                if (in.getCount() >= Math.min(in.getMaxStackSize(), handler.getSlotLimit(i))) continue;
                if (!shape.isEmpty() && !ItemStack.isSameItemSameComponents(shape, in)) return false;
                shape = in;
            }
            only[index] = shape;
            return true;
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
        int quantity(int slot, ItemStack visible) { return TieredStoragePort.quantity(inner, slot, visible); }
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
