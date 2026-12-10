package dev.mycraft.copperline.mixin;

import com.simibubi.create.content.kinetics.KineticNetwork;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Create retains unloaded generator capacity separately from unloaded shafts and consumers. */
@Mixin(value=KineticNetwork.class,remap=false)
public interface KineticNetworkAccess {
    @Accessor("unloadedCapacity") float copperline$unloadedCapacity();
}
