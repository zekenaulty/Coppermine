package dev.mycraft.copperline;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/** One inventory visit may return to its server-verified source table; no client-supplied location is trusted. */
@EventBusSubscriber(modid = "mycraft")
public final class ProjectTableInventoryReturn {
    enum Result { AVAILABLE, OPENED, BLOCKED, INVALID }
    private record Target(UUID ticket, ResourceKey<Level> dimension, ProjectTableEntity table) { }
    private static final Map<ServerPlayer, Target> TARGETS = new IdentityHashMap<>();

    private ProjectTableInventoryReturn() { }

    static Result remember(ServerPlayer player, int menuId, UUID ticket) {
        if (!player.isAlive() || player.isSpectator() || !(player.containerMenu instanceof ProjectTableMenu menu)
                || menu.containerId != menuId || !menu.stillValid(player) || !menu.getCarried().isEmpty()
                || !player.inventoryMenu.getCarried().isEmpty()) return Result.INVALID;
        var table = menu.inventoryReturnTarget();
        if (table == null) return Result.INVALID;
        TARGETS.put(player, new Target(ticket, player.level().dimension(), table));
        return Result.AVAILABLE;
    }

    static Result open(ServerPlayer player, UUID ticket) {
        var target = TARGETS.get(player);
        if (target == null || !target.ticket().equals(ticket)) return Result.INVALID;
        if (!player.isAlive() || player.isSpectator() || player.containerMenu != player.inventoryMenu) {
            TARGETS.remove(player); return Result.INVALID;
        }
        // A delayed request must not close a cursor stack into a full backpack or duplicate a drag transaction.
        if (!player.inventoryMenu.getCarried().isEmpty()) {
            player.inventoryMenu.broadcastChanges(); return Result.BLOCKED;
        }
        var table = target.table();
        if (!target.dimension().equals(player.level().dimension()) || table.isRemoved()
                || table.getLevel() != player.level() || !table.stillValid(player) || !table.canOpen(player)
                || !table.portable() && (!player.serverLevel().hasChunkAt(table.getBlockPos())
                    || ProjectTableEntity.at(player.serverLevel(), table.getBlockPos()) != table
                    || !player.canInteractWithBlock(table.getBlockPos(), 0)
                    || !IntegrationContent.mayModify(player, table.getBlockPos(), InteractionHand.MAIN_HAND))) {
            TARGETS.remove(player); return Result.INVALID;
        }
        TARGETS.remove(player);
        // Close the inventory only after validation. Vanilla returns its crafting inputs; the cursor is empty.
        player.closeContainer();
        return player.openMenu(table, table.getBlockPos()).isPresent() ? Result.OPENED : Result.INVALID;
    }

    static void cancel(ServerPlayer player, UUID ticket) {
        var target = TARGETS.get(player);
        if (target != null && target.ticket().equals(ticket)) TARGETS.remove(player);
    }

    @SubscribeEvent static void closed(PlayerContainerEvent.Close event) {
        if (event.getContainer() instanceof InventoryMenu && event.getEntity() instanceof ServerPlayer player)
            TARGETS.remove(player);
    }

    @SubscribeEvent static void opened(PlayerContainerEvent.Open event) {
        if (event.getEntity() instanceof ServerPlayer player) TARGETS.remove(player);
    }

    @SubscribeEvent static void logout(PlayerEvent.PlayerLoggedOutEvent event) { TARGETS.remove(event.getEntity()); }
    @SubscribeEvent static void dimension(PlayerEvent.PlayerChangedDimensionEvent event) { TARGETS.remove(event.getEntity()); }
    @SubscribeEvent static void stopped(ServerStoppedEvent event) { TARGETS.clear(); }
}
