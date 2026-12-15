package dev.mycraft.copperline;

import com.google.common.cache.CacheBuilder;
import com.google.common.cache.CacheLoader;
import com.google.common.cache.LoadingCache;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.IOUtilities;
import net.neoforged.neoforge.event.level.LevelEvent;

/** Existing cells finish all their decks using the same pool that placed their first chunk. */
@EventBusSubscriber(modid = "mycraft")
final class DungeonCourtHistory {
    private static final String FILE = "mycraft_underworks_courts_v2.dat";
    private static final Pattern REGION = Pattern.compile("r\\.(-?\\d+)\\.(-?\\d+)\\.mca");
    private static final LoadingCache<ServerLevel, DungeonCourtHistory> LEVELS = CacheBuilder.newBuilder()
        .weakKeys().build(new CacheLoader<>() {
            @Override public DungeonCourtHistory load(ServerLevel level) {
                var folder = DimensionType.getStorageFolder(level.dimension(), level.getServer().getWorldPath(LevelResource.ROOT));
                try {
                    return open(folder);
                } catch (IOException e) {
                    throw new UncheckedIOException("Could not preserve existing dungeon court layouts in " + folder, e);
                }
            }
        });

    private final Map<Long, Long> regions;

    private DungeonCourtHistory(Map<Long, Long> regions) {
        this.regions = Map.copyOf(regions);
    }

    @SubscribeEvent static void onLoad(LevelEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level && level.getChunkSource().getGenerator() instanceof DungeonGenerator)
            of(level);
    }

    static DungeonCourtHistory of(ServerLevel level) {
        return LEVELS.getUnchecked(level);
    }

    boolean legacy(int cellX, int cellZ) {
        // Anvil regions contain 32x32 chunks, each court occupies 4x4 chunks.
        long mask = regions.getOrDefault(ChunkPos.asLong(Math.floorDiv(cellX, 8), Math.floorDiv(cellZ, 8)), 0L);
        return (mask & (1L << (Math.floorMod(cellX, 8) + 8 * Math.floorMod(cellZ, 8)))) != 0;
    }

    static DungeonCourtHistory open(Path dimension) throws IOException {
        Path file = dimension.resolve("data").resolve(FILE);
        var masks = new HashMap<Long, Long>();
        if (!Files.notExists(file)) {
            var tag = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
            if (tag.getInt("Version") != 2 || !tag.contains("Regions", 12))
                throw new IOException("Invalid dungeon court history " + file);
            long[] data = tag.getLongArray("Regions");
            if (data.length % 2 != 0) throw new IOException("Incomplete dungeon court history " + file);
            for (int i = 0; i < data.length; i += 2) masks.put(data[i], data[i + 1]);
            return new DungeonCourtHistory(masks);
        }

        Path regionDir = dimension.resolve("region");
        if (!Files.notExists(regionDir)) {
            try (var paths = Files.newDirectoryStream(regionDir, "r.*.*.mca")) {
                for (var path : paths) {
                    var match = REGION.matcher(path.getFileName().toString());
                    if (!match.matches()) continue;
                    long key = ChunkPos.asLong(Integer.parseInt(match.group(1)), Integer.parseInt(match.group(2)));
                    long mask = readMask(path);
                    if (mask != 0) masks.put(key, mask);
                }
            }
        }
        long[] data = new long[masks.size() * 2];
        int i = 0;
        for (var region : masks.entrySet()) {
            data[i++] = region.getKey();
            data[i++] = region.getValue();
        }
        var tag = new CompoundTag();
        tag.putInt("Version", 2);
        tag.putLongArray("Regions", data);
        Files.createDirectories(file.getParent());
        // Persist even an empty first-launch cutover before any six-pool chunk can reach disk.
        IOUtilities.writeNbtCompressed(tag, file);
        return new DungeonCourtHistory(masks);
    }

    private static long readMask(Path region) throws IOException {
        byte[] bytes;
        try (var input = Files.newInputStream(region)) {
            bytes = input.readNBytes(4096);
        }
        // A damaged old header cannot prove that any of its cells were empty.
        if (bytes.length != 4096) return -1L;
        var header = ByteBuffer.wrap(bytes);
        long mask = 0;
        for (int z = 0; z < 32; z++) {
            for (int x = 0; x < 32; x++) {
                if (header.getInt() != 0) mask |= 1L << (x / 4 + 8 * (z / 4));
            }
        }
        return mask;
    }
}
