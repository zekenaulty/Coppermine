package dev.zythis.coppermine.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.zythis.coppermine.BeltRecipeTransfer;
import dev.zythis.coppermine.client.BeltJeiSource;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IStackHelper;
import mezz.jei.api.recipe.transfer.IRecipeTransferContext;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import mezz.jei.api.recipe.transfer.IRecipeTransferInfo;
import mezz.jei.common.network.packets.PacketRecipeTransferResult;
import mezz.jei.common.transfer.RecipeTransferOperationsResult;
import mezz.jei.common.transfer.TransferOperation;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * JEI 19.76.1.484: lets its standard + button count the worn belt on menus with the Bag / Belt switch (#955). Belt
 * supplies join JEI's own search as sources past the end of the menu, and a plan that needs them goes out as a
 * {@link BeltRecipeTransfer}. A plan the bag can pay for alone stays entirely JEI's.
 */
@Pseudo
@Mixin(targets = "mezz.jei.library.transfer.BasicRecipeTransferHandler", remap = false)
abstract class BeltJeiPlan {
    private static final String PLAN = "transferRecipeInternal";
    @Shadow @Final private IRecipeTransferHandlerHelper handlerHelper;
    @Shadow @Final private IRecipeTransferInfo<AbstractContainerMenu, Object> transferInfo;

    @WrapOperation(method = PLAN, at = @At(value = "INVOKE",
            target = "Lmezz/jei/common/transfer/RecipeTransferUtil;getRecipeTransferOperations(Lmezz/jei/api/helpers/IStackHelper;Ljava/util/Map;Ljava/util/List;Ljava/util/List;)Lmezz/jei/common/transfer/RecipeTransferOperationsResult;"))
    private RecipeTransferOperationsResult coppermine$search(IStackHelper helper, Map<Slot, ItemStack> available, List<IRecipeSlotView> required,
            List<Slot> grid, Operation<RecipeTransferOperationsResult> original, @Local(argsOnly = true) AbstractContainerMenu menu,
            @Local(argsOnly = true) Player player, @Local(argsOnly = true, ordinal = 0) boolean maximum, @Share("belt") LocalRef<BeltJeiSource> source) {
        var ordinary = original.call(helper, available, required, grid);
        if (ordinary.missingItems.isEmpty() && !maximum) return ordinary;
        var belt = BeltJeiSource.of(menu, player);
        if (belt == null) return ordinary;
        var more = belt.with(available);
        var plan = original.call(helper, more, required, grid);
        if (!plan.missingItems.isEmpty()) return plan; // Marks only what neither side has.
        if (!belt.accept(plan.results, more)) return ordinary;
        source.set(belt);
        return plan;
    }

    @WrapOperation(method = PLAN, at = @At(value = "INVOKE",
            target = "Lmezz/jei/common/transfer/RecipeTransferUtil;validateSlots(Lnet/minecraft/world/entity/player/Player;Ljava/util/Collection;Ljava/util/Collection;Ljava/util/Collection;)Z"))
    private boolean coppermine$check(Player player, Collection<TransferOperation> moves, Collection<Slot> grid, Collection<Slot> inventory,
            Operation<Boolean> original, @Share("belt") LocalRef<BeltJeiSource> source) {
        // The belt's sources have no slot in the menu. The rest of JEI's checks still apply.
        return original.call(player, source.get() == null ? moves : source.get().ordinary(moves), grid, inventory);
    }

    @Inject(method = PLAN, cancellable = true, at = @At(value = "INVOKE",
            target = "Lmezz/jei/api/recipe/transfer/IRecipeTransferInfo;requireCompleteSets(Lnet/minecraft/world/inventory/AbstractContainerMenu;Ljava/lang/Object;)Z"))
    private void coppermine$send(AbstractContainerMenu menu, Object recipe, IRecipeSlotsView slots, Player player, boolean maximum, boolean execute,
            IRecipeTransferContext<?, ?> context, CallbackInfoReturnable<IRecipeTransferError> result, @Share("belt") LocalRef<BeltJeiSource> source) {
        if (source.get() == null) return;
        if (player.containerMenu != menu) { result.setReturnValue(handlerHelper.createInternalError()); return; }
        var request = source.get().request(transferInfo.getRecipeSlots(menu, recipe), transferInfo.getInventorySlots(menu, recipe), maximum,
            transferInfo.requireCompleteSets(menu, recipe), context == null ? -1 : context.getTransferId());
        if (!request.fits(player.registryAccess())) {
            result.setReturnValue(handlerHelper.createUserErrorWithTooltip(Component.translatable("gui.coppermine.project_table.jei_unavailable")));
            return;
        }
        if (context != null) PacketRecipeTransferResult.registerPendingRecipeTransfer(context);
        PacketDistributor.sendToServer(request);
        result.setReturnValue(null);
    }
}
