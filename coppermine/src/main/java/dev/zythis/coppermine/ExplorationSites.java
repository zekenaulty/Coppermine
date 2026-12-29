package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Optional;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import com.google.common.hash.Hashing;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureCheckResult;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.storage.LevelResource;

/** The navigator and generator consult the same native placement and the same saved structure starts. */
public final class ExplorationSites {
    public enum Type { LANDFORM, VILLAGE, DUNGEON }
    public record Site(Type type, BlockPos center, int size, long seed, WorldStarts.Kind environment, SurveyTerrainProfile terrain) {}
    public static final ResourceKey<StructureSet> SET = ResourceKey.create(Registries.STRUCTURE_SET, Copperline.id("survey_sites"));
    static final ResourceKey<Structure> STRUCTURE = ResourceKey.create(Registries.STRUCTURE, Copperline.id("survey_site"));
    private ExplorationSites() {}

    static final long LAST_SIDING_SEED = 260712L;
    private static final String SIDING_MARKER = "Copperline - The Last Siding v1";
    // The trial originally shipped without our marker. Its distributed archive already has a stable JEI world UUID.
    private static final String SIDING_ARCHIVE_ID_SHA256 = "0c05fdd3118bcf0afa13f740cfdd0753aa3cfd4e54c8b08b0f52133e4161cf8b";

    static boolean trialLayers(FlatLevelSource flat, long seed) {
        var layers = flat.settings().getLayersInfo();
        return seed == LAST_SIDING_SEED && flat.settings().getBiome().is(Biomes.PLAINS) && layers.size() == 1
            && layers.getFirst().getHeight() == 1 && layers.getFirst().getBlockState().is(Blocks.AIR);
    }

    /** Called once while constructing this dimension's structure state. A renamed copy retains its map identity. */
    public static boolean isLegacySurveyWorld(ServerLevel level, FlatLevelSource flat, long seed) {
        if (permittedDimension(level.dimension(), environment(flat))) return true;
        if (level.dimension() != Level.OVERWORLD || !trialLayers(flat, seed)) return false;
        Path data = level.getServer().getWorldPath(LevelResource.ROOT).resolve("data");
        var marker = data.resolve("coppermine_last_siding_v1.txt");
        if (Files.isRegularFile(marker)) {
            try (var input = Files.newInputStream(marker)) {
                if (new String(input.readNBytes(128), StandardCharsets.UTF_8).strip().equals(SIDING_MARKER)) return true;
            } catch (IOException ignored) { /* Older releases can still be recognized below. */ }
        }
        var archiveId = data.resolve("mezz_config/server-id.txt");
        if (!Files.isRegularFile(archiveId)) return false;
        try (var input = Files.newInputStream(archiveId)) {
            return Hashing.sha256().hashBytes(input.readNBytes(128)).toString().equals(SIDING_ARCHIVE_ID_SHA256);
        } catch (IOException ignored) {
            return false;
        }
    }

    static WorldStarts.Kind terrainEnvironment(ChunkGenerator generator, long seed) {
        return generator instanceof FlatLevelSource flat && trialLayers(flat, seed) ? WorldStarts.Kind.SKY : environment(generator);
    }

    /** Legacy presets have no stored preset name, only this exact combination of layers, biome and overrides. */
    public static WorldStarts.Kind environment(ChunkGenerator generator) {
        if (!(generator instanceof FlatLevelSource flat)) return null;
        var settings = flat.settings();
        var sets = settings.structureOverrides();
        if (sets.isEmpty() || sets.get().size() != 0 && sets.get().stream().noneMatch(h -> h.is(SET))) return null;
        var layers = settings.getLayersInfo();
        if (settings.getBiome().is(Biomes.PLAINS)) {
            if (layers.isEmpty()) return WorldStarts.Kind.SKY;
            var heights = new int[]{1,64,6,33,6,6,6,16,6,240};
            var blocks = new net.minecraft.world.level.block.Block[]{Blocks.BEDROCK,Blocks.DEEPSLATE,Blocks.TUFF,Blocks.STONE,Blocks.ANDESITE,Blocks.STONE,Blocks.GRANITE,Blocks.STONE,Blocks.DIORITE,Blocks.STONE};
            if (layers.size() != heights.length) return null;
            for (int i=0; i<heights.length; i++)
                if (layers.get(i).getHeight() != heights[i] || !layers.get(i).getBlockState().is(blocks[i])) return null;
            return WorldStarts.Kind.STONE;
        }
        if (settings.getBiome().is(Biomes.DEEP_OCEAN) && layers.size()==4
            && layers.get(0).getBlockState().is(Blocks.BEDROCK) && layers.get(0).getHeight()==1
            && layers.get(1).getBlockState().is(Blocks.STONE) && layers.get(1).getHeight()==83
            && layers.get(2).getBlockState().is(Blocks.SAND) && layers.get(2).getHeight()==4
            && layers.get(3).getBlockState().is(Blocks.WATER) && layers.get(3).getHeight()==40) return WorldStarts.Kind.OCEAN;
        return null;
    }

    public static boolean permittedDimension(ResourceKey<Level> dimension, WorldStarts.Kind kind) {
        return kind != null && kind != WorldStarts.Kind.WILDS
                && (dimension == Level.OVERWORLD || HubContent.Home.of(dimension)!=null && HubContent.Home.of(dimension).kind == kind);
    }

    // Keep the original exclusion for determining what an already saved site could be.
    static boolean reserved(int x, int z) {
        return nearHome(x, z, 176);
    }

    static boolean nearHome(int x, int z, int radius) {
        int dx = Math.abs(Math.floorMod(x + HubContent.SPACING/2, HubContent.SPACING) - HubContent.SPACING/2);
        int dz = Math.abs(Math.floorMod(z + HubContent.SPACING/2, HubContent.SPACING) - HubContent.SPACING/2);
        return dx <= radius && dz <= radius;
    }

    // Keep the native grid and salt. Rerolling the grid would lose existing bearings and
    // could start a new island on top of a previously generated one at the old boundary.
    static boolean spaced(WorldStarts.Kind kind, long seed, ChunkPos pos, RandomSpreadStructurePlacement placement) {
        if (kind != WorldStarts.Kind.SKY && kind != WorldStarts.Kind.OCEAN) return true;
        if (nearHome(pos.getMiddleBlockX(), pos.getMiddleBlockZ(), 240)) return false;
        int step = placement.spacing();
        // Never require more than one cell of separation on a custom, denser grid.
        int distance = Math.min(19, step);
        if (placement.separation() + 1 >= distance) return true;
        long rank = priority(seed, pos);
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            if (dx == 0 && dz == 0) continue;
            var other = placement.getPotentialStructureChunk(seed, pos.x + dx * step, pos.z + dz * step);
            long x = (long)pos.x - other.x, z = (long)pos.z - other.z;
            if (x * x + z * z >= distance * distance
                    || nearHome(other.getMiddleBlockX(), other.getMiddleBlockZ(), 240)) continue;
            long rival = priority(seed, other);
            if (rank > rival || (rank == rival && pos.toLong() > other.toLong())) return false;
        }
        return true;
    }

    static long priority(long seed, ChunkPos pos) {
        return net.minecraft.util.Mth.getSeed(pos.x ^ (int)(seed >>> 32), 0, pos.z ^ (int)seed);
    }

    static boolean bearingAvailable(StructureCheckResult presence, boolean spaced) {
        // Already saved starts remain valid even if the new spacing skips their address.
        return presence == StructureCheckResult.START_PRESENT
                || presence == StructureCheckResult.CHUNK_LOAD_NEEDED && spaced;
    }

    /** A user-initiated bearing. Candidate calculations do not request chunks or create terrain. */
    public static Optional<BlockPos> nearest(ServerLevel level, BlockPos from, Type requested) {
        var guaranteed = requested == Type.VILLAGE ? NearbyVillages.nearest(level, from) : Optional.<BlockPos>empty();
        var ordinary = nearestOrdinary(level, from, requested);
        if (guaranteed.isEmpty()) return ordinary;
        if (ordinary.isEmpty()) return guaranteed;
        return guaranteed.get().distSqr(from) <= ordinary.get().distSqr(from) ? guaranteed : ordinary;
    }

    private static Optional<BlockPos> nearestOrdinary(ServerLevel level, BlockPos from, Type requested) {
        var source = level.getChunkSource();
        var state = source.getGeneratorState();
        if (state.possibleStructureSets().stream().noneMatch(h -> h.is(SET))) return Optional.empty();
        var kind = terrainEnvironment(source.getGenerator(), level.getSeed());
        if (!permittedDimension(level.dimension(), kind) || !level.structureManager().shouldGenerateStructures()) return Optional.empty();
        var structure = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(STRUCTURE);
        var set = level.registryAccess().registryOrThrow(Registries.STRUCTURE_SET).get(SET);
        if (!(structure instanceof SurveyStructure survey) || set==null || !(set.placement() instanceof RandomSpreadStructurePlacement placement)) return Optional.empty();
        var candidates = new ArrayList<Site>();
        var origin = new ChunkPos(from);
        int spacing = placement.spacing();
        // Widen only village bearings. Keep both the candidate count and the metadata probes bounded.
        int gap = CopperlineConfig.villageGapChunks();
        int radius = requested == Type.VILLAGE && gap > 0
            ? Math.clamp(Math.ceilDiv(3 * (gap + VillageSpacing.CAVERN_SPAN), spacing), 3, 16) : 3;
        for (int dz=-radius; dz<=radius; dz++) for (int dx=-radius; dx<=radius; dx++) {
            var chunk = placement.getPotentialStructureChunk(state.getLevelSeed(), origin.x+dx*spacing, origin.z+dz*spacing);
            var site = survey.describe(kind, level.getSeed(), chunk);
            if (site != null && site.type()==requested && level.getWorldBorder().isWithinBounds(site.center())
                    && placement.isStructureChunk(state, chunk.x, chunk.z)) candidates.add(site);
        }
        candidates.sort(Comparator.comparingDouble(s -> s.center().distSqr(from)));
        for (var site : candidates) {
            var chunk = new ChunkPos(site.center());
            var presence = level.structureManager().checkStructurePresence(chunk, structure, placement, false);
            if (bearingAvailable(presence, VillageSpacing.allowsSurvey(survey, site, level.getSeed(), chunk, placement, gap))) return Optional.of(site.center());
        }
        return Optional.empty();
    }

    /** Actual persisted start reached in the loaded world. Never awards a discovery based solely on a prediction. */
    public static Optional<Site> arrival(ServerLevel level, BlockPos at) {
        var chunk = level.getChunkSource().getChunkNow(at.getX()>>4, at.getZ()>>4);
        if (chunk==null) return Optional.empty();
        var structure = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(STRUCTURE);
        if (structure==null) return Optional.empty();
        for (long ref : chunk.getReferencesForStructure(structure)) {
            var startChunk = level.getChunkSource().getChunkNow(ChunkPos.getX(ref),ChunkPos.getZ(ref));
            if (startChunk==null) continue;
            var start = startChunk.getStartForStructure(structure);
            if (start==null || !start.isValid() || !start.getBoundingBox().isInside(at)) continue;
            if (start.getPieces().getFirst() instanceof SurveyTerrainPiece terrain && terrain.containsVisitor(at)) return Optional.of(terrain.site());
        }
        return Optional.empty();
    }
}
