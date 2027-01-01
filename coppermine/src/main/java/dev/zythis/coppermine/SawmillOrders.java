package dev.zythis.coppermine;

import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;

/** Compare the next drawing before paying. The example orders are optional. */
final class SawmillOrders {
    private SawmillOrders() {}

    static String benefit(int stage) {
        return switch (stage) {
            case 1 -> "Crank one log to strip it. Put the stripped log back for six planks.";
            case 2 -> "Water power runs both cuts. Choose stripped stock or planks without carrying returns.";
            case 3 -> "Supply a building drawer. A player link on II can match this speed.";
            case 4 -> "Grow replacement logs. Send surplus from the Gardener to the saw.";
            case 5 -> "Craft beside the saw. Dock both workers for twice the work per turn.";
            default -> throw new IllegalArgumentException("Unknown Sawmill tier");
        };
    }

    static void append(ListTag out, int stage) {
        if (stage == 2) {
            add(out, "Keep the saw and the Depot behind it. Remove the crank. Fit four conduits and three barrels.");
            add(out, "The barrel over the Depot holds stripped wood while the blade is busy. A direct return can jam.");
        }
        if (stage == 3) {
            add(out, "III adds a finished front and a building supply line. Already linked II? One tap and a Project Table can do the same work.");
        }
        add(out, "Use the site plan in air. Paste each pending conduit once. Use Connections for covered pipes.");
        add(out, "Open the plaque empty-handed. Service → Jobs sets the line. Choose Logs → Planks for oak or spruce.");
        add(out, "Put raw logs in the street barrel. The rear barrel gets six planks per log. Choose Stripped to stop after one cut.");
        add(out, "For bark on every side choose Wood. Match stems and hyphae or bamboo blocks to their own jobs. Bamboo yields three planks.");
        add(out, "Jam? Stop adding logs. Free the rear barrel. Check the Depot and high barrel from the side. Let both drain before switching.");
        add(out, "Use Repair for one face. Read the preview before restoring defaults. Recheck the wheel and try one log.");
        if (stage < 3) return;
        add(out, "Building boards keeps one plank per kind and sends the rest to the right-hand Project Table. The feed keeps running after a build.");
        add(out, "For a Meeting Canopy, stock the floor first or the Builder may pave with boards. Four matching logs cover 20 beams plus the reserve.");
        add(out, "Place your print. Use paper on an eligible Builder facing the building table and stay near the site. Check the drawer for leftovers.");
        if (stage < 4) return;
        add(out, "Choose Tree Pot in Jobs to take logs above one per kind from the Gardener's table. Choose Logs for street feed alone.");
        add(out, "Put dirt and an Oak Sapling in the Tree Pot. Growth takes 3 minutes at 20 ticks/s, or 90 seconds with a bucket of water.");
        add(out, "The tree stays planted. Leave room for sticks, apples and saplings. Check nearby storage if the crew drawer fills.");
        if (stage == 5) {
            add(out, "Keep log cutting separate from the Artisan's recipe. Try Birch Planks from Birch Wood while the front cuts oak logs.");
            add(out, "Crafting gives four planks per log. Sawing gives six. Order a different product to avoid competing for the same logs.");
        }
    }

    private static void add(ListTag out, String step) { out.add(StringTag.valueOf(step)); }
}
