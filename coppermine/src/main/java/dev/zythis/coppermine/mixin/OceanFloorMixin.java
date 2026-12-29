package dev.zythis.coppermine.mixin;

import dev.zythis.coppermine.OceanFloor;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.RandomState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FlatLevelSource.class)
abstract class OceanFloorMixin {
    @Inject(method = "buildSurface", at = @At("TAIL"))
    private void copperline$oceanFloor(WorldGenRegion region, StructureManager structures, RandomState random,
                                       ChunkAccess chunk, CallbackInfo ci) {
        OceanFloor.build((FlatLevelSource) (Object) this, region.getLevel().dimension(), random, chunk);
    }
}
