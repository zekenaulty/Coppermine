package dev.zythis.coppermine;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Street elevations grow around the old shed. The flat starter roof remains the ceiling. */
final class WorkshopArchitecture {
    private WorkshopArchitecture() {}

    private static Block trim(VillageBlueprint f) {
        return switch (f) {
            case MILL_HOUSE -> Blocks.BRICKS;
            case SAWMILL -> Blocks.SPRUCE_PLANKS;
            case PRESS_HOUSE -> Blocks.POLISHED_BLACKSTONE_BRICKS;
            case MIX_HOUSE -> Blocks.WAXED_CUT_COPPER;
            case WASH_HOUSE -> Blocks.PRISMARINE_BRICKS;
            case BLAST_HOUSE -> Blocks.RED_NETHER_BRICKS;
            default -> throw new IllegalArgumentException("No workshop");
        };
    }
    private static Block ridge(VillageBlueprint f) {
        return switch (f) {
            case MILL_HOUSE, SAWMILL -> Blocks.DARK_OAK_PLANKS;
            case MIX_HOUSE, WASH_HOUSE -> Blocks.PRISMARINE;
            default -> Blocks.DEEPSLATE_TILES;
        };
    }

    private static void place(WorkshopPlan.Builder b, int r, int y, int d, Block material, String label) {
        b.part(r, y, d, material.defaultBlockState(), label);
    }

    static void front(WorkshopPlan.Builder b, VillageBlueprint f) {
        boolean fans = f == VillageBlueprint.WASH_HOUSE || f == VillageBlueprint.BLAST_HOUSE;
        int right = fans ? 5 : 4;
        // Stepped gable with a high window. Long eaves shade the loading slot and the old hand posts.
        for (int d = 0; d <= 3; d++) {
            for (int r = -1; r <= right; r++) {
                int rise = Math.min(2, Math.min(r + 1, right - r));
                place(b, r, 5 + rise, d, d == 0 ? trim(f) : ridge(f), "Gable roof");
                if (d == 0 || d == 3) {
                    for (int y = 5; y < 5 + rise; y++)
                        place(b, r, y, d, rise == 2 && y == 6 ? Blocks.GLASS : ridge(f), "Gable infill");
                }
            }
        }
        for (int r : new int[]{-1, right}) {
            for (int y = 1; y <= 4; y++)
                place(b, r, y, 0, y == 1 ? Blocks.STONE_BRICKS : f == VillageBlueprint.BLAST_HOUSE
                    ? Blocks.POLISHED_ANDESITE : Blocks.STRIPPED_SPRUCE_LOG, "Street pier");
            for (int d = 1; d <= 3; d++) place(b, r, 4, d, ridge(f), "Eave beam");
        }
        // The viewing slot in front of the old roof stays open at player height.
        for (int r : new int[]{0, right - 1})
            place(b, r, 5, 1, Blocks.SHROOMLIGHT, "Gable light");
    }

    static void annex(WorkshopPlan.Builder b, VillageBlueprint family, boolean top, String branch) {
        if (family == VillageBlueprint.MILL_HOUSE) {
            for (int y : new int[]{4, 8, 12}) {
                for (int r = 5; r <= 6; r++) {
                    place(b, r, y, 7, trim(family), "Gallery cornice");
                    place(b, r, y + 1, 7, Blocks.IRON_BARS, "Gallery rail");
                }
            }
            for (int d = 4; d <= 7; d++) for (int r = 4; r <= 6; r++)
                place(b, r, 15, d, r == 5 ? Blocks.GLASS : branch.equals("crusher")
                    ? Blocks.DEEPSLATE_TILES : Blocks.BRICKS, "Tower skylight and cap");
            for (int y = 1; y < 15; y++)
                place(b, 6, y, 8, y % 4 == 2 ? Blocks.SHROOMLIGHT : Blocks.STONE_BRICKS, "Signal tower");
            if (top) for (int y = 1; y <= 6; y++) {
                place(b, 3, y, 6, y % 3 == 0 ? Blocks.IRON_BARS : Blocks.BRICKS, "Kiln flue");
            }
        } else if (family == VillageBlueprint.BLAST_HOUSE || family == VillageBlueprint.WASH_HOUSE) {
            for (int y = 1; y <= 7; y++) {
                place(b, 3, y, 7, y == 2 || y == 6 ? Blocks.SHROOMLIGHT : trim(family), "Raised flue");
                if (top && y > 1) place(b, 3, y, 5, y % 2 == 0 ? Blocks.GLASS : ridge(family), "Inspection window");
            }
            for (int r = -1; r <= 3; r++) for (int d = 6; d <= 7; d++)
                place(b, r, 8, d, r == 1 ? Blocks.GLASS : ridge(family), "High shed roof");
        } else {
            for (int r : new int[]{-2, 2}) for (int y = 1; y <= 4; y++)
                place(b, r, y, 5, y == 4 ? trim(family) : Blocks.STRIPPED_SPRUCE_LOG, "Crew bay post");
            for (int r = -2; r <= 2; r++) for (int d = 5; d <= 8; d++)
                place(b, r, 5, d, r == 1 ? Blocks.GLASS : ridge(family), "Crew bay skylight");
            if (top) {
                for (int r = -2; r <= 2; r++) {
                    place(b, r, 6, 5, r == 0 ? Blocks.SHROOMLIGHT : trim(family), "Clock lantern");
                    if (Math.abs(r) < 2) place(b, r, 7, 5, ridge(family), "Lantern cap");
                }
                place(b, 0, 8, 5, Blocks.WAXED_COPPER_GRATE, "Finial");
            }
        }
    }
}
