package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.phys.AABB;

/** One explicitly reserved village. This does not alter normal survey placement or acquire chunks. */
final class NearbyVillagePlacement {
    // Native structure references look no farther than eight chunks from a start.
    private static final int REFERENCE_REACH = 8;
    private static final SurveyTerrainProfile TERRAIN =
        new SurveyTerrainProfile(SurveyTerrainProfile.Form.RIDGE, 14, 2);

    record Plan(ExplorationSites.Site site, StructureStart start, BoundingBox bounds, List<ChunkPos> chunks) {
        Plan {
            Objects.requireNonNull(site);
            Objects.requireNonNull(start);
            bounds = new BoundingBox(bounds.minX(), bounds.minY(), bounds.minZ(),
                bounds.maxX(), bounds.maxY(), bounds.maxZ());
            chunks = List.copyOf(chunks);
        }
    }

    private NearbyVillagePlacement() {}

    /** Compose without requesting chunks. {@code floor} is the ground plane, not standing height. */
    static Plan plan(ServerLevel level, BlockPos floor, WorldStarts.Kind kind, long seed) {
        return compose(level,floor,kind,seed,false);
    }

    static Plan commons(ServerLevel level, BlockPos spawn, WorldStarts.Kind kind) {
        return compose(level,spawn.below(),kind,level.getSeed()^spawn.asLong(),true);
    }

    private static Plan compose(ServerLevel level, BlockPos floor, WorldStarts.Kind kind,long seed,boolean commons) {
        Objects.requireNonNull(kind);
        var site = new ExplorationSites.Site(ExplorationSites.Type.VILLAGE, floor.immutable(), 0, seed, kind, TERRAIN);
        var interior = new StructurePiecesBuilder();
        if (commons) ExplorationSettlements.commons(level,interior,site);
        else ExplorationSettlements.addPieces(level.getStructureManager(), level.registryAccess(), interior,
            site.center(), kind, false, 0, seed);
        if (interior.isEmpty()) throw new IllegalArgumentException("The nearby village has no native pieces");

        var footprint = interior.getBoundingBox();
        var pieces = new StructurePiecesBuilder();
        pieces.addPiece(new SurveyTerrainPiece(site, footprint,commons));
        interior.build().pieces().forEach(pieces::addPiece);
        pieces.addPiece(new SurveyFoundationPiece(footprint, floor.getY()));
        pieces.addPiece(new SurveySeamPiece(footprint));
        var structure = level.registryAccess().registryOrThrow(Registries.STRUCTURE).getOrThrow(ExplorationSites.STRUCTURE);
        if (!(structure instanceof SurveyStructure))
            throw new IllegalArgumentException("Nearby villages require the native survey_site structure");
        var origin = new ChunkPos(floor);
        var start = new StructureStart(structure, origin, 0, pieces.build());
        var bounds = start.getBoundingBox();
        var chunks = new ArrayList<ChunkPos>();
        int minX = bounds.minX() >> 4, maxX = bounds.maxX() >> 4;
        int minZ = bounds.minZ() >> 4, maxZ = bounds.maxZ() >> 4;
        if (Math.abs((long)minX - origin.x) > REFERENCE_REACH || Math.abs((long)maxX - origin.x) > REFERENCE_REACH
                || Math.abs((long)minZ - origin.z) > REFERENCE_REACH || Math.abs((long)maxZ - origin.z) > REFERENCE_REACH)
            throw new IllegalArgumentException("The nearby village exceeds native structure-reference reach");
        for (int z = minZ; z <= maxZ; z++) for (int x = minX; x <= maxX; x++) chunks.add(new ChunkPos(x, z));
        return new Plan(site, start, bounds, chunks);
    }

    /**
     * Validate the complete potential write envelope without loading anything. The caller's predicate must
     * exclude all claimed/reserved chunks, including its own claims. No partially approved village is placed.
     * Full chunks and their entities must already be ready; ordinary entities outside the envelope are ignored.
     * The arrival coordinator owns world eligibility; this helper checks the actual flat generator's terrain.
     */
    static String obstruction(ServerLevel level, Plan plan, Predicate<ChunkPos> chunkAllowed) {
        return obstruction(level,plan,chunkAllowed,false);
    }

    // Only the new Overworld spawn event runs before the entity manager starts ticking.
    static boolean createSpawnVillage(ServerLevel level, Plan plan) {
        for(var pos:plan.chunks()) level.getChunk(pos.x,pos.z);
        if(!obstruction(level,plan,pos->true,true).isEmpty()) return false;
        place(level,plan,true);
        return true;
    }

    private static String obstruction(ServerLevel level,Plan plan,Predicate<ChunkPos> chunkAllowed,boolean initial) {
        if (!(level.getChunkSource().getGenerator() instanceof FlatLevelSource flat))
            return "Nearby-village placement requires an unchanged flat terrain baseline";
        var bounds = plan.bounds();
        if (bounds.minY() < level.getMinBuildHeight() || bounds.maxY() >= level.getMaxBuildHeight())
            return "The village envelope crosses the world's build height";
        var border = level.getWorldBorder();
        if (bounds.minX() < border.getMinX() || (double)bounds.maxX() + 1 > border.getMaxX()
                || bounds.minZ() < border.getMinZ() || (double)bounds.maxZ() + 1 > border.getMaxZ())
            return "The village envelope crosses the world border";

        var loaded = new ArrayList<LevelChunk>(plan.chunks().size());
        for (var pos : plan.chunks()) {
            if (!chunkAllowed.test(pos)) return "A village chunk is claimed or reserved: " + pos;
            var chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
            if (chunk == null || (!initial && !level.areEntitiesLoaded(pos.toLong()))) return "A village chunk is not ready: " + pos;
            if (occupiedStructure(chunk)) return "A village chunk already belongs to a structure: " + pos;
            for (var at : chunk.getBlockEntitiesPos())
                if (bounds.isInside(at)) return "A block entity occupies the village envelope at " + at.toShortString();
            loaded.add(chunk);
        }
        if (!level.getEntities((Entity)null, AABB.of(bounds), entity -> !entity.isRemoved()).isEmpty())
            return "An entity occupies the village envelope";

        // Read the authored flat layers, rather than the generation working list whose feature layers may
        // have been replaced with null. Exact states also reject excavated rooms, bridges and changed fluids.
        var baseline = baseline(level, flat);
        var at = new BlockPos.MutableBlockPos();
        for (var chunk : loaded) {
            var clip = clip(plan, chunk.getPos());
            for (int y = clip.minY(); y <= clip.maxY(); y++) {
                var expected = baseline[y - level.getMinBuildHeight()];
                for (int z = clip.minZ(); z <= clip.maxZ(); z++) for (int x = clip.minX(); x <= clip.maxX(); x++) {
                    if (!chunk.getBlockState(at.set(x, y, z)).equals(expected))
                        return "Changed terrain occupies the village envelope at " + at.toShortString();
                }
            }
        }
        return "";
    }

    private static boolean occupiedStructure(LevelChunk chunk) {
        return chunk.getAllStarts().values().stream().anyMatch(start -> start != null && start.isValid())
            || chunk.getAllReferences().values().stream().anyMatch(refs -> !refs.isEmpty());
    }

    private static BlockState[] baseline(ServerLevel level, FlatLevelSource flat) {
        var states = new BlockState[level.getHeight()];
        Arrays.fill(states, Blocks.AIR.defaultBlockState());
        int offset = 0;
        for (var layer : flat.settings().getLayersInfo()) {
            int end = (int)Math.min(states.length, (long)offset + layer.getHeight());
            Arrays.fill(states, offset, end, layer.getBlockState());
            offset = end;
            if (offset == states.length) break;
        }
        return states;
    }

    /**
     * Apply once, immediately after whole-envelope validation on the server thread. The caller persists its
     * placement intent before this method and must never replay an interrupted village over player changes.
     * Each entity belongs to one inclusive chunk clip, so native residents are spawned once in this call.
     */
    static void place(ServerLevel level, Plan plan) {
        place(level,plan,false);
    }

    private static void place(ServerLevel level, Plan plan,boolean initial) {
        var loaded = new ArrayList<LevelChunk>(plan.chunks().size());
        for (var pos : plan.chunks()) {
            var chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
            if (chunk == null || (!initial && !level.areEntitiesLoaded(pos.toLong())))
                throw new IllegalStateException("Village chunks became unavailable before placement: " + pos);
            if (occupiedStructure(chunk))
                throw new IllegalStateException("Village placement would overwrite existing structure data: " + pos);
            loaded.add(chunk);
        }
        var start = plan.start();
        var origin = start.getChunkPos();
        var startChunk = level.getChunkSource().getChunkNow(origin.x, origin.z);
        if (startChunk == null) throw new IllegalStateException("The village's start chunk is unavailable");
        startChunk.setStartForStructure(start.getStructure(), start);
        startChunk.setUnsaved(true);
        for (var chunk : loaded) {
            chunk.addReferenceForStructure(start.getStructure(), origin.toLong());
            chunk.setUnsaved(true);
        }
        // Refresh Minecraft's cached presence check as well as the saved chunk metadata.
        level.onStructureStartsAvailable(startChunk);
        var generator = level.getChunkSource().getGenerator();
        for (var chunk : loaded) {
            var pos = chunk.getPos();
            start.placeInChunk(level, level.structureManager(), generator,
                RandomSource.create(plan.site().seed() ^ pos.toLong()), clip(plan, pos), pos);
            chunk.setUnsaved(true);
        }
        if (plan.site().environment() == WorldStarts.Kind.SKY || plan.site().environment() == WorldStarts.Kind.OCEAN)
            VillageCommissions.Villages.in(level).link((SurveyTerrainPiece) start.getPieces().getFirst());
    }

    private static BoundingBox clip(Plan plan, ChunkPos chunk) {
        var bounds = plan.bounds();
        return new BoundingBox(Math.max(bounds.minX(), chunk.getMinBlockX()), bounds.minY(),
            Math.max(bounds.minZ(), chunk.getMinBlockZ()), Math.min(bounds.maxX(), chunk.getMaxBlockX()),
            bounds.maxY(), Math.min(bounds.maxZ(), chunk.getMaxBlockZ()));
    }
}
