package dev.zythis.coppermine;

import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;

/** Optional follow-on work for the Mixing House. Keep orders independent of Finish. */
final class MixingHouseOrders {
    private MixingHouseOrders() {}

    static void append(ListTag out, int stage) {
        if (stage == 2) {
            add(out, "Make the first Whisk with 5 pressed Iron Sheets and 2 Andesite Alloy. Keep the original Mixer and Basin.");
            add(out, "One craft makes 8 Copperline Conduits. Fit 2 now. No Precision Funnels needed.");
        } else if (stage == 3) {
            add(out, "A cold II needs heat for brass. III shows a Solar Hearth in one floor position. Bring it yourself. A valid floor or heater stays.");
            add(out, "An equipped II already feeds a press. The 52 extra placements finish the frontage, with no speed increase.");
            add(out, "For sheets, choose Brass Ingots here and Brass Sheets at the press. Add your own conduit line.");
            add(out, "Take only Brass Ingots from the street barrel. Send on the same color to the barrel beside the press Depot.");
        }
        add(out, "Use the site plan in air. Locate each pending connection and paste once. Ready settings carry over.");
        add(out, "After Finish, open Service at the plaque empty-handed. Choose one product in Jobs before stocking the rear barrel.");
        add(out, "For 2 Dirt, stock 1 Sand, 1 Gravel and 1 Clay Ball. For 2 Brass Ingots, stock 1 Copper Ingot and 1 Zinc Ingot.");
        add(out, "Brass needs Kindled heat under the Basin. Use a Solar Hearth, supplied Solar Heat Receiver or fueled Blaze Burner.");
        add(out, "Keep two clear blocks under a burner and feed it standing up. A redstone signal pauses solar heat.");
        add(out, "Free room at the street barrel. Let the last portion finish before changing jobs. Check changed faces in Repair.");
        if (stage == 4) add(out, "Order Dirt at the rear table while the front ships brass. Hot rear jobs need their own heater.");
        if (stage == 5) {
            add(out, "For 4 Whisks, order Maintain stock 4 on the Mixer Golem. Leave the Press target empty. Supply 20 Iron Ingots and 8 Andesite Alloy.");
            add(out, "For a hot rear order, heat the Project Table separately. The front Basin keeps its own heater.");
            add(out, "Optional Precision Funnels. Send 3 Brass Ingots to the drawer. Add 5 Iron Ingots, 5 Polished Rose Quartz, 2 Comparators and 1 Dried Kelp.");
            add(out, "Clear the Press target. Set the Mixer Golem to Precision Funnel. Choose Order, Maintain stock, 2, then Apply.");
        }
    }

    private static void add(ListTag out, String step) {
        out.add(StringTag.valueOf(step));
    }
}
