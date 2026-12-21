package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.StructureCheckResult;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class IslandSpacingGameTests {
    @GameTest(template="test_room", timeoutTicks=100)
    public static void islandSpacingAndLegacyBearings(GameTestHelper h) {
        var set = h.getLevel().registryAccess().registryOrThrow(Registries.STRUCTURE_SET).getOrThrow(ExplorationSites.SET);
        var grid = (RandomSpreadStructurePlacement)set.placement();
        var before = new ArrayList<ChunkPos>();
        var after = new ArrayList<ChunkPos>();
        long seed = 672941;
        for (int z = -16; z <= 16; z++) for (int x = -16; x <= 16; x++) {
            var pos = grid.getPotentialStructureChunk(seed, x * grid.spacing(), z * grid.spacing());
            int bx = pos.getMiddleBlockX(), bz = pos.getMiddleBlockZ();
            if (ExplorationSites.reserved(bx, bz)) continue;
            before.add(pos);
            h.assertTrue(ExplorationSites.spaced(WorldStarts.Kind.STONE, seed, pos, grid), "Stone grid changed");
            boolean kept = ExplorationSites.spaced(WorldStarts.Kind.SKY, seed, pos, grid);
            h.assertTrue(kept == ExplorationSites.spaced(WorldStarts.Kind.OCEAN, seed, pos, grid), "Island grids differ");
            if (!kept) continue;
            int dx = Math.abs(Math.floorMod(bx + 2048, 4096) - 2048);
            int dz = Math.abs(Math.floorMod(bz + 2048, 4096) - 2048);
            h.assertTrue(Math.max(dx,dz) > 240, "Island encroaches on a home");
            after.add(pos);
        }
        h.assertTrue(after.size() * 3 > before.size() * 2, "Too many islands removed");
        double gain = meanDistance(h, after, 19) / meanDistance(h, before, 14);
        h.assertTrue(gain > 1.10 && gain < 1.22, "Unexpected spacing increase " + gain);
        for (var listed : List.of(new ChunkPos(26,-16), new ChunkPos(24,52), new ChunkPos(4,29), new ChunkPos(55,5)))
            h.assertTrue(after.contains(listed), "Documented expedition bearing lost " + listed);
        for (boolean kept : List.of(true, false)) {
            h.assertTrue(ExplorationSites.bearingAvailable(StructureCheckResult.START_PRESENT, kept), "Saved start lost");
            h.assertTrue(!ExplorationSites.bearingAvailable(StructureCheckResult.START_NOT_PRESENT, kept), "Old empty chunk advertised");
            h.assertTrue(ExplorationSites.bearingAvailable(StructureCheckResult.CHUNK_LOAD_NEEDED, kept) == kept, "False prediction");
        }
        h.succeed();
    }

    private static double meanDistance(GameTestHelper h, List<ChunkPos> sites, int minimum) {
        double sum = 0;
        for (var site : sites) {
            int nearest = Integer.MAX_VALUE;
            for (var other : sites) {
                if (site == other) continue;
                int dx = site.x - other.x, dz = site.z - other.z;
                nearest = Math.min(nearest, dx*dx + dz*dz);
            }
            h.assertTrue(nearest >= minimum*minimum, "Close island pair at " + site);
            sum += Math.sqrt(nearest);
        }
        return sum / sites.size();
    }
}
