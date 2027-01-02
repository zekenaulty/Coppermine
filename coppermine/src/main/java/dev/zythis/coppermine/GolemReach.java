package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * What a golem can reach besides its workstation: the storage and fluid sources among the 26 blocks around it.
 *
 * <p>Which blocks count is data, not code. A block is reached only if it is in one of these block tags, so a furnace
 * or another mod's machine is never mistaken for a chest just because it has slots:
 * <ul>
 *   <li>{@code coppermine:golem_reach/storage}: chests, barrels, vaults. Golems fetch missing ingredients from them, and
 *       put finished items there when the workstation drawer is full.</li>
 *   <li>{@code coppermine:golem_reach/conveyors}: depots and belts. Golems take ingredients off them, but never put
 *       finished items back on: a conveyor carries things somewhere, it is not storage.</li>
 *   <li>{@code coppermine:golem_reach/fluid_sources}: Springs and tanks. Golems draw water, lava and other recipe fluids
 *       from them.</li>
 * </ul>
 * A mod added later joins by adding its blocks to these tags, with {@code "required": false} entries so the pack still
 * loads without it. Machines that need slot roles (fuel, input, output) are a separate, later layer.
 */
public final class GolemReach {
    public static final TagKey<Block> STORAGE = TagKey.create(Registries.BLOCK, Copperline.id("golem_reach/storage"));
    public static final TagKey<Block> CONVEYORS = TagKey.create(Registries.BLOCK, Copperline.id("golem_reach/conveyors"));
    public static final TagKey<Block> FLUID_SOURCES = TagKey.create(Registries.BLOCK, Copperline.id("golem_reach/fluid_sources"));

    private record Port<T>(BlockPos pos, T handler, boolean takeOnly, Block source) {}
    record Pickup(Item item, Block source, BlockPos pos) {}
    record Take(List<ItemStack> stacks, Pickup last) {}
    private final List<Port<IItemHandler>> stores;
    private final List<Port<IFluidHandler>> fluids;

    private GolemReach(List<Port<IItemHandler>> stores, List<Port<IFluidHandler>> fluids) {
        this.stores = stores;
        this.fluids = fluids;
    }

    public static final GolemReach NONE = new GolemReach(List.of(), List.of());

    /** The tagged storage and fluid sources around {@code golem}, never including {@code skip} (its workstation). */
    public static GolemReach around(Level level, BlockPos golem, BlockPos skip) {
        if (level == null || level.isClientSide) return NONE;
        var stores = new ArrayList<Port<IItemHandler>>();
        var fluids = new ArrayList<Port<IFluidHandler>>();
        for (BlockPos at : BlockPos.betweenClosed(golem.offset(-1, -1, -1), golem.offset(1, 1, 1))) {
            if (at.equals(golem) || at.equals(skip) || !GolemOperator.ticking((net.minecraft.server.level.ServerLevel) level, at)) continue;
            var state = level.getBlockState(at);
            boolean conveyor = state.is(CONVEYORS), store = conveyor || state.is(STORAGE), source = state.is(FLUID_SOURCES);
            if (!store && !source) continue;
            // Ask from the face that looks toward the golem.
            Direction face = Direction.getNearest(golem.getX() - at.getX(), golem.getY() - at.getY(), golem.getZ() - at.getZ());
            var pos = at.immutable();
            if (store) {
                var h = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, face);
                if (h != null) stores.add(new Port<>(pos, h, conveyor && !state.is(STORAGE), state.getBlock()));
            }
            if (source) {
                var h = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, face);
                if (h != null) fluids.add(new Port<>(pos, h, false, state.getBlock()));
            }
        }
        return stores.isEmpty() && fluids.isEmpty() ? NONE : new GolemReach(stores, fluids);
    }

    public boolean hasStorage() { return !stores.isEmpty(); }
    public boolean hasFluids() { return !fluids.isEmpty(); }
    public List<BlockPos> storagePositions() { return stores.stream().map(Port::pos).toList(); }

    /** How many items matching {@code filter} the reached storage holds. */
    public int count(Predicate<ItemStack> filter) {
        long n = 0;
        for (var p : stores) for (int i = 0; i < p.handler().getSlots(); i++) {
            var s = p.handler().getStackInSlot(i);
            if (!s.isEmpty() && filter.test(s)) n += TieredStoragePort.quantity(p.handler(), i, s);
        }
        return (int) Math.min(n, Integer.MAX_VALUE);
    }

    /** Takes up to {@code max} items matching {@code filter}, as stacks of one kind each. */
    public List<ItemStack> take(Predicate<ItemStack> filter, int max) {
        return takeWithSource(filter, max).stacks();
    }

    Take takeWithSource(Predicate<ItemStack> filter, int max) {
        return takeWithSource(filter, max, (pos, stack) -> true);
    }

    Take takeWithSource(Predicate<ItemStack> filter, int max, java.util.function.BiPredicate<BlockPos, ItemStack> allowed) {
        Pickup last = null;
        var out = new ArrayList<ItemStack>();
        for (var p : stores) {
            var h = p.handler();
            for (int i = 0; i < h.getSlots() && max > 0; i++) {
                var s = h.getStackInSlot(i);
                if (s.isEmpty() || !filter.test(s) || !allowed.test(p.pos(), s)) continue;
                var got = h.extractItem(i, Math.min(max, s.getMaxStackSize()), false);
                if (got.isEmpty()) continue;
                max -= got.getCount();
                // Identical stacks from different ports can merge. Attribute only the last actual extraction.
                last = new Pickup(got.getItem(), p.source(), p.pos());
                merge(out, got);
            }
        }
        return new Take(out, last);
    }

    boolean canTakeOne(Predicate<ItemStack> filter) {
        for(var port:stores){
            var handler=port.handler();
            for(int slot=0;slot<handler.getSlots();slot++){
                if(!filter.test(handler.getStackInSlot(slot)))continue;
                var extracted=handler.extractItem(slot,1,true);
                if(!extracted.isEmpty()&&filter.test(extracted))return true;
            }
        }
        return false;
    }
    /** One already-made item from a reached inventory, only when its exact stack fits the drawer. */
    public boolean fetchOne(ProjectTableEntity drawer,Predicate<ItemStack> filter) {
        for(var port:stores){
            var handler=port.handler();
            for(int i=0;i<handler.getSlots();i++){
                if(!filter.test(handler.getStackInSlot(i)))continue;
                var sample=handler.extractItem(i,1,true);
                if(sample.isEmpty()||!filter.test(sample)||!drawer.depositDrawer(-1,sample,true).isEmpty())continue;
                var got=handler.extractItem(i,1,false);
                if(!got.isEmpty()){
                    drawer.depositDrawer(-1,got,false);
                    return true;
                }
            }
        }
        return false;
    }
    private static void merge(List<ItemStack> into, ItemStack s) {
        for (var e : into) if (ItemStack.isSameItemSameComponents(e, s) && e.getCount() + s.getCount() <= e.getMaxStackSize()) { e.grow(s.getCount()); return; }
        into.add(s);
    }

    /** Puts every stack into the reached storage, or nothing at all. */
    public boolean putAll(List<ItemStack> stacks) {
        if (stacks.stream().allMatch(ItemStack::isEmpty)) return true;
        if (stores.stream().allMatch(Port::takeOnly)) return false;
        return putAll(stacks, stores.stream().filter(p -> !p.takeOnly()).map(Port::handler).toList());
    }

    static boolean putAll(List<ItemStack> stacks, List<IItemHandler> receivers) {
        // Plan slot by slot, counting what earlier stacks in this same batch would already have put there.
        record Slot(IItemHandler h, int i) {}
        Map<Slot, ItemStack> planned = new HashMap<>();
        var moves = new ArrayList<Object[]>();
        TieredStoragePort.Deposits deposits = null;
        for (var stack : stacks) {
            if (stack.isEmpty()) continue;
            int left = stack.getCount();
            for (var handler : receivers) {
                if (handler instanceof TieredStoragePort port) {
                    if (deposits == null) deposits = new TieredStoragePort.Deposits();
                    left = deposits.offer(port, stack.copyWithCount(left)).getCount();
                    if (left == 0) break;
                    continue;
                }
                for (int i = 0; i < handler.getSlots() && left > 0; i++) {
                    var key = new Slot(handler, i);
                    var before = planned.get(key);
                    if (before != null && !ItemStack.isSameItemSameComponents(before, stack)) continue;
                    int already = before == null ? 0 : before.getCount();
                    var trial = stack.copyWithCount(already + left);
                    int fits = trial.getCount() - handler.insertItem(i, trial, true).getCount() - already;
                    if (fits <= 0) continue;
                    planned.put(key, stack.copyWithCount(already + fits));
                    moves.add(new Object[]{handler, i, stack.copyWithCount(fits)});
                    left -= fits;
                }
                if (left <= 0) break;
            }
            if (left > 0) return false;
        }
        if (deposits != null && !deposits.publish()) return false;
        // As before, ordinary handlers must honour their simulation on the server thread.
        for (var m : moves) ((IItemHandler) m[0]).insertItem((int) m[1], (ItemStack) m[2], false);
        if (deposits != null) deposits.notifyStores();
        return true;
    }

    /** Drains up to {@code amount} of a fluid that {@code accepts} allows, from the first source that has it. */
    public FluidStack drain(Predicate<FluidStack> accepts, int amount) {
        if (amount <= 0) return FluidStack.EMPTY;
        for (var p : fluids) {
            var h = p.handler();
            for (int t = 0; t < h.getTanks(); t++) {
                var in = h.getFluidInTank(t);
                if (in.isEmpty() || !accepts.test(in)) continue;
                var got = h.drain(in.copyWithAmount(amount), IFluidHandler.FluidAction.EXECUTE);
                if (!got.isEmpty()) return got;
            }
        }
        return FluidStack.EMPTY;
    }

    /** Drains up to {@code amount} of {@code fluid}. */
    public FluidStack drain(Fluid fluid, int amount) { return drain(f -> f.getFluid().isSame(fluid), amount); }

    /** How much of a fluid that {@code accepts} allows could be drained right now, up to {@code amount}. */
    public int available(Predicate<FluidStack> accepts, int amount) {
        int n = 0;
        for (var p : fluids) {
            var h = p.handler();
            for (int t = 0; t < h.getTanks() && n < amount; t++) {
                var in = h.getFluidInTank(t);
                if (in.isEmpty() || !accepts.test(in)) continue;
                n += h.drain(in.copyWithAmount(amount - n), IFluidHandler.FluidAction.SIMULATE).getAmount();
            }
        }
        return n;
    }
}
