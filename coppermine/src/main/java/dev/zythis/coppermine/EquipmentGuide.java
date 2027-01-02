package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Read-only descriptions shared by bench comparisons, item hover and JEI. */
public final class EquipmentGuide {
    private EquipmentGuide(){}
    private static String num(double n){
        if(n!=0&&Math.abs(n)<.001)return String.format(Locale.ROOT,"%.2g",n);
        return String.format(Locale.ROOT,"%.3f",n).replaceFirst("\\.?0+$","");
    }
    private static String name(OmniMaterial m){
        String text=m==null?"copper":m.material().replace('_',' ');
        return text.isBlank()?"Metal":Character.toUpperCase(text.charAt(0))+text.substring(1);
    }
    public static Component durability(ItemStack stack){
        return Component.literal("Durability "+Math.max(0,stack.getMaxDamage()-stack.getDamageValue())+" / "+stack.getMaxDamage());
    }
    public static Component worn(ItemStack stack){
        var material=OmniMaterial.of(Metalwork.core(stack));
        return Component.literal("Worn out • Repair with "+(material==null?"copper":material.material().replace('_',' '))).withStyle(ChatFormatting.RED);
    }
    public static void condition(ItemStack stack,List<Component> lines){
        if(!stack.isDamageableItem())return;
        lines.add(durability(stack).copy().withStyle(ChatFormatting.GRAY));
        if(EquipmentProgress.worn(stack))lines.add(worn(stack));
    }
    public static String source(OmniMaterial m){
        return switch(m.material()){
            case "bronze"->"Heated Basin • 3 copper + 1 tin → 4 bronze";
            case "rose_gold"->"Heated Basin • 3 gold + 1 copper → 4 rose gold";
            case "steel"->"Superheated Basin • 1 iron + 2 carbon flux";
            case "brass"->"Heated Basin • copper + zinc";
            case "tin"->"Wash gravel or sift with an Iron Mesh, then smelt tin fines.";
            case "andesite"->"Craft andesite with iron or zinc nuggets.";
            case "copper","iron","gold","zinc"->"Smelt raw "+m.material()+" or process ore with Create.";
            case "netherite"->"Craft 4 netherite scraps with 4 gold ingots.";
            case "quartz"->"Mine Nether quartz ore.";
            case "amethyst"->"Harvest a mature amethyst cluster.";
            case "diamond"->"Mine diamond ore or compact a heated diamond charge.";
            default->"See JEI for the material recipe.";
        };
    }
    public static String functionFitting(ItemStack input){
        if(input.getItem() instanceof net.minecraft.world.item.HoeItem)return "Tilling • Harvest "+CopperlineConfig.tillingRank();
        if(input.getItem() instanceof net.minecraft.world.item.ShearsItem)return "Shearing • Harvest "+CopperlineConfig.shearingRank();
        if(input.is(com.simibubi.create.AllItems.WRENCH.get()))return "Engineering • Building "+CopperlineConfig.engineeringRank();
        return "";
    }
    /** A payment alone has no piece history. Show starting gains and leave the quote to Equipment. */
    public static List<Component> materialHover(ItemStack input,boolean details){
        var payment=Metalwork.payment(input);
        if(payment==null)return List.of();
        var m=OmniMaterial.of(payment.item());
        var lines=new ArrayList<Component>();
        var core=m.core().filter(c->c.units()>0&&c.tier()>0&&ArmorInvestments.reachable(c));
        boolean accessory=m.durability()>0||core.isPresent();
        String pieces=accessory?"Rotor Harness, Spring Anklet, Survey Lens":"No accessory gain";
        if(!details){
            lines.add(Component.literal("Invest • Omni-Tool, Clockwork armor").withStyle(ChatFormatting.GOLD));
            lines.add(Component.literal("Flintlock and Shotgun").withStyle(ChatFormatting.AQUA));
            lines.add(Component.literal(pieces).withStyle(accessory?ChatFormatting.AQUA:ChatFormatting.GRAY));
        }else{
            lines.add(Component.literal(source(m)).withStyle(ChatFormatting.GOLD));
            lines.add(Component.literal("First gains per metal and piece").withStyle(ChatFormatting.AQUA));
            for(var line:material(input,new ItemStack(ToolmakingContent.OMNI_TOOL.get()),true))
                lines.add(line.copy().withStyle(ChatFormatting.GRAY));
            lines.add(Component.literal("Clockwork armor • "+armorGains(m,1,firstArmorStep(m))).withStyle(ChatFormatting.AQUA));
            if(m.armor()>0||m.toughness()>0)lines.add(Component.literal("  "+armorReach(m)).withStyle(ChatFormatting.AQUA));
            lines.add(Component.literal("Flintlock and Shotgun • "+gains(m,1,false,true)).withStyle(ChatFormatting.AQUA));
            lines.add(Component.literal(pieces).withStyle(accessory?ChatFormatting.GREEN:ChatFormatting.GRAY));
            if(accessory)lines.add(Component.literal(m.durability()>0?"  +"+num(2*m.durability())+" durability":"  Core progress only")
                .withStyle(ChatFormatting.GREEN));
            core.ifPresent(c->lines.add(Component.literal("Core rank • Armor & accessories "+(c.tier()*2)
                +" • Guns "+PistolProgression.coreRank(payment.item())).withStyle(ChatFormatting.GRAY)));
            lines.add(Component.literal("Batch • Shift to see, Shift-click to buy").withStyle(ChatFormatting.GRAY));
        }
        lines.add(Component.literal("Equipment • Cost, gain or refusal").withStyle(ChatFormatting.GOLD));
        return lines;
    }
    public static List<Component> material(ItemStack input,ItemStack gear){
        return material(input,gear,false);
    }
    private static List<Component> material(ItemStack input,ItemStack gear,boolean compact){
        var payment=Metalwork.payment(input);
        var m=OmniMaterial.of(payment.item());
        boolean omni=OmniTool.is(gear),pistol=PistolProgression.is(gear);
        var lines=new ArrayList<Component>();
        String station=ToolmakingMenu.requiresModule(gear,input,true)?" • Toolmaking Module":"";
        lines.add(Component.literal((compact?"Project Table":"Project Table → Equipment")+station));
        if(payment.value()>1)lines.add(Component.literal("1 block = "+String.format(java.util.Locale.US,"%,d",payment.value())+" items • Excess returned"));
        lines.add(Component.literal("Unit costs "+Metalwork.cost(0)+", "+Metalwork.cost(1)+", "+Metalwork.cost(2)+", "+Metalwork.cost(3)+"… • "
            +(gear.getItem() instanceof EquipmentContent.Armor?"Later steps add more armor":"Repeats "+Metalwork.falloffPercent()+"%")));
        if(gear.getItem() instanceof EquipmentContent.GearItem)
            lines.add(Component.literal("Accessory • "+(m.durability()>0?"+"+num(2*m.durability())+" durability":"No durability gain")));
        else{
            String label=omni?(compact?"Omni-Tool":"Omni"):pistol?"Flintlock":"Armor";
            lines.add(Component.literal(label+" • "+(omni||pistol?gains(m,1,omni,pistol):armorGains(m,1,firstArmorStep(m)))));
            if(!omni&&!pistol&&(m.armor()>0||m.toughness()>0))lines.add(Component.literal(armorReach(m)));
        }
        if(omni)m.trait().ifPresent(t->lines.add(Component.literal(OmniMaterial.TRAIT_UNITS+" units • ")
            .append(Component.translatable("trait.coppermine."+t.getSerializedName())).append(" • ")
            .append(Component.translatable("trait.coppermine."+t.getSerializedName()+".hint"))));
        m.core().filter(c->c.units()>0&&(!EquipmentProgress.is(gear)||ArmorInvestments.reachable(c))).ifPresent(c->{
            int total=0;
            for(int i=0;i<Math.min(c.units(),128);i++)total+=Metalwork.cost(i);
            String units=compact&&c.units()==1?"1 unit":c.units()+" units";
            String items=compact&&total==1?"1 item":total+" items";
            lines.add(Component.literal((compact?"Core":name(m)+" core")+" • "+units+(c.units()<=128?" ("+items+")":"")+" • "
                +(omni?"Mining ":"Rank ")+Metalwork.requiredRank(gear,payment.item())));
        });
        return lines;
    }
    private static double firstArmorStep(OmniMaterial m){return ArmorCurve.configured().weight(ArmorCurve.pace(m));}
    private static String armorReach(OmniMaterial m){
        double all=ArmorCurve.configured().weights().getLast();
        var parts=new ArrayList<String>();
        if(m.armor()>0)parts.add("+"+num(m.armor()*all)+" armor");
        if(m.toughness()>0)parts.add("+"+num(m.toughness()*all)+" toughness");
        return "Up to "+String.join(" and ",parts)+" from repeats";
    }
    private static String armorGains(OmniMaterial m,double weight,double protection){return gains(m,weight,protection,false,false);}
    private static String gains(OmniMaterial m,double weight,boolean omni,boolean pistol){return gains(m,weight,weight,omni,pistol);}
    private static String gains(OmniMaterial m,double weight,double protection,boolean omni,boolean pistol){
        var parts=new ArrayList<String>();
        if(m.durability()!=0)parts.add("+"+num(m.durability()*weight*(omni?1:2))+" durability");
        if(omni&&m.speed()!=0)parts.add("+"+(weight==1?String.format(Locale.ROOT,"%.2f",m.speed()):num(m.speed()*weight))+" speed");
        if(!omni&&!pistol&&m.armor()!=0)parts.add("+"+num(m.armor()*protection)+" armor");
        if(!omni&&!pistol&&m.toughness()!=0)parts.add("+"+num(m.toughness()*protection)+" toughness");
        if(m.enchantability()!=0)parts.add("+"+num(m.enchantability()*weight)+" enchantability");
        if((omni||pistol)&&m.damage()!=0)parts.add("+"+num(m.damage()*weight)+(omni?" blade":" damage"));
        return String.join(" • ",parts);
    }
    public static List<Component> treatment(ItemStack input,boolean pistol){
        var spec=OmniTreatment.of(input);var t=spec.treatment();
        boolean module=ToolmakingMenu.requiresModule(new ItemStack(ToolmakingContent.OMNI_TOOL.get()),input,true);
        var lines=new ArrayList<Component>();
        lines.add(Component.translatable("treatment.coppermine."+t.getSerializedName()).append(" • "+spec.count()+" per level • Max "+t.maxLevel));
        lines.add(Component.literal("Project Table → Equipment"+(module?" • Toolmaking Module":"")));
        if(pistol){
            lines.add(Component.literal("Flintlock • "+switch(t){
                case HASTE->"−8% reload time per level (10 ticks minimum)";
                case REINFORCED->"10% less wear per level";
                case HONED->"+0.5 damage per level";
                default->"Incompatible";
            }));
            lines.add(Component.literal("1 slot per level • 2 + 2 per core tier"));
        }else{
            lines.add(Component.translatable("treatment.coppermine."+t.getSerializedName()+".hint"));
            lines.add(Component.literal("1 slot per level • Gain 1 every "+Metalwork.levelsPerSlot()+" levels (1–10 per function)"));
        }
        return lines;
    }

    // A same-tier material with a real stat gain can become the first paid ID in promotion
    // order. The rule for accepting another core-only payment is deliberately stricter.
    private static java.util.Map<Integer,Item> pending(ItemStack gear){
        var pending=new java.util.TreeMap<Integer,Item>();
        int active=EquipmentProgress.coreTier(gear);
        Metalwork.history(gear).forEach((item,paid)->{
            var m=OmniMaterial.of(item);
            if(m!=null)m.core().filter(c->ArmorInvestments.reachable(c)&&c.tier()>active&&paid>=c.units())
                .ifPresent(c->pending.putIfAbsent(c.tier(),item));
        });
        return pending;
    }
    private static int statInvestments(ItemStack gear){
        return PistolProgression.is(gear)?PistolProgression.investments(gear):EquipmentProgress.units(gear);
    }
    /** What this piece gives when worn: its own plates plus everything developed, against the configured most. */
    static Component pieceTotal(ItemStack gear){
        int base=((EquipmentContent.Armor)gear.getItem()).getDefense();
        double bonus=EquipmentProgress.armorBonus(gear);
        return Component.literal("Armor "+num(base+bonus)+" • "+base+" base + "+num(bonus)+"/"+num(CopperlineConfig.gearArmorCap())+" bonus"
            +(EquipmentProgress.worn(gear)?" once repaired":""));
    }
    /** Older payments may have had other prices, so this is only what the steps cost today. */
    private static String spent(int steps){
        if(steps<=0||steps>100_000)return "";
        long total=0;
        for(int i=0;i<steps;i++)total+=Metalwork.cost(i);
        return String.format(Locale.US," • About %,d spent",total);
    }
    private static String stepGain(ItemStack before,ItemStack after){
        double armor=EquipmentProgress.armorBonus(after)-EquipmentProgress.armorBonus(before);
        double toughness=EquipmentProgress.toughnessBonus(after)-EquipmentProgress.toughnessBonus(before);
        return armor>0?" → +"+num(armor)+" armor":toughness>0?" → +"+num(toughness)+" toughness":"";
    }
    private static Component pendingLine(int tier,Item item){
        return Component.literal("Rank "+(tier*2)+" core • "+name(OmniMaterial.of(item))+" paid").withStyle(ChatFormatting.GOLD);
    }

    public static void history(ItemStack gear,List<Component> lines){
        history(gear,lines,i->{});
    }

    /** Mark each material so a short screen can keep its price and benefits together. */
    public static void history(ItemStack gear,List<Component> lines,java.util.function.IntConsumer startMetal){
        boolean omni=OmniTool.is(gear),pistol=PistolProgression.is(gear);
        var history=Metalwork.history(gear);
        lines.add(Component.literal("Metalwork • "+name(OmniMaterial.of(Metalwork.core(gear)))+" core").withStyle(ChatFormatting.GOLD));
        if(omni){
            lines.add(Component.literal("Speed "+num(OmniTool.baseSpeed(gear))+" • Enchantability "+OmniTool.enchantability(gear)
                +" • Attack "+num(OmniTool.attack(gear))));
            lines.add(Component.literal(OmniTool.treatment(gear,OmniTreatment.Treatment.CLOCKWORK_BLADE)>0
                ?"Clockwork Blade • +"+num(OmniTool.bladeDamage(gear))+" damage from materials"
                :"Fit Clockwork Blade to activate material damage.").withStyle(ChatFormatting.AQUA));
            int levels=OmniTool.masteryLevels(gear);
            lines.add(Component.literal(levels+" grade levels • "+(Metalwork.levelsPerSlot()-levels%Metalwork.levelsPerSlot())
                +" to next slot • Only levels 1–10 count").withStyle(ChatFormatting.GRAY));
        }else{
            var bonus=Metalwork.bonus(gear);
            if(gear.getItem() instanceof EquipmentContent.Armor)lines.add(pieceTotal(gear));
            lines.add(Component.literal(pistol?"+"+num(bonus.damage())+" material damage • Enchantability "+gear.getEnchantmentValue()
                :gear.getItem() instanceof EquipmentContent.Armor?"Toughness "+num(EquipmentProgress.toughnessBonus(gear))
                    +"/"+num(CopperlineConfig.gearToughnessCap())+" • Enchantability "+gear.getEnchantmentValue()
                :"+"+bonus.durability()+" material durability"));
            if(bonus.legacy()>0)lines.add(Component.literal(bonus.legacy()+" earlier investments retained"));
        }
        if(history.isEmpty())lines.add(Component.literal("Add a material at Project Table → Equipment.").withStyle(ChatFormatting.GRAY));
        boolean armor=gear.getItem() instanceof EquipmentContent.Armor;
        if(EquipmentProgress.is(gear))pending(gear).forEach((tier,item)->lines.add(pendingLine(tier,item)));
        boolean independent=Metalwork.independent(gear);
        var data=omni?null:pistol?PistolProgression.data(gear):EquipmentProgress.data(gear);
        for(var item:history.keySet().stream().sorted(java.util.Comparator.comparing(Item::toString)).toList()){
            var m=OmniMaterial.of(item);if(m==null)continue;
            int paid=history.get(item);
            int count=omni?paid:data.getCompound("MetalBonuses").getInt(item.toString());
            boolean candidate=Metalwork.candidate(gear,item);
            int need=candidate?m.core().get().units():0;
            String progress=paid<need?paid+"/"+need:Integer.toString(paid);
            String gate=candidate?" • "+(omni?"Mining ":"Rank ")+Metalwork.requiredRank(gear,item):"";
            String price=" • Next cost "+Metalwork.cost(paid);
            if(independent){
                // Inspect a copy with the same post-cap admission check as the bench. No charge or identity on read.
                var step=Metalwork.invest(gear,new ItemStack(item,Metalwork.cost(paid)));
                if(step.result().isEmpty())price=" • No stat or core gain";
                else if(statInvestments(step.result())==statInvestments(gear))price+=" (core only)";
                else if(armor)price+=stepGain(gear,step.result());
                // Equipment lists its paid cores above. A firearm names the rank its paid core waits for here.
                if(candidate&&paid>=need)gate=pistol?" • Core paid, needs rank "+Metalwork.requiredRank(gear,item):"";
            }else if(candidate&&paid>=need)price=omni?" • Reforge free":" • Core paid";
            startMetal.accept(lines.size());
            // Keep dark metal text legible on the tooltip background.
            int tint=(pistol||gear.getItem() instanceof EquipmentContent.GearItem)&&(m.color()&0x808080)==0?0xaaaaaa:m.color();
            lines.add(Component.literal(name(m)+" "+progress+(armor?" steps":" paid")+gate+price)
                .withStyle(style->style.withColor(tint)));
            double weight=omni?OmniTool.falloff(count):Metalwork.weight(data,item.toString(),count);
            if(independent)weight+=ArmorInvestments.weight(ArmorInvestments.credits(data),item.toString());
            double protection=weight;
            if(armor){
                var growth=ArmorInvestments.growth(data);
                weight+=ArmorInvestments.weight(growth,item.toString());
                protection+=ArmorInvestments.curveWeight(growth,item.toString(),m);
            }
            if(weight>0){
                String added=omni||pistol||armor?gains(m,weight,protection,omni,pistol)
                    :"+"+num(2*m.durability()*weight)+" durability before rounding";
                lines.add(Component.literal((armor?"  Before caps • ":"  ")+added+(armor?spent(paid):"")).withStyle(ChatFormatting.GRAY));
            }
        }
    }

    private static void delta(List<Component> lines,String label,double before,double after){
        if(before==after)return;
        String change=num(before)+" → "+num(after);
        if(num(before).equals(num(after)))change=(after>before?"+":"")+num(after-before);
        lines.add(Component.literal(label+"  "+change).withStyle(after>before?ChatFormatting.GREEN:ChatFormatting.YELLOW));
    }
    private static void pieceDelta(List<Component> lines,String stat,double base,double before,double after,double most){
        double gain=after-before;
        if(gain==0)return;
        String amount=java.math.BigDecimal.valueOf(gain).round(new java.math.MathContext(6)).stripTrailingZeros().toString();
        lines.add(Component.literal("Piece "+stat+"  "+(gain>0?"+":"")+amount+" • Now "+num(base+after)
            +(after>=most?" (full)":"")).withStyle(gain>0?ChatFormatting.GREEN:ChatFormatting.YELLOW));
    }

    /** Only the bonus on this slot changes on investment. Apply that replacement to a detached
     * attribute including multipliers and the vanilla cap. Never infer the floor from rounded text. */
    public static Component effectiveArmor(Player wearer,EquippedWorkpiece.Source slot,ItemStack before,ItemStack after){
        var armor=(EquipmentContent.Armor)before.getItem();
        var body=armor.getEquipmentSlot();
        if(!slot.name().equals(body.name()))return Component.literal("Equipped armor unchanged • Off body");
        if(EquipmentProgress.worn(before))return Component.literal("Equipped armor unchanged • Repair first");
        var live=wearer.getAttribute(Attributes.ARMOR);
        var id=Copperline.id("gear_armor_"+armor.getType().getName());
        var existing=live==null?null:live.getModifier(id);
        if(live==null||!ItemStack.matches(before,wearer.getItemBySlot(body))
            ||(existing==null?0:existing.amount())!=EquipmentProgress.armorBonus(before))
            return Component.literal("Equipped armor • Waiting for current gear");
        int from=wearer.getArmorValue(),to=net.minecraft.util.Mth.floor(projected(live,id,EquipmentProgress.armorBonus(after)));
        return Component.literal("Equipped armor  "+from+(from==to?" (unchanged)":" → "+to)
            +(Math.max(from,to)>20?" • Bar stops at 20":""));
    }
    private static double projected(AttributeInstance live,net.minecraft.resources.ResourceLocation id,double amount){
        var copy=new AttributeInstance(live.getAttribute(),ignored->{});
        copy.replaceFrom(live);
        copy.removeModifier(id);
        if(amount>0)copy.addTransientModifier(new AttributeModifier(id,amount,AttributeModifier.Operation.ADD_VALUE));
        return copy.getValue();
    }

    static final int HEAVY_HIT=30;
    /** Armor and toughness past the full bar still blunt heavy hits. Null off the body, or when this hit lands the same. */
    public static Component heavyHit(Player wearer,EquippedWorkpiece.Source slot,ItemStack before,ItemStack after){
        var piece=(EquipmentContent.Armor)before.getItem();
        var armor=wearer.getAttribute(Attributes.ARMOR);
        var toughness=wearer.getAttribute(Attributes.ARMOR_TOUGHNESS);
        if(!slot.name().equals(piece.getEquipmentSlot().name())||EquipmentProgress.worn(before)||armor==null||toughness==null
            ||!ItemStack.matches(before,wearer.getItemBySlot(piece.getEquipmentSlot())))return null;
        String type=piece.getType().getName();
        double now=taken(HEAVY_HIT,wearer.getArmorValue(),toughness.getValue());
        double then=taken(HEAVY_HIT,net.minecraft.util.Mth.floor(projected(armor,Copperline.id("gear_armor_"+type),EquipmentProgress.armorBonus(after))),
            projected(toughness,Copperline.id("gear_toughness_"+type),EquipmentProgress.toughnessBonus(after)));
        String from=String.format(Locale.ROOT,"%.1f",now),to=String.format(Locale.ROOT,"%.1f",then);
        return from.equals(to)?null:Component.literal(HEAVY_HIT+"-damage hit  "+from+" → "+to+" taken").withStyle(ChatFormatting.GREEN);
    }
    /** Minecraft's armor rule (CombatRules), before enchantments, guards and effects. */
    static double taken(double raw,double armor,double toughness){
        return raw*(1-Math.clamp(armor-raw/(2+toughness/4),armor*.2,20)/25);
    }

    /** Both stacks are server mirrors. Never forecast outcomes from the client's configuration. */
    public static List<Component> comparison(ItemStack before,ItemStack after,ItemStack input,boolean repair){
        var lines=new ArrayList<Component>();
        if(after.isEmpty())return lines;
        if(com.simibubi.create.AllBlocks.FLUID_TANK.isIn(input)){
            var registry=net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY);
            var from=RefineryFluidPool.inspectItem(before,registry);
            var to=RefineryFluidPool.inspectItem(after,registry);
            if(from!=null&&to!=null){
                lines.add(Component.literal("Copper Fluid Tanks  "+from.tanks()+" → "+to.tanks()+"/"+to.maxTanks()).withStyle(ChatFormatting.GREEN));
                lines.add(Component.literal(String.format(Locale.ROOT,"Fluid capacity  %,d/%,d mB → %,d/%,d mB",
                    from.usedVolume(),from.totalCapacity(),to.usedVolume(),to.totalCapacity())).withStyle(ChatFormatting.GREEN));
                lines.add(Component.literal("Fluid types  "+from.usedTypes()+"/"+from.maxTypes()+" → "+to.usedTypes()+"/"+to.maxTypes())
                    .withStyle(ChatFormatting.GREEN));
                return lines;
            }
        }
        boolean omni=OmniTool.is(before),pistol=PistolProgression.is(before);
        if(BuildersWand.is(before) && repair){
            delta(lines,"Repair",before.getMaxDamage()-before.getDamageValue(),after.getMaxDamage()-after.getDamageValue());
            return lines;
        }
        if(!omni&&!pistol&&!EquipmentProgress.is(before))return lines;
        var payment=Metalwork.payment(input);
        if(payment!=null&&!repair){
            Item item=payment.item();var metal=OmniMaterial.of(item);
            boolean candidate=Metalwork.candidate(before,item);
            int paid=Metalwork.paid(before,item),next=Metalwork.paid(after,item);
            int need=candidate?metal.core().get().units():0;
            String progress=paid<need?paid+"/"+need:Integer.toString(paid);
            String total=next<=need?next+"/"+need+" paid":next+(before.getItem() instanceof EquipmentContent.Armor?" steps paid":" units paid");
            lines.add(Component.literal((next==paid?"Reforge":"Invest")+" • "+progress+" "+metal.material().replace('_',' ')+" → "+total));
            if(EquipmentProgress.is(before)){
                var previous=pending(before);
                pending(after).forEach((tier,winner)->{
                    if(winner!=previous.get(tier))lines.add(pendingLine(tier,winner));
                });
            }
            if(Metalwork.independent(before)){
                int paidOnly=next-paid-(statInvestments(after)-statInvestments(before));
                if(paidOnly>0)lines.add(Component.literal(paidOnly+" core only • No stat credit").withStyle(ChatFormatting.GOLD));
                if(next-paid==ToolmakingMenu.ARMOR_BATCH)lines.add(Component.literal("Batch limit • Check the next quote"));
            }
            if(Metalwork.core(before)!=Metalwork.core(after))
                lines.add(Component.literal(name(OmniMaterial.of(Metalwork.core(after)))+" core").withStyle(ChatFormatting.GOLD));
            else if(candidate&&(!EquipmentProgress.is(before)||next<need)){
                int rankRequired=Metalwork.requiredRank(before,item);
                int have=omni?OmniTool.level(before,OmniTool.Function.MINING):pistol?PistolProgression.rank(before):EquipmentProgress.rank(before);
                if(rankRequired>have)lines.add(Component.literal("Core needs "+(omni?"Mining ":"rank ")+rankRequired+" • Have "+have).withStyle(ChatFormatting.YELLOW));
            }
            if(omni)for(var trait:OmniTool.traits(after))if(!OmniTool.traits(before).contains(trait))
                lines.add(Component.translatable("trait.coppermine."+trait.getSerializedName()).append(" unlocks").withStyle(ChatFormatting.GOLD));
        }
        var spec=OmniTreatment.of(input);
        if(spec!=null&&(omni||pistol)){
            var treatment=spec.treatment();
            int from=omni?OmniTool.treatment(before,treatment):PistolProgression.treatment(before,treatment);
            int to=omni?OmniTool.treatment(after,treatment):PistolProgression.treatment(after,treatment);
            lines.add(Component.translatable("treatment.coppermine."+treatment.getSerializedName()).append("  "+from+" → "+to+"/"+treatment.maxLevel));
        }
        if(repair)delta(lines,"Repair",before.getMaxDamage()-before.getDamageValue(),after.getMaxDamage()-after.getDamageValue());
        delta(lines,"Max durability",before.getMaxDamage(),after.getMaxDamage());
        delta(lines,"Enchantability",before.getEnchantmentValue(),after.getEnchantmentValue());
        if(omni){
            delta(lines,"Speed",OmniTool.baseSpeed(before),OmniTool.baseSpeed(after));
            delta(lines,"Attack",OmniTool.attack(before),OmniTool.attack(after));
            lines.add(Component.literal("Treatments "+OmniTool.upgrades(after).treated()+"/"+OmniTool.capacity(after)));
        }else if(pistol){
            delta(lines,"Damage",PistolProgression.damage(before),PistolProgression.damage(after));
            delta(lines,"Reload ticks",PistolProgression.reloadTicks(before),PistolProgression.reloadTicks(after));
            lines.add(Component.literal("Stat investments "+PistolProgression.investments(after)+" • Fittings "+PistolProgression.usedSlots(after)
                +"/"+PistolProgression.capacity(after)+" • Treatments "+PistolProgression.treated(after)+"/"+PistolProgression.treatmentCapacity(after)));
        }else{
            if(before.getItem() instanceof EquipmentContent.Armor){
                pieceDelta(lines,"armor",((EquipmentContent.Armor)before.getItem()).getDefense(),
                    EquipmentProgress.armorBonus(before),EquipmentProgress.armorBonus(after),CopperlineConfig.gearArmorCap());
                pieceDelta(lines,"toughness",0,EquipmentProgress.toughnessBonus(before),EquipmentProgress.toughnessBonus(after),
                    CopperlineConfig.gearToughnessCap());
                delta(lines,"Knockback resistance",EquipmentProgress.knockbackBonus(before),EquipmentProgress.knockbackBonus(after));
            }
            String investments=(before.getItem() instanceof EquipmentContent.GearItem?"Stat gains ":"Stat investments ")+EquipmentProgress.units(after);
            lines.add(Component.literal(investments+" • Fittings "+EquipmentProgress.usedSlots(after)+"/"+EquipmentProgress.slots(after)));
        }
        return lines;
    }
}
