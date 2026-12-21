package dev.mycraft.copperline.mixin;

import dev.mycraft.copperline.IndustrialRecipePack;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** AddPackFindersEvent lacks the world path. Bind the recipe pack when vanilla opens this exact save. */
@Mixin(ServerPacksSource.class)
abstract class IndustrialPackMixin {
    @Inject(method = "createPackRepository(Lnet/minecraft/world/level/storage/LevelStorageSource$LevelStorageAccess;)Lnet/minecraft/server/packs/repository/PackRepository;",
            at = @At("RETURN"))
    private static void copperline$profiles(LevelStorageSource.LevelStorageAccess world, CallbackInfoReturnable<PackRepository> result) {
        IndustrialRecipePack.attach(world.getLevelPath(LevelResource.ROOT), result.getReturnValue());
    }
}
