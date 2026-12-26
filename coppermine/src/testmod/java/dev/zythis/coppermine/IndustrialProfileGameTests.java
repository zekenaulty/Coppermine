package dev.zythis.coppermine;

import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class IndustrialProfileGameTests {
    @GameTest(template = "test_room")
    public static void allTwelveSaveTransitionsWaitForANewRepository(GameTestHelper h) throws Exception {
        var dir = Files.createTempDirectory("copperline-profiles");
        var file = dir.resolve(ProfileJournal.FILE);
        try {
            h.assertTrue(ProfileJournal.read(dir).next() == IndustrialProfile.NORMAL && !Files.exists(file),
                    "a fresh or legacy world should use Normal without a file");
            int checked = 0;
            for (var start : IndustrialProfile.values()) {
                var journal = ProfileJournal.read(dir).request(dir, start, "setup");
                journal.confirm(dir, start);
                var live = new PackRepository();
                IndustrialRecipePack.attach(dir, live);
                for (var target : IndustrialProfile.values()) {
                    if (target == start) continue;
                    var requested = ProfileJournal.read(dir).request(dir, target, "operator");
                    h.assertTrue(requested.active().equals(start.id()) && target.id().equals(requested.pending()),
                            "request switched a running world");
                    h.assertTrue(requested.request(dir, target, "operator") == requested, "duplicate requests changed history");
                    assertLoaded(h, live, start);
                    var reopened = new PackRepository();
                    IndustrialRecipePack.attach(dir, reopened);
                    assertLoaded(h, reopened, target);
                    ProfileJournal.read(dir).confirm(dir, target);
                    var committed = ProfileJournal.read(dir);
                    h.assertTrue(committed.pending() == null && committed.active().equals(target.id())
                            && committed.history().getLast().action().equals("activated"), "could not confirm world start");
                    committed.request(dir, start, "operator").confirm(dir, start);
                    checked++;
                }
            }
            h.assertTrue(checked == 12, "missing a profile transition");
            var current = ProfileJournal.read(dir);
            var cancelled = current.request(dir, IndustrialProfile.EASY, "operator").request(dir, current.next(), "operator");
            h.assertTrue(cancelled.pending() == null && cancelled.history().getLast().action().equals("cancelled"),
                    "could not cancel before restart");
            Files.writeString(file, "{\"schema\":1,\"active\":\"typo\",\"history\":[]}");
            try {
                ProfileJournal.read(dir);
                h.fail("a corrupted setting silently selected a different profile");
            } catch (IllegalStateException expected) {
                h.assertTrue(expected.getMessage().contains(ProfileJournal.FILE), "invalid profile did not identify the file");
            }
        } finally {
            Files.deleteIfExists(file);
            Files.deleteIfExists(dir);
        }
        h.succeed();
    }

    private static void assertLoaded(GameTestHelper h, PackRepository repository, IndustrialProfile expected) {
        repository.reload();
        repository.setSelected(List.of());
        try (var manager = new MultiPackResourceManager(PackType.SERVER_DATA, repository.openAllSelected())) {
            h.assertTrue(IndustrialRecipePack.profile(manager) == expected, "wrong profile after world switch or reload");
            var files = manager.listResources("recipe", path -> path.getPath().endsWith(".json"));
            if (expected == IndustrialProfile.NORMAL) {
                h.assertTrue(files.isEmpty(), "Normal should use ordinary installed recipes");
            } else {
                h.assertTrue(files.containsKey(Copperline.id("recipe/solar_heat_receiver.json")),
                        "missing Copperline replacement on " + expected);
                boolean create = files.containsKey(ResourceLocation.parse("create:recipe/crafting/kinetics/mechanical_crafter.json"));
                h.assertTrue(create == (expected == IndustrialProfile.EXPERT || expected == IndustrialProfile.EXTREME),
                        "incorrect Create overrides on " + expected);
                // The pre-wheel grit route (#432) is Expert and Extreme's own Millstone recipe.
                boolean grit = files.containsKey(Copperline.id("recipe/milling/cobbled_deepslate.json"));
                h.assertTrue(grit == (expected == IndustrialProfile.EXPERT || expected == IndustrialProfile.EXTREME),
                        "the cobbled deepslate Millstone recipe is wrongly " + (grit ? "present" : "missing") + " on " + expected);
                h.assertTrue(files.keySet().stream().noneMatch(id -> id.getNamespace().equals("minecraft")),
                        "survival recipes unexpectedly changed");
            }
        }
    }

    @GameTest(template = "test_room")
    public static void changingDifficultyRequiresAnOperatorAndDoesNotChangeVanillaDifficulty(GameTestHelper h) throws Exception {
        var server = h.getLevel().getServer();
        var dispatcher = server.getCommands().getDispatcher();
        var player = server.createCommandSourceStack().withPermission(0).withSuppressedOutput();
        var operator = player.withPermission(2);
        var before = server.getWorldData().getDifficulty();
        var profile = IndustrialProfile.active(server);
        h.assertTrue(dispatcher.execute("coppermine difficulty", player) == 1, "ordinary players cannot read the mode");
        for (var action : List.of("set easy", "set expert", "set extreme", "set normal", "history", "cancel")) {
            String command = "coppermine difficulty " + action;
            h.assertTrue(dispatcher.parse(command, player).getReader().canRead()
                    && !dispatcher.parse(command, operator).getReader().canRead(), "permission leak or missing command " + command);
        }
        h.assertTrue(before == server.getWorldData().getDifficulty() && IndustrialProfile.active(server) == profile,
                "a status query changed this save");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void profileAddsOnlyMillstoneRecipesWithoutABase(GameTestHelper h) {
        ResourceLocation id = Copperline.id("milling/cobbled_deepslate");
        IndustrialRecipePack.checkAddition(id, JsonParser.parseString("{\"type\":\"create:milling\"}").getAsJsonObject());
        for (var type : List.of("minecraft:crafting_shaped", "coppermine:integration", "create:pressing")) {
            try {
                IndustrialRecipePack.checkAddition(id, JsonParser.parseString("{\"type\":\"" + type + "\"}").getAsJsonObject());
                h.fail("a profile added a " + type + " recipe with no base to replace");
            } catch (IllegalStateException expected) {
                h.assertTrue(expected.getMessage().contains(id.toString()), "rejection did not identify recipe");
            }
        }
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void profileRejectsSubstitutedOutputOrReceipt(GameTestHelper h) {
        var base = JsonParser.parseString("""
                {"type":"coppermine:integration","receipt":"coppermine:old","assembly":{"result":{"id":"coppermine:integrated_kiln"}}}
                """).getAsJsonObject();
        ResourceLocation id = Copperline.id("integration/integrated_kiln");
        for (var field : List.of("type", "receipt", "count")) {
            var bad = base.deepCopy();
            if (field.equals("count")) bad.getAsJsonObject("assembly").getAsJsonObject("result").addProperty("count", 2);
            else bad.addProperty(field, "coppermine:other");
            try {
                IndustrialRecipePack.checkReplacement(id, base, bad);
                h.fail("accepted changed " + field);
            } catch (IllegalStateException expected) {
                h.assertTrue(expected.getMessage().contains(id.toString()), "rejection did not identify recipe");
            }
        }
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void tooltipsAndSupplyShelfNotesTrackActiveModeNotQueuedNextStart(GameTestHelper h) throws Exception {
        var server = h.getLevel().getServer();
        var resources = server.getResourceManager();
        var dir = Files.createTempDirectory("copperline-tooltip-modes");
        // Build JEI Supply Shelf notes while client profile is NORMAL (matching login before OnDatapackSyncEvent).
        IndustrialProfile.disconnect();
        var shelf = dev.zythis.coppermine.compat.CopperlineJEI.shelf();
        try {
            var activeBefore = IndustrialProfile.active(server);
            var queued = ProfileJournal.read(dir).request(dir, IndustrialProfile.EXTREME, "operator");
            h.assertTrue("extreme".equals(queued.pending()) && "normal".equals(queued.active())
                    && IndustrialProfile.active(server) == activeBefore,
                    "queueing a future mode altered the active mode");

            for (var part : IndustrialParts.NAMES) {
                h.assertTrue(resources.getResource(Copperline.id("recipe/industry/" + part + ".json")).isPresent(),
                        "missing always-on manufacturing recipe for " + part);
            }

            for (var mode : IndustrialProfile.values()) {
                IndustrialProfile.syncClient(mode);
                String prefix = "industrial_profiles/" + mode.id();
                var overlayFiles = mode == IndustrialProfile.NORMAL
                        ? java.util.Map.<ResourceLocation, net.minecraft.server.packs.resources.Resource>of()
                        : resources.listResources(prefix, p -> p.getPath().endsWith(".json"));
                var overlayText = new StringBuilder();
                for (var res : overlayFiles.values()) {
                    try (var in = res.open()) {
                        overlayText.append(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).append('\n');
                    }
                }
                String recipesBlob = overlayText.toString();
                String always;
                try (var in = resources.open(Copperline.id("recipe/integration/industrial_foundry.json"))) {
                    always = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                }

                for (var part : IndustrialParts.NAMES) {
                    boolean consumedByOverlay = mode != IndustrialProfile.NORMAL
                            && recipesBlob.contains("\"coppermine:" + part + "\"");
                    boolean inFoundry = always.contains("\"coppermine:" + part + "\"");
                    h.assertTrue(IndustrialParts.usedInMachines(part, mode) == (consumedByOverlay || inFoundry),
                            "machine-use classification drifted from profile recipes for " + part + " on " + mode);

                    var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(Copperline.id(part));
                    var lines = new java.util.ArrayList<net.minecraft.network.chat.Component>();
                    item.appendHoverText(new net.minecraft.world.item.ItemStack(item),
                            net.minecraft.world.item.Item.TooltipContext.EMPTY, lines,
                            net.minecraft.world.item.TooltipFlag.NORMAL);
                    // The seal adds its basin-loading hint (#399) in every mode.
                    boolean seal = part.equals("ceramic_seal");
                    h.assertTrue(lines.size() == (seal ? 3 : 2)
                            && lines.get(0).getString().equals(IndustrialParts.sharedFallback(part))
                            && lines.get(1).getString().equals(IndustrialParts.modeFallback(part, mode))
                            && (!seal || lines.get(2).getString().equals(IndustrialParts.SEAL_LOADING)),
                            "unexpected tooltip text for " + part + " on " + mode + ": " + lines);
                }

                // Verify explicit controls (Mechanical Drill, Solar Heat Receiver, Coppermine Conduit, Mechanical Pump).
                boolean hasSolarOverride = overlayFiles.containsKey(
                        Copperline.id(prefix + "/coppermine/solar_heat_receiver.json"));
                boolean hasPumpOverride = overlayFiles.containsKey(
                        Copperline.id(prefix + "/create/crafting/kinetics/mechanical_pump.json"));
                h.assertTrue(hasSolarOverride == (mode != IndustrialProfile.NORMAL)
                        && hasPumpOverride == (mode == IndustrialProfile.EXPERT || mode == IndustrialProfile.EXTREME),
                        "unexpected control recipe overrides on " + mode);

                assertShelfControl(h, shelf, mode, "create:mechanical_drill", switch (mode) {
                    case EASY -> "39 XP";
                    case NORMAL -> "48 XP";
                    case EXPERT -> "72 XP";
                    case EXTREME -> "Factory only on extreme";
                });
                assertShelfControl(h, shelf, mode, "coppermine:solar_heat_receiver", switch (mode) {
                    case EASY -> "77 XP";
                    case NORMAL -> "96 XP";
                    case EXPERT -> "Factory only on expert";
                    case EXTREME -> "Factory only on extreme";
                });
                assertShelfControl(h, shelf, mode, "coppermine:copperline_conduit", switch (mode) {
                    case EASY -> "32 XP";
                    case NORMAL -> "56 XP";
                    case EXPERT -> "102 XP";
                    case EXTREME -> "330 XP";
                });
            }

            IndustrialProfile.disconnect();
            assertShelfControl(h, shelf, IndustrialProfile.NORMAL, "create:mechanical_drill", "48 XP");
        } finally {
            IndustrialProfile.disconnect();
            Files.deleteIfExists(dir.resolve(ProfileJournal.FILE));
            Files.deleteIfExists(dir);
        }
        h.succeed();
    }

    private static void assertShelfControl(GameTestHelper h, List<dev.zythis.coppermine.compat.CopperlineJEI.Note> shelf,
            IndustrialProfile mode, String itemId, String expectedTerm) {
        var target = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(ResourceLocation.parse(itemId));
        var note = shelf.stream()
                .filter(n -> !n.outputs().isEmpty() && !n.outputs().getFirst().isEmpty()
                        && n.outputs().getFirst().getFirst().is(target))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing Supply Shelf note for " + itemId));
        var rendered = String.join(" | ", note.lines().stream().map(net.minecraft.network.chat.Component::getString).toList());
        h.assertTrue(rendered.contains(" · " + mode.id()) && rendered.contains(expectedTerm),
                "Supply Shelf note for " + itemId + " did not update to " + mode + " (" + expectedTerm + "): " + rendered);
    }
}
