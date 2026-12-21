package dev.zythis.coppermine;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.common.IOUtilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class DungeonCourtHistoryGameTests {
    private static byte[] header(int x, int z) {
        var buffer = ByteBuffer.allocate(4096);
        buffer.putInt(4 * (32 * z + x), 0x201);
        return buffer.array();
    }

    @GameTest(template="test_room")
    public static void formerChunkPinsItsWholeCourtButSubsequentExplorationNeverMovesTheBoundary(GameTestHelper h) throws IOException {
        Path save = Files.createTempDirectory("copperline-court-cutover");
        try {
            Path regions = Files.createDirectory(save.resolve("region"));
            Path region = regions.resolve("r.-1.2.mca");
            Files.write(region, header(31, 24));
            Files.write(regions.resolve("r.0.0.mca"), header(0, 0));
            Files.write(regions.resolve("r.2.0.mca"), new byte[67]);
            var first = DungeonCourtHistory.open(save);
            h.assertTrue(first.legacy(-1, 22) && first.legacy(0, 0), "partially generated old courts lost their pool");
            h.assertTrue(first.legacyTerrain(-1, 22) && first.legacyTerrain(0, 0), "direct upgrade lost old terrain");
            h.assertTrue(!first.legacy(-2, 22) && !first.legacy(-1, 23), "untouched adjacent court lost the expanded pool");
            h.assertTrue(first.legacy(16, 0) && first.legacy(23, 7), "truncated old region did not preserve its court layouts");
            // A crash or restart after generating a new chunk must never recalculate the baseline.
            Files.write(region, header(0, 31));
            Files.delete(regions.resolve("r.0.0.mca"));
            var restored = DungeonCourtHistory.open(save);
            h.assertTrue(restored.legacy(-1, 22) && restored.legacy(0, 0) && !restored.legacy(-8, 23),
                "reopening moved the old/new boundary");
            h.assertTrue(restored.legacyTerrain(-1, 22) && restored.legacyTerrain(0, 0) && !restored.legacyTerrain(-8, 23),
                "reopening moved the terrain boundary");

            var fresh = save.resolve("fresh");
            h.assertTrue(!DungeonCourtHistory.open(fresh).legacy(-1, 22), "fresh save has legacy courts");
            Files.createDirectory(fresh.resolve("region"));
            Files.write(fresh.resolve("region/r.-1.2.mca"), header(31, 24));
            var freshAgain = DungeonCourtHistory.open(fresh);
            h.assertTrue(!freshAgain.legacy(-1, 22) && !freshAgain.legacyTerrain(-1, 22),
                "empty fresh-world cutovers were not durable");
        } finally {
            try (var paths = Files.walk(save)) {
                for (var path : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void v2CourtKeepsItsSixRoomPoolAndItsPreCavernTerrainOnAllDecks(GameTestHelper h) throws IOException {
        Path save = Files.createTempDirectory("copperline-terrain-cutover");
        try {
            var data = Files.createDirectories(save.resolve("data"));
            var regions = Files.createDirectories(save.resolve("region"));
            // Exact v2 format. Cell (2,0) is known to have existed even though its old region is gone.
            var v2 = new CompoundTag();
            v2.putInt("Version", 2);
            v2.putLongArray("Regions", new long[]{ChunkPos.asLong(0,0), 1L << 2});
            var oldFile = data.resolve("coppermine_underworks_courts_v2.dat");
            IOUtilities.writeNbtCompressed(v2, oldFile);
            var before = Files.readAllBytes(oldFile);
            // A single saved protochunk at (-1,-1) protects all 16 chunks of that 64-block cell.
            var boundary = regions.resolve("r.-1.-1.mca");
            Files.write(boundary, header(31,31));
            Files.write(regions.resolve("r.1.0.mca"), new byte[40]);
            var history = DungeonCourtHistory.open(save);
            h.assertTrue(history.legacy(2,0) && history.legacyTerrain(2,0), "lost a pre-v2 cell");
            h.assertTrue(!history.legacy(-1,-1) && history.legacyTerrain(-1,-1), "v2 court changed its pool or terrain");
            h.assertTrue(!history.legacyTerrain(-2,-1) && !history.legacyTerrain(0,-1), "untouched neighbor inherited old terrain");
            h.assertTrue(!history.legacy(15,7) && history.legacyTerrain(15,7), "damaged region did not conservatively preserve terrain");
            h.assertTrue(Arrays.equals(before,Files.readAllBytes(oldFile)), "terrain migration rewrote the existing court snapshot");

            Files.write(boundary, header(27,31));
            var next = DungeonCourtHistory.open(save);
            h.assertTrue(next.legacyTerrain(-1,-1) && !next.legacyTerrain(-2,-1) && !next.legacy(-1,-1),
                "reloading rescanned newly generated cells or changed their pool");
        } finally {
            try (var paths = Files.walk(save)) {
                for (var path : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void libraryGrowthPreservesPartiallyGeneratedCells(GameTestHelper h) throws IOException {
        var rooms = DungeonLibrary.entries(h.getLevel());
        if (rooms.size() < 3) {
            h.succeed();
            return;
        }
        Path save = Files.createTempDirectory("copperline-library-cutover");
        try {
            var regions = Files.createDirectory(save.resolve("region"));
            var region = regions.resolve("r.0.0.mca");
            Files.write(region, header(0, 0));
            var first = DungeonCourtHistory.open(save, rooms.subList(0, 2));
            h.assertTrue(first.libraryCount(0, 0) == 0 && first.libraryCount(1, 0) == 2,
                "An old cell acquired the first library release");
            long seed = 0;
            while (first.libraryRoom(1, 0, seed) == null) seed++;
            var original = first.libraryRoom(1, 0, seed);

            var twoCells = header(0, 0);
            ByteBuffer.wrap(twoCells).putInt(4 * 4, 0x301);
            Files.write(region, twoCells);
            var second = DungeonCourtHistory.open(save, rooms);
            h.assertTrue(second.libraryCount(0, 0) == 0 && second.libraryCount(1, 0) == 2
                && second.libraryCount(2, 0) == rooms.size(), "The growth boundary moved an old court");
            h.assertTrue(original.equals(second.libraryRoom(1, 0, seed)), "A partially saved library room changed");
            var fresh = new java.util.HashSet<net.minecraft.resources.ResourceLocation>();
            for (int i = 0; i < rooms.size() * 32; i++) {
                var chosen = second.libraryRoom(2, 0, new DungeonLayout(i).courtSeed(new net.minecraft.core.BlockPos(160,64,32), false));
                if (chosen != null) fresh.add(chosen);
            }
            h.assertTrue(fresh.size() == rooms.size(), "New cells cannot draw from the full library");

            Files.write(region, header(8, 0));
            var reopened = DungeonCourtHistory.open(save, rooms);
            h.assertTrue(reopened.libraryCount(1, 0) == 2 && reopened.libraryCount(2, 0) == rooms.size(),
                "Reopening rescanned the same release");
        } finally {
            try (var paths = Files.walk(save)) {
                for (var path : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
        h.succeed();
    }
}
