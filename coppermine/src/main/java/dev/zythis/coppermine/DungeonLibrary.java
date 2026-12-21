package dev.zythis.coppermine;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

/** The manifest is append-only. A saved dungeon cell can keep drawing from any earlier prefix. */
final class DungeonLibrary {
    static final String PREFIX = "underworks_library/v1/";
    private static final ResourceLocation MANIFEST = Copperline.id(PREFIX + "rooms.json");

    private DungeonLibrary() {}

    static boolean isRoom(ResourceLocation id) {
        return id.getNamespace().equals("coppermine") && id.getPath().startsWith(PREFIX);
    }

    static List<ProvingGroundSite.Entry> entries(ServerLevel level) {
        var resources = level.getServer().getResourceManager();
        var resource = resources.getResource(MANIFEST);
        if (resource.isEmpty()) return List.of();
        var entries = new ArrayList<ProvingGroundSite.Entry>();
        var known = new HashSet<ResourceLocation>();
        try (var reader = resource.get().openAsReader()) {
            for (var value : JsonParser.parseReader(reader).getAsJsonArray()) {
                var room = value.getAsJsonObject();
                var id = Copperline.id(PREFIX + room.get("name").getAsString());
                if (!known.add(id) || resources.getResource(Copperline.id("structure/" + id.getPath() + ".nbt")).isEmpty())
                    throw new IOException("Duplicate or missing shipped Underworks room " + id);
                entries.add(new ProvingGroundSite.Entry(id, DungeonShowcase.GROUP, List.of(), room.get("title").getAsString()));
            }
        } catch (IOException error) {
            throw new UncheckedIOException("Could not load the Underworks library", error);
        }
        return List.copyOf(entries);
    }
}
