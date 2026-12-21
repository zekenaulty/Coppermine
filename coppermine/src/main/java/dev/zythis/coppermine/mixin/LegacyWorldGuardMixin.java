package dev.zythis.coppermine.mixin;

import dev.zythis.coppermine.LegacyWorldGuard;
import java.io.IOException;
import java.nio.file.Path;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelStorageSource.class)
abstract class LegacyWorldGuardMixin {
    @Shadow public abstract Path getLevelPath(String levelId);

    // Both WorldOpenFlows and dedicated Main use this path. Wait for symlink validation, stop before session.lock.
    @Inject(method = "validateAndCreateAccess", at = @At(value = "NEW",
            target = "net/minecraft/world/level/storage/LevelStorageSource$LevelStorageAccess"))
    private void coppermine$guardWorld(String levelId, CallbackInfoReturnable<LevelStorageSource.LevelStorageAccess> result)
            throws IOException {
        LegacyWorldGuard.check(getLevelPath(levelId));
    }
}
