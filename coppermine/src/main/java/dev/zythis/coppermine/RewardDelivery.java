package dev.zythis.coppermine;

import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Earned items use equipped belt storage first, independently of gathering tools and magnet filters. */
public final class RewardDelivery {
    private RewardDelivery() {}

    private record Delivery(ItemStack belt, CompoundTag data, CountedTableDrawer stock,
                            ItemStack remainder, int stored) {
        void commit(ServerPlayer player) {
            if (stored == 0) return;
            BeltContent.saveStorage(belt, data, stock, player.registryAccess());
            player.getInventory().setChanged();
            player.inventoryMenu.broadcastChanges();
            if (player.containerMenu != player.inventoryMenu) player.containerMenu.broadcastChanges();
        }
    }

    /** Plan against a detached drawer so a deferred parcel or dividend cannot partially pay its belt. */
    private static Delivery plan(ServerPlayer player, ItemStack reward) {
        var belt = BeltContent.equipped(player);
        var remainder = reward.copy();
        if (belt.isEmpty() || !BeltContent.fits(reward))
            return new Delivery(belt, null, null, remainder, 0);
        var data = BeltContent.read(belt);
        if (BeltContent.pages(data) == 0) return new Delivery(belt, data, null, remainder, 0);
        var stock = BeltContent.storage(data, player.registryAccess());
        while (!remainder.isEmpty()) {
            // FTB already splits its rewards, but native callers may offer several legal stacks at once.
            var offered = remainder.copyWithCount(Math.min(remainder.getCount(), remainder.getMaxStackSize()));
            var left = BeltContent.insert(stock, offered);
            remainder.shrink(offered.getCount() - left.getCount());
            if (!left.isEmpty()) break;
        }
        return new Delivery(belt, data, stock, remainder, reward.getCount() - remainder.getCount());
    }

    /** Return only the remainder; the originating quest retains its normal inventory/overflow policy. */
    public static ItemStack offerToBelt(ServerPlayer player, ItemStack reward) {
        var delivery = plan(player, reward);
        delivery.commit(player);
        if (delivery.stored() > 0) ShopDiscovery.observe(player, reward);
        return delivery.remainder();
    }

    /** Skill and hand-processing payouts retain vanilla inventory/drop handling for the unaccepted remainder. */
    static void give(ServerPlayer player, ItemStack reward) {
        var remainder = offerToBelt(player, reward);
        if (!remainder.isEmpty()) player.getInventory().placeItemBackInInventory(remainder);
    }

    /** Match vanilla Inventory.contains(ItemStack), including components, for FTB's only-one reward guard. */
    public static boolean beltContains(ServerPlayer player, ItemStack reward) {
        if (reward.isEmpty()) return false;
        var belt = BeltContent.equipped(player);
        return !belt.isEmpty()
            && BeltContent.storage(BeltContent.read(belt), player.registryAccess()).exactCount(reward) > 0;
    }

    /** Native parcels and dividends keep their whole-payment retry policy and never replace an empty active hand. */
    static boolean giveToBackpack(ServerPlayer player, ItemStack reward) {
        return giveWithReceipt(player, reward).isPresent();
    }

    record Receipt(int belt, int backpack) {}

    /** Report the committed split only after the entire parcel fits. A refusal leaves the belt plan detached. */
    static Optional<Receipt> giveWithReceipt(ServerPlayer player, ItemStack reward) {
        if (reward.isEmpty()) return Optional.empty();
        var delivery = plan(player, reward);
        int backpack = delivery.remainder().getCount();
        if (!delivery.remainder().isEmpty() && !BuilderSkill.giveToBackpack(player, delivery.remainder()))
            return Optional.empty();
        delivery.commit(player);
        ShopDiscovery.observe(player, reward);
        return Optional.of(new Receipt(delivery.stored(), backpack));
    }
}
