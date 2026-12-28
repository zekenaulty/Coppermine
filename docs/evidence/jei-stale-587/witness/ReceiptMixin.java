package jeitrace587.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.List;
import jeitrace587.Witness;
import mezz.jei.common.transfer.BasicRecipeTransferHandlerServer;
import mezz.jei.common.transfer.TransferOperation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;

/** Observe the whole native method, including early returns from other mixins. */
@Mixin(value = BasicRecipeTransferHandlerServer.class, remap = false)
abstract class ReceiptMixin {
    @WrapMethod(method = "setItemsWithResult", require = 1)
    private static boolean jeitrace587$observe(Player player, List<TransferOperation> operations,
            List<Slot> grid, List<Slot> inventory, boolean maximum, boolean complete, Operation<Boolean> original) {
        int id = Witness.sample(player, operations, grid, maximum, complete, 0, null);
        boolean result = original.call(player, operations, grid, inventory, maximum, complete);
        if (id != 0) Witness.sample(player, operations, grid, maximum, complete, id, result);
        return result;
    }
}
