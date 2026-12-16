package dev.mycraft.copperline.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.mycraft.copperline.ConduitSignals;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.SignalGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SignalGetter.class)
public interface ConduitSignalMixin {
    @ModifyReturnValue(method = "getSignal", at = @At("RETURN"))
    private int copperline$signal(int vanilla, BlockPos source, Direction face) {
        return this instanceof ServerLevel level ? ConduitSignals.read(level, source, face, false, vanilla) : vanilla;
    }

    @ModifyReturnValue(method = "getDirectSignal", at = @At("RETURN"))
    private int copperline$direct(int vanilla, BlockPos source, Direction face) {
        return this instanceof ServerLevel level ? ConduitSignals.read(level, source, face, true, vanilla) : vanilla;
    }
}
