package dev.zythis.coppermine;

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
import java.util.List;
import java.util.TreeMap;
import java.util.NavigableMap;
import java.util.regex.Pattern;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.IOUtilities;
import net.neoforged.neoforge.event.level.LevelEvent;

/** A partially generated cell finishes with the court pool and terrain rules in effect at their respective cutovers. */
@EventBusSubscriber(modid = "coppermine")
final class DungeonCourtHistory {
    private static final String COURTS = "coppermine_underworks_courts_v2.dat";
    private static final String TERRAIN = "coppermine_underworks_terrain_v3.dat";
    private static final Pattern LIBRARY = Pattern.compile("coppermine_underworks_library_(\\d+)\\.dat");
    private static final Pattern REGION = Pattern.compile("r\\.(-?\\d+)\\.(-?\\d+)\\.mca");
    private static final LoadingCache<ServerLevel, DungeonCourtHistory> LEVELS = CacheBuilder.newBuilder()
        .weakKeys().build(new CacheLoader<>() {
            @Override public DungeonCourtHistory load(ServerLevel level) {
                var folder = DimensionType.getStorageFolder(level.dimension(), level.getServer().getWorldPath(LevelResource.ROOT));
                try {
                    return open(folder, DungeonLibrary.entries(level));
                } catch (IOException e) {
                    throw new UncheckedIOException("Could not preserve existing dungeon generation history in " + folder, e);
                }
            }
        });

    private final Map<Long, Long> courts;
    private final Map<Long, Long> terrain;

    private final List<ProvingGroundSite.Entry> library;
    private final NavigableMap<Integer, Map<Long, Long>> cutovers;

    private DungeonCourtHistory(Map<Long, Long> courts, Map<Long, Long> terrain,
                                List<ProvingGroundSite.Entry> library, NavigableMap<Integer, Map<Long, Long>> cutovers) {
        this.library = library;
        this.cutovers = cutovers;
        this.courts = Map.copyOf(courts);
        this.terrain = courts == terrain ? this.courts : Map.copyOf(terrain);
    }

    @SubscribeEvent static void onLoad(LevelEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level && level.getChunkSource().getGenerator() instanceof DungeonGenerator)
            of(level);
    }

    static DungeonCourtHistory of(ServerLevel level) {
        return LEVELS.getUnchecked(level);
    }

    boolean legacy(int cellX, int cellZ) {
        return contains(courts, cellX, cellZ);
    }

    boolean legacyTerrain(int cellX, int cellZ) {
        return contains(terrain, cellX, cellZ);
    }

    ResourceLocation libraryRoom(int cellX, int cellZ, long seed) {
        int count = libraryCount(cellX, cellZ);
        // Studio halls occupy about half of fresh sites. Preserve the original six-court RNG on the other half.
        if (count == 0 || net.minecraft.util.RandomSource.create(seed ^ 0xb93bc914d192b583L).nextBoolean()) return null;
        int index = net.minecraft.util.RandomSource.create(seed ^ 0x6477d94c21baf82dL).nextInt(count);
        return library.get(index).template();
    }

    int libraryCount(int cellX, int cellZ) {
        int previous = 0;
        for (var cutover : cutovers.entrySet()) {
            if (contains(cutover.getValue(), cellX, cellZ)) return previous;
            previous = cutover.getKey();
        }
        return library.size();
    }

    private static boolean contains(Map<Long, Long> regions, int cellX, int cellZ) {
        // Anvil regions contain 32x32 chunks, each court occupies 4x4 chunks.
        long mask = regions.getOrDefault(ChunkPos.asLong(Math.floorDiv(cellX, 8), Math.floorDiv(cellZ, 8)), 0L);
        return (mask & (1L << (Math.floorMod(cellX, 8) + 8 * Math.floorMod(cellZ, 8)))) != 0;
    }

    static DungeonCourtHistory open(Path dimension) throws IOException {
        return open(dimension, List.of());
    }

    static DungeonCourtHistory open(Path dimension, List<ProvingGroundSite.Entry> library) throws IOException {
        Path data = dimension.resolve("data");
        Path courtFile = data.resolve(COURTS), terrainFile = data.resolve(TERRAIN);
        var courts = readSnapshot(courtFile, 2);
        var terrain = readSnapshot(terrainFile, 3);
        if (courts == null || terrain == null) {
            // Read each Anvil location header once, before generation. No chunk loads or status changes.
            var occupied = scanRegions(dimension.resolve("region"));
            if (courts == null) {
                courts = occupied;
                writeSnapshot(courtFile, 2, courts);
            }
            if (terrain == null) {
                if (courts != occupied) {
                    // Retain known pre-v2 cells even if an older region was removed before the terrain upgrade.
                    courts.forEach((region, mask) -> occupied.merge(region, mask, (left, right) -> left | right));
                }
                terrain = occupied;
                writeSnapshot(terrainFile, 3, terrain);
            }
        }
        var cutovers = new TreeMap<Integer, Map<Long, Long>>();
        if (!library.isEmpty()) {
            try (var paths = Files.newDirectoryStream(data, "coppermine_underworks_library_*.dat")) {
                for (var file : paths) {
                    var match = LIBRARY.matcher(file.getFileName().toString());
                    if (!match.matches()) continue;
                    int count = Integer.parseInt(match.group(1));
                    if (count > library.size())
                        throw new IOException("Underworks room library is older than this world. Restore the newer mod build.");
                    cutovers.put(count, readSnapshot(file, 4));
                }
            }
            if (!cutovers.containsKey(library.size())) {
                var occupied = scanRegions(dimension.resolve("region"));
                writeSnapshot(data.resolve("coppermine_underworks_library_" + library.size() + ".dat"), 4, occupied);
                cutovers.put(library.size(), occupied);
            }
        }
        return new DungeonCourtHistory(courts, terrain, library, cutovers);
    }

    private static Map<Long, Long> readSnapshot(Path file, int version) throws IOException {
        if (Files.notExists(file)) return null;
        var tag = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
        if (tag.getInt("Version") != version || !tag.contains("Regions", 12))
            throw new IOException("Invalid dungeon history " + file);
        long[] data = tag.getLongArray("Regions");
        if (data.length % 2 != 0) throw new IOException("Incomplete dungeon history " + file);
        var masks = new HashMap<Long, Long>();
        for (int i = 0; i < data.length; i += 2) masks.put(data[i], data[i + 1]);
        return masks;
    }

    private static Map<Long, Long> scanRegions(Path regionDir) throws IOException {
        var masks = new HashMap<Long, Long>();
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
        return masks;
    }

    private static void writeSnapshot(Path file, int version, Map<Long, Long> masks) throws IOException {
        long[] data = new long[masks.size() * 2];
        int i = 0;
        for (var region : masks.entrySet()) {
            data[i++] = region.getKey();
            data[i++] = region.getValue();
        }
        var tag = new CompoundTag();
        tag.putInt("Version", version);
        tag.putLongArray("Regions", data);
        Files.createDirectories(file.getParent());
        // An empty snapshot is meaningful. Persist it before the first new chunk can be saved.
        IOUtilities.writeNbtCompressed(tag, file);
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
