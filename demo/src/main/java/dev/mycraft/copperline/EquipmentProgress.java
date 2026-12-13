package dev.mycraft.copperline;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Develops the same item. Every operation preserves components owned by Minecraft and other mods. */
public final class EquipmentProgress {
    private EquipmentProgress(){}
    public static boolean is(ItemStack stack){return stack.getItem() instanceof EquipmentContent.GearItem || stack.getItem() instanceof EquipmentContent.Armor;}
    static CompoundTag data(ItemStack stack){return DriveBattery.data(stack).getCompound("CopperEquipment");}
    static void write(ItemStack stack,CompoundTag data){
        if(!data.hasUUID("Id"))data.putUUID("Id",UUID.randomUUID());
        CustomData.update(DataComponents.CUSTOM_DATA,stack,tag->tag.put("CopperEquipment",data));
    }
    public static UUID identity(ItemStack stack){
        var data=data(stack);if(!data.hasUUID("Id"))write(stack,data);
        return data.getUUID("Id");
    }
    public static int units(ItemStack stack){return Math.clamp(data(stack).getInt("Units"),0,32);}
    public static int rank(ItemStack stack){return (int)Math.min(12,Math.sqrt(Math.max(0,data(stack).getLong("Travel"))+Math.max(0,data(stack).getLong("Protection")))/4);}
    public static int slots(ItemStack stack){return 1+rank(stack)/3;}
    public static int fitted(ItemStack stack,String kind){return data(stack).getCompound("Fittings").getInt(kind);}
    public static int usedSlots(ItemStack stack){
        var fittings=data(stack).getCompound("Fittings");int count=0;
        for(var key:fittings.getAllKeys())count+=fittings.getInt(key);
        return count;
    }
    public static boolean worn(ItemStack stack){return stack.isDamageableItem() && stack.getDamageValue()>=stack.getMaxDamage()-1;}
    static int cost(ItemStack gear,ItemStack material){
        return 1+Math.clamp(data(gear).getCompound("Investments").getInt(material.getItem().toString()),0,32)/4;
    }
    public static void experience(ItemStack stack,String skill,int amount){
        if(!is(stack)||amount<=0)return;
        var data=data(stack);data.putLong(skill,Math.min(1000000L,data.getLong(skill)+amount));write(stack,data);
        promoteEarnedCore(stack);
    }
    private static void promoteEarnedCore(ItemStack gear){
        var data=data(gear);var investments=data.getCompound("Investments");boolean changed=false;
        for(var key:new java.util.TreeSet<>(investments.getAllKeys())){
            var id=net.minecraft.resources.ResourceLocation.tryParse(key);if(id==null)continue;
            var material=OmniMaterial.of(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(id));
            if(material==null||material.core().isEmpty())continue;var core=material.core().get();
            if(core.tier()>data.getInt("CoreTier")&&investments.getInt(key)>=core.units()&&rank(gear)>=core.tier()*2){
                data.putString("Core",key);data.putInt("CoreTier",core.tier());changed=true;
            }
        }
        if(changed)write(gear,data);
    }
    static ToolmakingMenu.Plan plan(ItemStack gear,ItemStack material,boolean invest){
        if(material.isEmpty())return ToolmakingMenu.Plan.NONE;
        var modifier=material.getItem() instanceof EquipmentContent.Fitting fitting?fitting.kind:null;
        if(modifier!=null){
            boolean compatible=modifier.equals("laminate")?gear.getItem() instanceof EquipmentContent.Armor:
                    gear.is(EquipmentContent.HARNESS.get());
            if(!compatible)return ToolmakingMenu.Plan.says(ToolmakingMenu.NOT_MATERIAL,0);
            if(usedSlots(gear)>=slots(gear))return ToolmakingMenu.Plan.says(ToolmakingMenu.NEEDS_ROOM,1);
            int maximum=modifier.equals("capacity")?2:3;
            if(fitted(gear,modifier)>=maximum)return ToolmakingMenu.Plan.says(ToolmakingMenu.AT_MAX,maximum);
            var result=gear.copy();var data=data(result);var fittings=data.getCompound("Fittings");
            fittings.putInt(modifier,fittings.getInt(modifier)+1);data.put("Fittings",fittings);write(result,data);
            return new ToolmakingMenu.Plan(result,1,ToolmakingMenu.TREAT,1);
        }
        var metal=OmniMaterial.of(material);
        if(metal==null)return ToolmakingMenu.Plan.says(ToolmakingMenu.NOT_MATERIAL,0);
        if(material.is(net.minecraft.world.item.Items.COPPER_INGOT) && gear.isDamaged() && !invest){
            int use=Math.min(material.getCount(),(gear.getDamageValue()+79)/80);
            var result=gear.copy();result.setDamageValue(Math.max(0,result.getDamageValue()-use*80));
            write(result,data(result));
            return new ToolmakingMenu.Plan(result,use,ToolmakingMenu.REPAIR,use);
        }
        if(units(gear)>=32)return ToolmakingMenu.Plan.says(ToolmakingMenu.AT_MAX,32);
        int cost=cost(gear,material);if(material.getCount()<cost)return ToolmakingMenu.Plan.says(ToolmakingMenu.NEEDS_MORE,cost);
        var result=gear.copy();var data=data(result);var investments=data.getCompound("Investments");
        String key=material.getItem().toString();investments.putInt(key,investments.getInt(key)+1);
        data.put("Investments",investments);data.putInt("Units",units(result)+1);
        write(result,data);
        promoteEarnedCore(result);
        int base=gear.getItem() instanceof EquipmentContent.Armor armor?armor.getType().getDurability(20):300;
        result.set(DataComponents.MAX_DAMAGE,base+(int)(Math.sqrt(units(result))*40));
        return new ToolmakingMenu.Plan(result,cost,ToolmakingMenu.INVEST,cost);
    }
    static void tooltip(ItemStack gear,List<Component> lines){
        lines.add(Component.literal("Rank "+rank(gear)+" · "+units(gear)+"/32 metal investments · fittings "+usedSlots(gear)+"/"+slots(gear)));
        lines.add(Component.literal("Exploration "+data(gear).getLong("Travel")+" · protection "+data(gear).getLong("Protection")+" XP"));
        if(data(gear).contains("Core"))lines.add(Component.literal("Core tier "+data(gear).getInt("CoreTier")+" · "+data(gear).getString("Core")));
        lines.add(Component.literal("Use copper to repair at a Toolmaking bench or an anvil. Develop one item at a time."));
        if(worn(gear))lines.add(Component.literal("Worn out · repair with copper at a Toolmaking bench"));
        if(gear.is(EquipmentContent.HARNESS.get()))lines.add(Component.literal("Spring charge "+DriveBattery.charge(gear)+"/"+DriveBattery.capacity(gear)+" drive units"));
    }
}
