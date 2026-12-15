package dev.mycraft.copperline;

import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public final class DungeonShowcaseGameTests {
    private DungeonShowcaseGameTests() {}

    @GameTest(template = "test_room", batch = "world_starts", timeoutTicks = 180)
    public static void sixCompleteDungeonPlotsResumeWithoutTouchingDrafts(GameTestHelper h) {
        var level = h.getLevel();
        var catalog = DungeonShowcase.entries(level);
        var names = catalog.stream().map(e -> e.template().getPath().replace("expedition/v1/", "")).collect(Collectors.toSet());
        h.assertTrue(names.equals(Set.of("bellfoundry_ring", "cinder_exchange", "counterweight_gallery", "lost_foundry", "relay_archive", "tide_pump")),
            "The dungeon wing should exhibit each of the six native Underworks courts once: " + names);

        var first = h.absolutePos(BlockPos.ZERO).offset(912384, 0, 912384).atY(192);
        int floor = first.getY();
        var state = new ProvingGroundSite.State();
        var pending = DungeonShowcase.installTasks(level, state, first, false);
        h.assertTrue(pending.size() == 6 && state.plots().isEmpty(), "Room receipts must wait for physical placement");
        // Install one plot, make an edit and reload the saved receipts halfway through the build.
        pending.getFirst().work().run();
        var firstPlot = state.plots().getFirst();
        var edit = firstPlot.origin().offset(3, 1, 3);
        level.setBlockAndUpdate(edit, Blocks.GOLD_BLOCK.defaultBlockState());
        var afterReload = ProvingGroundSite.State.load(state.save(new CompoundTag(), level.registryAccess()), level.registryAccess());
        var remaining = DungeonShowcase.installTasks(level, afterReload, first, false);
        h.assertTrue(remaining.size() == 5, "Reloading the wing should build only the missing plots");
        remaining.forEach(task -> task.work().run());
        h.assertTrue(DungeonShowcase.installTasks(level, afterReload, first, false).isEmpty() && level.getBlockState(edit).is(Blocks.GOLD_BLOCK),
            "Another visit must preserve a player's physical room edit");
        for (var plot : afterReload.plots()) {
            var nativeRoom = level.getStructureManager().get(plot.template()).orElseThrow();
            h.assertTrue(plot.dungeon() && plot.westFront() && nativeRoom.getSize().equals(plot.size()), "Wrong room size or entrance for " + plot.template());
            var seal = nativeRoom.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), ExpeditionContent.VAULT.get()).getFirst();
            var sealAt = plot.origin().offset(seal.pos());
            h.assertTrue(level.getBlockState(sealAt).equals(seal.state()) && level.getBlockEntity(sealAt) instanceof SurveyVaultEntity vault
                && vault.definition() != null, "Missing oriented encounter seal in " + plot.template());
            h.assertTrue(level.getBlockEntity(plot.table(floor)) instanceof SurveyContent.TableEntity table && plot.marker(floor).equals(table.anchor()),
                "The Schematic Table should be linked to its own room");
            var frame = SurveyContent.survey(level, plot.marker(floor));
            h.assertTrue(frame.markers().size() == 4 && plot.box().equals(frame.box()), "The survey frame clipped " + plot.template() + ": " + frame.box());
            h.assertTrue(!plot.box().isInside(plot.lectern(floor)) && !plot.box().isInside(plot.table(floor)) && !plot.box().isInside(plot.sign(floor)),
                "An authoring fixture leaked inside the editable room");
            for (var other : afterReload.plots()) if (other != plot)
                h.assertTrue(!plot.cell(floor).inflatedBy(8).intersects(other.cell(floor)), "Two working areas overlap");
        }
        // Before this wing existed a published copy could have been catalogued as 'other'.
        var old = new ProvingGroundSite.State();
        var entry = firstPlot.entry();
        old.replace(new ProvingGroundSite.Plot(new ProvingGroundSite.Entry(entry.template(), "other", entry.pools(), entry.title()),
            firstPlot.origin(), firstPlot.size(), firstPlot.offset()));
        h.assertTrue(DungeonShowcase.installTasks(level, old, first, false).size() == 5, "An old exhibit was scheduled for replacement");
        var adopted = old.plot(entry.template()).orElseThrow();
        h.assertTrue(adopted.dungeon() && !adopted.westFront() && adopted.origin().equals(firstPlot.origin()),
            "The migrated room should keep its original table position");
        h.succeed();
    }
}
