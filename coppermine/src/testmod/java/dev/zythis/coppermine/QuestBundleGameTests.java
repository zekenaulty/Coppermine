package dev.zythis.coppermine;

import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** #432: each world's FTB book is the bundle built for its industrial profile. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class QuestBundleGameTests {
    private static void bundle(Path config, String folder, boolean whole) throws IOException {
        var root = config.resolve(folder);
        Files.createDirectories(root.resolve("chapters"));
        Files.writeString(root.resolve("data.snbt"), "{}");
        if (whole) {
            Files.createDirectories(root.resolve("lang"));
            Files.writeString(root.resolve("lang/en_us.snbt"), "{}");
        }
    }

    /** Each profile reads its own bundle; a missing or partial one falls back to Normal's book, never to an empty one. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void eachProfileReadsItsOwnBundleOrNormals(GameTestHelper h) throws IOException {
        h.assertTrue(QuestBundles.folder(IndustrialProfile.NORMAL).equals("ftbquests/quests")
            && QuestBundles.folder(IndustrialProfile.EASY).equals("ftbquests/quests-easy")
            && QuestBundles.folder(IndustrialProfile.EXPERT).equals("ftbquests/quests-expert")
            && QuestBundles.folder(IndustrialProfile.EXTREME).equals("ftbquests/quests-extreme"), "bundle folders moved");
        var config = Files.createTempDirectory("coppermine-quest-bundles");
        try {
            bundle(config, QuestBundles.NORMAL, true);
            bundle(config, QuestBundles.folder(IndustrialProfile.EXPERT), true);
            bundle(config, QuestBundles.folder(IndustrialProfile.EASY), false);
            h.assertTrue(QuestBundles.choose(IndustrialProfile.NORMAL, config).equals(QuestBundles.NORMAL), "Normal left its own book");
            h.assertTrue(QuestBundles.choose(IndustrialProfile.EXPERT, config).equals("ftbquests/quests-expert"), "Expert did not read its bundle");
            h.assertTrue(QuestBundles.choose(IndustrialProfile.EASY, config).equals(QuestBundles.NORMAL), "Easy read a partial bundle");
            h.assertTrue(QuestBundles.choose(IndustrialProfile.EXTREME, config).equals(QuestBundles.NORMAL), "Extreme read a missing bundle");
            h.assertTrue(!Files.exists(config.resolve("ftbquests/quests-extreme")), "choosing created a bundle folder");
        } finally {
            try (var paths = Files.walk(config)) {
                for (var path : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
        h.succeed();
    }

    /** The test server's FTB book came from its profile's bundle, and every profile's bundle is installed beside it. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void ftbReadsTheActiveProfilesBundle(GameTestHelper h) {
        var server = h.getLevel().getServer();
        var config = FMLPaths.CONFIGDIR.get();
        var file = ServerQuestFile.INSTANCE;
        h.assertTrue(file != null, "FTB Quests has no server book");
        var expected = config.resolve(QuestBundles.folder(IndustrialProfile.active(server))).toAbsolutePath().normalize();
        h.assertTrue(file.getFolder().toAbsolutePath().normalize().equals(expected) && QuestBundles.fallback(server) == null,
            "FTB read " + file.getFolder() + " for a " + IndustrialProfile.active(server).id() + " world, not " + expected);
        for (var profile : IndustrialProfile.values())
            h.assertTrue(QuestBundles.complete(config, QuestBundles.folder(profile)), "the " + profile.id() + " bundle is not installed");
        h.succeed();
    }
}
