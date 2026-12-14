package dev.mycraft.copperline.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.mycraft.copperline.ProjectTableMenu;
import dev.mycraft.copperline.StationPlayerInventory;
import java.util.Map;
import mezz.jei.api.helpers.IStackHelper;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** The planner counts available units independently of the legal stack used to match an ingredient. */
@Pseudo
@Mixin(targets="mezz.jei.common.transfer.RecipeTransferUtil",remap=false)
public abstract class CountedDrawerJeiAvailability {
    @ModifyExpressionValue(method="lambda$getRecipeTransferOperations$11",at=@At(value="INVOKE",target="Lnet/minecraft/world/item/ItemStack;getCount()I"))
    private static int copperline$available(int ordinary,Map<?,?> counts,Map<?,?> ids,IStackHelper helper,Slot slot,ItemStack representative){
        return ProjectTableMenu.isDrawerSlot(slot)?ProjectTableMenu.storedCount(slot)
                :StationPlayerInventory.isBeltTransferSlot(slot)?StationPlayerInventory.beltTransferCount(slot):ordinary;
    }
}
