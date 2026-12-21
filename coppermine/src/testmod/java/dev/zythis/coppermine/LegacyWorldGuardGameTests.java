package dev.zythis.coppermine;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class LegacyWorldGuardGameTests {
    private static void level(Path path, String id) throws IOException {
        var mod = new CompoundTag();
        mod.putString("ModId", id);
        var list = new ListTag();
        list.add(mod);
        var fml = new CompoundTag();
        fml.put("LoadingModList", list);
        var root = new CompoundTag();
        root.put("fml", fml);
        root.put("Data", new CompoundTag());
        NbtIo.writeCompressed(root, path);
    }

    private static void refused(GameTestHelper h, LevelStorageSource source, Path marker) throws Exception {
        var before = Files.readAllBytes(marker);
        try (var ignored = source.validateAndCreateAccess("old")) {
            h.fail("Granted write access despite " + marker);
        } catch (LegacyWorldGuard.Refused expected) {
            h.assertTrue(Files.notExists(source.getLevelPath("old").resolve("session.lock"))
                    && Arrays.equals(before, Files.readAllBytes(marker)), "Refusal changed the save");
        }
    }

    @GameTest(template = "test_room")
    public static void oldWorldIsRefusedBeforeLockAndNewWorldCanReopen(GameTestHelper h) throws Exception {
        var dir = Files.createTempDirectory("coppermine-guard");
        try {
            var source = LevelStorageSource.createDefault(dir);
            var old = Files.createDirectory(dir.resolve("old"));
            var level = old.resolve("level.dat");
            var fallback = old.resolve("level.dat_old");
            level(level, "mycraft");
            refused(h, source, level);
            Files.move(level, fallback);
            level(level, "minecraft");
            refused(h, source, fallback);
            Files.delete(fallback);
            var data = Files.createDirectory(old.resolve("data"));
            var marker = Files.createFile(data.resolve("mycraft_companions.dat"));
            refused(h, source, marker);
            Files.delete(marker);
            Files.writeString(level, "truncated");
            refused(h, source, level);

            try (var access = source.validateAndCreateAccess("fresh")) {
                level(dir.resolve("fresh/level.dat"), "coppermine");
                level(dir.resolve("fresh/level.dat_old"), "minecraft");
            }
            try (var access = source.validateAndCreateAccess("fresh")) {
                h.assertTrue(access.hasWorldData(), "Could not reopen Coppermine world");
            }
        } finally {
            try (var paths = Files.walk(dir)) {
                for (var path : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
        h.succeed();
    }
}
