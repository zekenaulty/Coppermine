package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Prices and per-material progress for the three kinds of workpiece. Never edits a quoted input. */
public final class Metalwork {
    private Metalwork(){}
    /** What one item of a material pays: {@code value} loose units of {@code item}, an ingot or its equivalent. */
    public record Payment(Item item,long value){}
    /**
     * Only solid, known storage forms. Cut, waxed, raw and decorative variants are not ingots. A plain compressed block
     * (#379) pays its family base's value for every base item it holds, so a tier 9 iron block pays 3,486,784,401
     * ingots: exactly what unpacking it would, and nothing more.
     */
    public static Payment payment(ItemStack stack){
        if(stack.isEmpty())return null;
        var base=ResourceCompression.base(stack);
        if(base!=null){
            var unit=payment(new ItemStack(base));
            return unit==null?null:new Payment(unit.item(),Math.multiplyExact(unit.value(),ResourceCompression.units(stack)));
        }
        if(OmniMaterial.of(stack)!=null)return new Payment(stack.getItem(),1);
        var id=BuiltInRegistries.ITEM.getKey(stack.getItem());
        if(!id.getPath().endsWith("_block"))return null;
        var item=switch(id.toString()){
            case "minecraft:diamond_block"->Items.DIAMOND;
            case "minecraft:amethyst_block"->Items.AMETHYST_SHARD;
            case "minecraft:quartz_block"->Items.QUARTZ;
            case "create:andesite_alloy_block"->BuiltInRegistries.ITEM.get(ResourceLocation.parse("create:andesite_alloy"));
            default->BuiltInRegistries.ITEM.get(id.withPath(id.getPath().replaceFirst("_block$","_ingot")));
        };
        if(OmniMaterial.of(item)==null)return null;
        return new Payment(item,item==Items.AMETHYST_SHARD||item==Items.QUARTZ?4:9);
    }
    /**
     * {@code units} loose units of what {@code material} pays, given back as the fewest items of the same family: its
     * compressed tiers and ordinary blocks first, then loose units. They add up to exactly {@code units}.
     */
    public static List<ItemStack> change(ItemStack material,long units){
        if(units<0)throw new IllegalArgumentException("Negative change "+units);
        var payment=payment(material);
        if(payment==null||units==0)return List.of();
        // The storage block the material counts in: a compressed block's family base, or an ordinary block itself.
        var base=ResourceCompression.base(material);
        var family=base!=null?base:payment.value()>1?material.getItem():null;
        long per=family==null?1:payment(new ItemStack(family)).value();
        var out=new ArrayList<ItemStack>();
        if(family!=null)out.addAll(ResourceCompression.denominations(family,units/per));
        long loose=family==null?units:units%per;
        for(int max=payment.item().getDefaultMaxStackSize();loose>0;loose-=Math.min(loose,max))
            out.add(new ItemStack(payment.item(),(int)Math.min(loose,max)));
        return out;
    }
    /**
     * {@link #change(ItemStack,long)} and then {@code nuggets} of the paid metal's nugget: the change from a repair priced to
     * the nugget (#379). A payment with no nugget, such as a diamond, never has nuggets of change.
     */
    public static List<ItemStack> change(ItemStack material,long units,int nuggets){
        var out=new ArrayList<ItemStack>(change(material,units));
        var payment=payment(material);
        var nugget=payment==null?null:nugget(payment.item());
        if(nuggets>0&&nugget!=null)out.add(new ItemStack(nugget,nuggets));
        return out;
    }
    /**
     * The nugget a metal counts out in: the one named after its ingot, or Create's when the ingot's own mod has none (copper).
     * Null for a payment with no nugget.
     */
    public static Item nugget(Item ingot){
        var id=BuiltInRegistries.ITEM.getKey(ingot);
        if(!id.getPath().endsWith("_ingot"))return null;
        var metal=id.getPath().substring(0,id.getPath().length()-"_ingot".length());
        for(var candidate:List.of(id.withPath(metal+"_nugget"),ResourceLocation.fromNamespaceAndPath("create",metal+"_nugget")))
            if(BuiltInRegistries.ITEM.containsKey(candidate))return BuiltInRegistries.ITEM.get(candidate);
        return null;
    }
    public static int cost(int paid){
        return (int)Math.ceil(CopperlineConfig.investBaseCost()*(1+CopperlineConfig.investCostGrowth()*Math.max(0,paid))-1e-9);
    }
    public static int falloffPercent(){return (int)Math.round(100*CopperlineConfig.investFalloff());}
    public static int levelsPerSlot(){return CopperlineConfig.levelsPerSlot();}
    public static Item core(ItemStack stack){
        if(OmniTool.is(stack))return OmniTool.core(stack);
        if(PistolProgression.is(stack))return PistolProgression.coreItem(stack);
        var id=ResourceLocation.tryParse(EquipmentProgress.data(stack).getString("Core"));
        return id==null?Items.COPPER_INGOT:BuiltInRegistries.ITEM.getOptional(id).filter(i->OmniMaterial.of(i)!=null).orElse(Items.COPPER_INGOT);
    }
    public static int paid(ItemStack stack,Item item){
        if(OmniTool.is(stack))return OmniTool.upgrades(stack).units(item);
        if(PistolProgression.is(stack))return PistolProgression.metal(stack,item);
        return Math.max(0,EquipmentProgress.data(stack).getCompound("Investments").getInt(key(item)));
    }
    public static Map<Item,Integer> history(ItemStack stack){
        if(OmniTool.is(stack))return OmniTool.upgrades(stack).invested();
        var entries=PistolProgression.is(stack)?PistolProgression.data(stack).getCompound("Metals")
            :EquipmentProgress.data(stack).getCompound("Investments");
        var result=new TreeMap<Item,Integer>(java.util.Comparator.comparing(Metalwork::key));
        for(var key:entries.getAllKeys()){
            var id=ResourceLocation.tryParse(key);
            if(id!=null)BuiltInRegistries.ITEM.getOptional(id).ifPresent(i->result.put(i,entries.getInt(key)));
        }
        return result;
    }
    private static String key(Item item){return BuiltInRegistries.ITEM.getKey(item).toString();}

    /** Armor and firearms credit each material on its own (#740, #899). Accessories keep one shared limit. */
    public static boolean independent(ItemStack stack){
        return stack.getItem() instanceof EquipmentContent.Armor||PistolProgression.is(stack);
    }
    // Legacy armor and pistol bonuses keep their original value. Core-only payments never enter this ledger.
    public record Bonus(int legacy,int durability,int enchantability,float damage,double armor,double toughness){}
    static double weight(CompoundTag data,String id,int count){
        // Old payments already contribute their legacy bonus. Resume the repeat curve at the paid unit.
        int start=Math.clamp(data.getCompound("MetalOffsets").getInt(id),0,EquipmentProgress.MAX_INVESTMENTS);
        return OmniTool.falloff(start+count)-OmniTool.falloff(start);
    }
    public static Bonus bonus(ItemStack stack){
        boolean pistol=PistolProgression.is(stack);
        var data=pistol?PistolProgression.data(stack):EquipmentProgress.data(stack);
        var gains=data.getCompound("MetalBonuses");
        int legacy=pistol?PistolProgression.originalInvestments(data):EquipmentProgress.originalUnits(data);
        var credits=independent(stack)?ArmorInvestments.credits(data):null;
        var keys=gains.getAllKeys();
        if(credits!=null&&!credits.isEmpty()){
            // Keep old arithmetic order. Add new materials in stable order, including across reloads.
            keys=new java.util.LinkedHashSet<>(keys);
            keys.addAll(new java.util.TreeSet<>(credits.getAllKeys()));
        }
        double durability=0,enchant=0,damage=0,armor=0,toughness=0;
        for(var k:keys){
            int count=Math.clamp(gains.getInt(k),0,EquipmentProgress.MAX_INVESTMENTS);
            legacy-=count;
            var id=ResourceLocation.tryParse(k);
            var m=id==null?null:OmniMaterial.of(BuiltInRegistries.ITEM.get(id));
            if(m==null)continue;
            double weight=weight(data,k,count)+(credits==null?0:ArmorInvestments.weight(credits,k));
            durability+=2*m.durability()*weight;
            enchant+=m.enchantability()*weight;
            damage+=m.damage()*weight;
            armor+=m.armor()*weight;
            toughness+=m.toughness()*weight;
        }
        return new Bonus(Math.max(0,legacy),(int)Math.round(durability),(int)Math.round(enchant),(float)damage,armor,toughness);
    }

    public static int requiredRank(ItemStack stack,Item item){
        if(PistolProgression.is(stack))return PistolProgression.coreRank(item);
        var core=OmniMaterial.of(item).core().orElseThrow();
        return OmniTool.is(stack)?core.miningLevel():core.tier()*2;
    }
    public static boolean candidate(ItemStack stack,Item item){
        var m=OmniMaterial.of(item);
        if(m==null||m.core().isEmpty()||core(stack)==item)return false;
        var spec=m.core().get();
        if(OmniTool.is(stack))return spec.tier()>=OmniTool.coreSpec(stack).tier();
        if(PistolProgression.is(stack))return PistolProgression.better(item,spec,core(stack),PistolProgression.core(stack));
        if(stack.getItem() instanceof EquipmentContent.Armor&&!ArmorInvestments.reachable(spec))return false;
        if(spec.tier()<=EquipmentProgress.coreTier(stack))return false;
        // Armor cores in the same tier unlock at the same rank and never replace one another.
        // Once that tier is paid, another metal can still improve stats but cannot buy more core progress.
        for(var entry:history(stack).entrySet()){
            if(entry.getKey()==item)continue;
            var paid=OmniMaterial.of(entry.getKey());
            if(paid!=null&&paid.core().filter(c->c.tier()==spec.tier()&&entry.getValue()>=c.units()).isPresent())return false;
        }
        return true;
    }
    static ToolmakingMenu.Plan invest(ItemStack stack,ItemStack material){
        var item=material.getItem();
        var m=OmniMaterial.of(material);
        if(m==null)return ToolmakingMenu.Plan.says(ToolmakingMenu.NOT_MATERIAL,0);
        boolean pistol=PistolProgression.is(stack);
        boolean independent=independent(stack);
        int units=independent?0:EquipmentProgress.units(stack);
        int cap=EquipmentProgress.MAX_INVESTMENTS;
        int paid=paid(stack,item);
        boolean candidate=candidate(stack,item);
        int needed=candidate?m.core().get().units():0;
        int rank=candidate?requiredRank(stack,item):0;
        boolean coreProgress=candidate&&paid<needed;
        if(independent&&paid==Integer.MAX_VALUE)return ToolmakingMenu.Plan.says(ToolmakingMenu.NOTHING_TO_DO,0);
        if(!independent&&units>=cap&&!coreProgress)return ToolmakingMenu.Plan.says(ToolmakingMenu.AT_MAX,cap);
        int cost=cost(paid);
        var out=stack.copyWithCount(1);
        var data=pistol?PistolProgression.data(out):EquipmentProgress.data(out);
        String ledger=pistol?"Metals":"Investments";
        var payments=data.getCompound(ledger);
        payments.putInt(key(item),paid+1);data.put(ledger,payments);
        if(!independent&&units<cap){
            var gains=data.getCompound("MetalBonuses");
            if(paid>0&&!gains.contains(key(item))){
                var offsets=data.getCompound("MetalOffsets");
                offsets.putInt(key(item),paid);
                data.put("MetalOffsets",offsets);
            }
            gains.putInt(key(item),gains.getInt(key(item))+1);
            data.put("MetalBonuses",gains);
            data.putInt("Units",units+1);
        }
        if(pistol){
            PistolProgression.write(out,data);
            PistolProgression.promote(out);
            PistolProgression.refresh(out);
        }else{
            EquipmentProgress.write(out,data);
            EquipmentProgress.promoteEarnedCore(out);
            EquipmentProgress.refreshDurability(out);
        }
        if(independent){
            var credited=ArmorInvestments.credit(out,key(item),paid);
            if(!credited.isEmpty())out=credited;
            else if(!coreProgress)return ToolmakingMenu.Plan.says(ToolmakingMenu.NOTHING_TO_DO,0);
        }else if(!coreProgress&&!improved(stack,out))return ToolmakingMenu.Plan.says(ToolmakingMenu.NOTHING_TO_DO,0);
        if(material.getCount()<cost)return ToolmakingMenu.Plan.says(ToolmakingMenu.NEEDS_MORE,cost);
        if(core(out)!=core(stack))return new ToolmakingMenu.Plan(out,cost,ToolmakingMenu.REFORGE,cost);
        if(coreProgress&&paid+1==needed)return new ToolmakingMenu.Plan(out,cost,ToolmakingMenu.PISTOL_CORE_RANK,rank);
        if(coreProgress)return new ToolmakingMenu.Plan(out,cost,ToolmakingMenu.PISTOL_CORE_INVEST,needed-paid-1);
        return new ToolmakingMenu.Plan(out,cost,ToolmakingMenu.INVEST,cost);
    }
    static boolean improved(ItemStack before,ItemStack after){
        if(OmniTool.is(before))return OmniTool.maxDurability(after)>OmniTool.maxDurability(before)
            ||OmniTool.baseSpeed(after)>OmniTool.baseSpeed(before)||OmniTool.enchantability(after)>OmniTool.enchantability(before)
            ||OmniTool.attack(after)>OmniTool.attack(before)||!OmniTool.traits(before).containsAll(OmniTool.traits(after));
        if(after.getMaxDamage()>before.getMaxDamage()||after.getEnchantmentValue()>before.getEnchantmentValue())return true;
        if(PistolProgression.is(before))return PistolProgression.damage(after)>PistolProgression.damage(before);
        return before.getItem() instanceof EquipmentContent.Armor&&(EquipmentProgress.armorBonus(after)>EquipmentProgress.armorBonus(before)
            ||EquipmentProgress.toughnessBonus(after)>EquipmentProgress.toughnessBonus(before));
    }
}
