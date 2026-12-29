package dev.zythis.coppermine;

import java.util.function.Predicate;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BuiltinStructureSets;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/** Thin existing candidate grids without moving starts, reading neighboring chunks or depending on generation order. */
public final class VillageSpacing {
    // Plan for seven chunks on each side of the start including shores or vanilla streets.
    // Stone's galleries can reach the eighth chunk. These are horizontal planning envelopes.
    static final int VILLAGE_SPAN = 15;
    static final int CAVERN_SPAN = 17;

    private VillageSpacing() {}

    /** The server registry shares this placement between the normal Overworld and the Wilds. */
    public static boolean allowsNative(StructurePlacement placement, int x, int z, long seed) {
        if (!(placement instanceof RandomSpreadStructurePlacement grid)) return true;
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return true;
        var villages = server.registryAccess().registryOrThrow(Registries.STRUCTURE_SET).get(BuiltinStructureSets.VILLAGES);
        if (villages == null || villages.placement() != grid) return true;
        return selected(grid, seed, new ChunkPos(x, z), VILLAGE_SPAN, CopperlineConfig.villageGapChunks(), other -> true);
    }

    static boolean allowsSurvey(SurveyStructure survey, ExplorationSites.Site site, long seed, ChunkPos pos,
                                RandomSpreadStructurePlacement grid, int gap) {
        var kind = site.environment();
        if (!ExplorationSites.spaced(kind, seed, pos, grid)) return false;
        if (site.type() != ExplorationSites.Type.VILLAGE || gap == 0) return true;
        int span = kind == WorldStarts.Kind.STONE ? CAVERN_SPAN : VILLAGE_SPAN;
        if (nearStarter(pos, span, gap)) return false;
        return selected(grid, seed, pos, span, gap, other -> {
            if (nearStarter(other, span, gap)) return false;
            var rival = survey.describe(kind, seed, other);
            return rival != null && rival.type() == ExplorationSites.Type.VILLAGE
                && ExplorationSites.spaced(kind, seed, other, grid);
        });
    }

    // Protect even unclaimed team plots. A fallback village can be twelve chunks from the home.
    static boolean nearStarter(ChunkPos pos, int span, int gap) {
        int period = HubContent.SPACING / 16;
        int x = Math.floorMod(pos.x + period / 2, period) - period / 2;
        int z = Math.floorMod(pos.z + period / 2, period) - period / 2;
        return tooClose(x, z, span + NearbyVillages.RADIUS / 16, gap);
    }

    // Distance between the nearest edges of two squares, including diagonal approaches.
    static boolean tooClose(int dx, int dz, int span, int gap) {
        long x = Math.max(0, Math.abs(dx) - span);
        long z = Math.max(0, Math.abs(dz) - span);
        return x * x + z * z < (long) gap * gap;
    }

    static boolean selected(RandomSpreadStructurePlacement grid, long seed, ChunkPos pos, int span, int gap,
                            Predicate<ChunkPos> eligible) {
        if (gap == 0 || grid.separation() + 1 >= span + gap) return true;
        int step = grid.spacing();
        int reach = Math.ceilDiv(span + gap, step);
        // Keep the comparison bounded even if a data pack supplies a one-chunk grid.
        int stride = Math.ceilDiv(reach, 6);
        if (Math.floorMod(Math.floorDiv(pos.x, step), stride) != 0
                || Math.floorMod(Math.floorDiv(pos.z, step), stride) != 0) return false;
        long rank = ExplorationSites.priority(seed, pos);
        int cells = reach / stride;
        for (int dz = -cells; dz <= cells; dz++) for (int dx = -cells; dx <= cells; dx++) {
            if (dx == 0 && dz == 0) continue;
            var other = grid.getPotentialStructureChunk(seed, pos.x + dx * stride * step, pos.z + dz * stride * step);
            if (!tooClose(pos.x - other.x, pos.z - other.z, span, gap)) continue;
            long rival = ExplorationSites.priority(seed, other);
            if ((rival < rank || rival == rank && other.toLong() < pos.toLong()) && eligible.test(other)) return false;
        }
        return true;
    }
}
