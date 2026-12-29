package dev.zythis.coppermine;

import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;

/** Optional follow-on work for the Mixing House. Keep the trial and its Finish action independent. */
final class MixingHouseOrders {
    private MixingHouseOrders() {}

    static void append(ListTag out, int stage) {
        switch (stage) {
            case 2 -> {
                add(out, "Optional brass under a roof. Make a Solar Hearth. Use 6 Solar Thermal Panels, a Glowstone Core, "
                    + "a Solar Heat Receiver and an Insulated Thermal Cell.");
                add(out, "A redstone signal pauses solar heat. Release it and let the waiting metals mix before adding more.");
            }
            case 3, 4 -> {
                add(out, "Optional next shop. For brass, use Kindled heat and set the output filter to Brass Ingot.");
                add(out, "Save the 32 Quartz Chips from sifting 64 sand for the lights. For a fitting, use 12 chips and 56 Redstone Grit.");
                add(out, "Keep both ports running. Mix 2 Copper and 2 Zinc for 4 Brass Ingots. Save one and press two into sheets.");
                add(out, "Craft 2 Brass Funnels with the last ingot, 1 Electron Tube and 1 Dried Kelp.");
                add(out, "After Tier III, choose How to and Fit 2 funnels. Bring both Brass Funnels, both sheets and 2 Comparators.");
                add(out, "To craft both by hand instead, add 4 more tubes. Budget 28 chips and 184 grit in total.");
                if (stage == 4) {
                    add(out, "The front heater serves the Basin alone. For hot orders in the back, fit a second heater under the Project Table.");
                    add(out, "Order Dirt on the Mixer Golem while the front ships Brass. Stock the table drawer.");
                }
            }
            case 5 -> {
                add(out, "For hot rear orders, heat the Project Table separately. Keep two blocks clear below each burner for access.");
                add(out, "Optional orders. Use the Whisk with a Cogwheel and Andesite Casing for another Mechanical Mixer.");
                add(out, "For the regular crafting recipe, move 3 Brass Ingots to the drawer. Add 5 Iron Ingots, 5 Polished Rose Quartz, "
                    + "2 Comparators and 1 Dried Kelp.");
                add(out, "Clear the Press target. Set the Mixer Golem to Precision Funnel. Choose Order, Maintain stock, 2, then Apply.");
            }
        }
    }

    private static void add(ListTag out, String step) {
        out.add(StringTag.valueOf(step));
    }
}
