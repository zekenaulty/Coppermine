package dev.zythis.coppermine.testmixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.zythis.coppermine.TestResources;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.stats.ServerStatsCounter;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Covers the shared viewers, direct constructors and subclasses without replacing their login behavior. */
@Mixin(ServerPlayer.class)
public abstract class TestPlayerMixin {
    @WrapOperation(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/players/PlayerList;getPlayerStats(Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/stats/ServerStatsCounter;"))
    private ServerStatsCounter copperline$own(PlayerList list, Player player, Operation<ServerStatsCounter> original) {
        TestResources.constructing(list, (ServerPlayer) player);
        return original.call(list, player);
    }
}
