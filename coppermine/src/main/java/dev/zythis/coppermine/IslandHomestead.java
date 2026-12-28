package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * Two spacious homesteads around the shared first-quest stations. Work plots are kept empty:
 * they reserve the room to build the actual water-wheel rig, machines and utility stations.
 * Shape and decoration live outside those reservations, so scenery cannot consume the workshop.
 */
final class IslandHomestead {
    static final int MAX_RADIUS = 28;
    private static final Plot FIRST_GROVE = new Plot(4, 4, 7, 7);
    private static final double[][] SKY_LOBES = {
        {0, 0, 13, 12}, {-14.5, -12.5, 13.5, 11}, {-15.5, 1.5, 11, 9.5},
        {14, 0, 9, 9}, {8.5, 10.5, 13.5, 12}
    };
    private static final double[][] OCEAN_LOBES = {
        {0, 0, 13, 12}, {-14.5, -9.5, 13.5, 11}, {14, -1, 9, 9},
        {9, 8, 13, 12}, {.5, 15.5, 11, 10}, {-6, 8, 7, 6}
    };
    // Broad walks bend around the shared cane and wheat beds, instead of crossing them.
    private static final int[][] SKY_WALKS = {
        {0, 0, 0, 4}, {0, -1, -1, -5}, {-1, -3, -5, -5}, {-5, -5, -9, -6},
        {-3, -5, -8, -9}, {-3, 2, -4, 4}, {-4, 4, -10, 4},
        {-3, 4, -3, 8}, {-3, 8, 0, 10}, {1, -5, 10, -5},
        {9, -5, 9, 6}, {9, 11, 14, 12}
    };
    private static final int[][] OCEAN_WALKS = {
        {0, 0, 0, 4}, {0, -1, -1, -5}, {-1, -3, -5, -5}, {-5, -5, -10, -6},
        {-3, 2, -4, 4}, {-4, 4, -6, 7}, {-3, 4, -3, 9}, {-3, 9, 0, 12},
        {1, -5, 10, -6}, {9, -6, 9, 5}, {9, 5, 13, 6}
    };

    record Plot(int minX, int minZ, int width, int depth) {
        int maxX() { return minX + width - 1; }
        int maxZ() { return minZ + depth - 1; }
        boolean contains(int x, int z) { return contains(x, z, 0); }
        boolean contains(int x, int z, int margin) {
            return x >= minX - margin && x <= maxX() + margin
                && z >= minZ - margin && z <= maxZ() + margin;
        }
    }

    static Plot power(WorldStarts.Kind kind) {
        return kind == WorldStarts.Kind.SKY ? new Plot(-22, -18, 16, 12) : new Plot(-22, -15, 16, 12);
    }
    static Plot production(WorldStarts.Kind kind) {
        return kind == WorldStarts.Kind.SKY ? new Plot(-21, -3, 12, 10) : new Plot(-5, 11, 12, 10);
    }
    static Plot utility(WorldStarts.Kind kind) {
        return kind == WorldStarts.Kind.SKY ? new Plot(-2, 10, 6, 5) : new Plot(-8, 6, 5, 5);
    }
    static Plot farm(WorldStarts.Kind kind) {
        return kind == WorldStarts.Kind.SKY ? new Plot(10, -4, 9, 9) : new Plot(10, -5, 9, 9);
    }
    static Plot futureGrove(WorldStarts.Kind kind) {
        return kind == WorldStarts.Kind.SKY ? new Plot(11, 9, 7, 7) : new Plot(11, 7, 7, 7);
    }

    private final ServerLevel level;
    private final BlockPos origin;
    private final WorldStarts.Kind kind;
    private final List<Plot> plots;

    IslandHomestead(ServerLevel level, BlockPos origin, WorldStarts.Kind kind) {
        if (kind == WorldStarts.Kind.STONE) throw new IllegalArgumentException("Stone starts use StoneHollow");
        this.level = level;
        this.origin = origin;
        this.kind = kind;
        this.plots = List.of(power(kind), production(kind), utility(kind), farm(kind), futureGrove(kind));
    }

    void ground() {
        boolean village = NearbyVillageLookup.startAt(level, origin.below()) != null;
        for (int x = -MAX_RADIUS; x <= MAX_RADIUS; x++) {
            for (int z = -MAX_RADIUS; z <= MAX_RADIUS; z++) {
                // The northern road overlaps the last rows of the power yard. Keep the road,
                // bell and market intact while preserving full excavation depth under the yard.
                if (!land(x, z) || (village && z < -18)) continue;
                // New starts only. Keep the building volume clear even near a generated shoreline.
                boolean street = village && z <= -16;
                if (!street) for (int y = 0; y < 12; y++) set(x, y, z, Blocks.AIR);
                double inset = inset(x, z);
                boolean work = power(kind).contains(x, z) || production(kind).contains(x, z)
                    || utility(kind).contains(x, z);
                boolean garden = farm(kind).contains(x, z) || futureGrove(kind).contains(x, z)
                    || FIRST_GROVE.contains(x, z);
                boolean weatheredEdge = !garden && nearWork(x, z)
                    && Math.sin(x * .7 + z * .4) + Math.cos(z * .8 - x * .3) > -.2;
                int depth = Math.max(3, kind == WorldStarts.Kind.SKY
                    ? 3 + (int) Math.floor(inset * 1.35) : 3 + (int) Math.floor(inset * .8));
                if (work) depth = Math.max(depth, 6); // room for trenches, bottom drives and hoppers
                boolean beach = kind == WorldStarts.Kind.OCEAN && inset < 2.6 && !work && !garden;
                for (int d = street ? 2 : 1; d <= depth; d++) {
                    Block block;
                    if (d == 1) block = work || weatheredEdge ? workSurface(x, z) : beach ? Blocks.SAND : Blocks.GRASS_BLOCK;
                    else if (d == 2 && !work && !beach) block = Blocks.DIRT;
                    else if (kind == WorldStarts.Kind.OCEAN && (beach || d < 4)) block = Blocks.SANDSTONE;
                    else block = rock(x, -d, z);
                    set(x, -d, z, block);
                }
            }
        }
    }

    private Block workSurface(int x, int z) {
        double seam = Math.sin(x * .28 + z * .18) + Math.cos(z * .31 - x * .12);
        if (kind == WorldStarts.Kind.OCEAN) return seam > 1.2 ? Blocks.SMOOTH_SANDSTONE : Blocks.SANDSTONE;
        return seam > 1 ? Blocks.ANDESITE : seam < -1.3 ? Blocks.TUFF : Blocks.STONE;
    }

    private boolean nearWork(int x, int z) {
        return power(kind).contains(x, z, 2) || production(kind).contains(x, z, 2)
            || utility(kind).contains(x, z, 1);
    }

    private static Block rock(int x, int y, int z) {
        int band = Math.floorMod(y + Math.floorDiv(x + z, 7), 9);
        return band < 2 ? Blocks.TUFF : band == 2 ? Blocks.ANDESITE : Blocks.STONE;
    }

    private double inset(int x, int z) {
        double best = Double.NEGATIVE_INFINITY;
        for (double[] lobe : lobes()) {
            double dx = (x - lobe[0]) / lobe[2], dz = (z - lobe[1]) / lobe[3];
            best = Math.max(best, (1 - Math.sqrt(dx * dx + dz * dz)) * Math.min(lobe[2], lobe[3]));
        }
        return best;
    }

    private double[][] lobes() { return kind == WorldStarts.Kind.SKY ? SKY_LOBES : OCEAN_LOBES; }

    private boolean land(int x, int z) {
        // A service apron prevents shoreline variation from cutting a corner out of a useful plot.
        for (Plot plot : plots) if (plot.contains(x, z, 2)) return true;
        if (FIRST_GROVE.contains(x, z, 2) || onWalk(x, z)) return true;
        double edge = .25 * Math.sin(x * 1.3 + z * .4) + .2 * Math.cos(z * 1.1 - x * .3);
        if (inset(x, z) <= edge) return false;
        if (kind == WorldStarts.Kind.OCEAN) {
            double dx = (x + 16) / 6.0, dz = (z - 9) / 7.0;
            if (dx * dx + dz * dz < 1) return false;
        }
        return true;
    }

    void paths() {
        for (int x = -MAX_RADIUS; x <= MAX_RADIUS; x++) {
            for (int z = -MAX_RADIUS; z <= MAX_RADIUS; z++) {
                if (!onWalk(x, z) || farm(kind).contains(x, z) || futureGrove(kind).contains(x, z)
                    || FIRST_GROVE.contains(x, z)) continue;
                set(x, -1, z, kind == WorldStarts.Kind.SKY ? Blocks.POLISHED_ANDESITE : Blocks.SMOOTH_SANDSTONE);
            }
        }
    }

    private boolean onWalk(int x, int z) {
        for (int[] walk : kind == WorldStarts.Kind.SKY ? SKY_WALKS : OCEAN_WALKS) {
            double dx = walk[2] - walk[0], dz = walk[3] - walk[1];
            double t = Math.clamp(((x - walk[0]) * dx + (z - walk[1]) * dz) / (dx * dx + dz * dz), 0, 1);
            if (Math.hypot(x - walk[0] - t * dx, z - walk[1] - t * dz) <= 1.1) return true;
        }
        return false;
    }

    private boolean reserved(int x, int z) {
        if (FIRST_GROVE.contains(x, z) || onWalk(x, z)) return true;
        for (Plot plot : plots) if (plot.contains(x, z)) return true;
        return x >= -8 && x <= 8 && z >= -9 && z <= 8; // shared stations and arrival court
    }

    static final BlockPos BOARD = new BlockPos(1, 0, -2);

    void finish() {
        var board = origin.offset(BOARD);
        if (level.isEmptyBlock(board) && level.isEmptyBlock(board.above()))
            level.setBlock(board, VillageBoardContent.BOARD.get().defaultBlockState()
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING,
                    Direction.SOUTH), Block.UPDATE_CLIENTS);
        boolean village = NearbyVillageLookup.startAt(level, origin.below()) != null;
        // Corner lamps keep every planted wheat block productive after sunset without hanging over it.
        for (int x : new int[]{2, 8}) for (int z : new int[]{-3, 3}) lampPost(x, z);
        // The first oak's lamps survive harvesting, and do not occupy its canopy envelope.
        lamp(3, 7);
        lamp(9, 3);
        lamp(-3, 8);
        if (kind == WorldStarts.Kind.SKY) {
            lamp(-23, -19); lamp(-6, -16); lamp(-22, 7); lamp(18, 12);
            if (!village) outcrop(-8, -21, 3);
            outcrop(-24, 3, 2); outcrop(7, 18, 2); outcrop(20, -6, 3);
            // Short rim shelves punctuate the cliff; they do not fence the island into a square.
            if (!village) rim(-19, -20, -14, -20);
            rim(-24, -1, -24, 3);
        } else {
            lamp(-23, -16); lamp(-6, -13); lamp(7, 20); lamp(18, 10);
            if (!village) {
                outcrop(-19, -18, 2); outcrop(3, -11, 2); outcrop(8, 23, 2);
            }
            outcrop(19, 15, 2);
            landing(village);
        }
        flowers();
    }

    private void lamp(int x, int z) {
        if (!land(x, z) || onWalk(x, z) || plots.stream().anyMatch(p -> p.contains(x, z))
            || FIRST_GROVE.contains(x, z)) return;
        if (!level.getBlockState(origin.offset(x, 0, z)).isAir()) return;
        lampPost(x, z);
    }

    private void lampPost(int x, int z) {
        set(x, 0, z, kind == WorldStarts.Kind.SKY ? Blocks.COBBLESTONE_WALL : Blocks.SANDSTONE_WALL);
        set(x, 1, z, Blocks.LANTERN);
    }

    private void outcrop(int cx, int cz, int height) {
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            int x = cx + dx, z = cz + dz;
            if (!land(x, z) || reserved(x, z) || dx * dx + dz * dz > 5) continue;
            int top = Math.max(0, height - Math.abs(dx) - Math.abs(dz));
            for (int y = 0; y <= top; y++) set(x, y, z, kind == WorldStarts.Kind.SKY
                ? rock(x, y, z) : y == top ? Blocks.SMOOTH_SANDSTONE : Blocks.SANDSTONE);
        }
    }

    private void rim(int x1, int z1, int x2, int z2) {
        for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) {
            if (land(x, z) && !reserved(x, z)) set(x, 0, z, Blocks.ANDESITE_SLAB);
        }
    }

    private void landing(boolean village) {
        if (village) {
            // The commons fills the old cove. Continue the path beyond its new shore.
            for (int x = -46; x <= -9; x++) for (int z = 9; z <= 10; z++) {
                set(x, -1, z, x < -34 ? Blocks.SPRUCE_PLANKS : Blocks.SMOOTH_SANDSTONE);
                for (int y = 0; y < 3; y++) set(x, y, z, Blocks.AIR);
            }
            for (int x : new int[]{-46, -41, -35}) for (int z : new int[]{8, 11}) {
                for (int y = -5; y <= 0; y++) set(x, y, z, Blocks.STRIPPED_SPRUCE_LOG);
                set(x, 1, z, Blocks.LANTERN);
            }
            return;
        }
        // A two-wide stone landing meets the quiet cove. The outer stair is a way back from a swim.
        // No log piles or prebuilt machines subsidize the first timber and engineering quests.
        for (int x = -16; x <= -9; x++) for (int z = 9; z <= 10; z++) {
            set(x, -1, z, Blocks.SMOOTH_SANDSTONE_SLAB.defaultBlockState()
                .setValue(SlabBlock.TYPE, SlabType.TOP).setValue(SlabBlock.WATERLOGGED, true));
            for (int y = 0; y < 3; y++) set(x, y, z, Blocks.AIR);
        }
        for (int z = 9; z <= 10; z++) set(-17, -1, z, Blocks.SANDSTONE_STAIRS.defaultBlockState()
            .setValue(StairBlock.FACING, Direction.EAST).setValue(StairBlock.WATERLOGGED, true));
        for (int x : new int[]{-16, -12}) for (int y = -2; y >= -4; y--) set(x, y, 10, Blocks.SANDSTONE);
        set(-16, 0, 11, Blocks.SANDSTONE_WALL);
        set(-16, -1, 11, Blocks.SANDSTONE);
        set(-16, 1, 11, Blocks.LANTERN);
    }

    private void flowers() {
        for (int x = -MAX_RADIUS; x <= MAX_RADIUS; x++) for (int z = -MAX_RADIUS; z <= MAX_RADIUS; z++) {
            if (reserved(x, z) || Math.floorMod(x * 31 + z * 17, 43) != 0) continue;
            BlockPos pos = origin.offset(x, 0, z);
            if (level.getBlockState(pos).isAir() && level.getBlockState(pos.below()).is(Blocks.GRASS_BLOCK)) {
                set(x, 0, z, kind == WorldStarts.Kind.SKY
                    ? (Math.floorMod(x + z, 3) == 0 ? Blocks.OXEYE_DAISY : Blocks.CORNFLOWER)
                    : (Math.floorMod(x + z, 3) == 0 ? Blocks.DANDELION : Blocks.SHORT_GRASS));
            }
        }
    }

    private void set(int x, int y, int z, Block block) { set(x, y, z, block.defaultBlockState()); }
    private void set(int x, int y, int z, BlockState state) {
        level.setBlock(origin.offset(x, y, z), state, Block.UPDATE_CLIENTS);
    }
}
