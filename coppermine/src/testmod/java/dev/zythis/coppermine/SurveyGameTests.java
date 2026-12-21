package dev.zythis.coppermine;

import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;

import dev.zythis.coppermine.worldedit.server.WorldEditServerState;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Survey markers and the Schematic Table: recipes, linking, the framed box, the screen's actions and the showcase frame. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class SurveyGameTests {
    private SurveyGameTests() {}

    private static ItemStack craft(GameTestHelper h, List<ItemStack> items) {
        var level = h.getLevel();
        var input = CraftingInput.of(items.size(), 1, items);
        var recipes = level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, input, level);
        h.assertTrue(recipes.size() == 1, items + " should match exactly one recipe, matched " + recipes.size());
        return recipes.get(0).value().assemble(input, level.registryAccess());
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void markersAndTablesCraftCheaply(GameTestHelper h) {
        var markers = craft(h, List.of(new ItemStack(Items.STICK), new ItemStack(Items.LAPIS_LAZULI)));
        h.assertTrue(markers.is(SurveyContent.MARKER_ITEM.get()) && markers.getCount() == 4, "Lapis and a stick should make four markers, not " + markers);
        var table = craft(h, List.of(new ItemStack(Items.PAPER), new ItemStack(Items.CRAFTING_TABLE), new ItemStack(Items.LAPIS_LAZULI)));
        h.assertTrue(table.is(SurveyContent.TABLE_ITEM.get()), "A crafting table, paper and lapis should make a Schematic Table, not " + table);
        h.succeed();
    }

    /** Clears the lot above its floor, the test's barrier ceiling included, and stands markers at the corners of a rectangle at layer {@code y}. */
    private static List<BlockPos> corners(GameTestHelper h, int y) {
        var level = h.getLevel();
        for (var pos : BlockPos.betweenClosed(h.absolutePos(new BlockPos(1, y, 1)), h.absolutePos(new BlockPos(16, y + 24, 16))))
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        var out = List.of(h.absolutePos(new BlockPos(2, y, 2)), h.absolutePos(new BlockPos(9, y, 2)),
            h.absolutePos(new BlockPos(9, y, 7)), h.absolutePos(new BlockPos(2, y, 7)));
        for (var pos : out) level.setBlockAndUpdate(pos, SurveyContent.MARKER.get().defaultBlockState());
        return out;
    }

    private static SurveyContent.MarkerEntity marker(ServerLevel level, BlockPos pos) {
        return (SurveyContent.MarkerEntity) level.getBlockEntity(pos);
    }

    @GameTest(template = "works_lot", timeoutTicks = 40)
    public static void linkedMarkersFrameTheBoxBetweenThem(GameTestHelper h) {
        var level = h.getLevel();
        var m = corners(h, 4);
        h.assertTrue(SurveyContent.survey(level, m.get(0)).box() == null, "A lone marker frames nothing");
        // Two opposite corners each link to their two neighbours in line: one ring of four.
        h.assertTrue(SurveyContent.linkAligned(level, m.get(0)) == 2, "The first corner should link to its two neighbours");
        h.assertTrue(SurveyContent.linkAligned(level, m.get(2)) == 2, "The opposite corner should link to its two neighbours");
        h.assertTrue(SurveyContent.linkAligned(level, m.get(0)) == 0, "Linking again should add nothing");
        h.assertTrue(SurveyContent.group(level, m.get(1)).size() == 4, "All four should be one group");
        // One link per axis: a fifth marker in line with a framed corner cannot pull it out of its ring.
        var stray = m.get(1).east(4);
        level.setBlockAndUpdate(stray, SurveyContent.MARKER.get().defaultBlockState());
        h.assertTrue(SurveyContent.linkAligned(level, stray) == 0 && SurveyContent.group(level, m.get(1)).size() == 4,
            "A marker already linked along an axis should take no second link there");
        level.removeBlock(stray, false);

        SurveyContent.apply(level, m.get(3), "village/homes/qa_test", 2, 5, false);
        for (var pos : m) h.assertTrue(marker(level, pos).name().equals("village/homes/qa_test") && marker(level, pos).height() == 5,
            "Settings should reach every marker of the group");
        var survey = SurveyContent.survey(level, m.get(1));
        int base = m.get(0).getY();
        var expected = new BoundingBox(m.get(0).getX() + 1, base - 2, m.get(0).getZ() + 1, m.get(2).getX() - 1, base + 4, m.get(2).getZ() - 1);
        h.assertTrue(expected.equals(survey.box()), "The box should lie strictly between the markers, from Down below to Height up: " + survey.box());

        // Auto height reaches the tallest block inside, and markers never count.
        SurveyContent.apply(level, m.get(0), "village/homes/qa_test", 0, 5, true);
        level.setBlockAndUpdate(new BlockPos(expected.minX() + 2, base + 7, expected.minZ() + 1), Blocks.STONE.defaultBlockState());
        var auto = SurveyContent.survey(level, m.get(0)).box();
        h.assertTrue(auto != null && auto.minY() == base && auto.maxY() == base + 7, "Auto height should reach the stone at " + (base + 7) + ": " + auto);
        h.assertTrue(SurveyContent.apply(level, m.get(0), "", 999, -3, false) == 4 && marker(level, m.get(2)).down() == SurveyContent.MAX_DOWN
            && marker(level, m.get(2)).height() == 0, "Settings should be clamped");

        // Breaking a marker unlinks it; the three left still span both axes.
        level.destroyBlock(m.get(0), false);
        h.assertTrue(!marker(level, m.get(1)).links().contains(m.get(0)) && !marker(level, m.get(3)).links().contains(m.get(0)),
            "A broken marker should leave no links behind");
        h.assertTrue(SurveyContent.group(level, m.get(2)).size() == 3 && SurveyContent.survey(level, m.get(2)).box() != null,
            "Three markers in an L still frame a box");
        SurveyContent.unlink(level, marker(level, m.get(2)));
        h.assertTrue(SurveyContent.group(level, m.get(1)).size() == 1 && SurveyContent.survey(level, m.get(1)).box() == null,
            "Unlinking the elbow should leave two lone markers");
        h.succeed();
    }

    @GameTest(template = "works_lot", timeoutTicks = 40)
    public static void tableNamesSelectsAndGuardsItsBox(GameTestHelper h) {
        var level = h.getLevel();
        var m = corners(h, 4);
        SurveyContent.linkAligned(level, m.get(0));
        SurveyContent.linkAligned(level, m.get(2));
        var tablePos = h.absolutePos(new BlockPos(5, 4, 11));
        level.setBlockAndUpdate(tablePos, SurveyContent.TABLE.get().defaultBlockState());
        var table = (SurveyContent.TableEntity) level.getBlockEntity(tablePos);
        h.assertTrue(table.linkNearest() && table.anchor() != null && SurveyContent.group(level, table.anchor()).size() == 4,
            "A placed table should frame the nearest marker group");

        var p = CopperlineGameTests.actor(level, new GameProfile(UUID.randomUUID(), "Surveyor"));
        p.setPos(tablePos.getX() + 0.5, tablePos.getY(), tablePos.getZ() + 2.5);
        h.assertTrue(SurveyContent.act(p, tablePos, "save", "Bad Name!", 1, 4, false).startsWith("Names are template ids"), "A bad name should be refused");
        h.assertTrue(SurveyContent.act(p, tablePos, "export", "", 1, 4, false).startsWith("Name the schematic"), "Exporting needs a name");
        h.assertTrue(SurveyContent.act(p, tablePos, "save", "village/homes/qa_test", 1, 4, false).equals("Saved."), "Saving should work");
        for (var pos : m) h.assertTrue(marker(level, pos).name().equals("village/homes/qa_test") && marker(level, pos).down() == 1,
            "The table's fields should reach every marker");
        h.assertTrue(SurveyContent.templateId("village/homes/qa_test").orElseThrow().equals(Copperline.id("village/homes/qa_test")),
            "A bare name should take Copperline's namespace");

        h.assertTrue(SurveyContent.act(p, tablePos, "select", "village/homes/qa_test", 1, 4, false).startsWith("Selected"), "Select should work");
        var box = SurveyContent.survey(level, m.get(0)).box();
        var cuboid = WorldEditServerState.getSelections().getOrCreate(p.getUUID()).getCuboid();
        h.assertTrue(new BlockPos(box.minX(), box.minY(), box.minZ()).equals(cuboid.getPos1())
            && new BlockPos(box.maxX(), box.maxY(), box.maxZ()).equals(cuboid.getPos2()), "Select should make the framed box the WorldEdit selection");
        h.assertTrue(SurveyContent.act(p, tablePos, "rebuild", "village/homes/qa_test", 1, 4, false).startsWith("Only showcase plots"),
            "Rebuild belongs to showcase plots");

        p.setPos(tablePos.getX() + 0.5, tablePos.getY(), tablePos.getZ() + 30.5);
        h.assertTrue(SurveyContent.act(p, tablePos, "save", "village/homes/far", 1, 4, false).isEmpty()
            && marker(level, m.get(0)).name().equals("village/homes/qa_test"), "A player out of reach should change nothing");
        p.discard();
        h.succeed();
    }

    @GameTest(template = "works_lot", timeoutTicks = 100)
    public static void showcasePlotsStandInsideLinkedMarkers(GameTestHelper h) {
        var level = h.getLevel();
        var server = level.getServer();
        var entries = ProvingGroundSite.catalog(server);
        var entry = entries.stream().filter(e -> e.group().equals("homes"))
            .min(java.util.Comparator.comparingInt(e -> {
                var size = server.getStructureManager().get(e.template()).orElseThrow().getSize();
                return size.getX() * size.getZ();
            })).orElseThrow();
        var size = server.getStructureManager().get(entry.template()).orElseThrow().getSize();
        int floor = h.absolutePos(new BlockPos(0, 3, 0)).getY();
        int offset = ProvingGroundSite.offsets(server, entries).get(entry.template());
        var corner = h.absolutePos(new BlockPos(4, 0, 4));
        var plot = new ProvingGroundSite.Plot(entry, new BlockPos(corner.getX(), floor + offset, corner.getZ()), size, offset);
        ProvingGroundSite.placePlot(level, plot, floor);

        var survey = SurveyContent.survey(level, plot.marker(floor));
        h.assertTrue(survey.markers().size() == 4, "A plot should stand inside four linked markers, found " + survey.markers().size());
        h.assertTrue(plot.box().equals(survey.box()), "The markers should frame exactly the template box: " + survey.box() + " vs " + plot.box());
        h.assertTrue(survey.name().equals(entry.template().toString()) && !survey.auto(), "The markers should carry the template id and a fixed height");
        h.assertTrue(level.getBlockEntity(plot.table(floor)) instanceof SurveyContent.TableEntity table && plot.marker(floor).equals(table.anchor()),
            "The plot's table should frame its markers");
        // A rebuild replaces the frame rather than linking a second ring to the first.
        ProvingGroundSite.placePlot(level, plot, floor);
        var again = SurveyContent.survey(level, plot.marker(floor));
        h.assertTrue(again.markers().size() == 4 && plot.box().equals(again.box()), "A rebuilt plot should have one ring of four markers");
        for (var pos : again.markers()) h.assertTrue(marker(level, pos).links().size() == 2, "Each marker of a ring links to its two neighbours");
        h.succeed();
    }
}
