package dev.zythis.coppermine;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;

/** Carves within the chunk being generated, then places existing Copperline vault buildings inside selected courts. */
public final class DungeonGenerator extends FlatLevelSource {
    static final MapCodec<DungeonGenerator> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
        FlatLevelGeneratorSettings.CODEC.fieldOf("settings").forGetter(DungeonGenerator::settings)
    ).apply(instance, DungeonGenerator::new));

    public DungeonGenerator(FlatLevelGeneratorSettings settings) { super(settings); }
    @Override protected MapCodec<DungeonGenerator> codec() { return CODEC; }

    @Override public void buildSurface(WorldGenRegion region, StructureManager structures, RandomState random, ChunkAccess chunk) {
        var cp = chunk.getPos();
        int roomX = Math.floorDiv(cp.getMinBlockX(), DungeonLayout.ROOM);
        int roomZ = Math.floorDiv(cp.getMinBlockZ(), DungeonLayout.ROOM);
        var layout = new DungeonLayout(region.getSeed());
        boolean legacyTerrain = DungeonCourtHistory.of(region.getLevel()).legacyTerrain(roomX, roomZ);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int minX = Math.floorMod(cp.getMinBlockX(), DungeonLayout.ROOM), minZ = Math.floorMod(cp.getMinBlockZ(), DungeonLayout.ROOM);
        for (int floor = DungeonLayout.LOWEST; floor <= DungeonLayout.HIGHEST; floor += DungeonLayout.DECK) {
            var architecture = new DungeonArchitecture(layout, roomX, floor, roomZ, legacyTerrain);
            architecture.paint(minX, minZ, minX + 15, minZ + 15,
                (u, y, v, state) -> chunk.setBlockState(pos.set(roomX * DungeonLayout.ROOM + u, y,
                    roomZ * DungeonLayout.ROOM + v), state, false));
        }
    }

    @Override public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {
        var cp = chunk.getPos();
        int roomX = Math.floorDiv(cp.getMinBlockX(), 64), roomZ = Math.floorDiv(cp.getMinBlockZ(), 64);
        var layout = new DungeonLayout(level.getSeed());
        var history = DungeonCourtHistory.of(level.getLevel());
        boolean legacyCourt = history.legacy(roomX, roomZ);
        boolean legacyTerrain = history.legacyTerrain(roomX, roomZ);
        var clip = new BoundingBox(cp.getMinBlockX(), DungeonLayout.LOWEST, cp.getMinBlockZ(),
            cp.getMaxBlockX(), DungeonLayout.HIGHEST + 14, cp.getMaxBlockZ());
        for (int floor = DungeonLayout.LOWEST; floor <= DungeonLayout.HIGHEST; floor += DungeonLayout.DECK) {
            if (!layout.vault(roomX, floor, roomZ)) continue;
            var center = new BlockPos(roomX * 64 + 32, floor, roomZ * 64 + 32);
            long seed = layout.courtSeed(center, legacyTerrain);
            var pieces = new StructurePiecesBuilder();
            if (legacyCourt)
                ExplorationSettlements.addPieces(level.getLevel().getStructureManager(), level.registryAccess(), pieces,
                    center, WorldStarts.Kind.STONE, true, 0, seed);
            else
                ExplorationSettlements.addUnderworksCourt(level.getLevel().getStructureManager(), level.registryAccess(), pieces,
                    center, seed, history.libraryRoom(roomX, roomZ, seed));
            var buildings = pieces.build().pieces();
            if (!legacyTerrain && !buildings.isEmpty()
                    && buildings.getFirst() instanceof PoolElementStructurePiece hall) {
                courtMarkers(center, hall.getRotation(), clip, (pos, block) -> level.setBlock(pos, block.defaultBlockState(), 2));
            }
            for (var piece : buildings) {
                if (piece.getBoundingBox().intersects(clip)) {
                    piece.postProcess(level, structures, this, RandomSource.create(seed ^ cp.toLong()), clip, cp, center);
                }
            }
            for (var piece : buildings) if (piece.getBoundingBox().intersects(clip))
                BlockConnections.joinPieces(level, piece.getBoundingBox(), clip);
        }
    }

    // The authored halls open west in template coordinates. Take the actual rotation from the
    // pool piece, even in a chunk where the building itself falls outside the decoration clip.
    static void courtMarkers(BlockPos center, Rotation rotation, BoundingBox clip,
                             BiConsumer<BlockPos, Block> sink) {
        for (var approach : Direction.Plane.HORIZONTAL) {
            var turn = approach == Direction.EAST ? Direction.NORTH
                : approach == Direction.WEST ? Direction.EAST : Direction.WEST;
            var junction = center.relative(rotation.rotate(approach), 22);
            var forward = rotation.rotate(turn);
            var across = forward.getClockWise();
            // A copper chevron at each intersection. On the far side both ways are equally short.
            for (int offset = -1; offset <= 1; offset++) {
                var tip = junction.relative(forward, 1 - Math.abs(offset)).relative(across, offset);
                if (clip.isInside(tip)) sink.accept(tip, Blocks.WAXED_CUT_COPPER);
            }
            var light = junction.relative(forward, -1);
            if (clip.isInside(light)) sink.accept(light, Blocks.OCHRE_FROGLIGHT);
        }
    }
}
