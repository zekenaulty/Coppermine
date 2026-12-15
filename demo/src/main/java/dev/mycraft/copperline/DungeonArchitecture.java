package dev.mycraft.copperline;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.WallSide;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * Corridor-first masonry, evaluated from a room's purpose before any fittings are placed.
 * Each call owns only its requested horizontal columns and this deck's sixteen vertical layers.
 * No neighbour reads, block entities, random streams or generation-order-dependent edits are needed.
 */
final class DungeonArchitecture {
    static final int COURT_MIN = 12, COURT_MAX = 52, COURT_HEADROOM = 13;
    @FunctionalInterface
    interface Sink { void set(int localX, int worldY, int localZ, BlockState state); }

    private record Palette(Block masonry, Block paving, Block walk, Block trim, Block light,
                           Block grate, Block stair, Block slab, Block rail) {}

    private static final Palette[] PALETTES = {
        new Palette(Blocks.STONE_BRICKS, Blocks.SMOOTH_STONE, Blocks.POLISHED_ANDESITE,
            Blocks.CHISELED_STONE_BRICKS, Blocks.SHROOMLIGHT, Blocks.WAXED_EXPOSED_COPPER_GRATE,
            Blocks.STONE_BRICK_STAIRS, Blocks.STONE_BRICK_SLAB, Blocks.STONE_BRICK_WALL),
        new Palette(Blocks.DEEPSLATE_BRICKS, Blocks.POLISHED_DEEPSLATE, Blocks.POLISHED_BLACKSTONE,
            Blocks.CHISELED_POLISHED_BLACKSTONE, Blocks.SHROOMLIGHT, Blocks.WAXED_COPPER_GRATE,
            Blocks.DEEPSLATE_BRICK_STAIRS, Blocks.DEEPSLATE_BRICK_SLAB, Blocks.DEEPSLATE_BRICK_WALL),
        new Palette(Blocks.TUFF_BRICKS, Blocks.POLISHED_TUFF, Blocks.POLISHED_ANDESITE,
            Blocks.CHISELED_TUFF_BRICKS, Blocks.SEA_LANTERN, Blocks.WAXED_OXIDIZED_COPPER_GRATE,
            Blocks.TUFF_BRICK_STAIRS, Blocks.TUFF_BRICK_SLAB, Blocks.TUFF_BRICK_WALL)
    };
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState LANTERN = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);

    private final DungeonLayout.Profile profile;
    private final DungeonLayout layout;
    private final int roomX, roomZ;
    private final boolean legacyTerrain;
    private final Palette palette;
    private final int deck;
    private final boolean north, east, south, west, up, down, alongZ;
    private final BlockState stair, railX, railZ;

    DungeonArchitecture(DungeonLayout layout, int roomX, int deck, int roomZ) {
        this(layout, roomX, deck, roomZ, false);
    }

    DungeonArchitecture(DungeonLayout layout, int roomX, int deck, int roomZ, boolean legacyTerrain) {
        this.layout = layout;
        this.roomX = roomX;
        this.roomZ = roomZ;
        this.legacyTerrain = legacyTerrain;
        this.deck = deck;
        profile = layout.profile(roomX, deck, roomZ);
        palette = PALETTES[layout.palette(roomX, deck, roomZ)];
        north = layout.open(roomX, deck, roomZ, Direction.NORTH);
        east = layout.open(roomX, deck, roomZ, Direction.EAST);
        south = layout.open(roomX, deck, roomZ, Direction.SOUTH);
        west = layout.open(roomX, deck, roomZ, Direction.WEST);
        up = layout.stairsUp(roomX, deck, roomZ);
        down = layout.stairsUp(roomX, deck - DungeonLayout.DECK, roomZ);
        int vertical = (north ? 1 : 0) + (south ? 1 : 0), horizontal = (east ? 1 : 0) + (west ? 1 : 0);
        alongZ = vertical > horizontal || vertical == horizontal && layout.choice(roomX, deck, roomZ, 7, 2) == 0;
        stair = palette.stair.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST);
        railX = palette.rail.defaultBlockState().setValue(WallBlock.EAST_WALL, WallSide.LOW).setValue(WallBlock.WEST_WALL, WallSide.LOW);
        railZ = palette.rail.defaultBlockState().setValue(WallBlock.NORTH_WALL, WallSide.LOW).setValue(WallBlock.SOUTH_WALL, WallSide.LOW);
    }

    void paint(int minX, int minZ, int maxX, int maxZ, Sink sink) {
        if (minX < 0 || minZ < 0 || maxX >= DungeonLayout.ROOM || maxZ >= DungeonLayout.ROOM
            || minX > maxX || minZ > maxZ) throw new IllegalArgumentException("Room clip outside its cell");
        if (!legacyTerrain) {
            var cavern = new DungeonCavern(layout, roomX, deck, roomZ, profile);
            if (!cavern.ownsRoom()) masonry(minX, minZ, maxX, maxZ, sink);
            cavern.paint(minX, minZ, maxX, maxZ, sink);
            if (up || down) DungeonStairwell.paint(layout, roomX, deck, roomZ, minX, minZ, maxX, maxZ, sink);
            return;
        }
        masonry(minX, minZ, maxX, maxZ, sink);
    }

    private void masonry(int minX, int minZ, int maxX, int maxZ, Sink sink) {
        for (int u = minX; u <= maxX; u++) for (int v = minZ; v <= maxZ; v++) {
            int height = height(u, v);
            int neighbour = Math.max(Math.max(height(u - 1, v), height(u + 1, v)),
                Math.max(height(u, v - 1), height(u, v + 1)));
            boolean faceLamp = height == 0 && lampFace(u, v);
            boolean rearLamp = height == 0 && behindLamp(u, v);
            int pendant = height > 0 ? pendant(u, v) : 0;
            int basin = profile == DungeonLayout.Profile.CISTERN ? basin(u, v) : 0;
            for (int dy = 0; dy < DungeonLayout.DECK; dy++) {
                BlockState state = null;
                if (height > 0) {
                    if (dy == 0) state = floor(u, v);
                    else if (dy <= height) state = AIR;
                    else if (dy == height + 1) state = (rib(u, v) ? palette.trim : palette.masonry).defaultBlockState();
                    if (pendant > 0 && dy >= pendant && dy <= height)
                        state = dy == pendant ? LANTERN : Blocks.CHAIN.defaultBlockState();
                    if (profile == DungeonLayout.Profile.CISTERN) {
                        if (basin == 1 && dy == 1) state = palette.trim.defaultBlockState();
                        if (basin == 1 && dy == 2) state = palette.slab.defaultBlockState();
                        if (basin == 2 && dy == 0) state = Blocks.SEA_LANTERN.defaultBlockState();
                        if (basin == 2 && dy == 1) state = Blocks.WATER.defaultBlockState();
                    }
                    // Two jambs and a lintel frame the Hold's actual north doorway, outside its claimed room.
                    if (profile == DungeonLayout.Profile.HOLD && v == 31 && u >= 35 && u <= 39
                        && ((u == 35 || u == 39) && dy >= 1 && dy <= 5 || dy == 6))
                        state = palette.trim.defaultBlockState();
                } else if (neighbour > 0 && dy <= Math.min(14, neighbour + 1)) {
                    state = (dy == 0 || dy == 1 || rib(u, v) ? palette.trim : palette.masonry).defaultBlockState();
                    if (faceLamp && dy == 3) state = palette.grate.defaultBlockState();
                }
                // A light sits one block behind its grate, giving the walls depth rather than a floor grid.
                if (rearLamp && dy >= 2 && dy <= 4)
                    state = (dy == 3 ? palette.light : palette.masonry).defaultBlockState();
                if (profile == DungeonLayout.Profile.VAULT) {
                    var perimeter = courtPerimeter(u, dy, v, height, pendant);
                    if (perimeter != null) state = perimeter;
                }

                var flight = legacyTerrain ? flight(u, dy, v) : null;
                if (flight != null) state = flight;
                // The Hold is installed after generation and must retain its full one-chunk building envelope.
                if (profile == DungeonLayout.Profile.HOLD && rectangle(u, v, 33, 33, 42, 42) && dy <= 7)
                    state = dy == 0 ? palette.paving.defaultBlockState() : AIR;
                if (state != null) sink.set(u, deck + dy, v, state);
            }
        }
    }

    private int height(int u, int v) {
        if (u < 0 || u >= 64 || v < 0 || v >= 64) return 0;
        int height = chamber(u, v);
        if (u >= 30 && u <= 34 && (north && v <= 32 || south && v >= 32))
            height = Math.max(height, passage(u - 32, v));
        if (v >= 30 && v <= 34 && (west && u <= 32 || east && u >= 32))
            height = Math.max(height, passage(v - 32, u));
        // The flight's bottom, upper landing and return aisle belong to a dedicated stair volume.
        if (legacyTerrain && (up || down) && rectangle(u, v, 20, 35, 40, 40)) height = Math.max(height, 10);
        return height;
    }

    private int passage(int across, int along) {
        // The oldest shared doorway remains five wide with at least four clear blocks above its floor.
        return Math.floorMod(along, 8) == 0 && Math.abs(across) == 2 ? 4 : 5;
    }

    private int chamber(int u, int v) {
        int p = alongZ ? v : u, q = alongZ ? u : v;
        int a = Math.abs(p - 32), b = Math.abs(q - 32);
        return switch (profile) {
            case HOLD -> rectangle(u, v, 22, 24, 44, 44) ? 8 : 0;
            case STAIRWELL -> rectangle(u, v, 21, 28, 41, 41) ? (v >= 35 ? 10 : 7) : 0;
            case VAULT -> {
                if (!rectangle(u, v, 6, 6, 57, 57)) yield 0;
                int edgeX = Math.min(u - 6, 57 - u), edgeZ = Math.min(v - 6, 57 - v);
                if (edgeX + edgeZ < 4) yield 0;
                int edge = Math.min(edgeX, edgeZ);
                yield edge < 2 ? 9 : edge < 4 ? 11 : COURT_HEADROOM;
            }
            case GALLERY -> a <= 11 && b <= 5 && a + b <= 14 ? 9 - b / 2 : 0;
            case JUNCTION -> a <= 8 && b <= 8 && a + b <= 12 ? 8 - Math.max(0, Math.max(a, b) - 4) / 2 : 0;
            case CISTERN -> a <= 9 && b <= 9 && a + b <= 15 ? 8 - Math.max(a, b) / 4 : 0;
            case CRYPT -> {
                if (a <= 9 && b <= 4) yield 6;
                // Side recesses are separated by solid wall returns: cover follows the architecture.
                yield b <= 8 && (p >= 25 && p <= 28 || p >= 36 && p <= 39) ? 4 : 0;
            }
            case WORKHALL -> a <= 9 && b <= 6 && a + b <= 13 ? 8 - b / 3 : 0;
        };
    }

    private BlockState floor(int u, int v) {
        boolean route = Math.abs(u - 32) <= 1 || Math.abs(v - 32) <= 1;
        if (profile == DungeonLayout.Profile.HOLD && u >= 36 && u <= 38 && v >= 29 && v <= 33) route = true;
        boolean edge = height(u - 1, v) == 0 || height(u + 1, v) == 0 || height(u, v - 1) == 0 || height(u, v + 1) == 0;
        return (route ? palette.walk : edge ? palette.trim : palette.paving).defaultBlockState();
    }

    private boolean rib(int u, int v) {
        if (profile == DungeonLayout.Profile.VAULT) return u == 8 || u == 55 || v == 8 || v == 55;
        if (Math.abs(u - 32) <= 3) return Math.floorMod(v, 8) == 0;
        if (Math.abs(v - 32) <= 3) return Math.floorMod(u, 8) == 0;
        return Math.floorMod(alongZ ? v : u, 8) == 0;
    }

    private boolean lampFace(int u, int v) {
        if (u < 0 || u >= 64 || v < 0 || v >= 64 || height(u, v) != 0) return false;
        boolean eastWest = height(u - 1, v) > 0 || height(u + 1, v) > 0;
        boolean northSouth = height(u, v - 1) > 0 || height(u, v + 1) > 0;
        int along = eastWest ? v : u;
        boolean rhythm = profile == DungeonLayout.Profile.VAULT && rectangle(u, v, 5, 5, 58, 58)
            ? along == 8 || along == 18 || along == 32 || along == 46 || along == 56
            : Math.floorMod(along, 8) == 0;
        return eastWest != northSouth && rhythm;
    }

    private boolean behindLamp(int u, int v) {
        if (height(u, v) != 0) return false;
        return lampFace(u + 1, v) && height(u + 2, v) > 0
            || lampFace(u - 1, v) && height(u - 2, v) > 0
            || lampFace(u, v + 1) && height(u, v + 2) > 0
            || lampFace(u, v - 1) && height(u, v - 2) > 0;
    }

    private int pendant(int u, int v) {
        return switch (profile) {
            case VAULT -> (u == 9 || u == 54) && courtBay(v)
                || (v == 9 || v == 54) && courtBay(u) ? 4 : 0;
            case HOLD -> (u == 26 || u == 42) && v == 27 ? 5 : 0;
            case STAIRWELL -> (u == 24 || u == 39) && v == 31 ? 5 : 0;
            case GALLERY -> (alongZ ? u == 32 && (v == 24 || v == 40) : v == 32 && (u == 24 || u == 40)) ? 5 : 0;
            case CRYPT -> u == 32 && v == 32 ? 4 : 0;
            default -> u == 32 && v == 32 ? 5 : 0;
        };
    }

    /** An attached perimeter arcade supports its own arches; no columns stand in the court's circulation. */
    private BlockState courtPerimeter(int u, int dy, int v, int height, int pendant) {
        // Rotated expedition buildings own this complete central volume, including their roofline.
        if (rectangle(u, v, COURT_MIN, COURT_MIN, COURT_MAX, COURT_MAX) || !rectangle(u, v, 5, 5, 58, 58) || dy == 0) return null;
        int depthX = Math.min(u - 5, 58 - u), depthZ = Math.min(v - 5, 58 - v);
        int depth = Math.min(depthX, depthZ), along = depthX <= depthZ ? v : u;
        int pier = Math.min(Math.min(Math.abs(along - 12), Math.abs(along - 24)),
            Math.min(Math.abs(along - 40), Math.abs(along - 52)));
        BlockState state = null;
        // A stepped cornice meets the broad ceiling. Full blocks above a pendant give its chain a real anchor.
        int cornice = 8 + depth;
        if (depth >= 1 && depth <= 6 && dy >= cornice && dy <= 14)
            state = dy == cornice && pendant == 0
                ? palette.slab.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP)
                : palette.masonry.defaultBlockState();
        // Buttress bases are only two blocks deep, leaving a continuous three-or-more-wide perimeter walk.
        if (depth >= 1 && depth <= 2 && pier <= 1 && dy >= 1 && dy <= 6)
            state = (dy == 1 || dy == 6 ? palette.trim : depth == 2 ? palette.walk : palette.masonry).defaultBlockState();
        if (depth >= 1 && depth <= 3 && pier <= 1 && dy == 7) state = palette.trim.defaultBlockState();
        if (depth == 3 && along >= 11 && along <= 53) {
            int arch = 7 + Math.min(3, pier / 2);
            if (dy == arch) state = palette.trim.defaultBlockState();
            if (dy == arch + 1) state = palette.masonry.defaultBlockState();
        }
        // Masonry jambs and a lintel frame each grated light without closing an actual entrance.
        int light = Math.min(Math.min(Math.abs(along - 18), Math.abs(along - 32)), Math.abs(along - 46));
        if (depth == 0 && height == 0 && light <= 1 && dy >= 2 && dy <= 4)
            state = light == 0 && dy == 3 ? palette.grate.defaultBlockState() : palette.trim.defaultBlockState();
        return state;
    }

    private static boolean courtBay(int along) { return along == 18 || along == 32 || along == 46; }

    private static int basin(int u, int v) {
        int start = rectangle(u, v, 25, 25, 28, 28) ? 25 : rectangle(u, v, 36, 36, 39, 39) ? 36 : -1;
        return start < 0 ? 0 : u == start || u == start + 3 || v == start || v == start + 3 ? 1 : 2;
    }

    private BlockState flight(int u, int dy, int v) {
        if (!up && !down) return null;
        if (u >= 22 && u <= 37 && v >= 36 && v <= 38) {
            if (up) {
                int rise = u - 21;
                if (dy == rise) return stair;
                if (dy > rise && dy <= rise + 4) return AIR;
                // An arch keeps the north/south passage open below the stair's solid supporting spine.
                if (dy >= 1 && dy < rise && !(u >= 30 && u <= 34 && dy <= 4)) return palette.masonry.defaultBlockState();
            }
            if (down) {
                int rise = u - 37;
                if (dy == rise) return stair;
                if (dy > rise && dy <= rise + 4) return AIR;
            }
        }
        if (up && u >= 22 && u <= 37 && (v == 35 || v == 39)) {
            int rise = u - 21;
            if (dy == rise + 1) return railX;
            if (dy >= 1 && dy <= rise && !(u >= 30 && u <= 34 && dy <= 4)) return palette.masonry.defaultBlockState();
        }
        if (down && dy == 1) {
            if (u >= 32 && u <= 37 && (v == 35 || v == 39)) return railX;
            if (u == 32 && v >= 36 && v <= 38) return railZ;
        }
        return null;
    }

    private static boolean rectangle(int u, int v, int minX, int minZ, int maxX, int maxZ) {
        return u >= minX && u <= maxX && v >= minZ && v <= maxZ;
    }
}
