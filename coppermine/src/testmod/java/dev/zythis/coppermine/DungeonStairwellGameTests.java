package dev.zythis.coppermine;

import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class DungeonStairwellGameTests {
    private DungeonStairwellGameTests() {}

    /** A centerline flood-fill alone can accept a backwards stair, a one-wide landing or a blocked outer lane. */
    @GameTest(template = "test_room")
    public static void switchbackByTheHoldHasThreeFullLanesAndAGuardedGallery(GameTestHelper h) {
        var layout = new DungeonLayout(716492);
        int roomX = 64;
        while (roomX <= 2048 && !layout.stairsUp(roomX,64,0)) roomX += 64;
        h.assertTrue(roomX <= 2048, "Expected a stair at a reserved Hold for this seed");
        var blocks = new BlockState[32][64][64];
        for (int deck : new int[]{80, 64}) {
            var architecture = new DungeonArchitecture(layout, roomX, deck, 0);
            for (int x = 16; x <= 32; x += 16) for (int z = 0; z <= 32; z += 16)
                architecture.paint(x, z, x + 15, z + 15, (u,y,v,state) -> blocks[y - 64][u][v] = state);
        }
        for (int lane = 0; lane < 3; lane++) {
            for (int rise = 1; rise <= 8; rise++) {
                tread(h, blocks, 22 + lane, rise, 28 - rise, Direction.NORTH);
                tread(h, blocks, 26 + lane, rise + 8, 19 + rise, Direction.SOUTH);
            }
            h.assertTrue(blocks[17][22 + lane][28].getBlock() instanceof WallBlock, "Upper gallery has an open drop");
            for (int z = 28; z <= 32; z++) {
                landing(h, blocks, 22 + lane, 0, z);
                landing(h, blocks, 26 + lane, 16, z);
            }
        }
        for (int x = 22; x <= 28; x++) for (int z = 16; z <= 19; z++) landing(h, blocks, x, 8, z);
        for (int x = 33; x <= 42; x++) for (int z = 33; z <= 42; z++) for (int y = 1; y <= 7; y++)
            h.assertTrue(blocks[y][x][z].isAir(), "A stair component enters the reserved Hold");
        h.succeed();
    }

    private static void tread(GameTestHelper h, BlockState[][][] blocks, int x, int y, int z, Direction facing) {
        var state = blocks[y][x][z];
        h.assertTrue(state != null && state.getBlock() instanceof StairBlock && state.getValue(StairBlock.FACING) == facing,
            "Missing or reversed stair at " + x + "," + y + "," + z);
        h.assertTrue(blocks[y + 1][25][z] != null && !blocks[y + 1][25][z].isAir(), "Missing inner guard at " + z);
        clearance(h, blocks, x, y, z);
    }

    private static void landing(GameTestHelper h, BlockState[][][] blocks, int x, int y, int z) {
        var floor = blocks[y][x][z];
        h.assertTrue(floor != null && !floor.isAir() && !(floor.getBlock() instanceof StairBlock), "Landing lost its level floor");
        clearance(h, blocks, x, y, z);
    }

    private static void clearance(GameTestHelper h, BlockState[][][] blocks, int x, int y, int z) {
        for (int above = 1; above <= 4; above++)
            h.assertTrue(blocks[y + above][x][z] != null && blocks[y + above][x][z].isAir(),
                "Low ceiling at " + x + "," + (y + above) + "," + z);
    }
}
