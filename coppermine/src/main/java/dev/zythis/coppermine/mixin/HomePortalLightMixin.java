package dev.zythis.coppermine.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.zythis.coppermine.HomePortals;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Vanilla lights portal frames only in its own Overworld and Nether; the home worlds count too (#581). */
@Mixin(BaseFireBlock.class)
abstract class HomePortalLightMixin {
    @ModifyReturnValue(method="inPortalDimension",at=@At("RETURN"))
    private static boolean coppermine$homeWorldsLight(boolean lights,Level level){return lights||HomePortals.lights(level.dimension());}
}
