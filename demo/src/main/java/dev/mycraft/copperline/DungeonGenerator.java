package dev.mycraft.copperline;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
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

    public DungeonGenerator(FlatLevelGeneratorSettings settings) { super(settings); }
    @Override protected MapCodec<DungeonGenerator> codec() { return CODEC; }

    @Override public void buildSurface(WorldGenRegion region, StructureManager structures, RandomState random, ChunkAccess chunk) {
        var cp = chunk.getPos();
        int roomX = Math.floorDiv(cp.getMinBlockX(), DungeonLayout.ROOM);
        int roomZ = Math.floorDiv(cp.getMinBlockZ(), DungeonLayout.ROOM);
        var layout = new DungeonLayout(region.getSeed());
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int minX = Math.floorMod(cp.getMinBlockX(), DungeonLayout.ROOM), minZ = Math.floorMod(cp.getMinBlockZ(), DungeonLayout.ROOM);
        for (int floor = DungeonLayout.LOWEST; floor <= DungeonLayout.HIGHEST; floor += DungeonLayout.DECK) {
            var architecture = new DungeonArchitecture(layout, roomX, floor, roomZ);
            architecture.paint(minX, minZ, minX + 15, minZ + 15,
                (u, y, v, state) -> chunk.setBlockState(pos.set(roomX * DungeonLayout.ROOM + u, y,
                    roomZ * DungeonLayout.ROOM + v), state, false));
        }
    }

    @Override public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {
        var cp = chunk.getPos();
        int roomX = Math.floorDiv(cp.getMinBlockX(), 64), roomZ = Math.floorDiv(cp.getMinBlockZ(), 64);
        var layout = new DungeonLayout(level.getSeed());
        boolean legacyCourt = DungeonCourtHistory.of(level.getLevel()).legacy(roomX, roomZ);
        var clip = new BoundingBox(cp.getMinBlockX(), DungeonLayout.LOWEST, cp.getMinBlockZ(),
            cp.getMaxBlockX(), DungeonLayout.HIGHEST + 14, cp.getMaxBlockZ());
        for (int floor = DungeonLayout.LOWEST; floor <= DungeonLayout.HIGHEST; floor += DungeonLayout.DECK) {
            if (!layout.vault(roomX, floor, roomZ)) continue;
            var center = new BlockPos(roomX * 64 + 32, floor, roomZ * 64 + 32);
            long seed = level.getSeed() ^ center.asLong();
            var pieces = new StructurePiecesBuilder();
            if (legacyCourt)
                ExplorationSettlements.addPieces(level.getLevel().getStructureManager(), level.registryAccess(), pieces,
                    center, WorldStarts.Kind.STONE, true, 0, seed);
            else
                ExplorationSettlements.addUnderworksCourt(level.getLevel().getStructureManager(), level.registryAccess(), pieces, center, seed);
            for (var piece : pieces.build().pieces()) {
                if (piece.getBoundingBox().intersects(clip)) {
                    piece.postProcess(level, structures, this, RandomSource.create(seed ^ cp.toLong()), clip, cp, center);
                }
            }
        }
    }
}
