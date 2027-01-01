package dev.zythis.coppermine;

import com.simibubi.create.AllItems;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Evidence for one routed Mixer probe only. The two bounded shipment windows own the lifetime.
 * No stacks, inventories or level references. A recipe event separates the input and output legs. */
final class MixingShipment {
    private final Item product;
    private final Set<Item> missing = new HashSet<>();
    private boolean mixed, invalid;
    private int shipped;

    MixingShipment(Item product) {
        this.product = product;
        if (product == Items.DIRT) {
            missing.add(Items.SAND);
            missing.add(Items.GRAVEL);
            missing.add(Items.CLAY_BALL);
        } else if (product == AllItems.BRASS_INGOT.get()) {
            missing.add(Items.COPPER_INGOT);
            missing.add(AllItems.ZINC_INGOT.get());
        } else invalid = true;
    }

    void feed(Item item, int moved) {
        if (!mixed && moved > 0) missing.remove(item);
    }

    void collect(Item item, int moved) {
        if (!invalid && mixed && item == product && moved > 0) shipped = Math.min(2, shipped + moved);
    }

    // Called synchronously from the successful recipe event, before any subsequent extrusion.
    // An unproved batch could still be queued behind a full barrel. Never adopt it on a later mix.
    boolean produced(Item item) {
        if (!mixed && (item != product || !missing.isEmpty())) invalid = true;
        if (!invalid) mixed = true;
        return mixed;
    }

    String remaining(boolean expired) {
        if (invalid) return "Unverified batch. Finish delivery and restart the test with an empty Basin.";
        if (shipped == 2) return "";
        if (expired) return "Shipment observation expired. Restart the test.";
        if (!missing.isEmpty()) return "Waiting for a complete portion from the rear barrel.";
        if (!mixed) return "Waiting for the selected mix. Check Mixer speed and heat.";
        return "Waiting for " + (2 - shipped) + " more at the street barrel. Check the exit and free space.";
    }
}
