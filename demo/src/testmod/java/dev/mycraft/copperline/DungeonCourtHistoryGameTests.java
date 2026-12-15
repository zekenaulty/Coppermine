package dev.mycraft.copperline;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mycraft")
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
            h.assertTrue(!first.legacy(-2, 22) && !first.legacy(-1, 23), "untouched adjacent court lost the expanded pool");
            h.assertTrue(first.legacy(16, 0) && first.legacy(23, 7), "truncated old region did not preserve its court layouts");
            // A crash or restart after generating a new chunk must never recalculate the baseline.
            Files.write(region, header(0, 31));
            Files.delete(regions.resolve("r.0.0.mca"));
            var restored = DungeonCourtHistory.open(save);
            h.assertTrue(restored.legacy(-1, 22) && restored.legacy(0, 0) && !restored.legacy(-8, 23),
                "reopening moved the old/new boundary");

            var fresh = save.resolve("fresh");
            h.assertTrue(!DungeonCourtHistory.open(fresh).legacy(-1, 22), "fresh save has legacy courts");
            Files.createDirectory(fresh.resolve("region"));
            Files.write(fresh.resolve("region/r.-1.2.mca"), header(31, 24));
            h.assertTrue(!DungeonCourtHistory.open(fresh).legacy(-1, 22), "empty fresh-world cutover was not durable");
        } finally {
            try (var paths = Files.walk(save)) {
                for (var path : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
        h.succeed();
    }
}
