package dev.mycraft.copperline;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import java.util.Map;
import java.util.stream.Collectors;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;

/** Net construction, personal supply eligibility and fractional XP. All state lives in the existing Building ledger. */
final class BuilderRewards {
    private BuilderRewards() {}

    private static final Map<ResourceLocation, MiningShop.Offer> STOCK = MiningShop.STOCK.stream()
            .collect(Collectors.toUnmodifiableMap(MiningShop.Offer::itemId, o -> o, (a, b) -> a));
    private static final int MAX_RESERVE = 1200; // hundredths of a block, at most one fully talented nine-block parcel

    private static String key(BlockState state) {
        return BuiltInRegistries.ITEM.getKey(state.getBlock().asItem()).toString();
    }

    /** Keep a per-item counter so large rebuilds cannot overflow a 32-mark buffer or penalize unrelated work. */
    static void dismantle(CompoundTag ledger, BlockState state) {
        var reclaimed = Copperline.child(ledger, "ReclaimedBlocks");
        var id = key(state);
        int units = state.getOptionalValue(BlockStateProperties.SLAB_TYPE).orElse(null) == SlabType.DOUBLE ? 2 : 1;
        reclaimed.putLong(id, Math.min(Long.MAX_VALUE - units, Math.max(0, reclaimed.getLong(id))) + units);
    }

    static int newPlacement(CompoundTag ledger, BlockState state, int value) {
        var reclaimed = ledger.getCompound("ReclaimedBlocks");
        var id = key(state);
        long moved = reclaimed.getLong(id);
        if (moved > 0) {
            if (moved == 1) reclaimed.remove(id);
            else reclaimed.putLong(id, moved - 1);
            return 0;
        }
        // Old saves measured in marks and did not identify materials. Consume that balance once.
        int old = Math.max(0, ledger.getInt("Reclaimed"));
        if (old > 0) ledger.putInt("Reclaimed", Math.max(0, old - value));
        return Math.max(0, value - old);
    }

    /** A block earns only its own reserve. Previous profiles and cheap bulk blocks cannot finance rarer returns. */
    static final class Reserve {
        private final CompoundTag stock;
        private final String id;

        Reserve(CompoundTag ledger, IndustrialProfile profile, BlockState state, int percent) {
            stock = Copperline.child(Copperline.child(ledger, "Reserves"), profile.id());
            id = key(state);
            stock.putInt(id, Math.clamp(stock.getInt(id), 0, MAX_RESERVE - percent) + percent);
        }

        int available() { return stock.getInt(id) / 100; }

        /** Charge after the whole parcel fits in belt and backpack. */
        void delivered(int blocks) {
            if (blocks < 1 || blocks > available()) throw new IllegalArgumentException("Invalid reserve delivery");
            stock.putInt(id, stock.getInt(id) - blocks * 100);
        }
    }

    /** A private shop unlock cannot be borrowed by another player or an unowned workshop. */
    static ItemStack permitted(ItemStack gift, ServerPlayer player, boolean restricted) {
        if (!restricted || gift.is(Items.TORCH) || gift.is(Items.ANDESITE)) return gift;
        Item item = gift.is(AllItems.BRASS_NUGGET.get()) ? AllItems.BRASS_INGOT.get() : gift.getItem();
        var offer = STOCK.get(BuiltInRegistries.ITEM.getKey(item));
        if (player != null && offer != null && offer.unlocked(player)) return gift;
        // Preserve the find and the number of random draws. Keep simple supplies out of the machinery unlock path.
        if (gift.is(AllBlocks.SHAFT.asItem())) return new ItemStack(Items.COBBLESTONE, 4);
        if (gift.is(AllItems.ANDESITE_ALLOY.get())) return new ItemStack(Items.FLINT);
        return new ItemStack(Items.STICK, 2);
    }

    static boolean singleMaterial(Container grid) {
        Item first = null;
        for (int i = 0; i < grid.getContainerSize(); i++) {
            var cell = grid.getItem(i);
            if (cell.isEmpty()) continue;
            if (first == null) first = cell.getItem();
            else if (!cell.is(first)) return false;
        }
        return first != null;
    }

    /** Half of a posted unit price in hundredths of a point. Unsold ingredients are outside this direct-buy check. */
    static int halfPrice(Item item, IndustrialProfile profile) {
        var offer = STOCK.get(BuiltInRegistries.ITEM.getKey(item));
        if (offer == null || !offer.prices().get(profile).sold()) return Integer.MAX_VALUE;
        return offer.prices().get(profile).price() * 50 / offer.count();
    }

    /** A second reward after manufacture. At most half a Normal furnace (8 × 1.5 XP), less for cheap stock. */
    static int placementLimit(Item item, IndustrialProfile profile) {
        return Math.min(600, halfPrice(item, profile));
    }

    /** Count one paid item per occupied cell, even with a whole stack waiting in each slot. */
    static int craftLimit(Container grid, IndustrialProfile profile) {
        long limit = 0;
        for (int i = 0; i < grid.getContainerSize(); i++) {
            var cell = grid.getItem(i);
            if (!cell.isEmpty()) limit += halfPrice(cell.getItem(), profile);
        }
        return (int) Math.min(Integer.MAX_VALUE, limit);
    }

    /** Integer hundredths preserve 4.5-point bench awards and small tuning percentages across saves. */
    static int award(CompoundTag ledger, int stroke, int dividend, boolean bench, int percent, int limit) {
        int bonus = bench ? (dividend + dividend / 2) * percent : dividend * 100;
        int earned = Math.min(limit, stroke * 100 + bonus);
        int total = Math.clamp(ledger.getInt("XpRemainder"), 0, 99) + earned;
        ledger.putInt("XpRemainder", total % 100);
        return total / 100;
    }
}
