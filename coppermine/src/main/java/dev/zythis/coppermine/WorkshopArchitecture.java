package dev.zythis.coppermine;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Street elevations grow around the old shed. The flat starter roof remains the ceiling. */
final class WorkshopArchitecture {
    private WorkshopArchitecture() {}

    // A world without this wood, an ocean monument, bees or a Nether must still be buildable.
    // These substitutions apply only to labelled architectural cells, never to a drive or guard.
    static Block alternative(Block material) {
        if (material == Blocks.SHROOMLIGHT) return Blocks.GLOWSTONE;
        if (material == Blocks.DARK_OAK_PLANKS || material == Blocks.SPRUCE_PLANKS) return Blocks.OAK_PLANKS;
        if (material == Blocks.STRIPPED_SPRUCE_LOG) return Blocks.STRIPPED_OAK_LOG;
        if (material == Blocks.RED_NETHER_BRICKS) return Blocks.BRICKS;
        if (material == Blocks.PRISMARINE_BRICKS) return Blocks.POLISHED_ANDESITE;
        if (material == Blocks.PRISMARINE) return Blocks.STONE_BRICKS;
        if (material == Blocks.POLISHED_BLACKSTONE_BRICKS) return Blocks.DEEPSLATE_BRICKS;
        if (material == Blocks.WAXED_CUT_COPPER) return Blocks.BRICKS;
        if (material == Blocks.WAXED_COPPER_GRATE) return Blocks.IRON_BARS;
        return null;
    }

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
            // Carry the canopy from the ladder mast to a pair of piers in front of the stack.
            // Its middle stays open so players can work on the hopper line from the street.
            place(b, 4, 14, 7, Blocks.STRIPPED_SPRUCE_LOG, "Ladder post cap");
            for (int r : new int[]{4, 6}) {
                for (int y = 1; y <= 14; y++)
                    place(b, r, y, 4, y % 4 == 0 ? Blocks.BRICKS : Blocks.STONE_BRICKS, "Hoist pier");
            }
            for (int y : new int[]{4, 8, 12})
                place(b, 5, y, 4, Blocks.WAXED_COPPER_GRATE, "Open hoist grille");
            place(b, 6, 14, 7, Blocks.BRICKS, "Signal tower tie");
            for (int d = 4; d <= 7; d++) for (int r = 4; r <= 6; r++)
                place(b, r, 15, d, r == 5 ? Blocks.GLASS : branch.equals("crusher")
                    ? Blocks.DEEPSLATE_TILES : Blocks.BRICKS, "Tower skylight and cap");
            for (int y = 1; y < 15; y++)
                place(b, 6, y, 8, y % 4 == 2 ? Blocks.SHROOMLIGHT : Blocks.STONE_BRICKS, "Signal tower");
            if (top) for (int y = 1; y <= 6; y++) {
                place(b, 3, y, 6, y % 3 == 0 ? Blocks.IRON_BARS : Blocks.BRICKS, "Kiln flue");
            }
        } else WorkshopAnnexes.add(b, family, top, trim(family), ridge(family));
    }
}
