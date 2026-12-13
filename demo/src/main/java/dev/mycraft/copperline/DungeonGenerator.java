package dev.mycraft.copperline;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;

/** Carves within the chunk being generated, then places existing Copperline vault buildings inside selected courts. */
public final class DungeonGenerator extends FlatLevelSource {
    static final MapCodec<DungeonGenerator> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
        FlatLevelGeneratorSettings.CODEC.fieldOf("settings").forGetter(DungeonGenerator::settings)
    ).apply(instance, DungeonGenerator::new));

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState STAIR = Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST);

    public DungeonGenerator(FlatLevelGeneratorSettings settings) { super(settings); }
    @Override protected MapCodec<DungeonGenerator> codec() { return CODEC; }

    @Override public void buildSurface(WorldGenRegion region, StructureManager structures, RandomState random, ChunkAccess chunk) {
        var cp = chunk.getPos();
        int roomX = Math.floorDiv(cp.getMinBlockX(), DungeonLayout.ROOM);
        int roomZ = Math.floorDiv(cp.getMinBlockZ(), DungeonLayout.ROOM);
        var layout = new DungeonLayout(region.getSeed());
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int floor = DungeonLayout.LOWEST; floor <= DungeonLayout.HIGHEST; floor += DungeonLayout.DECK) {
            boolean north = layout.open(roomX, floor, roomZ, Direction.NORTH);
            boolean east = layout.open(roomX, floor, roomZ, Direction.EAST);
            boolean south = layout.open(roomX, floor, roomZ, Direction.SOUTH);
            boolean west = layout.open(roomX, floor, roomZ, Direction.WEST);
            boolean upper = layout.stairsUp(roomX, floor, roomZ), lower = layout.stairsUp(roomX, floor - DungeonLayout.DECK, roomZ);
            boolean court = layout.vault(roomX, floor, roomZ);
            int theme = layout.choice(roomX, floor, roomZ, 5, 3);
            int roomMin = court ? 6 : 17, roomMax = court ? 57 : 46;
            for (int x = cp.getMinBlockX(); x <= cp.getMaxBlockX(); x++) for (int z = cp.getMinBlockZ(); z <= cp.getMaxBlockZ(); z++) {
                int u = Math.floorMod(x, 64), v = Math.floorMod(z, 64);
                boolean corridor = u >= 30 && u <= 34 && (north && v < roomMin || south && v > roomMax)
                    || v >= 30 && v <= 34 && (west && u < roomMin || east && u > roomMax);
                boolean hall = u >= roomMin && u <= roomMax && v >= roomMin && v <= roomMax;
                if (corridor || hall) {
                    Block deck = switch(theme) {case 1 -> Blocks.DEEPSLATE_BRICKS; case 2 -> Blocks.TUFF_BRICKS; default -> Blocks.STONE_BRICKS;};
                    boolean aisle = u >= 30 && u <= 34 || v >= 30 && v <= 34;
                    set(chunk, pos, x, floor, z, (aisle ? Blocks.POLISHED_ANDESITE : deck).defaultBlockState());
                    int ceiling = corridor ? 4 : court ? 13 : 8;
                    for (int dy = 1; dy <= ceiling; dy++) set(chunk, pos, x, floor + dy, z, AIR);
                    if (!court && hall && (u == 21 || u == 42) && (v == 22 || v == 41)) {
                        Block pillar = theme == 1 ? Blocks.POLISHED_DEEPSLATE : Blocks.CHISELED_STONE_BRICKS;
                        for (int dy = 1; dy <= 8; dy++) set(chunk, pos, x, floor + dy, z, pillar.defaultBlockState());
                    }
                    if ((corridor && (u == 30 && v % 7 == 0 || v == 30 && u % 7 == 0))
                        || (hall && u % (court ? 7 : 9) == 0 && v % (court ? 7 : 9) == 0)) {
                        set(chunk, pos, x, floor, z, Blocks.SHROOMLIGHT.defaultBlockState());
                    }
                }
                // One flight runs east along the south gallery, with four blocks of headroom.
                if (v >= 36 && v <= 38 && u >= 22 && u < 38) {
                    if (upper) {
                        int rise = u - 21;
                        set(chunk, pos, x, floor + rise, z, STAIR);
                        for (int dy = 1; dy <= 4; dy++) set(chunk, pos, x, floor + rise + dy, z, AIR);
                    }
                    if (lower) {
                        int rise = u - 21 - DungeonLayout.DECK;
                        if (rise >= -4) {
                            set(chunk, pos, x, floor, z, rise == 0 ? STAIR : AIR);
                            for (int dy = 1; dy <= rise + 4; dy++) set(chunk, pos, x, floor + dy, z, AIR);
                        }
                    }
                }
            }
        }
    }

    private static void set(ChunkAccess chunk, BlockPos.MutableBlockPos pos, int x, int y, int z, BlockState state) {
        chunk.setBlockState(pos.set(x, y, z), state, false);
    }

    @Override public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {
        var cp = chunk.getPos();
        int roomX = Math.floorDiv(cp.getMinBlockX(), 64), roomZ = Math.floorDiv(cp.getMinBlockZ(), 64);
        var layout = new DungeonLayout(level.getSeed());
        var clip = new BoundingBox(cp.getMinBlockX(), DungeonLayout.LOWEST, cp.getMinBlockZ(),
            cp.getMaxBlockX(), DungeonLayout.HIGHEST + 14, cp.getMaxBlockZ());
        for (int floor = DungeonLayout.LOWEST; floor <= DungeonLayout.HIGHEST; floor += DungeonLayout.DECK) {
            if (!layout.vault(roomX, floor, roomZ)) continue;
            var center = new BlockPos(roomX * 64 + 32, floor, roomZ * 64 + 32);
            long seed = level.getSeed() ^ center.asLong();
            var pieces = new StructurePiecesBuilder();
            ExplorationSettlements.addPieces(level.getLevel().getStructureManager(), level.registryAccess(), pieces,
                center, WorldStarts.Kind.STONE, true, 0, seed);
            for (var piece : pieces.build().pieces()) {
                if (piece.getBoundingBox().intersects(clip)) {
                    piece.postProcess(level, structures, this, RandomSource.create(seed ^ cp.toLong()), clip, cp, center);
                }
            }
        }
    }
}
