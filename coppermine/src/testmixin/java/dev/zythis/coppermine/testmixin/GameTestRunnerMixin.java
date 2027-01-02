package dev.zythis.coppermine.testmixin;

import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Lets go of test players once their batch has ended. A real player's advancement listeners and stats are dropped
 * at logout. Most test players never log out, and each one kept its menus, inventory and over a megabyte of
 * listeners until the whole suite ran out of memory.
 */
@Mixin(GameTestRunner.class)
public abstract class GameTestRunnerMixin {
    @Shadow @Final ServerLevel level;

    @Inject(method = "runBatch", at = @At("HEAD"))
    private void copperline$releasePlayers(int batch, CallbackInfo callback) {
        var players = level.getServer().getPlayerList();
        var held = (PlayerListAccessor) players;
        held.copperline$advancements().entrySet().removeIf(entry -> {
            if (players.getPlayer(entry.getKey()) != null) return false;
            entry.getValue().stopListening();
            return true;
        });
        held.copperline$stats().keySet().removeIf(id -> players.getPlayer(id) == null);
    }
}
