package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class VillageGroundGameTests {
    /** Vanilla pieces that start at floor level carve their air padding into the deck. Every world's villages must refill it. */
    @GameTest(template = "test_room", timeoutTicks = 400)
    public static void everySurveyVillageKeepsAnUnbrokenGroundLayer(GameTestHelper h) {
        var level = h.getLevel();
        for (var kind : new WorldStarts.Kind[] {WorldStarts.Kind.SKY, WorldStarts.Kind.OCEAN, WorldStarts.Kind.STONE})
            for (int size = 0; size <= 2; size += 2) {
                var floor = new BlockPos(-700000 + size * 512, 200, -700000 + kind.ordinal() * 1024);
                var site = new ExplorationSites.Site(ExplorationSites.Type.VILLAGE, floor, size, 672941L, kind,
                    new SurveyTerrainProfile(SurveyTerrainProfile.Form.RIDGE, 14, 2));
                var builder = new StructurePiecesBuilder();
                SurveyStructure.compose(level.getStructureManager(), level.registryAccess(), builder, site);
                var pieces = builder.build().pieces();
                var footprint = pieces.stream().filter(p -> p instanceof SurveyFoundationPiece).findFirst()
                    .orElseThrow(() -> new AssertionError(kind + " village has no ground pass")).getBoundingBox();
                var bounds = BoundingBox.encapsulatingBoxes(pieces.stream().map(p -> p.getBoundingBox()).toList()).orElseThrow();
                for (int cx = bounds.minX() >> 4; cx <= bounds.maxX() >> 4; cx++)
                    for (int cz = bounds.minZ() >> 4; cz <= bounds.maxZ() >> 4; cz++) {
                        level.getChunk(cx, cz);
                        var pos = new ChunkPos(cx, cz);
                        var clip = new BoundingBox(pos.getMinBlockX(), bounds.minY(), pos.getMinBlockZ(),
                            pos.getMaxBlockX(), bounds.maxY(), pos.getMaxBlockZ());
                        for (var piece : pieces)
                            if (piece.getBoundingBox().intersects(clip))
                                piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(),
                                    RandomSource.create(pos.toLong()), clip, pos, BlockPos.ZERO);
                    }
                int holes = 0;
                BlockPos first = null;
                for (int x = footprint.minX(); x <= footprint.maxX(); x++)
                    for (int z = footprint.minZ(); z <= footprint.maxZ(); z++) {
                        var at = new BlockPos(x, floor.getY(), z);
                        if (level.getBlockState(at).isAir()) { holes++; if (first == null) first = at; }
                    }
                for (int x = bounds.minX(); x <= bounds.maxX(); x++)
                    for (int z = bounds.minZ(); z <= bounds.maxZ(); z++)
                        for (int y = bounds.minY(); y <= bounds.maxY(); y++) {
                            var at = new BlockPos(x, y, z);
                            if (!level.getBlockState(at).isAir()) level.setBlock(at, Blocks.AIR.defaultBlockState(), 2 | 16);
                        }
                h.assertTrue(holes == 0, kind + " size " + size + " village left " + holes + " holes in its ground, first at " + first);
            }
        h.succeed();
    }
}
