package dev.zythis.coppermine.testmixin;

import dev.zythis.coppermine.IndustrialProfile;
import dev.zythis.coppermine.ProductionBenchmark;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Lets a production benchmark (#395) apply one profile's progression rules on the GameTest server, which always
 * runs Normal. Only -PcopperTests builds load this mixin. It changes nothing unless a benchmark has set a profile,
 * and the benchmark batch runs alone, so no other test sees the change.
 */
@Mixin(targets = "dev.zythis.coppermine.ProgressionConfig")
public abstract class BenchmarkRulesMixin {
    @Redirect(method = "current", at = @At(value = "INVOKE",
            target = "Ldev/zythis/coppermine/IndustrialProfile;active(Lnet/minecraft/server/MinecraftServer;)Ldev/zythis/coppermine/IndustrialProfile;"))
    private static IndustrialProfile coppermine$benchmarkRules(MinecraftServer server) {
        var rules = ProductionBenchmark.rules();
        return rules != null ? rules : IndustrialProfile.active(server);
    }
}
