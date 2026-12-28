package dev.zythis.coppermine;

import dev.ftb.mods.ftbchunks.api.Protection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Fitting and refund use the actual hand, lock and claim at the instant of the action. */
@EventBusSubscriber(modid = "coppermine")
final class TieredStorageGuard {
    private TieredStorageGuard() {}

    static boolean canUse(ServerPlayer player, TieredStorageEntity storage) {
        var pos = storage.getBlockPos();
        return storage.available() && storage.getLevel() == player.level() && player.isAlive()
                && !player.isSpectator() && player.canInteractWithBlock(pos, 0)
                && storage.getLootTable() == null && storage.canOpen(player)
                && !HubContent.guarded(player, player.level()) && player.serverLevel().mayInteract(player, pos)
                && IntegrationContent.previewClaim(player, pos, InteractionHand.MAIN_HAND, Protection.INTERACT_BLOCK);
    }

    static boolean canModify(ServerPlayer player, TieredStorageEntity storage, InteractionHand hand) {
        return canUse(player, storage) && player.mayBuild()
                && IntegrationContent.previewClaim(player, storage.getBlockPos(), hand, Protection.EDIT_BLOCK)
                && IntegrationContent.previewClaim(player, storage.getBlockPos(), hand, Protection.INTERACT_BLOCK);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void install(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getEntity().isShiftKeyDown() || !(event.getItemStack().getItem() instanceof StorageMatrixItem)
                || event.getUseItem() == TriState.FALSE || event.getUseBlock() == TriState.FALSE
                || !(event.getLevel().getBlockEntity(event.getPos()) instanceof TieredStorageEntity storage)) return;
        if (event.getEntity() instanceof ServerPlayer player) {
            if (!canModify(player, storage, event.getHand())) {
                Copperline.say(player, "Check access, the lock and any unopened loot before fitting a Storage Matrix.");
            } else if (StorageUpgrade.inUse(player.level(), storage)) {
                Copperline.say(player, "Close this container before fitting a Storage Matrix.");
            } else {
                var hand = player.getItemInHand(event.getHand());
                int paid = storage.fit(hand);
                if (paid > 0 && !player.getAbilities().instabuild) hand.shrink(paid);
                var stock = storage.stock();
                int next = stock == null ? 0 : stock.nextGrade();
                String progress = "All nine grades are full.";
                if (next < StorageMatrixItem.TIER_STACKS.length) {
                    int left = StorageMatrixItem.sockets(next) - (stock == null ? 0 : stock.matrixCount(next));
                    progress = "Next fitting is " + left + " × "
                            + ProjectTableContent.MATRICES.get(next).get().getDescription().getString() + ".";
                }
                if (storage.protectedStock() && stock == null)
                    Copperline.say(player, "Storage needs recovery. The original data has been kept.");
                else Copperline.say(player, (paid > 0 ? "Installed " + paid + ". " : "No fitting installed. ") + progress);
            }
        }
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        event.setCanceled(true);
    }

    static void refund(ServerPlayer player, TieredStorageEntity storage) {
        var stock = storage.stock();
        if (stock == null || !(player.containerMenu instanceof TieredStorageMenu menu) || menu.storage() != storage
                || !menu.getCarried().isEmpty() || !canModify(player, storage, InteractionHand.MAIN_HAND)) {
            Copperline.say(player, "You need permission to modify this storage.");
            return;
        }
        if (storage.viewers() > 1) {
            Copperline.say(player, "Wait for the other viewer to close this storage.");
            return;
        }
        int blocked = stock.refundBlockedSlot();
        if (blocked >= 0) {
            Copperline.say(player, stock.matrixCount(0) == 1 ? "Empty the storage before removing its last matrix."
                    : "Take items out of slot " + (blocked + 1) + " before removing this matrix.");
            return;
        }

        // Reserve a specific compatible player slot. Creative inventory insertion can otherwise
        // report success by deleting a refund, and a full backpack must never force a ground drop.
        var inventory = player.getInventory();
        var expected = new ItemStack(ProjectTableContent.MATRICES.get(stock.highestGrade()).get());
        int slot = inventory.getSlotWithRemainingSpace(expected);
        if (slot == -1) slot = inventory.getFreeSlot();
        if (slot == -1) {
            Copperline.say(player, "Make space in your inventory for the matrix.");
            return;
        }
        var fitting = storage.refund();
        if (fitting.isEmpty()) return;
        var previous = inventory.getItem(slot);
        if (previous.isEmpty()) inventory.setItem(slot, fitting);
        else previous.grow(1);
        inventory.setChanged();
        if (storage.stock() == null) player.closeContainer();
        Copperline.say(player, "Returned one " + fitting.getHoverName().getString() + ".");
    }
}
