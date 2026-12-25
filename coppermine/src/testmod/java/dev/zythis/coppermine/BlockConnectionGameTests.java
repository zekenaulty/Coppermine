package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Fences, glass panes and iron bars in generated buildings join what they should (#573). */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class BlockConnectionGameTests {
    /** Fences, panes and bars whose saved sides differ from what the game would give them where they stand. */
    static List<String> stale(ServerLevel level, BoundingBox box) {
        var out = new ArrayList<String>();
        for (var pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            var state = level.getBlockState(pos);
            if (!BlockConnections.joins(state)) continue;
            var right = Block.updateFromNeighbourShapes(state, level, pos);
            if (right != state) out.add(pos.toShortString() + " " + state + " should be " + right);
        }
        return out;
    }

    private static void clear(ServerLevel level, BoundingBox box) {
        for (var pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()))
            if (!level.getBlockState(pos).isAir()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16);
    }

    @GameTest(template = "test_room", timeoutTicks = 1200, batch = "block_connections")
    public static void everySurveySiteBuildsJoinedFencesAndPanes(GameTestHelper h) {
        var level = h.getLevel();
        var problems = new ArrayList<String>();
        int row = 0;
        for (var kind : List.of(WorldStarts.Kind.SKY, WorldStarts.Kind.OCEAN, WorldStarts.Kind.STONE))
            for (var type : List.of(ExplorationSites.Type.VILLAGE, ExplorationSites.Type.DUNGEON)) {
                // The largest village has every kind of seam; a small dungeon already meets the stone world's rock.
                int size = type == ExplorationSites.Type.VILLAGE ? 2 : 0;
                var floor = new BlockPos(30_000 + 640 * row++, 100, 40_000);
                var site = new ExplorationSites.Site(type, floor, size, 672941L + row, kind,
                    new SurveyTerrainProfile(SurveyTerrainProfile.Form.RIDGE, 14, 2));
                var builder = new StructurePiecesBuilder();
                SurveyStructure.compose(level.getStructureManager(), level.registryAccess(), builder, site);
                var pieces = builder.build().pieces();
                var box = BoundingBox.encapsulatingBoxes(pieces.stream().map(p -> p.getBoundingBox()).toList()).orElseThrow();
                for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) {
                    level.getChunk(cx, cz);
                    var pos = new ChunkPos(cx, cz);
                    var clip = new BoundingBox(pos.getMinBlockX(), box.minY(), pos.getMinBlockZ(), pos.getMaxBlockX(), box.maxY(), pos.getMaxBlockZ());
                    for (var piece : pieces) if (piece.getBoundingBox().intersects(clip))
                        piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), RandomSource.create(pos.toLong()), clip, pos, BlockPos.ZERO);
                }
                var bad = stale(level, box);
                if (!bad.isEmpty()) problems.add(kind + " " + type + " " + size + ": " + bad.size() + ", first " + bad.getFirst());
                clear(level, box);
            }
        h.assertTrue(problems.isEmpty(), "unjoined fences or panes: " + problems);
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 1200, batch = "block_connections")
    public static void arenaBarsJoin(GameTestHelper h) {
        var level = h.getLevel();
        var at = new BlockPos(30_000, 100, 44_000);
        MonsterArenaSite.build(level, at);
        var arena = new BoundingBox(at.getX() - 30, at.getY() - 3, at.getZ() - 30, at.getX() + 30, at.getY() + 24, at.getZ() + 30);
        var bad = stale(level, arena);
        clear(level, arena);
        h.assertTrue(bad.isEmpty(), "arena bars: " + bad.size() + " " + bad.stream().limit(3).toList());
        h.succeed();
    }

    /**
     * Every building the mod ships, whichever script or export made it. Two fences or two panes side by side always
     * join, and neither joins open air, so this doesn't rely on the code under test.
     */
    @GameTest(template = "test_room", timeoutTicks = 400, batch = "block_connections")
    public static void everyShippedTemplateLoadsJoined(GameTestHelper h) {
        var level = h.getLevel();
        var problems = new TreeMap<String, Integer>();
        int checked = 0;
        for (var id : level.getStructureManager().listTemplates().filter(i -> i.getNamespace().equals("coppermine")).toList()) {
            var template = level.getStructureManager().get(id).orElseThrow();
            for (var palette : ((dev.zythis.coppermine.mixin.TemplatePalettes) template).coppermine$palettes()) {
                Map<BlockPos, BlockState> cells = new HashMap<>();
                for (var block : palette.blocks()) cells.put(block.pos(), block.state());
                for (var cell : cells.entrySet()) {
                    var state = cell.getValue();
                    if (!BlockConnections.joins(state)) continue;
                    checked++;
                    for (var side : Direction.Plane.HORIZONTAL) {
                        var other = cells.get(cell.getKey().relative(side));
                        if (other == null) continue;
                        boolean join = state.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side));
                        boolean pair = state.is(BlockTags.WOODEN_FENCES) ? other.is(BlockTags.WOODEN_FENCES)
                            : state.getBlock() instanceof IronBarsBlock && other.getBlock() instanceof IronBarsBlock;
                        if (pair && !join || other.isAir() && join) problems.merge(id.toString(), 1, Integer::sum);
                    }
                }
            }
        }
        h.assertTrue(checked > 10_000, "only " + checked + " fences and panes were found in the shipped templates");
        h.assertTrue(problems.isEmpty(), "shipped templates with unjoined fences or panes: " + problems);
        // The Proving Ground reads the file as stored; a plot that only joins its fences must not read as an owner's edit.
        var commons = Copperline.id("landfall/commons");
        var edits = ProvingGroundTemplates.diff(level, ProvingGroundTemplates.shipped(level.getServer(), commons).orElseThrow(),
            level.getStructureManager().get(commons).orElseThrow(), BlockPos.ZERO);
        h.assertTrue(edits.isEmpty(), "joined fences read as edits: " + edits.stream().limit(3).toList());
        h.succeed();
    }
}
