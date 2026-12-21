package dev.zythis.coppermine;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import top.theillusivec4.curios.api.type.ICuriosMenu;

/** An inventory visit can include personal-menu detours; its source remains the same server-verified table. */
@EventBusSubscriber(modid = "coppermine")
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
        var current = player.containerMenu;
        if (!player.isAlive() || player.isSpectator() || !personalInventory(player, current) || !current.stillValid(player)) {
            TARGETS.remove(player); return Result.INVALID;
        }
        // A delayed request must not close a cursor stack into a full backpack or duplicate a drag transaction.
        if (!current.getCarried().isEmpty() || !player.inventoryMenu.getCarried().isEmpty()) {
            current.broadcastChanges();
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
        // Close only after validation. Vanilla/Curios return their crafting inputs; both cursors are empty.
        player.closeContainer();
        return player.openMenu(table, table.getBlockPos()).isPresent() ? Result.OPENED : Result.INVALID;
    }

    private static boolean personalInventory(ServerPlayer player, AbstractContainerMenu menu) {
        return menu == player.inventoryMenu || ModList.get().isLoaded("curios") && menu instanceof ICuriosMenu;
    }

    private static boolean detour(ServerPlayer player, AbstractContainerMenu menu, Target target) {
        if (!menu.stillValid(player)) return false;
        if (personalInventory(player, menu) || menu instanceof BeltMenu || menu instanceof SkillTreeMenu) return true;
        if (menu instanceof ProjectTableMenu table)
            return table.inventoryReturnTarget() == target.table() || table.beltWorkshop();
        if (menu instanceof AdvancedRefineryMenu refinery)
            return refinery.inventoryReturnTarget() == target.table() || refinery.beltWorkshop();
        return false;
    }

    static void cancel(ServerPlayer player, UUID ticket) {
        var target = TARGETS.get(player);
        if (target != null && target.ticket().equals(ticket)) TARGETS.remove(player);
    }

    @SubscribeEvent static void closed(PlayerContainerEvent.Close event) {
        // Opening Curios does not close InventoryMenu. Its return toggle closes only the Curios menu.
        // Our personal shortcuts likewise leave InventoryMenu open until their server menu arrives.
        if (event.getContainer() instanceof InventoryMenu && event.getEntity() instanceof ServerPlayer player)
            TARGETS.remove(player);
    }

    @SubscribeEvent static void opened(PlayerContainerEvent.Open event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var target = TARGETS.get(player);
        if (target != null && !detour(player, event.getContainer(), target)) {
            TARGETS.remove(player);
            PacketDistributor.sendToPlayer(player, new ProjectTableReturnClosedPayload(target.ticket()));
        }
    }

    @SubscribeEvent static void logout(PlayerEvent.PlayerLoggedOutEvent event) { TARGETS.remove(event.getEntity()); }
    @SubscribeEvent static void dimension(PlayerEvent.PlayerChangedDimensionEvent event) { TARGETS.remove(event.getEntity()); }
    @SubscribeEvent static void stopped(ServerStoppedEvent event) { TARGETS.clear(); }
}
