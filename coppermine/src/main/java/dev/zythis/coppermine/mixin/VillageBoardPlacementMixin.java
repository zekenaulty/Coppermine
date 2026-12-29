package dev.zythis.coppermine.mixin;

import dev.zythis.coppermine.VillageBoards;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Work inside the generator's own clip after roads and buildings have had their turn. */
@Mixin(StructureStart.class)
abstract class VillageBoardPlacementMixin {
    @Inject(method = "placeInChunk", at = @At("TAIL"))
    private void coppermine$meetingBoard(WorldGenLevel level, StructureManager structures, ChunkGenerator generator,
            RandomSource random, BoundingBox clip, ChunkPos chunk, CallbackInfo callback) {
        VillageBoards.furnish(level, (StructureStart) (Object) this, clip);
    }
}
