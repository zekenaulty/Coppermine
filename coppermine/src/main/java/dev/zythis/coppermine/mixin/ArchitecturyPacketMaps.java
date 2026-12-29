package dev.zythis.coppermine.mixin;

import java.util.Collections;
import java.util.Map;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Architectury 13.0.12 allocates plain HashMaps here. Parallel NeoForge mod constructors
 * can lose even distinct packet IDs during a resize, leaving a transformer without a codec.
 * Wrap before class initialization publishes the tables to any registering thread. Keep
 * the original maps and null semantics. No change to packet formats or send/receive logic.
 */
@Mixin(targets = "dev.architectury.impl.NetworkAggregator", remap = false)
abstract class ArchitecturyPacketMaps {
    @Shadow @Final @Mutable public static Map<?, ?> C2S_TYPE;
    @Shadow @Final @Mutable public static Map<?, ?> S2C_TYPE;
    @Shadow @Final @Mutable public static Map<?, ?> C2S_RECEIVER;
    @Shadow @Final @Mutable public static Map<?, ?> S2C_RECEIVER;
    @Shadow @Final @Mutable public static Map<?, ?> C2S_CODECS;
    @Shadow @Final @Mutable public static Map<?, ?> S2C_CODECS;
    @Shadow @Final @Mutable public static Map<?, ?> C2S_TRANSFORMERS;
    @Shadow @Final @Mutable public static Map<?, ?> S2C_TRANSFORMERS;

    @Inject(method = "<clinit>", at = @At("RETURN"), require = 1)
    private static void coppermine$guardPacketRegistration(CallbackInfo ci) {
        C2S_TYPE = Collections.synchronizedMap(C2S_TYPE);
        S2C_TYPE = Collections.synchronizedMap(S2C_TYPE);
        C2S_RECEIVER = Collections.synchronizedMap(C2S_RECEIVER);
        S2C_RECEIVER = Collections.synchronizedMap(S2C_RECEIVER);
        C2S_CODECS = Collections.synchronizedMap(C2S_CODECS);
        S2C_CODECS = Collections.synchronizedMap(S2C_CODECS);
        C2S_TRANSFORMERS = Collections.synchronizedMap(C2S_TRANSFORMERS);
        S2C_TRANSFORMERS = Collections.synchronizedMap(S2C_TRANSFORMERS);
    }
}
