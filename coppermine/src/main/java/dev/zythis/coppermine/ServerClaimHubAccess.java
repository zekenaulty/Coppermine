package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Public Hub actions within the server claim; all other FTB protection remains in force. */
@EventBusSubscriber(modid = "coppermine")
public final class ServerClaimHubAccess {
    private ServerClaimHubAccess() { }

    private static boolean visitor(ServerPlayer player, BlockPos position) {
        var level = player.serverLevel();
        return !(player instanceof FakePlayer) && player.isAlive() && !player.isSpectator()
            && HubContent.isHub(level) && level.hasChunkAt(position)
            && player.canInteractWithBlock(position, 0) && level.mayInteract(player, position)
            && ServerClaims.owns(level, position);
    }

    /** A narrow read permission for the existing copper/Omni hydraulic lesson, never an edit permission. */
    static boolean mayInspect(ServerPlayer player, BlockPos position) {
        if (!visitor(player, position) || !player.isShiftKeyDown()
                || !Copperline.inspector(player.getMainHandItem())) return false;
        var level = player.serverLevel();
        return HydraulicCommission.target(level.getBlockState(position))
            && Copperline.relevant(level, position, player.getMainHandItem());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void rightClick(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || event.getUseBlock() == TriState.FALSE
                || event.getUseItem() == TriState.FALSE || !(event.getEntity() instanceof ServerPlayer player)
                || !visitor(player, event.getPos())) return;

        // These existing handlers expose a copied, immutable manual and a stock count, never exhibit storage.
        HubContent.readHubManual(event);
        if (event.isCanceled()) return;
        HubContent.showAssayStock(event);
        if (event.isCanceled()) return;

        if (mayInspect(player, event.getPos())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.CONSUME);
            HydraulicCommission.inspect(player, event.getPos());
            return;
        }

        if (!player.getMainHandItem().isEmpty()) return;
        var state = player.serverLevel().getBlockState(event.getPos());
        if (!(state.getBlock() instanceof HubContent.GateBlock) && !state.is(DungeonContent.GATE.get())) return;
        // Use the existing travel action, including its own arrival/ownership checks. No block permission is granted.
        event.setCanceled(true);
        event.setCancellationResult(state.useWithoutItem(player.serverLevel(), player, event.getHitVec()));
    }
}
