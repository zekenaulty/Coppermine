package dev.mycraft.copperline;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Optional;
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

/** The navigator and generator consult the same native placement and the same saved structure starts. */
public final class ExplorationSites {
    public enum Type { LANDFORM, VILLAGE, DUNGEON }
    public record Site(Type type, BlockPos center, int size, long seed, WorldStarts.Kind environment, SurveyTerrainProfile terrain) {}
    public static final ResourceKey<StructureSet> SET = ResourceKey.create(Registries.STRUCTURE_SET, Copperline.id("survey_sites"));
    static final ResourceKey<Structure> STRUCTURE = ResourceKey.create(Registries.STRUCTURE, Copperline.id("survey_site"));
    private ExplorationSites() {}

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
        return kind != null && (dimension == Level.OVERWORLD || HubContent.Home.of(dimension)!=null && HubContent.Home.of(dimension).kind == kind);
    }

    // Even as more teams found homes, their future addresses are already protected. A terrain piece fits within 112 blocks.
    static boolean reserved(int x, int z) {
        int dx = Math.abs(Math.floorMod(x + HubContent.SPACING/2, HubContent.SPACING) - HubContent.SPACING/2);
        int dz = Math.abs(Math.floorMod(z + HubContent.SPACING/2, HubContent.SPACING) - HubContent.SPACING/2);
        return dx <= 160 && dz <= 160;
    }

    /** A user-initiated bearing. Candidate calculations do not request chunks or create terrain. */
    public static Optional<BlockPos> nearest(ServerLevel level, BlockPos from, Type requested) {
        var source = level.getChunkSource();
        var kind = environment(source.getGenerator());
        if (!permittedDimension(level.dimension(), kind) || !level.structureManager().shouldGenerateStructures()) return Optional.empty();
        var structure = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(STRUCTURE);
        var set = level.registryAccess().registryOrThrow(Registries.STRUCTURE_SET).get(SET);
        if (!(structure instanceof SurveyStructure survey) || set==null || !(set.placement() instanceof RandomSpreadStructurePlacement placement)) return Optional.empty();
        var state = source.getGeneratorState();
        var candidates = new ArrayList<Site>();
        var origin = new ChunkPos(from);
        int spacing = placement.spacing();
        // Seven cells on each axis covers about 2 km. Probe saved start metadata in distance order.
        for (int dz=-3; dz<=3; dz++) for (int dx=-3; dx<=3; dx++) {
            var chunk = placement.getPotentialStructureChunk(state.getLevelSeed(), origin.x+dx*spacing, origin.z+dz*spacing);
            var site = survey.describe(kind, level.getSeed(), chunk);
            if (site != null && site.type()==requested && level.getWorldBorder().isWithinBounds(site.center())
                    && placement.isStructureChunk(state, chunk.x, chunk.z)) candidates.add(site);
        }
        candidates.sort(Comparator.comparingDouble(s -> s.center().distSqr(from)));
        for (var site : candidates) {
            var chunk = new ChunkPos(site.center());
            var presence = level.structureManager().checkStructurePresence(chunk, structure, placement, false);
            if (presence != StructureCheckResult.START_NOT_PRESENT) return Optional.of(site.center());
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
