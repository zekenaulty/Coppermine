package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/** Return live workshop contents before shutdown saves the players and disconnects them. */
@EventBusSubscriber(modid = "coppermine")
public final class WorkshopShutdown {
    private WorkshopShutdown() {}

    // The arena runs at normal priority and has separate overflow handling.
    @SubscribeEvent(priority = EventPriority.LOW)
    static void stopping(ServerStoppingEvent event) {
        for (var player : List.copyOf(event.getServer().getPlayerList().getPlayers())) close(player);
    }

    static void close(ServerPlayer player) {
        // Player NBT omits the cursor. Normal removal also returns Belt loans and clears transient docks.
        if (!(player.containerMenu instanceof StationInventoryMenu)) return;
        if (MonsterArena.inside(player) || MonsterArena.active(player)) return;
        player.closeContainer();
    }
}
