package dev.zythis.coppermine;

import mezz.jei.common.network.packets.PacketRecipeTransferResult;
import mezz.jei.common.transfer.BasicRecipeTransferHandlerServer;
import mezz.jei.common.transfer.TransferOperation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Loaded only with JEI. Keep payment, maximum sets and displaced stock in the existing transaction. */
public final class StationJeiOrders {
    private StationJeiOrders() {}

    static void handle(StationRecipeRequest request, ServerPlayer player, IPayloadContext ctx) {
        boolean success = apply(request, player);
        if (request.replyId() != -1) reply(request.replyId(), success, ctx);
    }
    static void reply(int id, boolean success, IPayloadContext ctx) { ctx.reply(new PacketRecipeTransferResult(id, success)); }

    static boolean apply(StationRecipeRequest request, ServerPlayer player) {
        if (!(player.containerMenu instanceof ProjectTableMenu menu)) return false;
        if (!request.matches(player, menu)) {
            if (menu.containerId == request.menuId() && menu.stillValid(player)) {
                if (menu.transferPlan() == request.ticket()) menu.advanceTransferPlan();
                StationRecipeRequest.refresh(menu, player);
            }
            return false;
        }
        menu.advanceTransferPlan();
        var operations = request.moves().stream().map(m -> new TransferOperation(m.from(), m.to(), m.count())).toList();
        boolean success = BasicRecipeTransferHandlerServer.setItemsWithResult(player, operations,
                menu.slots.subList(1, 10), menu.transferInventorySlots(), request.maximum(), true);
        if (!success) menu.broadcastFullState();
        return success;
    }
}
