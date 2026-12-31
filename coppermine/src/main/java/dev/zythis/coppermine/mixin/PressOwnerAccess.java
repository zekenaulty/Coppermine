package dev.zythis.coppermine.mixin;

import com.simibubi.create.foundation.advancement.AdvancementBehaviour;
import java.util.UUID;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Create saves the player who placed a machine for its own advancements. Read it, never change it. */
@Mixin(value = AdvancementBehaviour.class, remap = false)
public interface PressOwnerAccess {
    @Accessor("playerId") UUID coppermine$owner();
}
