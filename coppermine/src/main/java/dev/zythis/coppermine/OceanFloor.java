package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.KelpBlock;
import net.minecraft.world.level.block.TallSeagrassBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.Noises;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.synth.NormalNoise;

/** A seed-based surface pass shared with the home preview's terrain check. Never reads adjacent chunks. */
public final class OceanFloor {
    // Both ocean presets have sand at Y 20..23 and water at Y 24..63.
    private static final int SAND_BOTTOM = 20, SAND_TOP = 23;
    private final NormalNoise relief, sediment, vegetation;
    private final PositionalRandomFactory plants;

    private OceanFloor(RandomState random) {
        relief = random.getOrCreateNoise(Noises.SURFACE);
        sediment = random.getOrCreateNoise(Noises.GRAVEL);
        vegetation = random.getOrCreateNoise(Noises.SURFACE_SECONDARY);
        plants = random.getOrCreateRandomFactory(Copperline.id("ocean_plants"));
    }

    static OceanFloor forWorld(FlatLevelSource generator, ResourceKey<Level> dimension, RandomState random) {
        if (!ExplorationSites.permittedDimension(dimension, WorldStarts.Kind.OCEAN)
                || ExplorationSites.environment(generator) != WorldStarts.Kind.OCEAN) return null;
        return new OceanFloor(random);
    }

    public static void build(FlatLevelSource generator, ResourceKey<Level> dimension, RandomState random, ChunkAccess chunk) {
        var sea = forWorld(generator, dimension, random);
        if (sea == null) return;
        var pos = chunk.getPos();
        boolean survey = !chunk.getAllReferences().isEmpty();
        var at = new BlockPos.MutableBlockPos();
        for (int x = pos.getMinBlockX(); x <= pos.getMaxBlockX(); x++) {
            for (int z = pos.getMinBlockZ(); z <= pos.getMaxBlockZ(); z++) {
                var column = sea.column(x, z, survey);
                // Replace just the band between the old and new beds, including four layers of sediment.
                for (int y = Math.min(SAND_BOTTOM, column.floor - 3); y <= Math.max(SAND_TOP, column.tip); y++)
                    chunk.setBlockState(at.set(x, y, z), column.state(y), false);
            }
        }
    }

    // Landfall validates the entire commons from Y 27. Nearby villages may be placed after generation
    // up to 192 blocks away, with an eight-chunk reach and an envelope starting at Y 30.
    private static int ceiling(int x, int z, boolean survey) {
        if (ExplorationSites.nearHome(x, z, 47)) return 26;
        if (survey || ExplorationSites.nearHome(x, z, NearbyVillages.RADIUS + 9 * 16)) return 29;
        return 63;
    }

    Column column(int x, int z, boolean survey) {
        int ceiling = ceiling(x, z, survey);
        int floor = Math.min(ceiling - 2, 19 + (int) Math.round(9 * Math.tanh(1.8 * relief.getValue(x, 0, z))));
        double patch = sediment.getValue(x * 6.0, 0, z * 6.0);
        var bed = (patch < -.4 ? Blocks.STONE : patch < .05 ? Blocks.GRAVEL : Blocks.SAND).defaultBlockState();
        double cover = vegetation.getValue(x * 2.0, 0, z * 2.0);
        var random = plants.at(x, 0, z);
        if (cover > .2 && random.nextInt(5) == 0) {
            int tip = Math.min(ceiling, floor + 3 + random.nextInt(15));
            // Stop natural growth before it would obstruct a future village.
            int age = Math.max(20 + random.nextInt(4), 25 - (ceiling - tip));
            return new Column(floor, bed, tip, Blocks.KELP_PLANT.defaultBlockState(), Blocks.KELP.defaultBlockState().setValue(KelpBlock.AGE, age));
        }
        if (cover > -.3 && random.nextInt(5) == 0) {
            if (random.nextBoolean()) {
                var grass = Blocks.TALL_SEAGRASS.defaultBlockState();
                return new Column(floor, bed, floor + 2, grass.setValue(TallSeagrassBlock.HALF, DoubleBlockHalf.LOWER),
                    grass.setValue(TallSeagrassBlock.HALF, DoubleBlockHalf.UPPER));
            }
            return new Column(floor, bed, floor + 1, Blocks.SEAGRASS.defaultBlockState(), Blocks.SEAGRASS.defaultBlockState());
        }
        return new Column(floor, bed, floor, bed, bed);
    }

    // HomeClone has already rejected structures and claims. Require the entire clipped chunk to match
    // either the previous flat ocean or the new seeded terrain. Never accept a block-by-block mixture.
    boolean pristine(ChunkAccess chunk, BlockPos min, BlockPos max, BlockState[] layers) {
        var pos = chunk.getPos();
        var at = new BlockPos.MutableBlockPos();
        boolean flat = true, shaped = true;
        for (int x = Math.max(min.getX(), pos.getMinBlockX()); x <= Math.min(max.getX(), pos.getMaxBlockX()); x++) {
            for (int z = Math.max(min.getZ(), pos.getMinBlockZ()); z <= Math.min(max.getZ(), pos.getMaxBlockZ()); z++) {
                var column = column(x, z, false);
                for (int y = min.getY(); y <= max.getY(); y++) {
                    var original = layers[y - chunk.getMinBuildHeight()];
                    var actual = chunk.getBlockState(at.set(x, y, z));
                    flat &= actual == original;
                    shaped &= actual == (y > chunk.getMinBuildHeight() && y <= 63 ? column.state(y) : original);
                    if (!flat && !shaped) return false;
                }
            }
        }
        return true;
    }

    private record Column(int floor, BlockState bed, int tip, BlockState stem, BlockState head) {
        /** Between bedrock and sea level, inclusive of the top water block. */
        BlockState state(int y) {
            if (y < floor - 3) return Blocks.STONE.defaultBlockState();
            if (y <= floor) return bed;
            if (y > tip) return Blocks.WATER.defaultBlockState();
            return y == tip ? head : stem;
        }
    }
}
