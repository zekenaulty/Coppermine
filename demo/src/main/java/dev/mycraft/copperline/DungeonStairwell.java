package dev.mycraft.copperline;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.WallSide;

/** Two eight-riser flights share one lit landing. Both decks use height above the lower floor. */
final class DungeonStairwell {
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState BRICK = Blocks.DEEPSLATE_BRICKS.defaultBlockState();
    private static final BlockState RIB = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
    private static final BlockState COPPER = Blocks.WAXED_CUT_COPPER.defaultBlockState();
    private static final BlockState GRATE = Blocks.WAXED_COPPER_GRATE.defaultBlockState();
    private static final BlockState LIGHT = Blocks.SHROOMLIGHT.defaultBlockState();
    private static final BlockState LANTERN = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
    private static final BlockState NORTH = Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH);
    private static final BlockState SOUTH = NORTH.setValue(StairBlock.FACING, Direction.SOUTH);
    private static final BlockState RAIL = Blocks.DEEPSLATE_BRICK_WALL.defaultBlockState()
        .setValue(WallBlock.EAST_WALL, WallSide.LOW).setValue(WallBlock.WEST_WALL, WallSide.LOW);

    private DungeonStairwell() {}

    static void paint(DungeonLayout layout, int roomX, int deck, int roomZ, int minX, int minZ, int maxX, int maxZ,
                      DungeonArchitecture.Sink sink) {
        if (minX > 29 || minZ > 32 || maxX < 21 || maxZ < 15) return;
        boolean ascending = layout.stairsUp(roomX, deck, roomZ);
        int bottom = ascending ? deck : deck - DungeonLayout.DECK;
        for (int x = Math.max(minX, 21); x <= Math.min(maxX, 29); x++) {
            for (int z = Math.max(minZ, 15); z <= Math.min(maxZ, 32); z++) {
                // The two doors face the same cross aisle, west of the Hold's reserved foundation.
                if (z >= 29) {
                    int offset = Math.abs(x - (ascending ? 23 : 27));
                    if (offset <= 1) sink.set(x, deck, z, offset == 0 ? COPPER : RIB);
                    continue;
                }
                int roof = 26 - Math.max(0, Math.abs(x - 25) - 1);
                for (int y = deck; y < deck + DungeonLayout.DECK && y <= bottom + roof; y++) {
                    sink.set(x, y, z, block(x, y - bottom, z, roof));
                }
            }
        }
    }

    private static BlockState block(int x, int y, int z, int roof) {
        boolean arch = z == 15 || z == 19 || z == 24 || z == 28;
        if (y == roof) return arch ? COPPER : BRICK;
        if (z == 15 || x == 21 || x == 29) {
            if (z == 15 && y >= 10 && y <= 14 && (x == 23 || x == 27)) return LIGHT;
            if ((z == 19 || z == 24) && y % 8 == 5) return LIGHT;
            if (y == 8 || y == 16 || y == 21) return COPPER;
            return arch || x == 25 ? RIB : BRICK;
        }
        if (z == 28) {
            if (x == 25) return y == 3 || y == 19 ? LIGHT : y % 8 == 0 ? COPPER : RIB;
            if (y == 0 || y == 16) return COPPER;
            if (y == 17 && x < 25) return RAIL;
            if (y == 7 || y == 22) return RIB;
            if (y == 8 || y == 21 && (x == 22 || x == 24 || x == 26 || x == 28)) return COPPER;
            return AIR;
        }
        if (z <= 19) {
            if (y < 8) return BRICK;
            if (y == 8) return z == 16 || z == 19 ? COPPER : Blocks.POLISHED_ANDESITE.defaultBlockState();
            if (z == 17 && x == 25 && y >= 15) return y == 15 ? LANTERN : Blocks.CHAIN.defaultBlockState();
            return AIR;
        }
        int first = 28 - z;
        int second = 17 - first;
        if (x == 25) {
            if (y == first || y == second) return COPPER;
            if (y == first + 1 || y == second + 1) return GRATE;
            if (y == first - 1 && (z == 21 || z == 26)) return LIGHT;
            return y < first || y == second - 1 ? RIB : AIR;
        }
        int rise = x < 25 ? first : second;
        if (y == rise) return x < 25 ? NORTH : SOUTH;
        if (y > rise) return AIR;
        if (z == 27 && x == 27 && y >= 2 && y <= 5) return LIGHT;
        if (z == 27 && y >= 1 && y <= 6) return y == 1 || y == 6 ? COPPER : RIB;
        return y == rise - 1 ? RIB : BRICK;
    }
}
