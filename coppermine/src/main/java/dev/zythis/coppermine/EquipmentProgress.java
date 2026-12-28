package dev.zythis.coppermine;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Develops the same item. Every operation preserves components owned by Minecraft and other mods. */
public final class EquipmentProgress {
    public static final int MAX_RANK=12, MAX_INVESTMENTS=32;
    private static final long MAX_PRACTICE=1000000L;
    private static final String[] STAGES={"Mark I","Mark II","Mark III","Mark IV","Mark V"};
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
    static int originalUnits(CompoundTag data){return Math.clamp(data.getInt("Units"),0,MAX_INVESTMENTS);}
    public static int units(ItemStack stack){
        var data=data(stack);
        int count=originalUnits(data);
        if(stack.getItem() instanceof EquipmentContent.Armor){
            var credits=ArmorInvestments.credits(data);
            for(var id:credits.getAllKeys())count+=ArmorInvestments.count(credits,id);
        }
        return count;
    }
    public static long explorationExperience(ItemStack stack){return Math.clamp(data(stack).getLong("Travel"),0,MAX_PRACTICE);}
    public static long defenseExperience(ItemStack stack){return Math.clamp(data(stack).getLong("Protection"),0,MAX_PRACTICE);}
    public static long totalExperience(ItemStack stack){return explorationExperience(stack)+defenseExperience(stack);}
    public static int rank(ItemStack stack){return (int)Math.min(MAX_RANK,Math.sqrt(totalExperience(stack))/4);}
    public static int visualTier(ItemStack stack){return rank(stack)/3;}
    public static String stageName(ItemStack stack){return STAGES[visualTier(stack)];}
    public static long experienceForRank(int rank){long r=Math.clamp(rank,0,MAX_RANK);return 16*r*r;}
    public static long experienceToNextRank(ItemStack stack){return rank(stack)>=MAX_RANK?0:experienceForRank(rank(stack)+1)-totalExperience(stack);}
    public static int coreTier(ItemStack stack){return Math.clamp(data(stack).getInt("CoreTier"),0,6);}
    /** A render/tooltip read must not assign an identity or otherwise edit the stack. */
    public static OmniMaterial coreMaterial(ItemStack stack){
        var id=ResourceLocation.tryParse(data(stack).getString("Core"));
        var material=id==null?null:BuiltInRegistries.ITEM.getOptional(id).map(OmniMaterial::of).orElse(null);
        return material==null?OmniMaterial.COPPER:material;
    }
    public static int slots(ItemStack stack){return 1+rank(stack)/3;}
    public static int fitted(ItemStack stack,String kind){return Math.clamp(data(stack).getCompound("Fittings").getInt(kind),0,maximumFittings(kind));}
    public static int maximumFittings(String kind){return switch(kind){case "capacity"->2;case "laminate","damper","lining","governor"->3;default->0;};}
    public static int usedSlots(ItemStack stack){
        var fittings=data(stack).getCompound("Fittings");long count=0;
        for(var key:fittings.getAllKeys())count+=Math.max(0,fittings.getInt(key));
        return (int)Math.min(Integer.MAX_VALUE,count);
    }
    public static boolean worn(ItemStack stack){return stack.isDamageableItem() && stack.getDamageValue()>=stack.getMaxDamage()-1;}
    public static boolean acceptsFitting(ItemStack gear,String kind){
        return switch(kind){
            case "laminate","damper"->gear.getItem() instanceof EquipmentContent.Armor;
            case "lining"->is(gear);
            case "governor","capacity"->gear.is(EquipmentContent.HARNESS.get());
            default->false;
        };
    }
    public static List<ItemStack> compatibleFittings(ItemStack gear){
        return List.of(EquipmentContent.PLATE.get(),EquipmentContent.DAMPER.get(),EquipmentContent.LINING.get(),
                EquipmentContent.GOVERNOR.get(),EquipmentContent.CAPACITOR.get()).stream()
            .filter(item->item instanceof EquipmentContent.Fitting fitting&&acceptsFitting(gear,fitting.kind()))
            .map(ItemStack::new).toList();
    }
    public static Component fittingHint(ItemStack gear){
        var fittings=compatibleFittings(gear);var text=Component.literal("Fits: ");
        for(int i=0;i<fittings.size();i++){if(i>0)text.append(", ");text.append(fittings.get(i).getHoverName());}
        return fittings.isEmpty()?Component.literal("No compatible equipment fittings"):text;
    }
    public static double armorBonus(ItemStack gear){
        var bonus=Metalwork.bonus(gear);
        return Math.min(CopperlineConfig.gearArmorCap(),rank(gear)*.05+Math.sqrt(bonus.legacy())*.18+bonus.armor()+fitted(gear,"laminate")*.25);
    }
    public static double toughnessBonus(ItemStack gear){
        return Math.min(2,coreTier(gear)*.4+Metalwork.bonus(gear).toughness());
    }
    public static double knockbackBonus(ItemStack gear){return fitted(gear,"damper")*.04;}
    /** Equipment lining and the wearer's purchased Defense upkeep share one bounded wear calculation. */
    public static double wearReduction(ItemStack gear,LivingEntity wearer){
        return fitted(gear,"lining")*.10+PassiveSkillEffects.equipmentWearReduction(wearer);
    }
    /** Fractional savings are retained on this exact item; ten one-point hits save as much wear as one ten-point hit. */
    public static int mitigateWear(ItemStack gear,int requested,LivingEntity wearer){
        int available=Math.max(0,gear.getMaxDamage()-1-gear.getDamageValue());
        if(requested<=0||available==0)return 0;
        double reduction=Math.clamp(wearReduction(gear,wearer),0,.75);
        if(reduction<=0)return Math.min(requested,available);
        var data=data(gear);
        long saved=(long)requested*Math.round(reduction*10000)+Math.clamp(data.getInt("WearRemainder"),0,9999);
        data.putInt("WearRemainder",(int)(saved%10000));write(gear,data);
        return (int)Math.min(available,Math.max(0,(long)requested-saved/10000));
    }
    public static void experience(ItemStack stack,String skill,int amount){
        if(!is(stack)||amount<=0||!(skill.equals("Travel")||skill.equals("Protection")))return;
        var data=data(stack);long earned=amount;
        if(skill.equals("Travel")){
            long extra=(long)amount*(worn(stack)?0:fitted(stack,"lining"))+Math.clamp(data.getInt("TravelRemainder"),0,3);
            earned+=extra/4;data.putInt("TravelRemainder",(int)(extra%4));
        }
        data.putLong(skill,Math.min(MAX_PRACTICE,Math.clamp(data.getLong(skill),0,MAX_PRACTICE)+earned));write(stack,data);
        promoteEarnedCore(stack);
        refreshDurability(stack);
    }
    static void refreshDurability(ItemStack gear){
        if(!is(gear)||!gear.isDamageableItem())return;
        int base=gear.getItem() instanceof EquipmentContent.Armor armor?armor.baseDurability():300;
        var bonus=Metalwork.bonus(gear);
        int capacity=base+(int)(Math.sqrt(bonus.legacy())*40)+bonus.durability()+rank(gear)*12;
        // Preserve older/custom equipment that already has a larger capacity. Learning never silently repairs a worn item.
        if(capacity<=gear.getMaxDamage())return;
        boolean wasWorn=worn(gear);gear.set(DataComponents.MAX_DAMAGE,capacity);
        if(wasWorn)gear.setDamageValue(capacity-1);
    }
    static void promoteEarnedCore(ItemStack gear){
        var data=data(gear);var investments=data.getCompound("Investments");boolean changed=false;
        for(var key:new java.util.TreeSet<>(investments.getAllKeys())){
            var id=net.minecraft.resources.ResourceLocation.tryParse(key);if(id==null)continue;
            var material=OmniMaterial.of(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(id));
            if(material==null||material.core().isEmpty())continue;var core=material.core().get();
            if(gear.getItem() instanceof EquipmentContent.Armor&&!ArmorInvestments.reachable(core))continue;
            if(core.tier()>data.getInt("CoreTier")&&investments.getInt(key)>=core.units()&&rank(gear)>=core.tier()*2){
                data.putString("Core",key);data.putInt("CoreTier",core.tier());changed=true;
            }
        }
        if(changed)write(gear,data);
    }
    static ToolmakingMenu.Plan plan(ItemStack gear,ItemStack material,boolean invest){
        if(material.isEmpty())return ToolmakingMenu.Plan.NONE;
        var modifier=material.getItem() instanceof EquipmentContent.Fitting fitting?fitting.kind():null;
        if(modifier!=null){
            if(!acceptsFitting(gear,modifier))return ToolmakingMenu.Plan.says(ToolmakingMenu.NOT_MATERIAL,0);
            if(usedSlots(gear)>=slots(gear))return ToolmakingMenu.Plan.says(ToolmakingMenu.NEEDS_ROOM,1);
            int maximum=maximumFittings(modifier);
            if(fitted(gear,modifier)>=maximum)return ToolmakingMenu.Plan.says(ToolmakingMenu.AT_MAX,maximum);
            var result=gear.copy();var data=data(result);var fittings=data.getCompound("Fittings");
            fittings.putInt(modifier,fitted(gear,modifier)+1);data.put("Fittings",fittings);write(result,data);
            if(modifier.equals("laminate")&&armorBonus(result)<=armorBonus(gear))return ToolmakingMenu.Plan.says(ToolmakingMenu.NOTHING_TO_DO,0);
            return new ToolmakingMenu.Plan(result,1,ToolmakingMenu.TREAT,1);
        }
        var metal=OmniMaterial.of(material);
        if(metal==null)return ToolmakingMenu.Plan.says(ToolmakingMenu.NOT_MATERIAL,0);
        if(material.is(Metalwork.core(gear)) && gear.isDamaged() && !invest){
            int use=Math.min(material.getCount(),(gear.getDamageValue()+79)/80);
            var result=gear.copy();result.setDamageValue(Math.max(0,result.getDamageValue()-use*80));
            write(result,data(result));
            return new ToolmakingMenu.Plan(result,use,ToolmakingMenu.REPAIR,use);
        }
        return Metalwork.invest(gear,material);
    }
    static void tooltip(ItemStack gear,List<Component> lines){
        EquipmentGuide.condition(gear,lines);
        lines.add(Component.literal(stageName(gear)+" · rank "+rank(gear)+"/"+MAX_RANK
                +(rank(gear)<MAX_RANK?" · "+experienceToNextRank(gear)+" XP to next rank":" · fully trained")));
        lines.add(Component.literal("Equipment practice: "+defenseExperience(gear)+" defense · "+explorationExperience(gear)+" exploration XP"));
        String core=coreMaterial(gear).material().replace('_',' ');
        if(core.isEmpty())core="copper";
        lines.add(Component.literal("Core: "+Character.toUpperCase(core.charAt(0))+core.substring(1)
                +" · "+(gear.getItem() instanceof EquipmentContent.Armor?units(gear)+" stat investments"
                    :units(gear)+"/"+MAX_INVESTMENTS+" metal investments")));
        lines.add(Component.literal("Fittings "+usedSlots(gear)+"/"+slots(gear)+" · a new slot every 3 ranks"));
        for(var fitting:compatibleFittings(gear)){
            var item=(EquipmentContent.Fitting)fitting.getItem();int count=fitted(gear,item.kind());
            if(count>0)lines.add(Component.literal("  ").append(fitting.getHoverName()).append(" ×"+count));
        }
        lines.add(fittingHint(gear));
        if(gear.getItem() instanceof EquipmentContent.Armor)
            lines.add(Component.literal("Training: +0.05 armor and +12 durability per rank"));
        lines.add(Component.literal("Project Table → Equipment • Repair with "+core+" (+80)"));
        if(gear.is(EquipmentContent.HARNESS.get()))lines.add(Component.literal("Spring charge "+DriveBattery.charge(gear)+"/"+DriveBattery.capacity(gear)+" drive units"));
    }
}
