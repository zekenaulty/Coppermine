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
}
