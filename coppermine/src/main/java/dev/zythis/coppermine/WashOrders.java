package dev.zythis.coppermine;

import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;

/** Keep the first fan lesson and what each later purchase adds visible before building. */
final class WashOrders {
    private WashOrders() {}

    static String benefit(int stage) {
        return switch (stage) {
            case 1 -> "Crouch-crank Iron Fines on the wet Depot. Crouch-use Paper on the plate for the Chamber proof.";
            case 2 -> "Stock the rear barrel. Water power washes batches and separates side products.";
            case 3 -> "62 more placements add a second catch and frontage. Keep washing when the first catch fills. Both II and III can feed Blast.";
            case 4 -> "Run a second load in the rear Chamber. Four fans and a bucket of water. Available after the plate proof.";
            case 5 -> "15 more placements. Assay gives 3 per fine. Fire with lava and a second mill (128 SU at 64 RPM) or side charcoal."
                + " Collect metal or dough below the Chamber face. Add two upright catches for stack feed.";
            default -> throw new IllegalArgumentException("Unknown Wash House tier");
        };
    }

    static void append(ListTag out, int stage) {
        add(out, "Keep the water between both dams. Blow through it toward the Depot and solid stop.");
        add(out, "For the Chamber proof wash Iron Fines, then crouch-use Paper on the Depot. See JEI → Machine Integration.");
        add(out, "Use the plan in air. Paste each outstanding connection once. Start at the exits. Leave ready routes alone.");
        add(out, "Use Service → Jobs at the plaque. Feed the rear barrel. Look for wet goods in front and side products beside the stop.");
        add(out, "Choose loose fines or piles. The mixed jobs also take gravel and sand. Tin and gold fines go to the side for another wash.");
        if (stage >= 3) {
            add(out, "Leave space in either side barrel. Zinc can also give Gunpowder.");
            add(out, "To fire surplus, connect the street barrel to the Blast supply. Take only Washed Iron Grain and Keep 1.");
        }
        if (stage >= 4) {
            add(out, "The Chamber needs its own drive and 1,000 mB water. Fill from the front using the ladder.");
            add(out, "The small fan stays available. Put bulk stock in the top barrel. Power its conduit to stop the feed.");
        }
        if (stage == 5) {
            add(out, "Use Auto. Fill the turning Exchanger below the kiln with one lava bucket or leave it dry and use side charcoal.");
            add(out, "Collect fired metal or dough below the Chamber face. The street barrel still gets wet goods.");
            add(out, "Fit two optional barrels lid up. Flint and clay go behind the Chamber. Iron nuggets, tin and gold fines go to the side.");
            add(out, "For stack feed, turn both lids up. Keep the mill running and both catches accessible. Otherwise expect one per pull.");
            add(out, "With either catch fitted, a missing or full mate can hold the line. Clear that catch or collect by hand.");
            add(out, "After the wash clears, choose Rewash caught Tin and Gold Fines to return those fines. Leave nuggets in the catch.");
        }
    }

    private static void add(ListTag out, String text) { out.add(StringTag.valueOf(text)); }
}
