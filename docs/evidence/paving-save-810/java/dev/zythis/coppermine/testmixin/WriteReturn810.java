package dev.zythis.coppermine.testmixin;

import dev.zythis.coppermine.OrdinarySave810;
import java.nio.file.Path;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFileStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RegionFileStorage.class)
abstract class WriteReturn810 {
    @Shadow @Final private Path folder;

    // Normal return is after the chunk output stream closes and publishes its offset.
    @Inject(method = "write", at = @At("RETURN"))
    private void completed(ChunkPos pos, CompoundTag data, CallbackInfo call) {
        OrdinarySave810.written(folder, pos, data != null);
    }
}
