package dev.zythis.coppermine.testmixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.zythis.coppermine.GameTestMemory;
import dev.zythis.coppermine.TestResources;
import java.util.Set;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTestBatch;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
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

    @Shadow GameTestBatch currentBatch;
    @Unique private Set<UUID> copperline$existingAdvancements;
    @Unique private Set<UUID> copperline$existingStats;

    // GameTestTicker.clear() can stop a batch without marking unfinished attempts done.
    @WrapMethod(method = "stop")
    private void copperline$cancel(Operation<Void> stop) {
        try {
            stop.call();
        } finally {
            if (currentBatch != null) {
                for (var info : currentBatch.gameTestInfos())
                    ((TestResources.Owner) info).copperline$endAttempt();
            }
        }
    }

    @Inject(method = "runBatch", at = @At("HEAD"))
    private void copperline$releasePlayers(int batch, CallbackInfo callback) {
        var players = level.getServer().getPlayerList();
        var held = (PlayerListAccessor) players;
        // Preserve registrations from before this runner, including offline fixtures.
        if (copperline$existingAdvancements == null) {
            copperline$existingAdvancements = Set.copyOf(held.copperline$advancements().keySet());
            copperline$existingStats = Set.copyOf(held.copperline$stats().keySet());
            return;
        }
        int advancements = held.copperline$advancements().size();
        int stats = held.copperline$stats().size();
        held.copperline$advancements().entrySet().removeIf(entry -> {
            if (copperline$existingAdvancements.contains(entry.getKey()) || players.getPlayer(entry.getKey()) != null) return false;
            entry.getValue().stopListening();
            return true;
        });
        held.copperline$stats().keySet().removeIf(id -> !copperline$existingStats.contains(id) && players.getPlayer(id) == null);
        if (batch != 0 && currentBatch != null && level.getServer() instanceof GameTestServer server) {
            GameTestMemory.sample(server, "batch", currentBatch.name(), currentBatch.gameTestInfos().size(),
                    advancements - held.copperline$advancements().size(), stats - held.copperline$stats().size());
        }
    }
}
