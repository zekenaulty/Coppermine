package dev.zythis.coppermine.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.zythis.coppermine.ProjectTableJeiTransfer;
import dev.zythis.coppermine.ProjectTableMenu;
import dev.zythis.coppermine.StationPlayerInventory;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** JEI snapshots only a normal stack for a failed transfer. Preserve the hidden count for that one attempt. */
@Pseudo
@Mixin(targets="mezz.jei.common.transfer.BasicRecipeTransferHandlerServer",remap=false)
public abstract class CountedDrawerJeiRollback {
    @Shadow private static ItemStack stowItem(Player player,Collection<Slot> slots,ItemStack stack){throw new AssertionError();}

    @Inject(method="setItemsWithResult",at=@At(value="INVOKE",target="Lmezz/jei/common/transfer/BasicRecipeTransferHandlerServer;takeItemsFromInventory(Lnet/minecraft/world/entity/player/Player;Ljava/util/List;Ljava/util/List;Ljava/util/List;ZZ)Ljava/util/Map;"),cancellable=true)
    private static void copperline$beforePayment(Player player,List<?> operations,List<Slot> grid,List<Slot> inventory,
            boolean maximum,boolean complete,CallbackInfoReturnable<Boolean> callback,
            @Share("tableTransfer")LocalRef<ProjectTableJeiTransfer> transfer){
        if(player instanceof ServerPlayer server&&player.containerMenu instanceof ProjectTableMenu menu){
            transfer.set(ProjectTableJeiTransfer.begin(server,menu,grid,inventory));
            if(transfer.get()==null)callback.setReturnValue(false);
        }
    }

    // JEI stows both the displaced grid and any excess ingredients. Let its normal single-stack
    // routine use the real slots, stopping before the bulk routine can drop a remainder.
    @WrapOperation(method="setItemsWithResult",at=@At(value="INVOKE",target="Lmezz/jei/common/transfer/BasicRecipeTransferHandlerServer;stowItems(Lnet/minecraft/world/entity/player/Player;Ljava/util/List;Ljava/util/List;)V"),require=2)
    private static void copperline$stow(Player player,List<Slot> inventory,List<ItemStack> stacks,Operation<Void> original,
            @Share("tableTransfer")LocalRef<ProjectTableJeiTransfer> transfer){
        var attempt=transfer.get();
        if(attempt==null){original.call(player,inventory,stacks);return;}
        for(var stack:stacks){
            if(attempt.failed())break;
            attempt.finishStowing(stowItem(player,inventory,stack));
        }
    }

    @Inject(method="setItemsWithResult",at=@At(value="INVOKE",target="Lnet/minecraft/world/inventory/AbstractContainerMenu;broadcastChanges()V"),cancellable=true)
    private static void copperline$beforePublish(CallbackInfoReturnable<Boolean> callback,
            @Share("tableTransfer")LocalRef<ProjectTableJeiTransfer> transfer){
        if(transfer.get()!=null&&transfer.get().failed()){
            transfer.get().refuse();
            callback.setReturnValue(false);
        }
    }

    @WrapOperation(method="removeOneSetOfItemsFromInventory",at=@At(value="INVOKE",target="Lnet/minecraft/world/inventory/Slot;getItem()Lnet/minecraft/world/item/ItemStack;"))
    private static ItemStack copperline$snapshot(Slot slot,Operation<ItemStack> original,@Share("drawerCounts")LocalRef<Map<Slot,Object>> saved){
        Object snapshot=ProjectTableMenu.isDrawerSlot(slot)?Integer.valueOf(ProjectTableMenu.storedCount(slot))
                :StationPlayerInventory.snapshotJeiBelt(slot);
        if(snapshot!=null){
            if(saved.get()==null)saved.set(new IdentityHashMap<>());
            saved.get().putIfAbsent(slot,snapshot);
        }
        return original.call(slot);
    }
    @WrapOperation(method="removeOneSetOfItemsFromInventory",at=@At(value="INVOKE",target="Lnet/minecraft/world/inventory/Slot;set(Lnet/minecraft/world/item/ItemStack;)V"))
    private static void copperline$restore(Slot slot,ItemStack stack,Operation<Void> original,@Share("drawerCounts")LocalRef<Map<Slot,Object>> saved){
        var n=saved.get()==null?null:saved.get().get(slot);
        if(n instanceof StationPlayerInventory.BeltTransferSnapshot belt){belt.restore(stack);return;}
        if(!(n instanceof Integer count)||!ProjectTableMenu.restoreJeiDrawer(slot,stack,count))original.call(slot,stack);
    }
}
