package dev.zythis.coppermine;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.CustomData;

/**
 * A flintlock develops on its own stack. Repairs, investments, treatments and fittings copy every component, including
 * its paid chamber, enchantments and foreign data. Its earned practice is independent of the player's spendable XP.
 *
 * <p>Like the Omni-Tool and clockwork armor it is built around a metal core from the shared {@link OmniMaterial} data:
 * copper first, then bronze, iron or steel, diamond and netherite. A better core is invested a unit at a time and
 * reforges the pistol once enough is in and the pistol has earned the core's rank. Each core raises damage and
 * durability, shortens loading, rates the barrel for heavier rounds, opens a fitting slot and two treatment levels.
 */
public final class PistolProgression {
    private static final String KEY="FlintlockProgress";
    /** MAX_INVESTMENTS bounds only the frozen {@code CopperInvestments} record from before #899. It limits no new investment. */
    public static final int MAX_RANK=10,MAX_INVESTMENTS=16,REPAIR_PER_COPPER=128;
    public static final int BASE_DURABILITY=512,BASE_RELOAD=35,MIN_RELOAD=10;
    public static final int SHOTGUN_RELOAD=50;
    /** Ticks before Haste with every rank, core tier and Clockwork Action, and the steps of speed that lead there. */
    private static final float FULL_RELOAD=17,FULL_SHOTGUN_RELOAD=23.8f;
    private static final int STEPS_PER_TIER=5,STEPS_PER_ACTION=8,RELOAD_STEPS=MAX_RANK+3*STEPS_PER_TIER+STEPS_PER_ACTION;
    public static final float BASE_DAMAGE=12,BASE_INACCURACY=1.8f;
    /** Per treatment level: loading shortened, wear shrugged off, damage added. */
    public static final float HASTE_PER_LEVEL=.08f,REINFORCED_PER_LEVEL=.10f,HONED_PER_LEVEL=.5f;
    /** Rounds a Clockwork Magazine holds; without one the chamber holds one. A shotgun's Double Barrel holds two. */
    public static final int MAGAZINE_ROUNDS=3,DOUBLE_ROUNDS=2;
    /** Solar Focus: stored heat in joules, what one beam costs, and charging in full sun and from its glowstone core. */
    public static final long CHARGE_CAPACITY=400_000,BEAM_COST=20_000,SUN_WATTS=4_000,CORE_WATTS=1_000;
    private static final long MAX_EXPERIENCE=1_000_000;

    public enum Fitting {
        BARREL(2,false),ACTION(4,true),SIGHT(6,true),REPAIR(2,false),LOADER(5,true),MAGAZINE(7,true),FOCUS(6,true),
        DOUBLE(4,true);
        public final int rank;
        public final boolean advanced;
        Fitting(int rank,boolean advanced){this.rank=rank;this.advanced=advanced;}
        public String key(){return name().toLowerCase(Locale.ROOT);}
        public Component label(){return Component.translatable("pistol.coppermine.fitting."+key());}
        public Item item(){
            return switch(this){
                case BARREL->FlintlockContent.BARREL.get();case ACTION->FlintlockContent.ACTION.get();case SIGHT->FlintlockContent.SIGHT.get();
                case REPAIR->FlintlockContent.REPAIR_KIT.get();case LOADER->FlintlockContent.LOADER.get();
                case MAGAZINE->FlintlockContent.MAGAZINE.get();case FOCUS->FlintlockContent.FOCUS.get();
                case DOUBLE->FlintlockContent.DOUBLE_BARREL.get();
            };
        }
        /** The pistol's Magazine doesn't fit a break-action shotgun; the Double Barrel is the shotgun's alone. */
        public boolean fits(ItemStack gun){
            return switch(this){
                case MAGAZINE->!shotgun(gun);
                case DOUBLE->shotgun(gun);
                default->true;
            };
        }
    }

    /** The Omni-Tool treatments that mean something on a pistol. */
    public static boolean pistolTreatment(OmniTreatment.Treatment t){
        return t==OmniTreatment.Treatment.HASTE||t==OmniTreatment.Treatment.REINFORCED||t==OmniTreatment.Treatment.HONED;
    }

    private PistolProgression(){}
    public static boolean is(ItemStack stack){return FlintlockPistol.is(stack);}
    public static boolean shotgun(ItemStack stack){return stack.getItem() instanceof ClockworkShotgun;}
    static CompoundTag data(ItemStack stack){return DriveBattery.data(stack).getCompound(KEY);}
    static void write(ItemStack stack,CompoundTag data){
        if(!data.hasUUID("Id"))data.putUUID("Id",UUID.randomUUID());
        CustomData.update(DataComponents.CUSTOM_DATA,stack,tag->tag.put(KEY,data));
    }
    /** Read only: rendering and comparisons must never assign a new identity. */
    public static UUID id(ItemStack stack){
        if(!is(stack))return null;
        var data=data(stack);return data.hasUUID("Id")?data.getUUID("Id"):null;
    }
    /** Called when this physical item is first made or used on the server. */
    public static UUID identify(ItemStack stack){
        if(!is(stack))return null;
        var data=data(stack);if(!data.hasUUID("Id"))write(stack,data);
        return data.getUUID("Id");
    }
    public static UUID identity(ItemStack stack){return identify(stack);}
    public static long experience(ItemStack stack){return is(stack)?Math.clamp(data(stack).getLong("Practice"),0,MAX_EXPERIENCE):0;}
    public static long threshold(int rank){return 16L*Math.clamp(rank,0,MAX_RANK)*Math.clamp(rank,0,MAX_RANK);}
    public static int rank(ItemStack stack){
        long xp=experience(stack);int rank=0;
        while(rank<MAX_RANK&&xp>=threshold(rank+1))rank++;
        return rank;
    }

    // ---------------- the metal core ----------------
    /** The metal the pistol is built around; copper until reforged. */
    public static Item coreItem(ItemStack stack){
        if(!is(stack))return Items.COPPER_INGOT;
        var id=ResourceLocation.tryParse(data(stack).getString("Core"));
        var item=id==null?null:BuiltInRegistries.ITEM.getOptional(id).orElse(null);
        return item!=null&&coreOf(item)!=null?item:Items.COPPER_INGOT;
    }
    private static OmniMaterial.Core coreOf(Item item){
        var material=OmniMaterial.of(item);
        if(material==null)return item==Items.COPPER_INGOT?OmniMaterial.COPPER.core().get():null;
        return material.core().orElse(null);
    }
    public static OmniMaterial.Core core(ItemStack stack){var core=coreOf(coreItem(stack));return core==null?OmniMaterial.COPPER.core().get():core;}
    /** 0 copper, 1 iron, bronze or steel, 2 diamond, 3 netherite. */
    public static int tier(ItemStack stack){return is(stack)?Math.max(0,core(stack).tier()):0;}
    public static String coreName(ItemStack stack){
        var material=OmniMaterial.of(coreItem(stack));
        return material==null?"copper":material.material();
    }
    /** Pistol rank needed for a core: iron 2, bronze 3, steel 4, diamond 5, netherite 7. */
    public static int coreRank(Item item){
        var core=coreOf(item);if(core==null)return 0;
        var material=OmniMaterial.of(item);
        if(material!=null){
            if("iron".equals(material.material()))return 2;
            if("bronze".equals(material.material()))return 3;
        }
        return core.miningLevel();
    }
    private static float coreAttack(Item item,OmniMaterial.Core core){
        var material=OmniMaterial.of(item);
        if(material!=null){
            if("iron".equals(material.material()))return 3.0f;
            if("bronze".equals(material.material()))return 3.5f;
        }
        return core.attack();
    }
    /** A better core: a higher tier, or a harder metal within the same tier (iron -> bronze -> steel). Cores never step down. */
    static boolean better(Item candidateItem,OmniMaterial.Core candidate,Item currentItem,OmniMaterial.Core current){
        return candidate.tier()>current.tier()
            ||candidate.tier()==current.tier()&&coreAttack(candidateItem,candidate)>coreAttack(currentItem,current);
    }
    /** Units of a candidate core metal invested toward reforging. */
    public static int metal(ItemStack stack,Item item){
        return is(stack)?Math.max(0,data(stack).getCompound("Metals").getInt(BuiltInRegistries.ITEM.getKey(item).toString())):0;
    }
    /** Reforges around the best invested core the pistol has fully paid for and earned. True when the core changed. */
    static boolean promote(ItemStack stack){
        if(!is(stack))return false;
        var metals=data(stack).getCompound("Metals");Item best=coreItem(stack);var bestCore=core(stack);boolean changed=false;
        for(var key:new java.util.TreeSet<>(metals.getAllKeys())){
            var id=ResourceLocation.tryParse(key);if(id==null)continue;
            var item=BuiltInRegistries.ITEM.getOptional(id).orElse(null);var core=item==null?null:coreOf(item);
            if(core==null||!better(item,core,best,bestCore)||metals.getInt(key)<core.units()||rank(stack)<coreRank(item))continue;
            best=item;bestCore=core;changed=true;
        }
        if(!changed)return false;
        var data=data(stack);data.putString("Core",BuiltInRegistries.ITEM.getKey(best).toString());write(stack,data);
        return true;
    }

    // ---------------- investments, fittings and treatments ----------------
    static int originalInvestments(CompoundTag data){return Math.clamp(data.getInt("CopperInvestments"),0,MAX_INVESTMENTS);}
    /** Every investment that improved this gun's stats: the original record plus the per-material credits. */
    public static int investments(ItemStack stack){
        if(!is(stack))return 0;
        var data=data(stack);
        return originalInvestments(data)+ArmorInvestments.total(data);
    }
    public static int investmentCost(ItemStack stack){return Metalwork.cost(metal(stack,coreItem(stack)));}
    /** One fitting slot to start, one more every three ranks and one for each core tier. */
    public static int capacity(ItemStack stack){return 1+rank(stack)/3+tier(stack);}
    public static int fitting(ItemStack stack,Fitting fitting){
        return is(stack)&&data(stack).getCompound("Fittings").getBoolean(fitting.key())?1:0;
    }
    public static int fitting(ItemStack stack,String key){
        for(var fitting:Fitting.values())if(fitting.key().equals(key))return fitting(stack,fitting);
        return 0;
    }
    public static int fitted(ItemStack stack,String key){return fitting(stack,key);}
    public static int usedSlots(ItemStack stack){
        int count=0;for(var fitting:Fitting.values())count+=fitting(stack,fitting);return count;
    }
    public static Fitting fittingFor(ItemStack material){
        for(var fitting:Fitting.values())if(material.is(fitting.item()))return fitting;
        return null;
    }
    public static int treatment(ItemStack stack,OmniTreatment.Treatment t){
        return is(stack)&&pistolTreatment(t)?Math.clamp(data(stack).getCompound("Treatments").getInt(t.getSerializedName()),0,t.maxLevel):0;
    }
    public static int treated(ItemStack stack){
        int n=0;for(var t:OmniTreatment.Treatment.values())n+=treatment(stack,t);return n;
    }
    /** Two treatment levels for copper and two more for each better core tier. */
    public static int treatmentCapacity(ItemStack stack){return 2*(tier(stack)+1);}

    // ---------------- stats ----------------
    public static int maxDurability(ItemStack stack){
        var bonus=Metalwork.bonus(stack);
        return BASE_DURABILITY+Math.max(0,core(stack).durability()-OmniMaterial.COPPER.core().get().durability())
            +12*rank(stack)+24*bonus.legacy()+bonus.durability()+180*fitting(stack,Fitting.BARREL);
    }
    /** The core's own damage before practice: copper 12, iron 13, bronze 14, steel 15, diamond 16, netherite 18. */
    public static float coreDamage(ItemStack stack){
        var item=coreItem(stack);
        return Math.max(BASE_DAMAGE,BASE_DAMAGE+2*(coreAttack(item,core(stack))-OmniMaterial.COPPER.core().get().attack()));
    }
    public static float damageBonus(ItemStack stack){
        return Metalwork.bonus(stack).damage()+rank(stack)/5f+2*fitting(stack,Fitting.BARREL)+HONED_PER_LEVEL*treatment(stack,OmniTreatment.Treatment.HONED);
    }
    /** The gun's own damage, before its round's, defenses and Marksmanship. */
    public static float damage(ItemStack stack){return (is(stack)?coreDamage(stack):BASE_DAMAGE)+damageBonus(stack);}
    /** Every rank, core tier and Clockwork Action closes its share of the gap between a fresh gun and a fully developed one. */
    private static float reloadBase(ItemStack stack){
        int steps=rank(stack)+STEPS_PER_TIER*tier(stack)+STEPS_PER_ACTION*fitting(stack,Fitting.ACTION);
        float fresh=maxReload(stack),full=shotgun(stack)?FULL_SHOTGUN_RELOAD:FULL_RELOAD;
        return fresh+(full-fresh)*Math.min(steps,RELOAD_STEPS)/RELOAD_STEPS;
    }
    public static int reloadTicks(ItemStack stack){
        float haste=1-HASTE_PER_LEVEL*treatment(stack,OmniTreatment.Treatment.HASTE);
        return Math.max(MIN_RELOAD,Math.round(reloadBase(stack)*haste));
    }
    /** The slowest a fresh copper weapon loads. */
    public static int maxReload(ItemStack stack){return shotgun(stack)?SHOTGUN_RELOAD:BASE_RELOAD;}
    public static float spreadMultiplier(ItemStack stack){return fitting(stack,Fitting.SIGHT)>0?.6f:1;}
    public static float inaccuracy(ItemStack stack){return BASE_INACCURACY*spreadMultiplier(stack);}
    /** Chance one point of firing wear is shrugged off. */
    public static float wearSkip(ItemStack stack){return REINFORCED_PER_LEVEL*treatment(stack,OmniTreatment.Treatment.REINFORCED);}
    public static int chamberSize(ItemStack stack){
        if(fitting(stack,Fitting.MAGAZINE)>0&&Fitting.MAGAZINE.fits(stack))return MAGAZINE_ROUNDS;
        return fitting(stack,Fitting.DOUBLE)>0&&Fitting.DOUBLE.fits(stack)?DOUBLE_ROUNDS:1;
    }
    public static boolean canFire(ItemStack stack,FlintlockRound round){
        return round!=null&&tier(stack)>=round.tier&&(!round.laser()||laser(stack));
    }

    // ---------------- solar focus ----------------
    public static boolean laser(ItemStack stack){return fitting(stack,Fitting.FOCUS)>0&&tier(stack)>=2;}
    public static long charge(ItemStack stack){return laser(stack)?Math.clamp(data(stack).getLong("Charge"),0,CHARGE_CAPACITY):0;}
    /** Adds (or with a negative amount, spends) stored heat. Returns what actually moved. */
    public static long addCharge(ItemStack stack,long joules){
        if(!laser(stack)||joules==0)return 0;
        long before=charge(stack),after=Math.clamp(before+joules,0,CHARGE_CAPACITY);
        if(after==before)return 0;
        var data=data(stack);data.putLong("Charge",after);write(stack,data);
        return after-before;
    }

    // ---------------- the chosen round ----------------
    /** The kind of round the next load takes, or null for the first one carried. */
    public static FlintlockRound selected(ItemStack stack){return is(stack)?FlintlockRound.byKey(data(stack).getString("Round")):null;}
    static void select(ItemStack stack,FlintlockRound round){
        var data=data(stack);
        if(round==null)data.remove("Round");else data.putString("Round",round.key());
        write(stack,data);
    }

    /** Reconcile derived state on the server without rewriting chamber or unrelated components. */
    public static void refresh(ItemStack stack){
        if(!is(stack))return;
        int max=maxDurability(stack);
        if(stack.getMaxDamage()!=max)stack.set(DataComponents.MAX_DAMAGE,max);
        if(stack.getDamageValue()>max-1)stack.setDamageValue(max-1);
        int rank=rank(stack),tier=tier(stack);
        var rarity=rank>=10||tier>=3?Rarity.EPIC:rank>=6||tier>=2?Rarity.RARE:rank>=3||tier>=1?Rarity.UNCOMMON:Rarity.COMMON;
        if(stack.get(DataComponents.RARITY)!=rarity)stack.set(DataComponents.RARITY,rarity);
    }
    /** The authoritative projectile calls this once after one paid shot actually damages a hostile target. */
    public static void onConfirmedHit(ItemStack stack,int hits){
        if(!is(stack)||hits<=0)return;
        var data=data(stack);data.putLong("Practice",Math.min(MAX_EXPERIENCE,experience(stack)+4));
        write(stack,data);promote(stack);refresh(stack);
    }

    // ---------------- repair ----------------
    /** Wear one unit of the core metal mends: 128 for copper, 128 more for each tier. */
    public static int repairPer(ItemStack stack){return REPAIR_PER_COPPER*(1+tier(stack));}
    public static int repairUnits(ItemStack stack){
        return is(stack)&&stack.isDamaged()?(int)((stack.getDamageValue()+(long)repairPer(stack)-1)/repairPer(stack)):0;
    }
    public static ItemStack repair(ItemStack stack,int units){
        if(!is(stack))return ItemStack.EMPTY;
        var result=stack.copyWithCount(1);
        int paid=Math.clamp(units,0,repairUnits(stack));
        result.setDamageValue((int)Math.max(0,stack.getDamageValue()-(long)paid*repairPer(stack)));
        identify(result);refresh(result);return result;
    }

    // ---------------- the Equipment bench ----------------
    public static boolean requiresModule(ItemStack pistol,ItemStack material){
        var fitting=fittingFor(material);
        if(fitting!=null)return fitting.advanced;
        return OmniMaterial.of(material)!=null&&!material.is(Items.COPPER_INGOT);
    }

    static ToolmakingMenu.Plan plan(ItemStack pistol,ItemStack material,boolean invest){
        if(!is(pistol))return ToolmakingMenu.Plan.says(ToolmakingMenu.NOT_TOOL,0);
        if(material.isEmpty())return ToolmakingMenu.Plan.NONE;
        if(material.is(coreItem(pistol))){
            if(pistol.isDamaged()&&!invest){
                int use=Math.min(material.getCount(),repairUnits(pistol));
                return new ToolmakingMenu.Plan(repair(pistol,use),use,ToolmakingMenu.REPAIR,use);
            }
            return Metalwork.invest(pistol,material);
        }
        var treatment=OmniTreatment.of(material);
        if(treatment!=null){
            if(!pistolTreatment(treatment.treatment()))return ToolmakingMenu.Plan.says(ToolmakingMenu.PISTOL_NOT_TREATMENT,0);
            var t=treatment.treatment();
            if(treatment(pistol,t)>=t.maxLevel)return ToolmakingMenu.Plan.says(ToolmakingMenu.AT_MAX,t.maxLevel);
            if(treated(pistol)>=treatmentCapacity(pistol))return ToolmakingMenu.Plan.says(ToolmakingMenu.PISTOL_TREATED,treatmentCapacity(pistol));
            if(material.getCount()<treatment.count())return ToolmakingMenu.Plan.says(ToolmakingMenu.NEEDS_MORE,treatment.count());
            var result=pistol.copyWithCount(1);var data=data(result);var treatments=data.getCompound("Treatments");
            treatments.putInt(t.getSerializedName(),treatment(pistol,t)+1);data.put("Treatments",treatments);write(result,data);refresh(result);
            if(t==OmniTreatment.Treatment.HASTE&&reloadTicks(result)>=reloadTicks(pistol))
                return ToolmakingMenu.Plan.says(ToolmakingMenu.NOTHING_TO_DO,0);
            return new ToolmakingMenu.Plan(result,treatment.count(),ToolmakingMenu.TREAT,treatment.count());
        }
        var fitting=fittingFor(material);
        if(fitting!=null){
            if(!fitting.fits(pistol))return ToolmakingMenu.Plan.says(ToolmakingMenu.PISTOL_WRONG_GUN,0);
            if(fitting(pistol,fitting)>0)return ToolmakingMenu.Plan.says(ToolmakingMenu.NOTHING_TO_DO,0);
            if(fitting==Fitting.FOCUS&&tier(pistol)<2)return ToolmakingMenu.Plan.says(ToolmakingMenu.PISTOL_CORE,2);
            if(rank(pistol)<fitting.rank)return ToolmakingMenu.Plan.says(ToolmakingMenu.PISTOL_RANK,fitting.rank);
            if(usedSlots(pistol)>=capacity(pistol)){
                int nextRank=(usedSlots(pistol)-tier(pistol))*3;
                if(nextRank<=MAX_RANK)return ToolmakingMenu.Plan.says(ToolmakingMenu.PISTOL_NO_SLOT,Math.max(1,nextRank));
                if(tier(pistol)<3)return ToolmakingMenu.Plan.says(ToolmakingMenu.PISTOL_NO_SLOT_CORE,0);
                return ToolmakingMenu.Plan.says(ToolmakingMenu.AT_MAX,capacity(pistol));
            }
            var result=pistol.copyWithCount(1);var data=data(result);var fittings=data.getCompound("Fittings");
            fittings.putBoolean(fitting.key(),true);data.put("Fittings",fittings);write(result,data);refresh(result);
            return new ToolmakingMenu.Plan(result,1,ToolmakingMenu.PISTOL_FIT,fitting.ordinal());
        }
        return Metalwork.invest(pistol,material);
    }

    // ---------------- tooltips ----------------
    private static String title(String material){
        var words=material.replace('_',' ');
        return words.isEmpty()?"Copper":Character.toUpperCase(words.charAt(0))+words.substring(1);
    }
    public static void tooltip(ItemStack pistol,List<Component> lines){
        int rank=rank(pistol);
        lines.add(Component.translatable("pistol.coppermine.rank",rank,MAX_RANK).withStyle(ChatFormatting.GOLD));
        lines.add(Component.translatable(rank<MAX_RANK?"pistol.coppermine.practice":"pistol.coppermine.practice_mastered",
                experience(pistol),threshold(rank+1)).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("pistol.coppermine.core",title(coreName(pistol)),
                Component.translatable("round.coppermine.tier."+Math.min(3,tier(pistol)))).withStyle(ChatFormatting.GOLD));
        var metals=data(pistol).getCompound("Metals");
        for(var key:new java.util.TreeSet<>(metals.getAllKeys())){
            var id=ResourceLocation.tryParse(key);var item=id==null?null:BuiltInRegistries.ITEM.getOptional(id).orElse(null);
            var core=item==null?null:coreOf(item);
            if(core==null||!better(item,core,coreItem(pistol),core(pistol)))continue;
            var material=OmniMaterial.of(item);
            lines.add(Component.translatable("pistol.coppermine.core_progress",title(material==null?key:material.material()),
                Math.min(metals.getInt(key),core.units()),core.units(),coreRank(item)).withStyle(ChatFormatting.GRAY));
        }
        lines.add(Component.translatable("pistol.coppermine.investments",investments(pistol),
                usedSlots(pistol),capacity(pistol)).withStyle(ChatFormatting.GRAY));
        if(treated(pistol)>0||tier(pistol)>0){
            var line=Component.translatable("pistol.coppermine.treatments",treated(pistol),treatmentCapacity(pistol));
            for(var t:OmniTreatment.Treatment.values())if(treatment(pistol,t)>0)
                line.append(" ").append(Component.translatable("treatment.coppermine."+t.getSerializedName())).append(" "+treatment(pistol,t));
            lines.add(line.withStyle(ChatFormatting.GRAY));
        }
        for(var fitting:Fitting.values())if(fitting(pistol,fitting)>0)
            lines.add(Component.translatable("pistol.coppermine.fitted",fitting.label()).withStyle(ChatFormatting.DARK_AQUA));
        var round=selected(pistol);
        lines.add((round==null?Component.translatable("pistol.coppermine.round_any"):Component.translatable("pistol.coppermine.round",round.label()))
                .withStyle(ChatFormatting.GRAY));
        if(laser(pistol))lines.add(Component.translatable("pistol.coppermine.charge",charge(pistol)/1000,CHARGE_CAPACITY/1000)
                .withStyle(ChatFormatting.YELLOW));
        lines.add(Component.translatable("pistol.coppermine.repair",new ItemStack(coreItem(pistol)).getHoverName(),repairPer(pistol))
                .withStyle(ChatFormatting.GRAY));
    }
    public static Component materialHint(ItemStack pistol){
        return Component.translatable("pistol.coppermine.bench_hint").withStyle(ChatFormatting.GRAY);
    }
    public static void fittingTooltip(ItemStack material,List<Component> lines){
        var fitting=fittingFor(material);if(fitting==null)return;
        lines.add(Component.translatable("pistol.coppermine.fitting."+fitting.key()+".hint"));
        lines.add(Component.translatable("pistol.coppermine.fitting.rank",fitting.rank).withStyle(ChatFormatting.GRAY));
        if(fitting==Fitting.FOCUS)lines.add(Component.translatable("pistol.coppermine.fitting.focus.core").withStyle(ChatFormatting.GRAY));
        if(fitting==Fitting.MAGAZINE)
            lines.add(Component.translatable("pistol.coppermine.fitting.pistol_only").withStyle(ChatFormatting.GRAY));
        if(fitting==Fitting.DOUBLE)lines.add(Component.translatable("pistol.coppermine.fitting.shotgun_only").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable(fitting.advanced?"pistol.coppermine.fitting.advanced":"pistol.coppermine.fitting.basic")
                .withStyle(ChatFormatting.GRAY));
    }
}
