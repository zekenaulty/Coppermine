package dev.zythis.coppermine.testmixin;

import dev.zythis.coppermine.OrdinarySave810;
import it.unimi.dsi.fastutil.longs.Long2LongMap;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkMap.class)
abstract class SaveChoice810 {
    @Shadow @Final private Long2LongMap chunkSaveCooldowns;

    @Inject(method = "saveChunkIfNeeded", at = @At("HEAD"))
    private void before(ChunkHolder holder, CallbackInfoReturnable<Boolean> call) {
        OrdinarySave810.inspect((ChunkMap)(Object)this, holder, chunkSaveCooldowns, false);
    }

    @Inject(method = "saveChunkIfNeeded", at = @At("RETURN"))
    private void after(ChunkHolder holder, CallbackInfoReturnable<Boolean> call) {
        if (call.getReturnValueZ())
            OrdinarySave810.inspect((ChunkMap)(Object)this, holder, chunkSaveCooldowns, true);
    }

    @Inject(method = "saveAllChunks", at = @At("HEAD"))
    private void saving(boolean flush, CallbackInfo call) {
        OrdinarySave810.pass((ChunkMap)(Object)this, flush);
    }
}
