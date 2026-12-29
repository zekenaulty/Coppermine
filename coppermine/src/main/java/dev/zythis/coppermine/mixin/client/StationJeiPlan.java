package dev.zythis.coppermine.mixin.client;

import com.llamalad7.mixinextras.sugar.Local;
import dev.zythis.coppermine.ProjectTableMenu;
import dev.zythis.coppermine.StationRecipeRequest;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.transfer.IRecipeTransferContext;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import mezz.jei.common.network.packets.PacketRecipeTransferResult;
import mezz.jei.common.transfer.RecipeTransferOperationsResult;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.network.PacketDistributor;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** JEI 19.76.1.484, after validating the final plan, before the result/legacy send split. */
@Pseudo
@Mixin(targets = "mezz.jei.library.transfer.BasicRecipeTransferHandler", remap = false)
abstract class StationJeiPlan {
    @Shadow @Final private IRecipeTransferHandlerHelper handlerHelper;

    @Inject(method = "transferRecipeInternal", cancellable = true, require = 1,
            at = @At(value = "INVOKE", target = "Lmezz/jei/api/recipe/transfer/IRecipeTransferInfo;requireCompleteSets(Lnet/minecraft/world/inventory/AbstractContainerMenu;Ljava/lang/Object;)Z"))
    private void coppermine$plan(AbstractContainerMenu container, Object recipe, IRecipeSlotsView slots,
            Player player, boolean maximum, boolean execute, IRecipeTransferContext<?, ?> context,
            CallbackInfoReturnable<IRecipeTransferError> result, @Local RecipeTransferOperationsResult plan) {
        if (!(container instanceof ProjectTableMenu menu) || !execute) return;
        if (player.containerMenu != menu || !(recipe instanceof RecipeHolder<?> holder)) {
            result.setReturnValue(handlerHelper.createInternalError());
            return;
        }
        var moves = plan.results.stream().map(op -> new StationRecipeRequest.Move(
                op.inventorySlotId(), op.craftingSlotId(), op.count(),
                menu.getSlot(op.inventorySlotId()).getItem().copyWithCount(1))).toList();
        var request = new StationRecipeRequest(menu.containerId, menu.transferPlan(), holder.id(), maximum,
                context == null ? -1 : context.getTransferId(), moves);
        if (!request.fits(player.registryAccess())) {
            result.setReturnValue(handlerHelper.createUserErrorWithTooltip(
                    Component.translatable("gui.coppermine.project_table.jei_unavailable")));
            return;
        }
        if (context != null) PacketRecipeTransferResult.registerPendingRecipeTransfer(context);
        PacketDistributor.sendToServer(request);
        result.setReturnValue(null);
    }
}
