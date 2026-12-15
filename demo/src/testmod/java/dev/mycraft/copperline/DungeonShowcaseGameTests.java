package dev.mycraft.copperline;

import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public final class DungeonShowcaseGameTests {
    private DungeonShowcaseGameTests() {}

    @GameTest(template = "test_room", batch = "world_starts", timeoutTicks = 900)
    public static void sixCompleteDungeonPlotsResumeWithoutTouchingDrafts(GameTestHelper h) {
        var level = h.getLevel();
        var catalog = DungeonShowcase.entries(level);
        var names = catalog.stream().map(e -> e.template().getPath().replace("expedition/v1/", "")).collect(Collectors.toSet());
        h.assertTrue(names.equals(Set.of("bellfoundry_ring", "cinder_exchange", "counterweight_gallery", "lost_foundry", "relay_archive", "tide_pump")),
            "The dungeon wing should exhibit each of the six native Underworks courts once: " + names);

        var scope = new SurveyTrialGameTests.Scope(h, 912384);
        var first = scope.origin.atY(ProvingGroundSite.floor(level));
        int floor = first.getY();
        var chestAt = first.offset(2, 1, 2);
        var standAt = chestAt.south(64);
        scope.cover(chestAt, chestAt);
        scope.cover(standAt, standAt);
        var state = new ProvingGroundSite.State();
        var firstInstalled = catalog.get(2);
        var size = level.getStructureManager().get(firstInstalled.template()).orElseThrow().getSize();
        var firstPlot = new ProvingGroundSite.Plot(firstInstalled, first.south(128), size, 0, true);
        var edit = firstPlot.origin().offset(3, 1, 3);
        var restored = new AtomicReference<ProvingGroundSite.State>();
        var finished = new AtomicBoolean();
        var stand = EntityType.ARMOR_STAND.create(level);
        stand.setNoGravity(true);
        h.startSequence().thenWaitUntil(scope::ready).thenExecute(() -> {
            h.assertTrue(DungeonShowcase.installTasks(level, state, first, false).size() == 6 && state.plots().isEmpty(),
                "Room receipts must wait for physical placement");
            // A model village on a pre-upgrade save may have live builds which never received plot registrations.
            level.setBlockAndUpdate(chestAt, Blocks.CHEST.defaultBlockState());
            ((ChestBlockEntity)level.getBlockEntity(chestAt)).setItem(0, new ItemStack(Items.DIAMOND, 3));
            stand.moveTo(standAt.getX()+.5, standAt.getY(), standAt.getZ()+.5);
            h.assertTrue(level.addFreshEntity(stand), "Could not place the old armor stand on the second site");
            ProvingGroundSite.placePlot(level, firstPlot, floor);
            state.replace(firstPlot);
            level.setBlockAndUpdate(edit, Blocks.GOLD_BLOCK.defaultBlockState());
            restored.set(ProvingGroundSite.State.load(state.save(new CompoundTag(), level.registryAccess()), level.registryAccess()));
            var remaining = DungeonShowcase.installTasks(level, restored.get(), first, false);
            h.assertTrue(remaining.size() == 5, "Reloading the wing should build only the missing plots");
            ProvingGroundSite.queue(new ProvingGroundSite.Job("dungeon showcase regression", level, remaining, () -> finished.set(true)));
        }).thenWaitUntil(() -> h.assertTrue(finished.get(), "Waiting for the six room sites")).thenExecute(() -> {
            h.assertTrue(level.getBlockEntity(chestAt) instanceof ChestBlockEntity chest
                && chest.getItem(0).is(Items.DIAMOND) && chest.getItem(0).getCount() == 3, "Installing the wing erased a player's stocked chest");
            h.assertTrue(level.getEntity(stand.getUUID()) == stand, "Installing the wing removed a player's armor stand from a block-empty site");
            var afterReload = restored.get();
            h.assertTrue(afterReload.plots.size() == 6 && afterReload.plots.stream().noneMatch(p ->
                p.cell(floor).isInside(chestAt) || p.cell(floor).isInside(standAt)), "Occupied sites should be skipped and all six rooms should be placed");
            verifyRooms(h, afterReload, firstPlot, first, edit);
            stand.discard();
            level.removeBlock(chestAt, false);
            for (var plot : afterReload.plots()) ProvingGroundSite.wipe(level, plot.cell(floor), floor);
        }).thenSucceed();
    }

    private static void verifyRooms(GameTestHelper h, ProvingGroundSite.State afterReload, ProvingGroundSite.Plot firstPlot,
                                    BlockPos first, BlockPos edit) {
        var level = h.getLevel();
        int floor = first.getY();
        h.assertTrue(DungeonShowcase.installTasks(level, afterReload, first, false).isEmpty() && level.getBlockState(edit).is(Blocks.GOLD_BLOCK),
            "Another visit must preserve a player's physical room edit");
        for (var plot : afterReload.plots()) {
            // The installer releases its tickets as it moves on. Visit the whole room before checking all four corners.
            for (var chunk : ProvingGroundSite.chunks(plot.cell(floor))) level.getChunk(chunk.x, chunk.z);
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
    }
}
