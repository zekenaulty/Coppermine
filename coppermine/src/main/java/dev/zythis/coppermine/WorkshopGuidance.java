package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;

/** The same earned tier and next step at handover and on the original machine. */
public final class WorkshopGuidance {
    static final List<String> TIERS = List.of("", "I", "II", "III", "IV", "V");

    private WorkshopGuidance() {}

    static String machine(VillageBlueprint family) {
        return switch (family) {
            case MILL_HOUSE -> "Millstone";
            case PRESS_HOUSE -> "Mechanical Press";
            case MIX_HOUSE -> "Mechanical Mixer";
            case SAWMILL -> "Mechanical Saw";
            case WASH_HOUSE, BLAST_HOUSE -> "Encased Fan";
            default -> throw new IllegalArgumentException("Not a workshop");
        };
    }

    static String title(VillageBlueprint family, int stage, String branch) {
        return stage == 1 ? family.title : WorkshopPlan.name(family, stage, branch);
    }

    static String benefit(VillageBlueprint family, int stage, String branch) {
        if (family == VillageBlueprint.WASH_HOUSE) return WashOrders.benefit(stage);
        if (family == VillageBlueprint.SAWMILL) return SawmillOrders.benefit(stage);
        if (family == VillageBlueprint.PRESS_HOUSE) {
            if (stage == 1) return "Turn the crank. Finish II for Precision Mechanisms.";
            if (stage == 2) return "Water power runs batches. Workshop → Clockmaker after II.";
            if (stage == 3) {
                // A next-tier preview may still carry the current branch. Inspect the target drawing, never the world.
                var drawing = WorkshopPlan.of(family, 3, "automatic").plan();
                boolean table = drawing.cells().stream().anyMatch(cell -> cell.sample().is(ProjectTableContent.BLOCK.get()));
                return table ? "Use barrels. The Project Table crafts conduits from Copper Sheets. Set up III, then use Service → Jobs."
                    : "Use barrels for bulk jobs. Collect pressed sheets.";
            }
        }
        if (family == VillageBlueprint.MIX_HOUSE) {
            if (stage == 1) return "Crank Sand, Gravel and a Clay Ball into Dirt. Heat is optional.";
            if (stage == 2) return "Stock the rear barrel. Water power mixes whole portions. Add heat for brass.";
            if (stage == 3) return "Finish the frontage. Supply heat and a link to a press. A connected II already works.";
        }
        return switch (stage) {
            case 1 -> family == VillageBlueprint.WASH_HOUSE || family == VillageBlueprint.BLAST_HOUSE
                ? "Crouch and hold Use on the crank to blow toward the Depot." : "Turn the hand crank to run the workshop.";
            case 2 -> "Water power replaces hand cranking.";
            case 3 -> "Feed and collect goods through barrels.";
            case 4 -> switch (family) {
                case MILL_HOUSE -> branch.equals("crusher") ? "Crush gravel for copper and zinc." : "Mill ore for iron and flint.";
                case PRESS_HOUSE -> "A rear Press Golem presses from its own table while the front runs.";
                case MIX_HOUSE -> "Run a separate rear mixing order while the front ships brass.";
                case SAWMILL -> "Grow timber with a Gardener and Tree Pot.";
                case WASH_HOUSE -> "Wash fines in a Hydraulic Washing Chamber.";
                case BLAST_HOUSE -> "Fire batches in an Integrated Kiln.";
                default -> throw new IllegalArgumentException("Not a workshop");
            };
            case 5 -> switch (family) {
                case MIX_HOUSE -> "The rear Press supplies sheets for repeat Whisks. Power both workers for 2× work.";
                case PRESS_HOUSE -> "Assembly uses rear sheets and parts per Mechanism attempt. Power both golems for 2× work.";
                case MILL_HOUSE, WASH_HOUSE, BLAST_HOUSE -> "Recover more metal with the washer and kiln.";
                default -> "Dock both workers for twice the work per turn.";
            };
            default -> throw new IllegalArgumentException("Unknown workshop tier");
        };
    }

    static String next(VillageBlueprint family, int stage, String branch) {
        if (stage == 5) return "Final tier · " + benefit(family, stage, branch);
        if (stage == 3 && family == VillageBlueprint.MILL_HOUSE)
            return "Tier IV · Ore mill for iron and flint\nor Crushing plant for copper and zinc.";
        String path = stage == 3 ? WorkshopPlan.specialty(family) : branch;
        return "Tier " + TIERS.get(stage + 1) + " · " + title(family, stage + 1, path)
            + "\n" + benefit(family, stage + 1, path);
    }

    static String completion(VillageBlueprint family, CompoundTag record) {
        int stage = record.getInt("Stage");
        String branch = record.getString("Branch");
        String crank = stage == 1 && (family == VillageBlueprint.SAWMILL || family == VillageBlueprint.MIX_HOUSE || family == VillageBlueprint.WASH_HOUSE || family == VillageBlueprint.BLAST_HOUSE)
            ? benefit(family, stage, branch) + "\n" : "";
        String crew = family == VillageBlueprint.PRESS_HOUSE && stage >= 4
            ? "Order sheets at the rear Press Golem independently of front jobs and the optional Clockmaker.\n"
                + (stage == 5 ? "Mechanical Assembly can attempt Precision Mechanisms from that drawer.\n" : "")
            : "";
        return title(family, stage, branch) + " · Tier " + TIERS.get(stage) + " complete\n" + crank + crew
            + next(family, stage, branch) + "\nShift + right-click the original " + machine(family)
            + " with your Omni-Tool for " + (stage == 5 ? "upkeep." : "upgrades.")
            + "\n" + CompletedBuilding.entrance();
    }

    /** Read only the registered anchor. The server checks the entire lot when opening or acting. */
    public static List<String> targeting(ServerPlayer player, BlockPos at) {
        var level = player.serverLevel();
        if (!level.hasChunkAt(at) || !player.canInteractWithBlock(at, 1)
                || !Copperline.canUse(player, at, InteractionHand.MAIN_HAND)) return List.of();
        var record = MillUpgrade.registered(level, at);
        if (record.isEmpty()) return List.of();
        var family = VillageBlueprint.valueOf(record.getString("Family"));
        int stage = record.getInt("Stage");
        String branch = record.getString("Branch");
        if (!WorkshopPlan.valid(family, stage, branch)) return List.of("Unknown workshop tier");
        String name = title(family, stage, branch) + " · Tier " + TIERS.get(stage);
        if (!record.getString("DisplayName").isBlank()) name = record.getString("DisplayName") + " · " + name;
        if (!record.hasUUID("Builder") || !record.getUUID("Builder").equals(player.getUUID()))
            return List.of(name, "Only the builder can upgrade this workshop.");
        if (!VillageCommissions.mayBuild(player)) return List.of(name, "Use the workshop in Survival.");
        var held = player.getMainHandItem();
        if (OmniTool.broken(held)) return List.of(name, "Repair your Omni-Tool to inspect upgrades.");
        if (OmniTool.is(held) && (!MillUpgrade.tool(held) || OmniWrench.ctrlDown(player)))
            return List.of(name, "For upgrades use Smart mode without Ctrl.");
        String action = stage == 5 ? "Upkeep" : "Upgrades";
        if (family == VillageBlueprint.MILL_HOUSE) action += " + mill lessons";
        return List.of(name, next(family, stage, branch), action + " · Shift + right-click with Omni-Tool");
    }
}
