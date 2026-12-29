package dev.zythis.coppermine.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.zythis.coppermine.VillageSpacing;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Both new starts and unsaved /locate predictions check this after the native random-spread roll. */
@Mixin(StructurePlacement.class)
abstract class VillageSpacingMixin {
    @ModifyReturnValue(method = "applyAdditionalChunkRestrictions", at = @At("RETURN"))
    private boolean coppermine$villageGap(boolean allowed, int x, int z, long seed) {
        return allowed && VillageSpacing.allowsNative((StructurePlacement) (Object) this, x, z, seed);
    }
}
