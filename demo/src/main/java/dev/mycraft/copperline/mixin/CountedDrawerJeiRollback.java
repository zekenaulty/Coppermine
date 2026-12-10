package dev.mycraft.copperline.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.mycraft.copperline.ProjectTableMenu;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** JEI snapshots only a normal stack for a failed transfer. Preserve the hidden count for that one attempt. */
@Pseudo
@Mixin(targets="mezz.jei.common.transfer.BasicRecipeTransferHandlerServer",remap=false)
public abstract class CountedDrawerJeiRollback {
    @WrapOperation(method="removeOneSetOfItemsFromInventory",at=@At(value="INVOKE",target="Lnet/minecraft/world/inventory/Slot;getItem()Lnet/minecraft/world/item/ItemStack;"))
    private static ItemStack copperline$snapshot(Slot slot,Operation<ItemStack> original,@Share("drawerCounts")LocalRef<Map<Slot,Integer>> saved){
        if(ProjectTableMenu.isDrawerSlot(slot)){
            if(saved.get()==null)saved.set(new IdentityHashMap<>());
            saved.get().putIfAbsent(slot,ProjectTableMenu.storedCount(slot));
        }
        return original.call(slot);
    }
    @WrapOperation(method="removeOneSetOfItemsFromInventory",at=@At(value="INVOKE",target="Lnet/minecraft/world/inventory/Slot;set(Lnet/minecraft/world/item/ItemStack;)V"))
    private static void copperline$restore(Slot slot,ItemStack stack,Operation<Void> original,@Share("drawerCounts")LocalRef<Map<Slot,Integer>> saved){
        var n=saved.get()==null?null:saved.get().get(slot);
        if(n==null||!ProjectTableMenu.restoreJeiDrawer(slot,stack,n))original.call(slot,stack);
    }
}
