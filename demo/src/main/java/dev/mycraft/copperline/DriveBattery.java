package dev.mycraft.copperline;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** A wound spring accumulator. Drive units are an explicit gameplay unit of shaft work, independent of thermal joules. */
public final class DriveBattery {
    public static final int BASE_CAPACITY=24000;
    private DriveBattery(){}
    public static int tier(ItemStack stack){
        return stack.getItem() instanceof EquipmentContent.BatteryItem battery?battery.tier:
                Math.clamp(1+EquipmentProgress.fitted(stack,"capacity"),1,3);
    }
    public static int capacity(ItemStack stack){return CopperlineConfig.springCapacity()*(1 << (2*(tier(stack)-1)));}
    public static int charge(ItemStack stack){
        return Math.clamp(data(stack).getInt("DriveCharge"),0,capacity(stack));
    }
    static CompoundTag data(ItemStack stack){return stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();}
    static void set(ItemStack stack,int charge){
        CustomData.update(DataComponents.CUSTOM_DATA,stack,tag->tag.putInt("DriveCharge",Math.clamp(charge,0,capacity(stack))));
    }
    public static int receive(ItemStack stack,int amount){
        int added=Math.clamp(amount,0,capacity(stack)-charge(stack));
        if(added>0)set(stack,charge(stack)+added);return added;
    }
    public static boolean spend(ItemStack stack,int amount){
        if(amount<0 || charge(stack)<amount)return false;
        if(amount>0)set(stack,charge(stack)-amount);return true;
    }
}
