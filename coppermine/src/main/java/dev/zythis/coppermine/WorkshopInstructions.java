package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.processing.recipe.StandardProcessingRecipe;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

/** The guide shows where the blocks go. These steps cover placement order, settings and the first batch. */
final class WorkshopInstructions {
    private WorkshopInstructions() {}

    /** A snapshot for the named example, independent of construction and any active recipe. */
    static String basinHeat(ServerLevel level, WorkshopLot lot, VillageBlueprint family) {
        boolean press = family == VillageBlueprint.PRESS_HOUSE;
        if (!press && family != VillageBlueprint.MIX_HOUSE) return "";
        var basin = lot.local(1, 1, 2);
        if (press) {
            var second = lot.local(-1, 1, 2);
            if (level.isLoaded(second) && AllBlocks.BASIN.has(level.getBlockState(second))) basin = second;
        }
        if (!level.isLoaded(basin) || !AllBlocks.BASIN.has(level.getBlockState(basin))) return "";
        var id = press ? Copperline.id("compacting/netherrack") : ResourceLocation.parse("create:mixing/brass_ingot");
        var example = level.getRecipeManager().byKey(id).orElse(null);
        if (example == null || !(example.value() instanceof StandardProcessingRecipe<?> recipe)) return "";
        var heat = WorkshopHeat.below(level, basin);
        String product = press ? "Netherrack with Coal Dust" : "Brass";
        return "Front Basin · " + product + (recipe.getRequiredHeat().testBlazeBurner(heat)
            ? " has enough heat." : " needs " + WorkshopHeat.requirement(recipe.getRequiredHeat())
                + ". Fuel a captured blaze or supply solar heat below the Basin.");
    }

    static ListTag steps(WorkshopPlan plan) {
        var out = new ListTag();
        var family = plan.family();
        boolean crusher = plan.branch().equals("crusher");
        if (family == VillageBlueprint.MILL_HOUSE && plan.stage() == 4)
            add(out, crusher ? "Crushing plant gives iron, copper, zinc and Clay Dust. Budget a crusher and one more drive socket."
                : "Ore mill gives iron and flint with three passes and two drive sockets. Choose Crushing plant for copper and zinc.");
        add(out, "Use Start upgrade, then Active guide for all layers or one. Build by hand, facing in from the door.");
        add(out, "Keep a working drive. Finish checks the build and power. Recipes below are optional examples.");
        drive(out, family);
        if (plan.stage() >= 3) {
            add(out, "Island counts local blocks. Choose Style for the illustrated roof. A solid block fits a stair slot.");
            if (plan.stage() == 3 && family != VillageBlueprint.PRESS_HOUSE) {
                add(out, "At 180 village reputation, finish the Public receiving depot for both Precision Funnels. An automatic shop can fit the next pair.");
                add(out, "Rinse 64 sand or 128 cobblestone by hand with a Copper Mesh on Normal. Turn 32 Luminous Grit into eight dust, then two Glowstone.");
                if (family == VillageBlueprint.MILL_HOUSE) {
                    add(out, "Oak planks fit both grille positions. Use 32 planks in all if you skip the two iron bars.");
                    add(out, "Mill 48 dirt for 96 Clay Dust. Pack 24 clay balls, fire them and craft the six brick blocks.");
                    add(out, "Flour can ship before the gable is finished. Complete the roof. Keep your stock in place.");
                }
                if (family == VillageBlueprint.BLAST_HOUSE)
                    add(out, "Press two stone and one gravel in an unheated Basin. Stonecut the Cobbled Deepslate into bricks or tiles. Ada sells it at Mining 3.");
            }
        }
        if (plan.stage() >= 4) {
            if (family != VillageBlueprint.PRESS_HOUSE)
                add(out, "For the next shop, keep this automatic line running. Choose Fit 2 funnels here to see the cost before paying.");
            add(out, "Use a sealed mill, or connect a shared compact mill with a Shaft or horizontal Gearbox. Count the load before connecting.");
            add(out, "To learn compact drives, turn a gauge at 256 RPM with four water wheels. Crouch-use copper on the gauge.");
        }
        if (family == VillageBlueprint.PRESS_HOUSE) pressing(out, plan.stage());
        if (plan.stage() == 5) add(out, benefit(family));
        if (family == VillageBlueprint.WASH_HOUSE && plan.stage() == 5) catches(out);
        if (family == VillageBlueprint.BLAST_HOUSE)
            add(out, "Keep the Sealed Blast Grate, hood and stone stop in place. Never pour lava.");
        if (family == VillageBlueprint.BLAST_HOUSE && plan.stage() >= 4)
            add(out, "The kiln needs a guarded, turning fan. A redstone signal on the kiln pauses heat. Lock the charge hopper separately.");
        if (family == VillageBlueprint.WASH_HOUSE)
            add(out, "Keep the wash water, both dams and the stone stop in place.");
        switch (plan.stage()) {
            case 2 -> {
                if (family != VillageBlueprint.PRESS_HOUSE) water(out, family, plan.floorMill());
            }
            case 3 -> {
                if (family != VillageBlueprint.PRESS_HOUSE) shipping(out, family);
            }
            case 4, 5 -> {
                boolean top = plan.stage() == 5;
                switch (family) {
                    case MILL_HOUSE -> tower(out, crusher, top);
                    case WASH_HOUSE, BLAST_HOUSE -> refinery(out, family, top);
                    default -> crew(out, family, top);
                }
            }
            default -> throw new IllegalArgumentException("Unknown workshop upgrade");
        }
        add(out, "Keep the drive running. Shift + right-click the original machine with your Omni-Tool and choose Finish.");
        if (family == VillageBlueprint.MIX_HOUSE) MixingHouseOrders.append(out, plan.stage());
        return out;
    }

    static ListTag maintenance(WorkshopPlan plan) {
        var out = new ListTag();
        var family = plan.family();
        add(out, benefit(family));
        drive(out, family);
        if (family == VillageBlueprint.PRESS_HOUSE) pressing(out, plan.stage());
        else add(out, "Choose Fit 2 funnels for another workshop. Keep the original line running with both funnels enabled.");
        add(out, "Keep the drive and original machine running. A stopped or incomplete workshop keeps its tier. Restore the line to regain the benefit.");
        add(out, "Check the layer map for missing parts. The repair list credits both local materials and the illustrated design.");
        add(out, "For shared power, fit a Shaft or horizontal Gearbox in a rear drive socket. Connect to a turning compact mill. Leave headroom for the load.");
        switch (family) {
            case PRESS_HOUSE, MIX_HOUSE, SAWMILL -> {
                add(out, "Both crew members must face and reach the same Project Table. Check both shafts, even for a single order.");
                if (family == VillageBlueprint.MIX_HOUSE) MixingHouseOrders.append(out, plan.stage());
                if (family == VillageBlueprint.SAWMILL)
                    add(out, "Set the Artisan to Continuous for stock. At 256 RPM it needs 6,144 SU. Use an Industrial Compact drive or a shared mill with room.");
            }
            default -> {
                if (family == VillageBlueprint.BLAST_HOUSE) {
                    add(out, "Keep the grate, stone stop and slab. Stop the hot fan before opening the guard.");
                    add(out, "Power the kiln with redstone to pause firing. Lock the hopper separately to stop feed. A broken guard or stopped fan holds the kiln cold.");
                    add(out, "Load washed grains in nines into the charge hopper. A stack of 63 makes 7 ingots. Loose remainders make nuggets.");
                }
                if (family == VillageBlueprint.WASH_HOUSE) catches(out);
                if (family == VillageBlueprint.MILL_HOUSE) {
                    add(out, "Keep the upper mill running. Filter loose fines through the Precision Chute for automatic nuggets.");
                    add(out, "For ingots, pause the chute. Craft nine matching fines into a pile and feed it directly into the washer from above.");
                }
                add(out, "Fill the chamber with water. Feed fines or packed piles from above. Collect byproducts from the hopper.");
                add(out, "Use charcoal in the fuel barrel and Auto on the kiln. Check for redstone locks on both drop hoppers and room in the barrel.");
                add(out, "The kiln can fire a stack of matching washed metal at once. Each ingot costs 25 ticks of burn time. A lit kiln still spends fuel while waiting.");
            }
        }
        return out;
    }

    private static void catches(ListTag out) {
        add(out, "For gravel or sand, fit two barrels lid up beside the chamber. Flint and clay go behind it. Iron nuggets and tin or gold fines go to its right.");
        add(out, "Both sorting barrels let the working chamber draw a stack through the top hopper. Power that hopper with redstone to stop the feed.");
        add(out, "Wash the recovered fines again. If either barrel fills, clear it or take the waiting goods from the chamber by hand.");
    }

    static String benefit(VillageBlueprint family) {
        return switch (family) {
            case MILL_HOUSE, WASH_HOUSE, BLAST_HOUSE ->
                "Working Tier V towers recover three grains per fine or three washed piles per pile. More RPM speeds up the washer. The kiln can fire washed metal in batches.";
            case PRESS_HOUSE -> "Dock and power both golems at the same rear table for twice the work per turn. Assembly uses its sheets and parts. Attempts can return salvage.";
            default -> "Tier V shares the crew's tools. Both workers must be docked for twice the work per turn. Orders still need their ingredients and heat.";
        };
    }

    private static void add(ListTag out, String text) {
        out.add(StringTag.valueOf(text));
    }

    private static void drive(ListTag out, VillageBlueprint family) {
        add(out, "Start with the wheel and shafts shown. For more speed, swap a Shaft for a Compound Gearbox. Aim LOW at the hub.");
        add(out, "A Gearshift or Gearbox can replace a Shaft. Connect both ends. A straight Gearbox reverses rotation before any shift.");
        add(out, "For more power, fit a Compact Water Mill at the hub. Start at 8 RPM before connecting. Check stress and keep each shaft within 256 RPM.");
        add(out, "A sealed mill needs no flow. For a basic mill, dam the old outlet. Run water along the shaft under the mill.");
        add(out, "Close the floor and sides around the new source before opening an end bank. At a lot edge, use a waterlogged stair with its back out.");
        if (family == VillageBlueprint.MILL_HOUSE || family == VillageBlueprint.MIX_HOUSE)
            add(out, "A Vertical Gearshift Gearbox works at the same turn. Connect the rear shaft and the upright axle.");
        if (family == VillageBlueprint.WASH_HOUSE || family == VillageBlueprint.BLAST_HOUSE) {
            add(out, "Fan pulling? Keep the speed. At a Shaft, use an unpowered Inverted Gearshift or a powered Inverted Gearshift Gearbox.");
            add(out, "At the corner, use an Inverted Gearshift Gearbox without a signal instead.");
            add(out, "A signal reverses a Gearshift Gearbox and restores normal rotation on an Inverted one. Recheck the air.");
        }
        if (family == VillageBlueprint.SAWMILL || family == VillageBlueprint.WASH_HOUSE || family == VillageBlueprint.BLAST_HOUSE)
            add(out, "Wrong way? Swap the source and flow under the wheel, reverse the axial current or reverse a sealed mill. Recheck after gearing.");
    }

    private record Batch(String ingredients, String where, String product) {}

    private static Batch batch(VillageBlueprint family) {
        return switch (family) {
            case MILL_HOUSE -> new Batch("1 Wheat", "into the Millstone", "Wheat Flour");
            case PRESS_HOUSE -> new Batch("1 Copper Ingot", "on the Depot", "Copper Sheet");
            case MIX_HOUSE -> new Batch("1 Sand, 1 Gravel and 1 Clay Ball", "in the Basin", "Dirt");
            case SAWMILL -> new Batch("1 Oak Log", "on the upward blade", "Stripped Oak Log");
            case WASH_HOUSE -> new Batch("1 Iron Fines", "on the Depot", "Washed Iron Grain");
            case BLAST_HOUSE -> new Batch("1 Sand", "on the guarded Depot", "Glass");
            default -> throw new IllegalArgumentException("Not a workshop");
        };
    }

    private static void water(ListTag out, VillageBlueprint family, boolean floorMill) {
        if (family == VillageBlueprint.WASH_HOUSE || family == VillageBlueprint.BLAST_HOUSE)
            add(out, "Before the retrofit, crouch and hold Use on the Hand Crank to blow toward the Depot.");
        add(out, "Use a pick or crouch-use a Create wrench to take off just the Hand Crank.");
        String flow = switch (family) {
            case MILL_HOUSE -> {
                if (floorMill) add(out, "Keep the floor Millstone and the small cog behind it. Leave the top of the Millstone clear.");
                else add(out, "Fit two small cogs with vertical axles, one under the Millstone and one behind it.");
                add(out, "Put a Vertical Gearbox on the rear cog. Extend a Shaft toward the rear.");
                yield "right";
            }
            case PRESS_HOUSE, SAWMILL -> {
                add(out, "Replace the crank with a Shaft. Fit a small cog on its right end.");
                String side = family == VillageBlueprint.PRESS_HOUSE ? "below" : "above";
                add(out, "Mesh a small cog " + side + " it. Extend a Shaft right. All axles cross the doorway.");
                yield "toward the door";
            }
            case MIX_HOUSE -> {
                add(out, "Keep the top cog. Fit small cogs under it and one block behind. Use vertical axles.");
                add(out, "Mesh a large cog diagonally back and right of the rear cog. Stack a small cog on top.");
                add(out, "Repeat the diagonal with a large cog on a Vertical Gearbox. Run a Shaft back.");
                yield "right";
            }
            case WASH_HOUSE, BLAST_HOUSE -> {
                add(out, "Fit small cogs in the crank spot and just above it. Both axles cross the doorway.");
                add(out, "Fit a horizontal Gearbox right of the top cog. Run two Shafts toward the rear.");
                yield "left";
            }
            default -> throw new IllegalArgumentException("Not a workshop");
        };
        add(out, "Close the trough floor and all six banks first.");
        add(out, "Pour under the future hub. Water flows " + flow + ". Fit the Water Wheel on the Shaft last.");
        if (family == VillageBlueprint.MIX_HOUSE) add(out, "Check the Mixer reaches 32 RPM.");
        processChoices(out, family);
        if (family == VillageBlueprint.MILL_HOUSE && floorMill)
            add(out, "Walk up to the Millstone. Look into the top and drop 1 Wheat. Collect Wheat Flour empty-handed.");
        else if (family == VillageBlueprint.PRESS_HOUSE || family == VillageBlueprint.MIX_HOUSE)
            add(out, "Try one batch at a time. Wait for the result.");
        else {
            var example = batch(family);
            add(out, "Put " + example.ingredients() + " " + example.where() + ". Wait for " + example.product() + ".");
        }
    }

    private static void pressing(ListTag out, int stage) {
        if (stage == 2) {
            add(out, "Remove the crank. Keep the Depot on the right. Move any starter Basin and its heater to the left and restore the Depot floor.");
            add(out, "Run the wheel through two small cogs. Continue the shaft through both heads. Leave one air gap above each work surface.");
        }
        add(out, "Set pending connections individually at the plaque, including buried ones. Then choose one front job in Service → Jobs.");
        add(out, "For sheets, stock matching ingots beside the Depot. Collect in that same barrel.");
        add(out, "For blocks, stock the rear barrel on the left. Collect at the street. Check the Basin filter before filling.");
        add(out, "For Cobbled Deepslate use 2 Stone and 1 Gravel. For 2 Netherrack use 2 Cobblestone, 1 Redstone Dust and 1 Coal Dust.");
        add(out, "Only Netherrack needs Kindled heat here. Use a Solar Hearth, powered Solar Heat Receiver or fueled Blaze Burner under the Basin.");
        if (stage >= 3) {
            add(out, "For 8 conduits, check Jobs for the bill. The Depot barrel takes 4 Copper Ingots on Normal or 2 on other profiles.");
            add(out, "Put other parts in the front Project Table under Supplies. Leave the grid clear. Collect 8 in the barrel over the door.");
            add(out, "Only ingots feed from that barrel. To reuse Copper Sheets left there, move them by hand to Supplies instead of adding ingots.");
        }
        if (stage >= 4) add(out, "Order sheets at the rear Press Golem. It uses its own Project Table even while a different front job runs.");
        add(out, "Empty the working line before changing orders. Check power and room for results. Repair individual connections at the plaque.");
        add(out, "Optional Clockmaker at the right rear. For two attempts stock 2 Golden Sheets and 10 each of small cogs, large cogs and Iron Nuggets.");
        add(out, "Collect mechanisms and salvage at the far end. The bench runs independently of crew orders.");
    }

    private static boolean processChoices(ListTag out, VillageBlueprint family) {
        if (family == VillageBlueprint.MIX_HOUSE) {
            add(out, "For 2 Dirt, use 1 Sand, 1 Gravel and 1 Clay Ball.");
            add(out, "For 2 Brass Ingots, use 1 Copper Ingot and 1 Zinc Ingot.");
            add(out, "Brass needs Kindled heat under the Basin. Use a Solar Heat Receiver, Solar Hearth or fueled Blaze Burner. Never use open fire.");
            add(out, "For a burner, leave a two-block-high path below it. Stand upright to feed the blaze.");
            return true;
        }
        return false;
    }

    private static void shipping(ListTag out, VillageBlueprint family) {
        String direction = switch (family) {
            case MILL_HOUSE -> "from left to right";
            case SAWMILL -> "from the door toward the rear Depot";
            default -> "from the rear toward the door";
        };
        add(out, "Keep the flat roof under the gable. Aim both Precision Funnels " + direction + ".");
        add(out, "Put the supply barrel before the feed funnel and a barrel past the exit funnel.");
        add(out, "Use First match, Always and 1 per turn on both. Keep the feed filter empty.");
        boolean choice = processChoices(out, family);
        if (family == VillageBlueprint.SAWMILL) {
            add(out, "For stripping, feed one Oak Log and filter only Stripped Oak Log. For six boards, feed one Stripped Oak Log and filter only Oak Planks.");
            choice = true;
        }
        var example = batch(family);
        String product = choice ? "your chosen product" : example.product();
        add(out, "Open the exit funnel empty-handed. Drag only " + product + " from JEI into its filter.");
        add(out, "Optional first order");
        add(out, "Put " + (choice ? "one matching batch" : example.ingredients()) + " in the supply barrel. Let both funnels work.");
        add(out, "Watch for " + product + " in the goods barrel.");
    }

    private static void tower(ListTag out, boolean crusher, boolean top) {
        if (!top) {
            add(out, "Raise the ladder and landings. Face machines rearward and hoppers down.");
            add(out, "Set the Cobble Crucible to cobblestone. Open the Milling Column empty-handed.");
            add(out, crusher ? "Choose Gravel. Fit a Paired Roll Crusher on layer 9."
                : "Choose Pass 3 and clear the bottom filter. Fit an ore barrel on layer 9.");
            add(out, "At 64 RPM one Advanced Compact Water Mill can drive all rear shafts. Keep the front wheel separate.");
            add(out, crusher ? "Allow 2,048 SU now and 2,560 with the washer."
                : "Allow 1,024 SU now and 1,536 with the washer.");
        } else {
            add(out, "Keep the upper line running. Point a Precision Chute down under the fines barrel.");
            add(out, crusher ? "Drag just Iron Fines, Copper Fines and Zinc Fines from JEI into the chute filter."
                : "Drag only Iron Fines from JEI into the chute filter.");
            chamber(out, "the rear");
            kiln(out);
        }
        add(out, "Optional first order");
        add(out, top ? "Feed charcoal from the right barrel. Watch a fresh run from cobblestone to nuggets."
            : "Let the tower process fresh cobblestone. Watch for fines in the barrel on layer 7.");
    }

    private static void chamber(ListTag out, String facing) {
        add(out, "Face the Hydraulic Washing Chamber toward " + facing + " on layer 5. Add one bucket of water.");
        add(out, "Drive the left shaft at 64 RPM with an Advanced Compact Water Mill or extend a shared drive.");
    }

    private static void kiln(ListTag out) {
        add(out, "Set the Integrated Kiln to Auto. Intake above, fuel right, output below.");
        add(out, "Point the fuel hopper left into the kiln. Point the charge and output hoppers down.");
    }

    private static void refinery(ListTag out, VillageBlueprint family, boolean top) {
        boolean washer = top || family == VillageBlueprint.WASH_HOUSE;
        boolean smelter = top || family == VillageBlueprint.BLAST_HOUSE;
        if (!top) add(out, "Fit the ladder on the front of the stone pier behind the starter.");
        if (washer) {
            add(out, "Put the fines barrel on layer 7 with a hopper pointing down.");
            chamber(out, "the door");
        }
        if (smelter) kiln(out);
        add(out, "Optional first order");
        if (smelter) add(out, "Put charcoal in the fuel barrel on the right.");
        add(out, washer ? "Put Iron Fines in the top barrel. Wait for fresh Washed Iron Grain."
            : "Put Washed Iron Grain in the hopper above the kiln.");
        if (smelter) add(out, "Check the bottom barrel for fresh iron nuggets.");
    }

    private static void crew(ListTag out, VillageBlueprint family, boolean top) {
        String golem = switch (family) {
            case PRESS_HOUSE -> top ? "Mechanical Assembly" : "Press";
            case MIX_HOUSE -> top ? "Press" : "Mixer";
            case SAWMILL -> top ? "Artisan" : "Gardener";
            default -> throw new IllegalArgumentException("Not a staffed workshop");
        };
        if (top) add(out, "Place the " + golem + " Golem left of the same Project Table, facing right.");
        else add(out, "Set a Project Table in the rear bay. Place the " + golem + " Golem behind it facing the table.");
        add(out, "Fit an Advanced Compact Water Mill to the new golem's rear shaft. Set 64 RPM.");
        if (family == VillageBlueprint.PRESS_HOUSE || family == VillageBlueprint.MIX_HOUSE)
            add(out, "For heated jobs, fit a separate heater below the Project Table or the working golem. The front Basin heats only its own batch.");
        if (family == VillageBlueprint.SAWMILL && !top)
            add(out, "From the door, put a Tree Pot right of the Gardener. Add dirt and water.");
        add(out, "Optional first order");
        if (family != VillageBlueprint.SAWMILL || top)
            add(out, "Drag a JEI item to the golem's target square. Supply and collect at the table drawer.");
        switch (family) {
            case PRESS_HOUSE -> {
                if (top) {
                    add(out, "Order a fresh Golden Sheet from the Press Golem. Stock one Gold Ingot.");
                    add(out, "Add 5 each of Cogwheels, Large Cogwheels and Iron Nuggets.");
                    add(out, "Order a Precision Mechanism from Assembly. The sequence can return salvage.");
                } else add(out, "Order a Golden Sheet from the Press Golem and stock one Gold Ingot.");
            }
            case MIX_HOUSE -> {
                if (top) {
                    add(out, "Leave the Press idle. Remove spare sheets and whisks. Stock 5 Iron Ingots and 2 Andesite Alloy.");
                    add(out, "Set the Mixer Golem to Whisk. Choose Order, Craft, 1, then Apply. The Press supplies five sheets.");
                } else add(out, "Order Dirt from the Mixer Golem. Supply 1 Sand, 1 Gravel and 1 Clay Ball.");
            }
            case SAWMILL -> {
                if (!top) add(out, "Plant an Oak Sapling. Watch the Gardener harvest logs into the table drawer.");
                else add(out, "Grow another oak harvest. Set the Artisan to Oak Planks. Choose Order, Continuous, then Apply for repeat batches.");
                add(out, "Bone meal speeds growth. Emptying the tray alone won't count as a harvest.");
            }
            default -> throw new IllegalArgumentException("Not a staffed workshop");
        }
        if (top) add(out, "Wait for both golems to deliver fresh work to the table.");
    }
}
