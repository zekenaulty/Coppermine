package dev.zythis.coppermine;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/** Return live workshop contents before shutdown saves the players and disconnects them. */
@EventBusSubscriber(modid = "coppermine")
public final class WorkshopShutdown {
    private WorkshopShutdown() {}

    // Let the arena's normal-priority settlement handle its own players and overflow first.
    @SubscribeEvent(priority = EventPriority.LOW)
    static void stopping(ServerStoppingEvent event) {
        for (var player : event.getServer().getPlayerList().getPlayers()) close(player);
    }

    static void close(ServerPlayer player) {
        // Player NBT omits the cursor. Normal removal also returns Belt loans and clears transient docks.
        if (player.containerMenu instanceof StationInventoryMenu) player.closeContainer();
    }
}
