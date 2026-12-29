package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.StructureCheckResult;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.phys.AABB;

/** Native Wilds village discovery. These reads never request block chunks, place terrain or claim a home. */
final class NearbyVanillaVillages {
    private static final int BASE_RADIUS = 2048;
    static final int CANDIDATE_LIMIT = 25;
    private static final int REFERENCE_REACH = 8;
    // A piece in the eighth neighboring chunk can extend past that chunk's center.
    private static final int START_MARGIN = (REFERENCE_REACH + 1) * 16;

    private NearbyVanillaVillages() {}

    /**
     * Normal generation candidates, not promised villages. The caller owns any asynchronous loading
     * and must still inspect the resulting native start and living settlement before accepting one.
     */
    static List<ChunkPos> candidates(ServerLevel level, BlockPos anchor) {
        // The search still returns at most 25 sites. Only the seed calculations range farther.
        int radius = Math.max(BASE_RADIUS, 5 * (VillageSpacing.VILLAGE_SPAN + CopperlineConfig.villageGapChunks()) * 16);
        return candidates(level, anchor, radius, false);
    }

    static List<ChunkPos> nearExistingHome(ServerLevel level, BlockPos anchor) {
        return candidates(level, anchor, NearbyVillageLookup.RADIUS + START_MARGIN, true);
    }

    private static List<ChunkPos> candidates(ServerLevel level, BlockPos anchor, int radius, boolean includeSaved) {
        if (!level.structureManager().shouldGenerateStructures()) return List.of();
        var state = level.getChunkSource().getGeneratorState();
        var order = Comparator.<ChunkPos>comparingDouble(pos -> distance(anchor, pos.getMiddleBlockX(), pos.getMiddleBlockZ()))
            .thenComparingInt(pos -> pos.x).thenComparingInt(pos -> pos.z);
        var nearest = new TreeSet<>(order);
        var seen = new HashSet<RandomSpreadStructurePlacement>();
        int minX = (int)Math.floorDiv((long)anchor.getX() - radius, 16L);
        int maxX = (int)Math.floorDiv((long)anchor.getX() + radius, 16L);
        int minZ = (int)Math.floorDiv((long)anchor.getZ() - radius, 16L);
        int maxZ = (int)Math.floorDiv((long)anchor.getZ() + radius, 16L);
        for (var holder : state.possibleStructureSets()) {
            var set = holder.value();
            if (!(set.placement() instanceof RandomSpreadStructurePlacement placement)
                    || set.structures().stream().noneMatch(entry -> entry.structure().is(StructureTags.VILLAGE))
                    || !seen.add(placement)) continue;
            int spacing = placement.spacing();
            if (spacing <= 0) continue;
            for (int z = Math.floorDiv(minZ, spacing); z <= Math.floorDiv(maxZ, spacing); z++)
                for (int x = Math.floorDiv(minX, spacing); x <= Math.floorDiv(maxX, spacing); x++) {
                    var origin = placement.getPotentialStructureChunk(state.getLevelSeed(), x * spacing, z * spacing);
                    long centerX = (long)origin.x * 16 + 8, centerZ = (long)origin.z * 16 + 8;
                    if (centerX < Integer.MIN_VALUE || centerX > Integer.MAX_VALUE
                            || centerZ < Integer.MIN_VALUE || centerZ > Integer.MAX_VALUE) continue;
                    var center = new BlockPos((int)centerX, anchor.getY(), (int)centerZ);
                    if (!within(anchor, center, radius) || !level.getWorldBorder().isWithinBounds(center)) continue;
                    // An inhabited start from before the gap changed can still serve an established home.
                    if (!placement.isStructureChunk(state, origin.x, origin.z) && !(includeSaved && set.structures().stream()
                        .anyMatch(entry -> entry.structure().is(StructureTags.VILLAGE) && level.structureManager()
                            .checkStructurePresence(origin, entry.structure().value(), placement, false)
                                == StructureCheckResult.START_PRESENT))) continue;
                    nearest.add(origin);
                    if (nearest.size() > CANDIDATE_LIMIT) nearest.pollLast();
                }
        }
        return List.copyOf(nearest);
    }

    /**
     * Whether a village could start in this chunk, by Minecraft's own check for /locate: the same biome and placement
     * test generation uses, without generating the chunk. False means generation can't put one there. True is not a
     * promise, so the caller must still load the chunk and read its start. A saved chunk's own record is used instead.
     */
    static boolean possible(ServerLevel level, ChunkPos origin) {
        var state = level.getChunkSource().getGeneratorState();
        for (var holder : state.possibleStructureSets()) {
            var set = holder.value();
            if (!(set.placement() instanceof RandomSpreadStructurePlacement placement)
                    || set.structures().stream().noneMatch(entry -> entry.structure().is(StructureTags.VILLAGE))
                    || !placement.isStructureChunk(state, origin.x, origin.z)) continue;
            for (var entry : set.structures())
                if (entry.structure().is(StructureTags.VILLAGE) && level.structureManager().checkStructurePresence(origin,
                        entry.structure().value(), placement, false) != StructureCheckResult.START_NOT_PRESENT) return true;
        }
        return false;
    }

    /** Resolve only an already loaded, bounded native start carrying Minecraft's village tag. */
    static StructureStart startAt(ServerLevel level, ChunkPos origin) {
        var chunk = level.getChunkSource().getChunkNow(origin.x, origin.z);
        if (chunk == null) return null;
        var registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        return chunk.getAllStarts().values().stream()
            .filter(start -> valid(level, start) && start.getChunkPos().equals(origin))
            .min(Comparator.comparing(start -> registry.getKey(start.getStructure()).toString())).orElse(null);
    }

    /** Bounded footprint for the caller's tickets; invalid metadata never expands into a loading request. */
    static List<ChunkPos> chunks(StructureStart start) {
        if (!bounded(start)) return List.of();
        var bounds = start.getBoundingBox();
        var result = new ArrayList<ChunkPos>();
        for (int z = bounds.minZ() >> 4; z <= bounds.maxZ() >> 4; z++)
            for (int x = bounds.minX() >> 4; x <= bounds.maxX() >> 4; x++) result.add(new ChunkPos(x, z));
        return List.copyOf(result);
    }

    /**
     * Return an actual surviving bell only when the entire native village is loaded and has a living
     * adult and a surviving home POI. A radius of -1 omits the distance limit; all other radii are horizontal.
     */
    static Optional<BlockPos> inhabited(ServerLevel level, StructureStart start, BlockPos anchor, int radius) {
        if (radius < -1 || !valid(level, start)) return Optional.empty();
        var origin = start.getChunkPos();
        var originChunk = level.getChunkSource().getChunkNow(origin.x, origin.z);
        if (originChunk == null || originChunk.getStartForStructure(start.getStructure()) != start) return Optional.empty();
        var footprint = chunks(start);
        for (var pos : footprint) {
            if (level.getChunkSource().getChunkNow(pos.x, pos.z) == null
                    || !level.areEntitiesLoaded(pos.toLong())) return Optional.empty();
        }
        var bounds = start.getBoundingBox();
        if (level.getEntitiesOfClass(Villager.class, AABB.of(bounds),
                resident -> resident.isAlive() && !resident.isRemoved() && !resident.isBaby()).isEmpty()) return Optional.empty();
        BlockPos nearest = null;
        double nearestDistance = Double.POSITIVE_INFINITY;
        boolean bed = false;
        for (var pos : footprint) {
            var chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
            if (chunk == null) return Optional.empty();
            // These chunks were checked above; a circular POI lookup could reach outside that envelope.
            try (var records = level.getPoiManager().getInChunk(type -> type.is(PoiTypes.HOME) || type.is(PoiTypes.MEETING),
                    pos, PoiManager.Occupancy.ANY)) {
                var iterator = records.iterator();
                while (iterator.hasNext()) {
                    var record = iterator.next();
                    var at = record.getPos();
                    if (!bounds.isInside(at)) continue;
                    var block = chunk.getBlockState(at);
                    var actual = PoiTypes.forState(block);
                    if (record.getPoiType().is(PoiTypes.HOME)
                            && actual.filter(type -> type.is(PoiTypes.HOME)).isPresent()) bed = true;
                    if (!record.getPoiType().is(PoiTypes.MEETING) || !block.is(Blocks.BELL)
                            || actual.filter(type -> type.is(PoiTypes.MEETING)).isEmpty()
                            || radius >= 0 && !within(anchor, at, radius)) continue;
                    double distance = distance(anchor, at.getX(), at.getZ());
                    if (distance < nearestDistance) {
                        nearest = at.immutable();
                        nearestDistance = distance;
                    }
                }
            }
        }
        return bed ? Optional.ofNullable(nearest) : Optional.empty();
    }

    /** Loaded village starts can lie beyond the entry radius while their actual meeting point lies inside it. */
    static Optional<BlockPos> existing(ServerLevel level, BlockPos anchor) {
        int reach = NearbyVillageLookup.RADIUS + START_MARGIN;
        int minX = (int)Math.floorDiv((long)anchor.getX() - reach, 16L);
        int maxX = (int)Math.floorDiv((long)anchor.getX() + reach, 16L);
        int minZ = (int)Math.floorDiv((long)anchor.getZ() - reach, 16L);
        int maxZ = (int)Math.floorDiv((long)anchor.getZ() + reach, 16L);
        BlockPos nearest = null;
        double nearestDistance = Double.POSITIVE_INFINITY;
        for (int z = minZ; z <= maxZ; z++) for (int x = minX; x <= maxX; x++) {
            var start = startAt(level, new ChunkPos(x, z));
            if (start == null) continue;
            var bell = inhabited(level, start, anchor, NearbyVillageLookup.RADIUS);
            if (bell.isEmpty()) continue;
            var at = bell.get();
            double distance = distance(anchor, at.getX(), at.getZ());
            if (distance < nearestDistance) {
                nearest = at;
                nearestDistance = distance;
            }
        }
        return Optional.ofNullable(nearest);
    }

    private static boolean valid(ServerLevel level, StructureStart start) {
        if (!bounded(start) || !level.registryAccess().registryOrThrow(Registries.STRUCTURE)
                .wrapAsHolder(start.getStructure()).is(StructureTags.VILLAGE)) return false;
        var bounds = start.getBoundingBox();
        return bounds.minY() >= level.getMinBuildHeight() && bounds.maxY() < level.getMaxBuildHeight()
            && level.getWorldBorder().isWithinBounds(new BlockPos(bounds.minX(), bounds.minY(), bounds.minZ()))
            && level.getWorldBorder().isWithinBounds(new BlockPos(bounds.maxX(), bounds.maxY(), bounds.maxZ()));
    }

    private static boolean bounded(StructureStart start) {
        if (start == null || !start.isValid() || start.getPieces().isEmpty()) return false;
        var origin = start.getChunkPos();
        var bounds = start.getBoundingBox();
        return Math.abs((long)(bounds.minX() >> 4) - origin.x) <= REFERENCE_REACH
            && Math.abs((long)(bounds.maxX() >> 4) - origin.x) <= REFERENCE_REACH
            && Math.abs((long)(bounds.minZ() >> 4) - origin.z) <= REFERENCE_REACH
            && Math.abs((long)(bounds.maxZ() >> 4) - origin.z) <= REFERENCE_REACH;
    }

    private static boolean within(BlockPos anchor, BlockPos at, int radius) {
        long dx = (long)at.getX() - anchor.getX(), dz = (long)at.getZ() - anchor.getZ();
        return dx >= -(long)radius && dx <= radius && dz >= -(long)radius && dz <= radius
            && dx * dx + dz * dz <= (long)radius * radius;
    }

    private static double distance(BlockPos anchor, int x, int z) {
        double dx = (long)x - anchor.getX(), dz = (long)z - anchor.getZ();
        return dx * dx + dz * dz;
    }
}
