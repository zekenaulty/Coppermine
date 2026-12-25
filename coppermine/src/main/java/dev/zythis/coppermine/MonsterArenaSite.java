package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The permanent masonry shell of one player's arena. Encounter state belongs to MonsterArena. */
public final class MonsterArenaSite {
    static final int SURFACE_Y = 64;
    static final int RADIUS = 24;
    static final int SPACING = 4096;
    static final int COLUMNS = 32;
    static final int MAX_PLOTS = COLUMNS * 7000;
    private static final int ROOF = 10;
    private static final int[][] APPROACHES = {
        {0, -17}, {8, -15}, {15, -8}, {17, 0}, {15, 8}, {8, 15},
        {0, 17}, {-8, 15}, {-15, 8}, {-17, 0}, {-15, -8}, {-8, -15}
    };

    private MonsterArenaSite() { }

    /** Stable, widely separated plots; every valid coordinate remains inside the ordinary world border. */
    static BlockPos plot(int index) {
        if (index < 0 || index >= MAX_PLOTS) throw new IllegalArgumentException("Arena plot index is out of range");
        return new BlockPos((index % COLUMNS + 1) * SPACING, SURFACE_Y, index / COLUMNS * SPACING);
    }

    /** The south entrance looks north across the fighting floor. */
    static BlockPos arrival(BlockPos center) { return center.offset(0, 0, 18); }

    /** All marks have a full, dry floor and clear headroom, away from the supporting piers. */
    static List<BlockPos> spawns(BlockPos center) {
        var result = new ArrayList<BlockPos>(APPROACHES.length);
        for (var offset : APPROACHES) result.add(center.offset(offset[0], 0, offset[1]));
        return List.copyOf(result);
    }

    /** Includes the shell, its recessed entrances and the roof, without reaching any neighboring plot. */
    static AABB bounds(BlockPos center) {
        return new AABB(center.getX() - RADIUS - 1, center.getY() - 2, center.getZ() - RADIUS - 1,
            center.getX() + RADIUS + 2, center.getY() + ROOF + 4, center.getZ() + RADIUS + 2);
    }

    static boolean within(BlockPos center, Vec3 position) { return bounds(center).contains(position); }

    static boolean ready(ServerLevel level, BlockPos center) {
        var stand = arrival(center);
        return level.getWorldBorder().isWithinBounds(stand) && HubContent.safeHome(level, stand);
    }

    /** Called only when the registry first allocates this plot; ordinary visits never rebuild a player's arena. */
    static BlockPos build(ServerLevel level, BlockPos center) {
        if (center.getY() - 2 < level.getMinBuildHeight() || center.getY() + ROOF + 2 >= level.getMaxBuildHeight())
            throw new IllegalArgumentException("Arena shell does not fit the dimension height");
        for (int chunkX = (center.getX() - RADIUS) >> 4; chunkX <= (center.getX() + RADIUS) >> 4; chunkX++)
            for (int chunkZ = (center.getZ() - RADIUS) >> 4; chunkZ <= (center.getZ() + RADIUS) >> 4; chunkZ++)
                level.getChunk(chunkX, chunkZ);

        for (int x = -RADIUS; x <= RADIUS; x++) for (int z = -RADIUS; z <= RADIUS; z++) {
            if (!octagon(x, z, RADIUS, 34)) continue;
            put(level, center.offset(x, -2, z), Blocks.DEEPSLATE_BRICKS);
            put(level, center.offset(x, -1, z), floor(x, z));
            boolean wall = !octagon(x, z, 21, 30);
            for (int y = 0; y < ROOF; y++)
                put(level, center.offset(x, y, z), wall ? wall(x, z, y) : Blocks.AIR);
            boolean rib = x == 0 || z == 0 || Math.abs(x) == Math.abs(z);
            int distance = x * x + z * z;
            Block roof = wall ? Blocks.POLISHED_DEEPSLATE
                : rib || distance >= 36 && distance <= 49 ? Blocks.WAXED_WEATHERED_CUT_COPPER : Blocks.TINTED_GLASS;
            put(level, center.offset(x, ROOF, z), roof);
            // A low crenellated crown makes the enclosing wall readable against the night sky.
            if (wall && (Math.floorMod(x, 4) < 2 && Math.abs(z) >= 22
                    || Math.floorMod(z, 4) < 2 && Math.abs(x) >= 22))
                put(level, center.offset(x, ROOF + 1, z), Blocks.TUFF_BRICK_WALL);
        }

        for (var outward : List.of(Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST))
            archway(level, center, outward);
        for (int sx : new int[]{-1, 1}) for (int sz : new int[]{-1, 1}) {
            for (int x = 15; x <= 16; x++) for (int z = 15; z <= 16; z++) for (int y = 0; y < ROOF; y++)
                put(level, center.offset(sx * x, y, sz * z), y < 2 ? Blocks.POLISHED_DEEPSLATE
                    : y == 8 ? Blocks.CHISELED_TUFF_BRICKS : y == 9 ? Blocks.WAXED_CUT_COPPER : Blocks.POLISHED_TUFF);
            hangingLight(level, center.offset(sx * 13, 0, sz * 13), 6);
        }
        for (var spawn : spawns(center)) put(level, spawn.below(), Blocks.WAXED_CHISELED_COPPER);
        var entrance = arrival(center);
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++)
            put(level, entrance.offset(x, -1, z), x == 0 ? Blocks.WAXED_OXIDIZED_CUT_COPPER : Blocks.POLISHED_DEEPSLATE);
        hangingLight(level, center, 8);
        return entrance;
    }

    private static boolean octagon(int x, int z, int radius, int diagonal) {
        return Math.abs(x) <= radius && Math.abs(z) <= radius && Math.abs(x) + Math.abs(z) <= diagonal;
    }

    private static Block floor(int x, int z) {
        int distance = x * x + z * z;
        if (Math.abs(x) <= 2 && Math.abs(z) <= 2) return (x + z) % 2 == 0
            ? Blocks.WAXED_OXIDIZED_CUT_COPPER : Blocks.WAXED_CUT_COPPER;
        if ((x == 0 || z == 0 || Math.abs(x) == Math.abs(z)) && distance <= 49) return Blocks.WAXED_CUT_COPPER;
        if (distance >= 18 * 18 && distance < 19 * 19) return Blocks.WAXED_WEATHERED_CUT_COPPER;
        if (!octagon(x, z, 20, 29)) return Blocks.POLISHED_DEEPSLATE;
        return Math.floorMod(x, 8) == 0 || Math.floorMod(z, 8) == 0 ? Blocks.STONE_BRICKS : Blocks.POLISHED_TUFF;
    }

    private static Block wall(int x, int z, int y) {
        if (y < 2) return Blocks.POLISHED_DEEPSLATE;
        if (y == 2 || y == 8) return Blocks.WAXED_WEATHERED_CUT_COPPER;
        if (y == 7) return Blocks.CHISELED_TUFF_BRICKS;
        if (y == 9) return Blocks.TUFF_BRICKS;
        return Math.floorMod(x + z, 7) == 0 ? Blocks.POLISHED_TUFF : Blocks.TUFF_BRICKS;
    }

    private static BlockPos at(BlockPos center, Direction outward, int side, int depth, int height) {
        return center.relative(outward, depth).relative(outward.getClockWise(), side).above(height);
    }

    /** Thick recessed doorways give the perimeter depth; their rear bars never open into the void. */
    private static void archway(ServerLevel level, BlockPos center, Direction outward) {
        for (int depth = 21; depth <= 23; depth++) for (int side = -3; side <= 3; side++)
            for (int y = 0; y <= 4; y++)
                if (y < 4 || Math.abs(side) < 3) put(level, at(center, outward, side, depth, y), Blocks.AIR);
        for (int side = -2; side <= 2; side++) for (int y = 0; y <= 4; y++)
            put(level, at(center, outward, side, 23, y), Blocks.IRON_BARS);
        for (int side : new int[]{-1, 1}) {
            for (int y = 0; y <= 7; y++) put(level, at(center, outward, side * 4, 20, y),
                y == 0 || y == 7 ? Blocks.CHISELED_TUFF_BRICKS : Blocks.POLISHED_TUFF);
            var facing = side > 0 ? outward.getCounterClockWise() : outward.getClockWise();
            put(level, at(center, outward, side * 3, 20, 4), Blocks.POLISHED_TUFF_STAIRS.defaultBlockState()
                .setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, Half.TOP));
            put(level, at(center, outward, side * 2, 20, 5), Blocks.POLISHED_TUFF_STAIRS.defaultBlockState()
                .setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, Half.TOP));
            hangingLight(level, at(center, outward, side * 6, 18, 0), 5);
            put(level, at(center, outward, side * 2, 24, 2), Blocks.SEA_LANTERN);
        }
        for (int side = -1; side <= 1; side++) put(level, at(center, outward, side, 20, 6), Blocks.CHISELED_TUFF_BRICKS);
        put(level, at(center, outward, 0, 20, 7), Blocks.WAXED_CHISELED_COPPER);
        for (int side = -3; side <= 3; side++) put(level, at(center, outward, side, 21, 8), Blocks.WAXED_CUT_COPPER);
    }

    private static void hangingLight(ServerLevel level, BlockPos floor, int height) {
        for (int y = height + 1; y < ROOF; y++) put(level, floor.above(y), Blocks.CHAIN);
        put(level, floor.above(height), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
    }

    private static void put(ServerLevel level, BlockPos position, Block block) { put(level, position, block.defaultBlockState()); }

    private static void put(ServerLevel level, BlockPos position, BlockState state) {
        state = BlockConnections.inPlace(level, position, state);
        if (!level.getBlockState(position).equals(state)) level.setBlock(position, state, Block.UPDATE_CLIENTS);
    }
}
