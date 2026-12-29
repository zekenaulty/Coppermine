package dev.zythis.coppermine;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Rear elevations. Keep the service aisle open and the original water race clear. */
final class WorkshopAnnexes {
    private WorkshopAnnexes() {}

    static void add(WorkshopPlan.Builder b, VillageBlueprint family, boolean top, Block trim, Block ridge) {
        if (family == VillageBlueprint.BLAST_HOUSE || family == VillageBlueprint.WASH_HOUSE)
            tower(b, family == VillageBlueprint.BLAST_HOUSE, top, trim, ridge);
        else crew(b, family, top, trim, ridge);
    }

    private static void place(WorkshopPlan.Builder b, int r, int y, int d, Block material, String label) {
        b.part(r, y, d, material.defaultBlockState(), label);
    }

    private static void crew(WorkshopPlan.Builder b, VillageBlueprint family, boolean top, Block trim, Block ridge) {
        for (int r : new int[]{-2, 2}) for (int d : new int[]{5, 8}) {
            for (int y = 1; y <= 4; y++)
                place(b, r, y, d, y == 4 ? trim : Blocks.STRIPPED_SPRUCE_LOG, "Crew bay post");
        }
        for (int r = -2; r <= 2; r++) for (int d = 5; d <= 8; d++) {
            // The strip of glass runs above the Tree Pot. Both eaves carry a solid beam.
            boolean glass = r == 1 && (d == 6 || d == 7);
            place(b, r, 5, d, glass ? Blocks.GLASS : ridge, glass ? "Crew bay skylight" : "Crew bay roof");
        }
        if (!top) return;

        // Give each trade a profile that reads from the back street, above the two drives.
        place(b, 0, 6, 8, Blocks.SHROOMLIGHT, "Workshop lantern");
        for (int r : new int[]{-1, 1}) place(b, r, 6, 8, trim, "Lantern sill");
        switch (family) {
            case PRESS_HOUSE -> {
                place(b, 0, 7, 8, Blocks.WAXED_COPPER_GRATE, "Hammer stem");
                for (int r = -1; r <= 1; r++) place(b, r, 8, 8, trim, "Hammer head");
            }
            case MIX_HOUSE -> {
                for (int r : new int[]{-1, 1}) {
                    place(b, r, 7, 8, trim, "Copper vent");
                    place(b, r, 8, 8, Blocks.WAXED_COPPER_GRATE, "Vent grille");
                }
            }
            case SAWMILL -> {
                for (int side : new int[]{-1, 1}) {
                    place(b, 2 * side, 6, 8, ridge, "Timber gable foot");
                    place(b, side, 7, 8, ridge, "Timber gable");
                }
                place(b, 0, 7, 8, Blocks.GLASS, "Gable window");
                place(b, 0, 8, 8, ridge, "Timber peak");
            }
            default -> throw new IllegalArgumentException("Not a crew bay");
        }
    }

    private static void tower(WorkshopPlan.Builder b, boolean hot, boolean top, Block trim, Block ridge) {
        for (int y = 1; y <= 7; y++)
            place(b, 3, y, 7, y == 2 || y == 6 ? Blocks.SHROOMLIGHT : trim, "Raised flue");
        for (int r = -1; r <= 3; r++) for (int d = 6; d <= 7; d++)
            place(b, r, 8, d, r == 1 ? Blocks.GLASS : ridge, "High shed roof");

        // Carry the washer drive off the masonry pier. Leave (1,4,6) for the kiln's charge hopper.
        if (!hot || top) for (int d = 6; d <= 7; d++)
            place(b, 0, 4, d, Blocks.STONE_BRICKS, "Washer bracket");
        if (!top) return;

        // The end bank of the wheel trough serves as the sill at (3,1,5).
        for (int y = 2; y <= 7; y++)
            place(b, 3, y, 5, y % 2 == 0 ? Blocks.GLASS : ridge, "Inspection window");
        place(b, 3, 7, 6, trim, "Window return");
        place(b, 3, 8, 5, ridge, "Window cap");
        if (hot) {
            for (int r : new int[]{2, 4}) place(b, r, 7, 7, trim, "Chimney shoulder");
            place(b, 4, 8, 7, ridge, "Chimney cap");
        } else {
            place(b, 2, 8, 5, trim, "Wash tower eave");
            place(b, 1, 8, 5, Blocks.GLASS, "Wash tower skylight");
        }
    }
}
