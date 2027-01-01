package dev.zythis.coppermine;

import com.simibubi.create.AllItems;
import net.minecraft.world.item.Item;

/** A short front test. Only an accepted input, matching splash and actual street delivery count. */
final class WashShipment {
    private final WashHouseJobs.Order order;
    private Item expected;
    private int fed, received;
    private boolean processed, invalid;

    WashShipment(WashHouseJobs.Order order) {
        this.order = order;
    }

    void feed(Item item, int moved) {
        if (processed || moved <= 0) return;
        // The mixed job can also make secondary rolls. None of those proves a metal delivery.
        for (int i = 0; i < order.goods().size(); i++) {
            if (!order.feed().get(i).is(item)) continue;
            var product = order.goods().get(i).getItem();
            if (expected == null) expected = product;
            if (expected == product) fed += moved;
        }
    }

    boolean produced(Item item, long units) {
        if (!processed && expected != null && item == expected && units > 0 && units <= fed) processed = true;
        else if (!processed && order.goods().stream().anyMatch(stack -> stack.is(item))) invalid = true;
        return processed && !invalid;
    }

    void collect(Item item, int moved) {
        if (processed && !invalid && item == expected && moved > 0) received += moved;
    }

    String remaining(boolean expired) {
        if (invalid) return "Unverified wash. Empty the Depot and restart the delivery test.";
        int need = expected == AllItems.DOUGH.get() ? 1 : 2;
        if (received >= need) return "";
        if (expired) return "Wash observation expired. Empty the Depot and retry.";
        if (expected == null) return order.dough() ? "Put Wheat Flour in the rear barrel."
            : "Put Iron Fines" + (order.piles() ? " Pile" : "") + " in the rear barrel.";
        if (!processed) return "Waiting for the fan to wash the Depot load.";
        return "Waiting for " + (need - received) + " more at the street barrel. Check the split and space.";
    }
}
