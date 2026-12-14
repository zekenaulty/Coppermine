package dev.mycraft.copperline;

import java.util.List;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.capability.ICurioItem;

/** Loaded only when Curios is installed. The equipment and flight code use ordinary stacks. */
final class EquipmentCurios {
    static void register(){
        for(var item:List.of(EquipmentContent.HARNESS.get(),EquipmentContent.ANKLET.get(),EquipmentContent.LENS.get(),BeltContent.BELT.get()))
            CuriosApi.registerCurio(item,new ICurioItem(){});
    }
    static ItemStack find(LivingEntity entity,Item item){
        String slot=item==EquipmentContent.HARNESS.get()?"back":item==EquipmentContent.ANKLET.get()?"feet":item==BeltContent.BELT.get()?"belt":"charm";
        return CuriosApi.getCuriosInventory(entity).flatMap(inv->inv.getStacksHandler(slot))
                .map(handler->handler.getStacks().getSlots()>0?handler.getStacks().getStackInSlot(0):ItemStack.EMPTY)
                .filter(stack->stack.is(item)).orElse(ItemStack.EMPTY);
    }
    static boolean visible(LivingEntity entity){
        return CuriosApi.getCuriosInventory(entity).flatMap(inv->inv.getStacksHandler("back"))
                .map(handler->handler.getStacks().getSlots()==0||handler.getStacks().getStackInSlot(0).isEmpty()
                        ||handler.getRenders().get(0)).orElse(true);
    }
    static boolean beltVisible(LivingEntity entity){
        return CuriosApi.getCuriosInventory(entity).flatMap(inv->inv.getStacksHandler("belt"))
                .map(handler->handler.getStacks().getSlots()==0||!handler.getStacks().getStackInSlot(0).is(BeltContent.BELT.get())
                        ||handler.getRenders().get(0)).orElse(true);
    }
}
