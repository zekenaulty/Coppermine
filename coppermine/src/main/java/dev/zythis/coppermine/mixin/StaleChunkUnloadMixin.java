package dev.zythis.coppermine.mixin;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A chunk asked for again while it waits to unload goes back into use, but vanilla keeps its unload task, which queues
 * itself again for as long as the chunk is generating. A stopping server empties that queue with no time limit, on the
 * thread generation needs, so it never stops (#560). Vanilla ignores the task once the chunk is ready, because the
 * chunk no longer waits to unload, so it can be dropped at once. A later unload queues its own task.
 */
@Mixin(ChunkMap.class)
abstract class StaleChunkUnloadMixin {
    @Shadow @Final private Long2ObjectLinkedOpenHashMap<ChunkHolder> pendingUnloads;

    @Inject(method="scheduleUnload",at=@At("HEAD"),cancellable=true)
    private void coppermine$dropStaleUnload(long pos,ChunkHolder holder,CallbackInfo ci){
        if(pendingUnloads.get(pos)!=holder)ci.cancel();
    }
}
