package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import com.mojang.authlib.GameProfile;

import dev.zythis.coppermine.worldedit.common.WorldEditItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The Proving Ground: its gate, separate inventory, showcase plots, export round trip, live templates and guides. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ProvingGroundGameTests {
    private ProvingGroundGameTests() {}

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void provingGateCraftsFromDirtAndGlass(GameTestHelper h) {
        var level = h.getLevel();
        var input = CraftingInput.of(2, 1, List.of(new ItemStack(Items.GLASS), new ItemStack(Items.DIRT)));
        var recipes = level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, input, level);
        h.assertTrue(recipes.size() == 1, "Dirt and glass should match exactly one recipe, matched " + recipes.size());
        var result = recipes.get(0).value().assemble(input, level.registryAccess());
        h.assertTrue(result.is(ProvingGround.GATE_ITEM.get()), "Dirt and glass should craft a Proving Gate, not " + result);
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void provingGroundKeepsItsOwnInventoryAndGameMode(GameTestHelper h) {
        var level = h.getLevel();
        var p = CopperlineGameTests.actor(level, new GameProfile(UUID.randomUUID(), "ProvingVisitor"));
        p.setGameMode(GameType.SURVIVAL);
        p.getInventory().add(new ItemStack(Items.IRON_INGOT, 7));
        p.getEnderChestInventory().setItem(0, new ItemStack(Items.DIAMOND, 2));
        // This test server has no Proving Ground dimension: entering must refuse and leave everything alone.
        if (level.getServer().getLevel(ProvingGround.DIMENSION) == null)
            h.assertTrue(!ProvingGround.enter(p) && p.getInventory().countItem(Items.IRON_INGOT) == 7, "Entering a missing dimension changed the player");
        ProvingGround.arrive(p);
        h.assertTrue(p.isCreative(), "Inside, the visitor should be in Creative");
        h.assertTrue(p.getInventory().countItem(Items.IRON_INGOT) == 0, "The survival inventory should stay outside");
        h.assertTrue(p.getEnderChestInventory().isEmpty(), "The survival ender chest should stay outside");
        h.assertTrue(p.getInventory().countItem(WorldEditItems.WORLDEDIT_WAND.get()) == 1, "The kit should hold a WorldEdit Wand");
        h.assertTrue(p.getInventory().countItem(Items.WRITTEN_BOOK) == 6, "The kit should hold the six guides");
        h.assertTrue(p.getInventory().countItem(SurveyContent.MARKER_ITEM.get()) == 8 && p.getInventory().countItem(SurveyContent.TABLE_ITEM.get()) == 1,
            "The kit should hold survey markers and a Schematic Table");
        h.assertTrue(p.getInventory().countItem(ProvingGround.GATE_ITEM.get()) == 1, "The kit should hold a Proving Gate");
        p.getInventory().add(new ItemStack(Items.BEDROCK, 3));
        ProvingGround.depart(p);
        h.assertTrue(p.gameMode.getGameModeForPlayer() == GameType.SURVIVAL, "Leaving should restore Survival");
        h.assertTrue(p.getInventory().countItem(Items.IRON_INGOT) == 7 && p.getEnderChestInventory().getItem(0).is(Items.DIAMOND),
            "Leaving should give back the survival inventory and ender chest");
        h.assertTrue(p.getInventory().countItem(Items.BEDROCK) == 0 && p.getInventory().countItem(WorldEditItems.WORLDEDIT_WAND.get()) == 0,
            "Creative items must not leave the Proving Ground");
        ProvingGround.arrive(p);
        h.assertTrue(p.getInventory().countItem(Items.BEDROCK) == 3 && p.getInventory().countItem(Items.WRITTEN_BOOK) == 6,
            "Coming back should return the Proving Ground inventory, without a second kit");
        // A visitor who dies inside respawns outside: reconciling there restores the survival side.
        ProvingGround.reconcile(p);
        h.assertTrue(p.gameMode.getGameModeForPlayer() == GameType.SURVIVAL && p.getInventory().countItem(Items.IRON_INGOT) == 7,
            "Being outside with the inside flag set should restore the survival side");
        p.discard();
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void showcaseHoldsEveryVillageBuildingApart(GameTestHelper h) {
        var server = h.getLevel().getServer();
        var entries = ProvingGroundSite.catalog(server);
        var ids = entries.stream().map(ProvingGroundSite.Entry::template).toList();
        h.assertTrue(new HashSet<>(ids).size() == ids.size(), "The showcase lists a building twice");
        var pools = server.registryAccess().registryOrThrow(Registries.TEMPLATE_POOL);
        for (var group : ProvingGroundSite.GROUPS) {
            var pool = pools.get(Copperline.id("expedition/v1/" + group));
            h.assertTrue(pool != null, "Missing pool expedition/v1/" + group);
            for (var element : pool.getShuffledTemplates(net.minecraft.util.RandomSource.create(1)))
                ProvingGroundSite.template(element).ifPresent(id -> h.assertTrue(ids.contains(id), "The showcase misses " + id + " from " + group));
        }
        for (var plan : VillageSchematics.plans())
            h.assertTrue(ids.contains(plan.template()) != plan.id().startsWith("dungeon"),
                (plan.id().startsWith("dungeon") ? "The showcase should leave out " : "The showcase misses ") + plan.template());
        for (var element : pools.get(Copperline.id("expedition/v1/dungeons")).getShuffledTemplates(net.minecraft.util.RandomSource.create(1)))
            ProvingGroundSite.template(element).ifPresent(id -> h.assertTrue(!ids.contains(id), "Dungeons wait for their own proving ground: " + id));
        for (var piece : ProvingGroundSite.PIECES) h.assertTrue(ids.contains(ResourceLocation.parse(piece)), "The showcase misses " + piece);

        var offsets = ProvingGroundSite.offsets(server, entries);
        var plots = ProvingGroundSite.layout(server.getStructureManager(), entries, offsets, 0);
        h.assertTrue(plots.size() == entries.size(), "Every building should get a plot");
        for (var plot : plots) {
            h.assertTrue(Math.abs(plot.offset()) <= 4, plot.template() + " sits " + plot.offset() + " from the ground");
            h.assertTrue(plot.cell(0).minZ() > ProvingGroundSite.HALL_Z + 8, plot.template() + " reaches the Drafting Hall");
        }
        for (int i = 0; i < plots.size(); i++) for (int j = i + 1; j < plots.size(); j++) {
            var a = plots.get(i).cell(0);
            var b = plots.get(j).cell(0);
            h.assertTrue(!a.inflatedBy(6).intersects(b), plots.get(i).template() + " stands too close to " + plots.get(j).template());
        }
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void provingGroundVillageIsTheLargestAndFitsItsSquare(GameTestHelper h) {
        var level = h.getLevel();
        for (var style : ProvingGroundSite.STYLES) for (int n = 0; n < 3; n++) {
            long seed = ProvingGroundSite.DEFAULT_SEED + 104729L * n;
            var pieces = ProvingGroundSite.village(level, 0, style, seed);
            var box = BoundingBox.encapsulatingBoxes(pieces.stream().map(StructurePiece::getBoundingBox).toList()).orElseThrow();
            h.assertTrue(box.minX() > -ProvingGroundSite.VILLAGE_CLEAR + 2 && box.maxX() < ProvingGroundSite.VILLAGE_CLEAR - 2
                && box.minZ() > -ProvingGroundSite.VILLAGE_CLEAR + 2 && box.maxZ() < ProvingGroundSite.VILLAGE_CLEAR - 2,
                "The " + style + " village " + seed + " spreads past the cleared square: " + box);
            h.assertTrue(box.maxZ() < ProvingGroundSite.HALL_Z - 10, "The village reaches the Drafting Hall: " + box);
            h.assertTrue(box.maxY() < ProvingGroundSite.CLEAR_HEIGHT, "The village is taller than a rebuild clears: " + box);
            h.assertTrue(pieces.size() > 60, "A largest village should have many pieces, had " + pieces.size());
        }
        h.succeed();
    }

    @GameTest(template = "works_lot", timeoutTicks = 100)
    public static void showcasePlotExportsUnchangedUntilEdited(GameTestHelper h) {
        var level = h.getLevel();
        var server = level.getServer();
        var entries = ProvingGroundSite.catalog(server);
        var offsets = ProvingGroundSite.offsets(server, entries);
        // The smallest house: its plot, markers and ledger fit inside the lot.
        var entry = entries.stream().filter(e -> e.group().equals("homes"))
            .min(java.util.Comparator.comparingInt(e -> {
                var size = server.getStructureManager().get(e.template()).orElseThrow().getSize();
                return size.getX() * size.getZ();
            })).orElseThrow();
        var size = server.getStructureManager().get(entry.template()).orElseThrow().getSize();
        int floor = h.absolutePos(new BlockPos(0, 3, 0)).getY();
        int offset = offsets.get(entry.template());
        var corner = h.absolutePos(new BlockPos(4, 0, 4));
        var plot = new ProvingGroundSite.Plot(entry, new BlockPos(corner.getX(), floor + offset, corner.getZ()), size, offset);
        h.assertTrue(size.getX() + 7 <= 24 && size.getZ() + 11 <= 28, "The smallest house does not fit the test lot: " + size);
        ProvingGroundSite.placePlot(level, plot, floor);

        var box = plot.box();
        for (int[] c : new int[][] {{box.minX() - 1, box.minZ() - 1}, {box.maxX() + 1, box.minZ() - 1}, {box.minX() - 1, box.maxZ() + 1}, {box.maxX() + 1, box.maxZ() + 1}})
            h.assertTrue(level.getBlockState(new BlockPos(c[0], floor + 1, c[1])).is(SurveyContent.MARKER.get()), "A survey marker is missing at " + c[0] + " " + c[1]);
        h.assertTrue(level.getBlockEntity(plot.lectern(floor)) instanceof LecternBlockEntity lectern && lectern.hasBook()
            && lectern.getBook().get(DataComponents.WRITABLE_BOOK_CONTENT).pages().get(0).raw().contains(entry.template().toString()),
            "The plot's ledger should name its template");

        var shipped = ProvingGroundTemplates.shipped(server, entry.template()).orElseThrow();
        var captured = ProvingGroundTemplates.capture(level, plot.origin(), plot.size(), shipped, BlockPos.ZERO, floor, "test");
        var diff = ProvingGroundTemplates.diff(level, shipped, captured, BlockPos.ZERO);
        h.assertTrue(diff.isEmpty(), "An untouched plot should export as shipped, but " + diff.size() + " differ: " + diff.stream().limit(5).toList());

        level.setBlock(plot.origin().offset(0, size.getY() - 1, 0), Blocks.GOLD_BLOCK.defaultBlockState(), 3);
        var edited = ProvingGroundTemplates.capture(level, plot.origin(), plot.size(), shipped, BlockPos.ZERO, floor, "test");
        var changes = ProvingGroundTemplates.diff(level, shipped, edited, BlockPos.ZERO);
        h.assertTrue(changes.size() == 1 && changes.get(0).contains("minecraft:gold_block"), "The one edit should be the whole diff: " + changes);
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void liveTemplatesReplaceTheShippedOneUntilReverted(GameTestHelper h) {
        var level = h.getLevel();
        var server = level.getServer();
        var id = Copperline.id("qa_probe");
        var manager = server.getStructureManager();
        h.assertTrue(manager.get(id).orElseThrow().getSize().getX() == 3, "The shipped probe is 3 wide");
        var replacement = new net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate();
        replacement.fillFromWorld(level, h.absolutePos(BlockPos.ZERO), new net.minecraft.core.Vec3i(5, 2, 4), false, null);
        try {
            ProvingGroundTemplates.publish(server, id, replacement.save(new CompoundTag()));
            h.assertTrue(manager.get(id).orElseThrow().getSize().getX() == 5, "A live template should replace the shipped one at once");
            var live = ProvingGroundTemplates.overrides(level).stream().filter(l -> l.id().equals(id)).findFirst();
            h.assertTrue(live.isPresent() && live.get().shipped() && !live.get().same(), "The live probe should be listed as differing from the shipped one");
            h.assertTrue(ProvingGroundTemplates.revert(server, id), "Reverting should remove the live template");
            h.assertTrue(manager.get(id).orElseThrow().getSize().getX() == 3, "After reverting the shipped probe applies again");
            h.assertTrue(!ProvingGroundTemplates.liveFiles(server).containsKey(id), "The reverted probe is still listed as live");
            h.assertTrue(!ProvingGroundTemplates.revert(server, id), "Reverting twice should report nothing to revert");
        } catch (java.io.IOException failed) {
            throw new IllegalStateException(failed);
        }
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void guidesPrintOnlyCommandsThatParse(GameTestHelper h) {
        var server = h.getLevel().getServer();
        var dispatcher = server.getCommands().getDispatcher();
        var source = server.createCommandSourceStack().withLevel(h.getLevel());
        for (var command : ProvingGroundBooks.EXAMPLES) {
            var parse = dispatcher.parse(command.substring(1), source);
            var context = parse.getContext();
            while (context.getChild() != null) context = context.getChild(); // /we redirects to /worldedit
            h.assertTrue(!parse.getReader().canRead() && parse.getExceptions().isEmpty() && context.getCommand() != null,
                "A guide prints a command that does not parse: " + command);
        }
        var guides = ProvingGroundBooks.guides();
        h.assertTrue(guides.size() == 6, "There should be six guides");
        for (var guide : guides) {
            var content = guide.get(DataComponents.WRITTEN_BOOK_CONTENT);
            h.assertTrue(content.title().raw().length() <= 32 && content.pages().size() >= 6, "A guide is too thin or its title too long: " + content.title().raw());
        }
        var text = new StringBuilder();
        for (var guide : guides) guide.get(DataComponents.WRITTEN_BOOK_CONTENT).getPages(false).forEach(p -> text.append(p.getString()).append(' '));
        for (var topic : List.of("pos1", "export", "live", "revert", "import", "inbox", "agent", "jigsaw", "marker", "schematic table"))
            h.assertTrue(text.toString().toLowerCase(java.util.Locale.ROOT).contains(topic), "The guides never mention " + topic);
        h.succeed();
    }

    @GameTest(template = "works_lot", timeoutTicks = 40)
    public static void draftingHallShelvesTheGuidesBesideAGate(GameTestHelper h) {
        var level = h.getLevel();
        int floor = h.absolutePos(new BlockPos(0, 2, 0)).getY();
        var center = new BlockPos(h.absolutePos(new BlockPos(12, 0, 14)).getX(), floor, h.absolutePos(new BlockPos(12, 0, 14)).getZ());
        ProvingGroundSite.placeHall(level, center, floor);
        var lecterns = ProvingGroundSite.hallLecterns(center);
        var titles = new ArrayList<String>();
        for (var pos : lecterns)
            if (level.getBlockEntity(pos) instanceof LecternBlockEntity lectern && lectern.hasBook())
                titles.add(lectern.getBook().get(DataComponents.WRITTEN_BOOK_CONTENT).title().raw());
        h.assertTrue(titles.equals(List.of("Proving Ground", "Selecting", "Editing", "Exporting", "Live Templates", "Survey Markers")), "The hall's lecterns hold " + titles);
        h.assertTrue(level.getBlockState(ProvingGroundSite.hallGate(center)).is(ProvingGround.GATE.get()), "The hall should have a gate out");
        var stand = ProvingGroundSite.hallStand(center);
        h.assertTrue(HubContent.safeHome(level, stand), "Arrivals in the hall should stand safely");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 200)
    public static void rebuildJobsLoadTheirChunksAndFinish(GameTestHelper h) {
        var level = h.getLevel();
        var a = h.absolutePos(new BlockPos(1, 1, 1));
        var b = h.absolutePos(new BlockPos(5, 1, 5));
        var done = new AtomicBoolean();
        ProvingGroundSite.queue(new ProvingGroundSite.Job("probe " + a, level, List.of(
            new ProvingGroundSite.Task(List.of(new ChunkPos(a)), () -> level.setBlockAndUpdate(a, Blocks.EMERALD_BLOCK.defaultBlockState())),
            new ProvingGroundSite.Task(List.of(new ChunkPos(b)), () -> level.setBlockAndUpdate(b, Blocks.EMERALD_BLOCK.defaultBlockState()))),
            () -> done.set(true)));
        h.succeedWhen(() -> {
            h.assertTrue(done.get(), "The job has not finished");
            h.assertTrue(level.getBlockState(a).is(Blocks.EMERALD_BLOCK) && level.getBlockState(b).is(Blocks.EMERALD_BLOCK), "The job's steps did not run");
        });
    }
}
