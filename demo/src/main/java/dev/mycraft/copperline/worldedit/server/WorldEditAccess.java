package dev.mycraft.copperline.worldedit.server;

import dev.mycraft.copperline.CopperlineConfig;
import dev.mycraft.copperline.worldedit.common.WorldEditItems;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Who may use WorldEdit. A player needs a WorldEdit Wand anywhere in their inventory and the configured
 * command permission level (0 by default). Without a wand the commands are absent from the player's
 * command tree and fail to parse. Console and function sources need operator level 2.
 */
public final class WorldEditAccess {
    /** Operator level for sources that are not players, matching vanilla's game-master commands. */
    public static final int NON_PLAYER_LEVEL = 2;
    private static final Map<UUID, Boolean> SENT = new ConcurrentHashMap<>();

    private WorldEditAccess() {
    }

    public static boolean carriesWand(Player player) {
        return player.getInventory().contains(WorldEditItems::isWand)
                || WorldEditItems.isWand(player.containerMenu.getCarried());
    }

    public static boolean canUse(CommandSourceStack source) {
        if (source.getEntity() instanceof ServerPlayer player) {
            return !(player instanceof FakePlayer)
                    && source.hasPermission(CopperlineConfig.worldEditPermission())
                    && carriesWand(player);
        }
        return source.getEntity() == null && source.hasPermission(NON_PLAYER_LEVEL);
    }

    public static boolean canUse(ServerPlayer player) {
        return !(player instanceof FakePlayer)
                && player.hasPermissions(CopperlineConfig.worldEditPermission())
                && carriesWand(player);
    }

    /** Resend the command tree when wand access changes, so suggestions match what the server accepts. */
    static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer
                || player.tickCount % 10 != 0) {
            return;
        }
        boolean allowed = canUse(player);
        Boolean previous = SENT.put(player.getUUID(), allowed);
        if (previous != null && previous != allowed) {
            player.server.getCommands().sendCommands(player);
        }
    }

    static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) SENT.put(player.getUUID(), canUse(player));
    }

    static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        SENT.remove(event.getEntity().getUUID());
        WorldEditServerState.forget(event.getEntity().getUUID());
    }
}
