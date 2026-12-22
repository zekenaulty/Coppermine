package dev.zythis.coppermine.testmixin;

import net.neoforged.fml.loading.FMLEnvironment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Works around a JourneyMap 6.0.11 vs. NeoForge GameTestServer dist-check mismatch (#394).
 *
 * Vanilla GameTestServer.isDedicatedServer() returns false even though runGameTestServer runs on
 * Dist.DEDICATED_SERVER. JourneyMap's PermissionsManager.getPlayerConfig() checks
 * !Services.COMMON_SERVICE.isDedicatedServer() before touching Minecraft.getInstance(), which
 * RuntimeDistCleaner forbids on Dist.DEDICATED_SERVER. Real dedicated servers and singleplayer
 * clients are unaffected; only -PcopperTests builds load this mixin.
 */
@Pseudo
@Mixin(targets = "journeymap.common.helpers.NeoForgeHooks", remap = false)
public abstract class JourneyMapGameTestMixin {
    @Inject(method = "isDedicatedServer", at = @At("HEAD"), cancellable = true, remap = false)
    private void coppermine$treatHeadlessDistAsDedicated(CallbackInfoReturnable<Boolean> cir) {
        if (FMLEnvironment.dist.isDedicatedServer()) {
            cir.setReturnValue(true);
        }
    }
}
