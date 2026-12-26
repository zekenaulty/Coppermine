package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

/** One physical coal slot, a nonrefundable FE balance, and one second of dispatchable power. */
public final class FuelGeneratorStore {
    static final int BASE_RATE = 40;
    static final int COAL_FE = BASE_RATE * 1_600;
    private final int rate;
    private int credit, energy;
    private long window = Long.MIN_VALUE;
    private int dispatched;
    private ItemStack stock = ItemStack.EMPTY;

    public FuelGeneratorStore(int tier) {
        rate = BASE_RATE << (2 * java.util.Objects.checkIndex(tier, 4));
    }
    public int rate() { return rate; }
    public int capacity() { return 20 * rate; }
    public int energy() { return energy; }
    public int credit() { return credit; }
    public ItemStack stock() { return stock.copy(); }
    public boolean empty() { return energy == 0 && credit == 0 && stock.isEmpty(); }

    static boolean accepts(ItemStack fuel) { return value(fuel) > 0; }

    private static int value(ItemStack fuel) {
        if (fuel.isEmpty() || !fuel.isComponentsPatchEmpty()) return 0;
        return fuel.is(Items.COAL_BLOCK) ? 10 * COAL_FE : fuel.is(Items.COAL) || fuel.is(Items.CHARCOAL) ? COAL_FE : 0;
    }

    public ItemStack insert(ItemStack offered, boolean simulate) {
        if (value(offered) == 0 || !stock.isEmpty() && !ItemStack.isSameItemSameComponents(stock, offered)) return offered;
        int n = Math.min(offered.getCount(), offered.getMaxStackSize() - stock.getCount());
        if (n <= 0) return offered;
        if (!simulate) stock = offered.copyWithCount(stock.getCount() + n);
        return offered.copyWithCount(offered.getCount() - n);
    }

    public ItemStack take(int n, boolean simulate) {
        if (n <= 0 || stock.isEmpty()) return ItemStack.EMPTY;
        return simulate ? stock.copyWithCount(Math.min(n, stock.getCount())) : stock.split(n);
    }

    public int generate() {
        int request = Math.min(rate, capacity() - energy);
        if (request == 0) return 0;
        // Even the largest generator consumes less per tick than one piece buys.
        if (credit < request && !stock.isEmpty()) {
            credit += value(stock);
            stock.shrink(1);
        }
        int made = Math.min(request, credit);
        energy += made;
        credit -= made;
        return made;
    }

    public int extract(int n, boolean simulate) {
        int sent = Math.clamp(n, 0, energy);
        if (!simulate) energy -= sent;
        return sent;
    }

    /** The five-tick output allowance belongs to this machine, even when it changes racks. */
    int dispatch(long now, int request, boolean simulate) {
        int used = window == now ? dispatched : 0;
        int sent = extract(Math.min(request, rate * FeNetwork.STEP - used), simulate);
        if (!simulate && sent > 0) {
            window = now;
            dispatched = used + sent;
        }
        return sent;
    }

    void restoreDispatch(long step, int used) {
        window = step;
        dispatched = Math.clamp(used, 0, rate * FeNetwork.STEP);
    }

    public CompoundTag save(HolderLookup.Provider regs) {
        return save(regs, null);
    }
    CompoundTag save(HolderLookup.Provider regs, Level level) {
        var tag = new CompoundTag();
        if (energy > 0) tag.putInt("StoredEnergy", energy);
        if (credit > 0) tag.putInt("FuelCredit", credit);
        if (!stock.isEmpty()) tag.put("Fuel", stock.save(regs));
        if (dispatched > 0 && (level == null || window == Math.floorDiv(level.getGameTime(), FeNetwork.STEP))) {
            tag.putLong("LastWindow", window);
            tag.putInt("Dispatched", dispatched);
        }
        return tag;
    }

    public boolean load(CompoundTag tag, HolderLookup.Provider regs) {
        if (tag.contains("StoredEnergy") && !tag.contains("StoredEnergy", Tag.TAG_INT)
                || tag.contains("FuelCredit") && !tag.contains("FuelCredit", Tag.TAG_INT)) return false;
        int stored = tag.getInt("StoredEnergy"), remaining = tag.getInt("FuelCredit");
        if (stored < 0 || stored > capacity() || remaining < 0 || remaining > rate * 16_000) return false;
        var fuel = ItemStack.EMPTY;
        if (tag.contains("Fuel")) {
            fuel = ItemStack.parseOptional(regs, tag.getCompound("Fuel"));
            if (value(fuel) == 0 || fuel.getCount() > fuel.getMaxStackSize()) return false;
        }
        stock = fuel;
        energy = stored;
        credit = remaining;
        restoreDispatch(tag.getLong("LastWindow"), tag.getInt("Dispatched"));
        return true;
    }

    static int tier(ItemStack stack) {
        return stack.getItem() instanceof BlockItem b && b.getBlock() instanceof FuelGeneratorBlock g ? g.tier : -1;
    }

    public static FuelGeneratorStore fromItem(ItemStack stack, HolderLookup.Provider regs) {
        int tier = tier(stack);
        if (tier < 0) return null;
        var store = new FuelGeneratorStore(tier);
        var cargo = stack.get(FanModuleContent.CARGO.get());
        if (cargo == null) return store;
        var tag = cargo.copyTag();
        if (!store.load(tag, regs) || !tag.equals(store.save(regs))) return null;
        return store;
    }

    public ItemStack writeItem(ItemStack template, HolderLookup.Provider regs) {
        return writeItem(template, regs, null);
    }
    ItemStack writeItem(ItemStack template, HolderLookup.Provider regs, Level level) {
        var result = template.copyWithCount(1);
        if (empty()) result.remove(FanModuleContent.CARGO.get());
        else result.set(FanModuleContent.CARGO.get(), CustomData.of(save(regs, level)));
        return result;
    }

    /** Four working machines can combine if their unburned stock and names still fit one machine. */
    static ItemStack compress(ItemStack result, List<ItemStack> parts, HolderLookup.Provider regs) {
        int tier = tier(result);
        if (tier < 1) return ItemStack.EMPTY;
        var combined = new FuelGeneratorStore(tier);
        Component name = null;
        int count = 0;
        for (var part : parts) {
            if (part.isEmpty()) continue;
            if (tier(part) < 0) {
                if (!part.isComponentsPatchEmpty()) return ItemStack.EMPTY;
                continue;
            }
            if (tier(part) != tier - 1 || ++count > 4) return ItemStack.EMPTY;
            var label = part.get(DataComponents.CUSTOM_NAME);
            if (label != null) {
                if (name != null && !name.equals(label)) return ItemStack.EMPTY;
                name = label;
            }
            int allowed = (label == null ? 0 : 1) + (part.has(FanModuleContent.CARGO.get()) ? 1 : 0);
            if (part.getComponentsPatch().size() != allowed) return ItemStack.EMPTY;
            var store = fromItem(part, regs);
            if (store == null || !combined.insert(store.stock, false).isEmpty()) return ItemStack.EMPTY;
            combined.energy += store.energy;
            combined.credit += store.credit;
            // Only the newest window can still be live. Add all four machines' debits for it.
            if (store.dispatched > 0 && store.window >= combined.window)
                combined.restoreDispatch(store.window, store.dispatched
                        + (store.window == combined.window ? combined.dispatched : 0));
        }
        if (count != 4) return ItemStack.EMPTY;
        var product = combined.writeItem(result, regs);
        if (name != null) product.set(DataComponents.CUSTOM_NAME, name);
        return product;
    }
}
