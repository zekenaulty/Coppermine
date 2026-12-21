package dev.zythis.coppermine;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;

/** Inspect the save on disk before vanilla can rotate level.dat or rewrite unresolved registry entries. */
public final class LegacyWorldGuard {
    private LegacyWorldGuard() {}

    public static final class Refused extends IOException {
        private Refused(String message, Throwable cause) { super(message, cause); }
    }

    public static void check(Path world) throws Refused {
        try {
            if (!hasLegacyFiles(world) && !hasLegacyData(world.resolve("level.dat"))
                    && !hasLegacyData(world.resolve("level.dat_old"))) return;
        } catch (IOException | RuntimeException failure) {
            throw new Refused("Could not verify the save “" + world.getFileName()
                    + "”. Keep a backup and check the world files with the original pack before trying again.", failure);
        }
        throw new Refused("“" + world.getFileName() + "” uses the old mycraft identifiers. "
                + "Keep this world in the previous pack. Start a new world in Create: Coppermine.", null);
    }

    private static boolean hasLegacyFiles(Path world) throws IOException {
        if (Files.exists(world.resolve("copperline-industrial.json"))
                || Files.exists(world.resolve("dimensions/mycraft"))) return true;
        var data = world.resolve("data");
        if (Files.notExists(data)) return false;
        try (var entries = Files.newDirectoryStream(data, "mycraft_*")) {
            return entries.iterator().hasNext();
        }
    }

    private static boolean hasLegacyData(Path file) throws IOException {
        if (Files.notExists(file)) return false;
        // Match vanilla's level.dat memory limit. Dedicated saves have no local Player tag.
        var root = NbtIo.readCompressed(file, NbtAccounter.create(100L * 1024 * 1024));
        var mods = root.getCompound("fml").getList("LoadingModList", Tag.TAG_COMPOUND);
        for (int i = 0; i < mods.size(); i++) {
            if ("mycraft".equals(mods.getCompound(i).getString("ModId"))) return true;
        }
        var data = root.getCompound("Data");
        var packs = data.getCompound("DataPacks").getList("Enabled", Tag.TAG_STRING);
        for (int i = 0; i < packs.size(); i++) {
            if ("mod/mycraft".equals(packs.getString(i))) return true;
        }
        return data.getCompound("Player").getCompound("NeoForgeData").getCompound("PlayerPersisted")
                .contains("MycraftCopperline");
    }
}
