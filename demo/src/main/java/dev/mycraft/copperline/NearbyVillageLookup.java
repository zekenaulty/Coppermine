package dev.mycraft.copperline;

import java.util.HashSet;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;

/** Read-only adoption of actual survey villages. No lookup requests or forces a block chunk. */
final class NearbyVillageLookup {
    static final int RADIUS = 192;
    private static final int REFERENCE_REACH = 8;

    private NearbyVillageLookup() {}

    /** The nearest inhabited, completely loaded native village within the horizontal entry radius. */
    static Optional<BlockPos> existing(ServerLevel level, BlockPos anchor) {
        var structure = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(ExplorationSites.STRUCTURE);
        if (!(structure instanceof SurveyStructure)) return Optional.empty();
        int minX = (int)Math.floorDiv((long)anchor.getX() - RADIUS, 16L);
        int maxX = (int)Math.floorDiv((long)anchor.getX() + RADIUS, 16L);
        int minZ = (int)Math.floorDiv((long)anchor.getZ() - RADIUS, 16L);
        int maxZ = (int)Math.floorDiv((long)anchor.getZ() + RADIUS, 16L);
        var seen = new HashSet<Long>();
        BlockPos nearest = null;
        long nearestDistance = Long.MAX_VALUE;
        for (int z = minZ; z <= maxZ; z++) for (int x = minX; x <= maxX; x++) {
            var chunk = level.getChunkSource().getChunkNow(x, z);
            if (chunk == null) continue;
            var start = chunk.getStartForStructure(structure);
            var terrain = village(start);
            if (terrain == null) continue;
            var center = terrain.site().center();
            if (!within(anchor, center) || !seen.add(center.asLong())) continue;
            long dx = (long)center.getX() - anchor.getX(), dz = (long)center.getZ() - anchor.getZ();
            long distance = dx * dx + dz * dz;
            if (distance >= nearestDistance || !inhabited(level, start, center)) continue;
            nearest = center.immutable();
            nearestDistance = distance;
        }
        return Optional.ofNullable(nearest);
    }

    /**
     * Resolve metadata in the already loaded center chunk. The caller may use its bounds to prepare a
     * bounded natural-site probe; this alone does not establish loaded terrain or a living settlement.
     */
    static StructureStart startAt(ServerLevel level, BlockPos center) {
        var chunk = level.getChunkSource().getChunkNow(center.getX() >> 4, center.getZ() >> 4);
        if (chunk == null) return null;
        var structure = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(ExplorationSites.STRUCTURE);
        if (!(structure instanceof SurveyStructure)) return null;
        var start = chunk.getStartForStructure(structure);
        var terrain = village(start);
        return terrain != null && terrain.site().center().equals(center) && bounded(level, start, center) ? start : null;
    }

    static boolean within(BlockPos anchor, BlockPos center) {
        long dx = (long)center.getX() - anchor.getX(), dz = (long)center.getZ() - anchor.getZ();
        // Reject before squaring, including malformed coordinates far beyond the playable world.
        return dx >= -RADIUS && dx <= RADIUS && dz >= -RADIUS && dz <= RADIUS
            && dx * dx + dz * dz <= (long)RADIUS * RADIUS;
    }

    private static SurveyTerrainPiece village(StructureStart start) {
        if (start == null || !start.isValid() || !(start.getStructure() instanceof SurveyStructure)
                || start.getPieces().isEmpty()
                || !(start.getPieces().getFirst() instanceof SurveyTerrainPiece terrain)
                || terrain.site().type() != ExplorationSites.Type.VILLAGE) return null;
        var center = terrain.site().center();
        return start.getChunkPos().equals(new ChunkPos(center)) ? terrain : null;
    }

    /** Validate metadata before any caller expands it into a chunk-loading request. */
    private static boolean bounded(ServerLevel level, StructureStart start, BlockPos center) {
        var bounds = start.getBoundingBox();
        var origin = new ChunkPos(center);
        int minX = bounds.minX() >> 4, maxX = bounds.maxX() >> 4;
        int minZ = bounds.minZ() >> 4, maxZ = bounds.maxZ() >> 4;
        // The survey catalog obeys Minecraft's eight-chunk reference reach. Bound even damaged metadata.
        return bounds.isInside(center)
            && Math.abs((long)minX - origin.x) <= REFERENCE_REACH && Math.abs((long)maxX - origin.x) <= REFERENCE_REACH
            && Math.abs((long)minZ - origin.z) <= REFERENCE_REACH && Math.abs((long)maxZ - origin.z) <= REFERENCE_REACH
            && bounds.minY() >= level.getMinBuildHeight() && bounds.maxY() < level.getMaxBuildHeight();
    }

    private static boolean inhabited(ServerLevel level, StructureStart start, BlockPos center) {
        if (!bounded(level, start, center)) return false;
        var bounds = start.getBoundingBox();
        int minX = bounds.minX() >> 4, maxX = bounds.maxX() >> 4;
        int minZ = bounds.minZ() >> 4, maxZ = bounds.maxZ() >> 4;
        for (int z = minZ; z <= maxZ; z++) for (int x = minX; x <= maxX; x++) {
            if (level.getChunkSource().getChunkNow(x, z) == null
                    || !level.areEntitiesLoaded(ChunkPos.asLong(x, z))) return false;
        }
        if (level.getEntitiesOfClass(Villager.class, AABB.of(bounds),
                resident -> resident.isAlive() && !resident.isRemoved() && !resident.isBaby()).isEmpty()) return false;

        boolean bell = false, bed = false;
        var pois = level.getPoiManager();
        // Query only the already checked footprint chunks; a circular POI query could reach outside them.
        for (int z = minZ; z <= maxZ; z++) for (int x = minX; x <= maxX; x++) {
            var chunk = level.getChunkSource().getChunkNow(x, z);
            if (chunk == null) return false;
            try (var records = pois.getInChunk(type -> type.is(PoiTypes.MEETING) || type.is(PoiTypes.HOME),
                    chunk.getPos(), PoiManager.Occupancy.ANY)) {
                var iterator = records.iterator();
                while (iterator.hasNext()) {
                    var record = iterator.next();
                    if (!bounds.isInside(record.getPos())) continue;
                    // A stale POI record is insufficient: its actual block must still supply that POI type.
                    var actual = PoiTypes.forState(chunk.getBlockState(record.getPos()));
                    if (record.getPoiType().is(PoiTypes.MEETING)
                            && actual.filter(type -> type.is(PoiTypes.MEETING)).isPresent()) bell = true;
                    if (record.getPoiType().is(PoiTypes.HOME)
                            && actual.filter(type -> type.is(PoiTypes.HOME)).isPresent()) bed = true;
                    if (bell && bed) return true;
                }
            }
        }
        return false;
    }
}
