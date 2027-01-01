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
            case 3 -> "Builder supply with Service. A conduit and Project Table on II are just as fast.";
            case 4 -> "Grow replacement logs. Send surplus from the Gardener to the saw.";
            case 5 -> "Craft beside the saw. Dock both workers for twice the work per turn.";
            default -> throw new IllegalArgumentException("Unknown Sawmill tier");
        };
    }

    // A normal switch can involve many identical eight-item filters. Name the route once,
    // and give an arm-by-arm comparison where an actual customization would be overwritten.
    static String preview(WorkshopSetup before, WorkshopSetup target, boolean restore) {
        var text = new StringBuilder(restore ? "Restore " : "Switch to ").append(target.job.product()).append(".");
        var registry = before.level.registryAccess();
        for (int i = 0; i < target.line.nodes.size(); i++) {
            var node = target.line.nodes.get(i);
            if (!restore && node.ready()) continue;
            var original = before.line.nodes.get(i).target().faces();
            boolean heading = false;
            for (var face : node.target().faces()) {
                var arm = face.arm();
                var port = node.pipe().port(ConduitDomain.ITEM, arm);
                if (!restore && WorkshopConnections.equivalent(port, face.settings())) continue;
                var now = port.save(registry);
                if (now.equals(face.settings().save(registry))) continue;
                if (original.stream().noneMatch(old -> old.arm() == arm && now.equals(old.settings().save(registry)))) {
                    text.append("\n").append(WorkshopActions.describe(node, arm));
                } else if (!heading) {
                    text.append("\n").append(node.target().purpose()).append(" · ").append(node.target().destination());
                    heading = true;
                }
            }
        }
        return text.toString();
    }

    static void compare(ListTag out) {
        add(out, "II has 67 blocks including water. Add a conduit and Project Table yourself for 69. Set the filters and reserve by hand.");
        add(out, "III adds 54 to II for 121 in all. The same pair comes with 52 frontage blocks and Service → Jobs setup and repair.");
        add(out, "Keep one plank per kind. Stock stone first or the Builder can use boards for paving. Feed continues after the order.");
    }

    static void append(ListTag out, int stage) {
        if (stage == 2) {
            add(out, "Keep the saw and the Depot behind it. Remove the crank. Fit four conduits and three barrels.");
            add(out, "The barrel over the Depot holds stripped wood while the blade is busy. A direct return can jam.");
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
