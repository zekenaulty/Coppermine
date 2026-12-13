package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Emberspring Hollow: a small, habitable cave around the shared start's station coordinates.
 * Ground stays level for building and walking; overlapping chambers, roof heights and rock bands
 * provide the shape. Only the orchard and farm supply soil. This is used for new Stone starts only.
 */
final class StoneHollow {
    private static final int EXTENT = 14;
    private static final int ROOF = 12;
    private static final double[][] CHAMBERS = {
        // x, z, x radius, z radius, ceiling height at the center
        {0, -.5, 7.8, 6.8, 7},       // arrival court
        {-6, -.2, 3.6, 5, 6},        // spring and cane
        {-.5, -7, 4.6, 3.4, 6},     // fireproof generator nook
        {5, 0, 4.6, 4.5, 6},         // small sown field
        {0, 6, 4.2, 3.8, 5},         // stone workbench
        {-5.2, 5.4, 2.6, 2.7, 4},   // a short face the player can excavate
        {7, 7, 5.1, 5.1, 11}        // taller oak chimney
    };

    private final ServerLevel level;
    private final BlockPos origin;

    StoneHollow(ServerLevel level, BlockPos origin) {
        this.level = level;
        this.origin = origin;
    }

    void carve() {
        for (int x = -EXTENT; x <= EXTENT; x++) {
            for (int z = -EXTENT; z <= EXTENT; z++) {
                int ceiling = ceilingAt(x, z);
                if (ceiling == 0 && !bordersChamber(x, z)) continue;
                // A complete stone skin also makes the structure self-contained in preview/test worlds.
                for (int y = -2; y <= ROOF; y++) {
                    set(x, y, z, y >= 0 && y < ceiling ? Blocks.AIR : rock(x, y, z));
                }
                if (ceiling > 0 && isOrchardSoil(x, z)) {
                    set(x, -2, z, Blocks.DIRT);
                    set(x, -1, z, Blocks.GRASS_BLOCK);
                }
            }
        }
        // Short ceiling ribs break up the court without occupying the walking floor or the oak canopy.
        roofRib(-2, 2, 2);
        roofRib(2, -3, 2);
        roofRib(-8, -1, 1);
    }

    private static int ceilingAt(int x, int z) {
        int ceiling = 0;
        double edge = .035 * Math.sin(x * 1.7 + z * .6) + .025 * Math.cos(z * 1.3 - x * .4);
        for (double[] chamber : CHAMBERS) {
            double dx = (x - chamber[0]) / chamber[2];
            double dz = (z - chamber[1]) / chamber[3];
            double radius = dx * dx + dz * dz + edge;
            if (radius < 1) {
                ceiling = Math.max(ceiling, 3 + (int) Math.round((chamber[4] - 3) * (1 - radius)));
            }
        }
        // Ordinary oak growth must remain possible after the supplied tree has been harvested.
        // Reserve its canopy, not just a hole for the first tree's trunk.
        if (x >= 4 && x <= 10 && z >= 4 && z <= 10) ceiling = Math.max(ceiling, 9);
        if (x >= -2 && x <= 2 && z >= 5 && z <= 7) ceiling = Math.max(ceiling, 5);
        return ceiling;
    }

    private static boolean bordersChamber(int x, int z) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (ceilingAt(x + dx, z + dz) > 0) return true;
            }
        }
        return false;
    }

    private static boolean isOrchardSoil(int x, int z) {
        double dx = (x - 7) / 3.2, dz = (z - 7) / 3.0;
        return dx * dx + dz * dz <= 1;
    }

    private static Block rock(int x, int y, int z) {
        // Continuous tilted strata, rather than a different random block on every surface.
        int band = Math.floorMod(y + Math.floorDiv(x + 2 * z, 6), 8);
        if (x <= -7 && z >= -4 && z <= 3 && y >= 0 && y <= 5 && band == 1) return Blocks.CALCITE;
        return band == 0 ? Blocks.TUFF : band == 1 ? Blocks.ANDESITE : Blocks.STONE;
    }

    void paths() {
        // Slightly offset stepping stones lead to useful places without drawing a cross across the room.
        int[][] stones = {
            {0, 0}, {0, 1}, {-1, 1}, {-1, 2}, {0, 2}, {0, 3}, {0, 4}, {0, 5},
            {1, 0}, {2, 0}, {-1, 0}, {-2, 0}, {-3, 0}, {-4, 0},
            {0, -1}, {-1, -1}, {-1, -2}, {-1, -3}, {-1, -4}, {-1, -5}, {-2, -5},
            {-2, -1}, {-3, -1}, {-3, -2}, {-3, -3},
            {1, 3}, {2, 4}, {3, 4}, {3, 5}, {4, 5},
            {-2, 3}, {-3, 4}, {-4, 4}, {-5, 5}
        };
        for (int[] p : stones) set(p[0], -1, p[1], Blocks.POLISHED_ANDESITE);
    }

    void finish() {
        // Reach the generator's protective lip without an awkward jump against its front wall.
        set(-1, 0, -5, Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH));
        // Farm lamps are deliberately low: even the far corners receive useful light at crop level.
        hangingLantern(4, 2, -1);
        hangingLantern(6, 2, 1);
        hangingLantern(-4, 3, -2);
        hangingLantern(-8, 3, 1);
        hangingLantern(-1, 3, -9);
        hangingLantern(-6, 2, 6);
        // The orchard's light survives felling. Keep both posts outside its reserved 7x7 growth volume.
        standingLantern(3, 7);
        standingLantern(9, 3);
        standingLantern(11, 8);

        // A weathered edge makes the water alcove read as a spring without giving away spreading moss.
        for (int z = -2; z <= 2; z++) set(-8, -1, z, z == 0 ? Blocks.MOSSY_STONE_BRICKS : Blocks.COBBLESTONE);
        set(-8, 0, -3, Blocks.MOSSY_COBBLESTONE);
        set(-8, 0, 3, Blocks.COBBLESTONE);
        springCascade();
        // A little life around the oak, leaving its trunk and replanting point completely clear.
        flower(9, 5, Blocks.OXEYE_DAISY);
        flower(5, 8, Blocks.DANDELION);
    }

    private void springCascade() {
        // Water emerges from the rock, drops into a one-block basin, and stays behind a low stone bank.
        // Build every retaining block before scheduling the source's first fluid tick.
        set(-11, 1, 0, Blocks.STONE);
        set(-10, 0, 0, Blocks.STONE);
        set(-10, 2, 0, Blocks.CALCITE);
        for (int z : new int[]{-1, 1}) {
            set(-10, 1, z, Blocks.CALCITE);
            set(-9, 0, z, Blocks.MOSSY_COBBLESTONE);
        }
        set(-8, 0, 0, Blocks.MOSSY_COBBLESTONE);
        set(-9, -2, 0, Blocks.STONE);
        set(-9, -1, 0, Blocks.AIR);
        level.setBlockAndUpdate(origin.offset(-10, 1, 0), Blocks.WATER.defaultBlockState());
    }

    private void flower(int x, int z, Block flower) {
        BlockPos at = origin.offset(x, 0, z);
        if (level.getBlockState(at).isAir() && level.getBlockState(at.below()).is(Blocks.GRASS_BLOCK)) {
            set(x, 0, z, flower);
        }
    }

    private void roofRib(int x, int z, int length) {
        int ceiling = ceilingAt(x, z);
        for (int y = ceiling - 1; y >= Math.max(3, ceiling - length); y--) set(x, y, z, rock(x, y, z));
    }

    private void hangingLantern(int x, int y, int z) {
        int ceiling = ceilingAt(x, z);
        for (int chainY = y + 1; chainY < ceiling; chainY++) set(x, chainY, z, Blocks.CHAIN);
        set(x, y, z, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
    }

    private void standingLantern(int x, int z) {
        set(x, 0, z, Blocks.STONE_BRICK_WALL);
        set(x, 1, z, Blocks.LANTERN);
    }

    private void set(int x, int y, int z, Block block) {
        set(x, y, z, block.defaultBlockState());
    }

    private void set(int x, int y, int z, BlockState state) {
        level.setBlock(origin.offset(x, y, z), state, Block.UPDATE_CLIENTS);
    }
}
