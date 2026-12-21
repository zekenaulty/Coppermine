package dev.zythis.coppermine;

import java.nio.file.Files;
import java.util.concurrent.CompletableFuture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.IOUtilities;

/** An acknowledged placement-intent write, ordered after earlier native SavedData writes. */
final class NearbyVillageJournal {
    private NearbyVillageJournal() {}

    static CompletableFuture<Void> flush(ServerLevel level, NearbyVillages.Registry registry) {
        var result = new CompletableFuture<Void>();
        if (!level.getServer().isSameThread()) {
            result.completeExceptionally(new IllegalStateException("Nearby village intent must be captured on the server thread"));
            return result;
        }
        try {
            var root = new CompoundTag();
            root.put("data", registry.save(new CompoundTag(), level.registryAccess()));
            NbtUtils.addCurrentDataVersion(root);
            var snapshot = root.copy();
            var path = DimensionType.getStorageFolder(level.dimension(), level.getServer().getWorldPath(LevelResource.ROOT))
                .resolve("data").resolve("coppermine_nearby_villages.dat");
            IOUtilities.withIOWorker(() -> {
                try {
                    Files.createDirectories(path.getParent());
                    // The native writer forces the temporary file, then uses an atomic move where supported.
                    IOUtilities.writeNbtCompressed(snapshot, path);
                    result.complete(null);
                } catch (Throwable failure) {
                    // Do not fail NeoForge's shared save chain: report only this request's failure.
                    result.completeExceptionally(failure);
                }
            });
        } catch (Throwable failure) {
            result.completeExceptionally(failure);
        }
        // Leave dirty state alone: a later ordinary save must include changes made after this snapshot.
        return result;
    }
}
