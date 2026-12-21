package dev.mycraft.copperline.mixin.client;

import net.minecraft.client.gui.screens.worldselection.WorldOpenFlows;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Re-Create reuses this recipe manager in a different save, which starts on Normal without a journal. */
@Mixin(WorldOpenFlows.class)
abstract class RecreateIndustrialWorldMixin {
    @Redirect(method = "recreateWorldData", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/packs/repository/ServerPacksSource;createPackRepository(Lnet/minecraft/world/level/storage/LevelStorageSource$LevelStorageAccess;)Lnet/minecraft/server/packs/repository/PackRepository;"))
    private PackRepository copperline$newWorldPacks(LevelStorageSource.LevelStorageAccess source) {
        return ServerPacksSource.createPackRepository(source.getLevelPath(LevelResource.DATAPACK_DIR),
                source.parent().getWorldDirValidator());
    }
}
