package dev.zythis.coppermine;

import java.util.HashSet;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.KelpBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkPyramid;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class OceanFloorGameTests {
    private static FlatLevelSource ocean(ServerLevel level, boolean hub) {
        var preset = level.registryAccess().registryOrThrow(Registries.WORLD_PRESET)
            .getOrThrow(ResourceKey.create(Registries.WORLD_PRESET, Copperline.id(hub ? "hub" : "ocean_world")));
        var stem = hub ? ResourceKey.create(Registries.LEVEL_STEM, HubContent.Home.OCEAN.dimension.location()) : LevelStem.OVERWORLD;
        return (FlatLevelSource) preset.createWorldDimensions().dimensions().get(stem).generator();
    }

    private static ProtoChunk fill(ServerLevel level, FlatLevelSource generator, ChunkPos pos) {
        var chunk = new ProtoChunk(pos, UpgradeData.EMPTY, level, level.registryAccess().registryOrThrow(Registries.BIOME), null);
        generator.fillFromNoise(Blender.empty(), level.getChunkSource().randomState(), level.structureManager(), chunk).join();
        chunk.setPersistedStatus(ChunkStatus.NOISE);
        return chunk;
    }

    @GameTest(template="test_room",batch="ocean_floor",timeoutTicks=40)
    public static void bothOceansGenerateTheSameLivingSeabed(GameTestHelper h) {
        var level = h.getLevel();
        var solo = ocean(level, false);
        var hub = ocean(level, true);
        h.assertTrue(solo.settings().getBiome().is(Biomes.DEEP_OCEAN) && hub.settings().getBiome().is(Biomes.DEEP_OCEAN),
            "both starts need vanilla deep ocean spawn tables");
        var random = RandomState.create(NoiseGeneratorSettings.dummy(), level.registryAccess().lookupOrThrow(Registries.NOISE), 0L);
        var heights = new HashSet<Integer>();
        var blocks = new HashSet<Block>();
        var at = new BlockPos.MutableBlockPos();
        for (var pos : new ChunkPos[]{new ChunkPos(0, 0), new ChunkPos(-1, 0), new ChunkPos(24, 52), new ChunkPos(-14, -7)}) {
            var sea = fill(level, solo, pos);
            // Exercise the actual flat generator hook with no neighbouring chunks available.
            var region = new WorldGenRegion(level, null, ChunkPyramid.GENERATION_PYRAMID.getStepTo(ChunkStatus.SURFACE), sea);
            solo.buildSurface(region, level.structureManager(), random, sea);
            var home = fill(level, hub, pos);
            OceanFloor.build(hub, HubContent.Home.OCEAN.dimension, random, home);
            for (int x = pos.getMinBlockX(); x <= pos.getMaxBlockX(); x++) {
                for (int z = pos.getMinBlockZ(); z <= pos.getMaxBlockZ(); z++) {
                    int floor = sea.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z);
                    heights.add(floor);
                    h.assertTrue(floor >= 10 && floor <= 28 && sea.getBlockState(at.set(x, 64, z)).isAir(), "wrong depth or sea level");
                    for (int y = floor; y <= 63; y++) {
                        var state = sea.getBlockState(at.set(x, y, z));
                        h.assertTrue(state == home.getBlockState(at), "hub and standalone oceans differ");
                        h.assertTrue(y == floor || state.getFluidState().isSource(), "gap in the water column");
                        blocks.add(state.getBlock());
                    }
                }
            }
        }
        h.assertTrue(heights.size() >= 6, "flat seabed");
        for (var block : new Block[]{Blocks.SAND, Blocks.GRAVEL, Blocks.SEAGRASS, Blocks.TALL_SEAGRASS, Blocks.KELP, Blocks.KELP_PLANT})
            h.assertTrue(blocks.contains(block), "missing ocean block " + block);
        h.succeed();
    }

    @GameTest(template="test_room",batch="ocean_floor",timeoutTicks=20)
    public static void oceanPlantsLeaveRoomForLandfallAndFutureVillages(GameTestHelper h) {
        var level = h.getLevel().getServer().getLevel(HubContent.Home.OCEAN.dimension);
        h.assertTrue(level != null, "missing ocean home");
        var origin = HubContent.plot(123);
        var commons = NearbyVillagePlacement.commons(level, origin, WorldStarts.Kind.OCEAN);
        var village = NearbyVillagePlacement.plan(level, origin.offset(176, 2, 0), WorldStarts.Kind.OCEAN, 672941L);
        var at = new BlockPos.MutableBlockPos();
        for (var plan : new NearbyVillagePlacement.Plan[]{commons, village}) {
            var pos = new ChunkPos(plan.site().center());
            var chunk = level.getChunk(pos.x, pos.z);
            int bottom = plan.bounds().minY();
            h.assertTrue(level.getBiome(plan.site().center()).is(Biomes.DEEP_OCEAN), "wrong biome around the village");
            for (int x = pos.getMinBlockX(); x <= pos.getMaxBlockX(); x++) {
                for (int z = pos.getMinBlockZ(); z <= pos.getMaxBlockZ(); z++) {
                    for (int y = 10; y <= 63; y++) {
                        var state = chunk.getBlockState(at.set(x, y, z));
                        if (y >= bottom) h.assertTrue(state.is(Blocks.WATER), "new terrain would block a village");
                        if (state.is(Blocks.KELP))
                            h.assertTrue(y + 25 - state.getValue(KelpBlock.AGE) < bottom, "kelp could grow into the village");
                    }
                }
            }
        }
        h.succeed();
    }

    @GameTest(template="test_room",batch="ocean_floor",timeoutTicks=20)
    public static void oceanPreviewAcceptsBothSeabedsButRefusesEdits(GameTestHelper h) {
        var level = h.getLevel();
        var generator = ocean(level, true);
        var random = level.getChunkSource().randomState();
        var dimension = HubContent.Home.OCEAN.dimension;
        var ocean = OceanFloor.forWorld(generator, dimension, random);
        var layers = generator.settings().getLayers().toArray(BlockState[]::new);
        var pos = new ChunkPos(24, 52);
        var chunk = fill(level, generator, pos);
        var min = pos.getBlockAt(0, 14, 0);
        var max = pos.getBlockAt(15, 63, 15);
        h.assertTrue(ocean.pristine(chunk, min, max, layers), "previous flat seabed rejected");
        OceanFloor.build(generator, dimension, random, chunk);
        h.assertTrue(ocean.pristine(chunk, min, max, layers), "generated seabed rejected");
        chunk.setBlockState(pos.getBlockAt(3, 36, 5), Blocks.GOLD_BLOCK.defaultBlockState(), false);
        h.assertTrue(!ocean.pristine(chunk, min, max, layers), "a player build was treated as fresh ocean");
        h.succeed();
    }

    @GameTest(template="test_room",batch="ocean_floor",timeoutTicks=20)
    public static void legacyOceansRespectIslandAndDimensionLimits(GameTestHelper h) {
        var level = h.getLevel();
        var settings = ocean(level, false).settings();
        var legacy = new FlatLevelSource(settings.withBiomeAndLayers(settings.getLayersInfo(), Optional.of(HolderSet.empty()), settings.getBiome()));
        var pos = new ChunkPos(24, 52);
        var chunk = fill(level, legacy, pos);
        var random = level.getChunkSource().randomState();
        chunk.addReferenceForStructure(level.registryAccess().registryOrThrow(Registries.STRUCTURE).getOrThrow(ExplorationSites.STRUCTURE), pos.toLong());
        OceanFloor.build(legacy, Level.NETHER, random, chunk);
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++)
            h.assertTrue(chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) == 23, "changed an unrelated dimension");
        OceanFloor.build(legacy, Level.OVERWORLD, random, chunk);
        boolean changed = false;
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            changed |= chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) != 23;
            h.assertTrue(chunk.getBlockState(pos.getBlockAt(x, 30, z)).is(Blocks.WATER), "growth reaches the island keel");
        }
        h.assertTrue(changed, "missing seabed in new chunks of an existing ocean world");
        h.succeed();
    }
}
