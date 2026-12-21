package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.slf4j.Logger;

/** Opt-in studio packs supply editing plots only. No draft is registered in a generation pool. */
final class DungeonDrafts {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String PREFIX = "underworks_drafts/v1/";
    private static final String DIRECTORY = "structure/underworks_drafts/v1";
    private static final Pattern NAME = Pattern.compile("[a-z][a-z0-9_]{2,30}_[0-9a-f]{8}");
    private static final int LIMIT = 16;
    private DungeonDrafts() {}

    static boolean isDraft(ResourceLocation id) {
        return id.getNamespace().equals("coppermine") && id.getPath().startsWith(PREFIX)
            && NAME.matcher(id.getPath().substring(PREFIX.length())).matches();
    }

    // Discover only enabled packs. A live override left behind in generated/ cannot add a plot.
    static List<ResourceLocation> candidates(Collection<ResourceLocation> files) {
        return files.stream().filter(file -> file.getNamespace().equals("coppermine")
                && file.getPath().startsWith(DIRECTORY + "/") && file.getPath().endsWith(".nbt"))
            .map(file -> Copperline.id(file.getPath().substring("structure/".length(), file.getPath().length() - 4)))
            .filter(DungeonDrafts::isDraft).distinct().sorted(Comparator.comparing(ResourceLocation::getPath))
            .limit(LIMIT).toList();
    }

    static List<ProvingGroundSite.Entry> entries(ServerLevel level) {
        var files = level.getServer().getResourceManager().listResources(DIRECTORY, file -> file.getPath().endsWith(".nbt"));
        return candidates(files.keySet()).stream().filter(id -> resolve(level, id).isPresent())
            .map(id -> new ProvingGroundSite.Entry(id, DungeonShowcase.GROUP, List.of(), "Draft · " + ProvingGroundSite.title(id)))
            .toList();
    }

    static Optional<StructureTemplate> resolve(ServerLevel level, ResourceLocation id) {
        if (!isDraft(id) || level.getServer().getResourceManager().getResource(Copperline.id("structure/" + id.getPath() + ".nbt")).isEmpty())
            return Optional.empty();
        try {
            var template = level.getStructureManager().get(id).orElseThrow(() -> new IOException("Unreadable template"));
            validate(template);
            return Optional.of(template);
        } catch (IOException | RuntimeException invalid) {
            LOGGER.warn("Skipping Underworks draft {}: {}", id, invalid.getMessage());
            return Optional.empty();
        }
    }

    static void validate(StructureTemplate template) throws IOException {
        DungeonRoomEdits.validate(template, true);
        Vec3i size = template.getSize();
        if (size.getX() <= 0 || size.getY() <= 0 || size.getZ() <= 0) throw new IOException("Empty draft frame");
        // Vanilla places stored positions even when they exceed the declared extent. Check the
        // full block list before reserving land or wiping any part of an existing editing plot.
        var tag = template.save(new CompoundTag());
        if (tag.contains("palettes") || !tag.getList("entities", Tag.TAG_COMPOUND).isEmpty())
            throw new IOException("Use a single palette and put guardians in the survey seal");
        for (var value : tag.getList("blocks", Tag.TAG_COMPOUND)) {
            var pos = ((CompoundTag)value).getList("pos", Tag.TAG_INT);
            if (pos.size() != 3 || pos.getInt(0) < 0 || pos.getInt(0) >= size.getX()
                    || pos.getInt(1) < 0 || pos.getInt(1) >= size.getY() || pos.getInt(2) < 0 || pos.getInt(2) >= size.getZ())
                throw new IOException("Block outside the draft frame");
        }
    }
}
