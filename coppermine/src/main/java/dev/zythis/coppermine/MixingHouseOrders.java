package dev.zythis.coppermine;

import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;

/** Optional follow-on work for the Mixing House. Keep the trial and its Finish action independent. */
final class MixingHouseOrders {
    private MixingHouseOrders() {}

    static void append(ListTag out, int stage) {
        switch (stage) {
            case 2 -> {
                add(out, "For brass under a roof, make a Solar Hearth. Use 6 Solar Thermal Panels, a Glowstone Core, "
                    + "a Solar Heat Receiver and an Insulated Thermal Cell.");
                add(out, "Leave two clear blocks below the heater for a service path. Stand upright to feed a captured blaze.");
                add(out, "A redstone signal pauses solar heat. Release it and let the waiting metals mix before adding more.");
            }
            case 3 -> {
                add(out, "Save the Quartz Chips when sifting sand for the two lights. For a pair crafted by hand, "
                    + "28 chips make 7 Quartz and 184 Redstone Grit make 46 Redstone Dust.");
                add(out, "Keep both ports running. Mix 2 Copper and 2 Zinc for 4 Brass Ingots. Save one and press two into sheets.");
                add(out, "Craft 2 Brass Funnels with the last ingot, 1 Electron Tube and 1 Dried Kelp.");
                add(out, "For each Precision Funnel add 1 Brass Sheet, 2 more tubes and 1 Comparator.");
            }
            case 4 -> {
                add(out, "The front heater serves the Basin alone. For hot orders in the back, fit a second heater under the Project Table.");
                add(out, "To run cold and hot together, order Dirt at the table while the front ships Brass.");
            }
            case 5 -> {
                add(out, "After the trial, use the Whisk with a Cogwheel and Andesite Casing for another Mechanical Mixer.");
                add(out, "For the regular crafting recipe, move 3 Brass Ingots to the drawer. Add 5 Iron Ingots, 5 Polished Rose Quartz, "
                    + "2 Comparators and 1 Dried Kelp.");
                add(out, "Leave the Press idle. Set the Mixer to keep 2 Precision Funnels in stock. The crew makes the sheets and tubes too.");
            }
        }
    }

    private static void add(ListTag out, String step) {
        out.add(StringTag.valueOf(step));
    }
}
