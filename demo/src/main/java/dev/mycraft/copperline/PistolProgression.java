package dev.mycraft.copperline;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.CustomData;

/**
 * A flintlock develops on its own stack. Repairs and fittings copy every component, including its paid chamber,
 * enchantments and foreign data. Its earned practice is independent of the player's spendable experience.
 */
public final class PistolProgression {
    private static final String KEY="FlintlockProgress";
    public static final int MAX_RANK=10,MAX_INVESTMENTS=16,REPAIR_PER_COPPER=128;
    public static final int BASE_DURABILITY=512,BASE_RELOAD=50,MIN_RELOAD=32;
    public static final float BASE_DAMAGE=12,MAX_DAMAGE=16,BASE_INACCURACY=1.8f;
    private static final long MAX_EXPERIENCE=1_000_000;

    public enum Fitting {
        BARREL(2,false),ACTION(4,true),SIGHT(6,true);
        public final int rank;
        public final boolean advanced;
        Fitting(int rank,boolean advanced){this.rank=rank;this.advanced=advanced;}
        public String key(){return name().toLowerCase(Locale.ROOT);}
        public Component label(){return Component.translatable("pistol.mycraft.fitting."+key());}
    }

    private PistolProgression(){}
    public static boolean is(ItemStack stack){return FlintlockPistol.is(stack);}
    static CompoundTag data(ItemStack stack){return DriveBattery.data(stack).getCompound(KEY);}
    private static void write(ItemStack stack,CompoundTag data){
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
    public static int investments(ItemStack stack){return is(stack)?Math.clamp(data(stack).getInt("CopperInvestments"),0,MAX_INVESTMENTS):0;}
    public static int investmentCost(ItemStack stack){return 1+investments(stack)/4;}
    public static int capacity(ItemStack stack){return 1+rank(stack)/3;}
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
        if(material.is(FlintlockContent.BARREL.get()))return Fitting.BARREL;
        if(material.is(FlintlockContent.ACTION.get()))return Fitting.ACTION;
        if(material.is(FlintlockContent.SIGHT.get()))return Fitting.SIGHT;
        return null;
    }
    public static int maxDurability(ItemStack stack){
        return BASE_DURABILITY+12*rank(stack)+24*investments(stack)+180*fitting(stack,Fitting.BARREL);
    }
    public static float damageBonus(ItemStack stack){return .2f*rank(stack)+2*fitting(stack,Fitting.BARREL);}
    public static float damage(ItemStack stack){return Math.min(MAX_DAMAGE,BASE_DAMAGE+damageBonus(stack));}
    public static int reloadReduction(ItemStack stack){return rank(stack)+8*fitting(stack,Fitting.ACTION);}
    public static int reloadTicks(ItemStack stack){return Math.max(MIN_RELOAD,BASE_RELOAD-reloadReduction(stack));}
    public static float spreadMultiplier(ItemStack stack){return fitting(stack,Fitting.SIGHT)>0?.6f:1;}
    public static float inaccuracy(ItemStack stack){return BASE_INACCURACY*spreadMultiplier(stack);}
    /** Reconcile derived state on the server without rewriting chamber or unrelated components. */
    public static void refresh(ItemStack stack){
        if(!is(stack))return;
        int max=maxDurability(stack);
        if(stack.getMaxDamage()!=max)stack.set(DataComponents.MAX_DAMAGE,max);
        if(stack.getDamageValue()>max-1)stack.setDamageValue(max-1);
        int rank=rank(stack);
        var rarity=rank>=10?Rarity.EPIC:rank>=6?Rarity.RARE:rank>=3?Rarity.UNCOMMON:Rarity.COMMON;
        if(stack.get(DataComponents.RARITY)!=rarity)stack.set(DataComponents.RARITY,rarity);
    }
    /** The authoritative projectile calls this once after one paid shot actually damages a hostile target. */
    public static void onConfirmedHit(ItemStack stack,int hits){
        if(!is(stack)||hits<=0)return;
        var data=data(stack);data.putLong("Practice",Math.min(MAX_EXPERIENCE,experience(stack)+4));
        write(stack,data);refresh(stack);
    }
    public static int repairUnits(ItemStack stack){
        return is(stack)&&stack.isDamaged()?(int)((stack.getDamageValue()+REPAIR_PER_COPPER-1L)/REPAIR_PER_COPPER):0;
    }
    public static ItemStack repair(ItemStack stack,int copper){
        if(!is(stack))return ItemStack.EMPTY;
        var result=stack.copyWithCount(1);
        int paid=Math.clamp(copper,0,repairUnits(stack));
        result.setDamageValue((int)Math.max(0,stack.getDamageValue()-(long)paid*REPAIR_PER_COPPER));
        identify(result);refresh(result);return result;
    }
    public static boolean requiresModule(ItemStack material){
        var fitting=fittingFor(material);return fitting!=null&&fitting.advanced;
    }
    static ToolmakingMenu.Plan plan(ItemStack pistol,ItemStack material,boolean invest){
        if(!is(pistol))return ToolmakingMenu.Plan.says(ToolmakingMenu.NOT_TOOL,0);
        if(material.isEmpty())return ToolmakingMenu.Plan.NONE;
        if(material.is(Items.COPPER_INGOT)){
            if(pistol.isDamaged()&&!invest){
                int use=Math.min(material.getCount(),repairUnits(pistol));
                return new ToolmakingMenu.Plan(repair(pistol,use),use,ToolmakingMenu.REPAIR,use);
            }
            if(investments(pistol)>=MAX_INVESTMENTS)return ToolmakingMenu.Plan.says(ToolmakingMenu.AT_MAX,MAX_INVESTMENTS);
            int use=investmentCost(pistol);
            if(material.getCount()<use)return ToolmakingMenu.Plan.says(ToolmakingMenu.NEEDS_MORE,use);
            var result=pistol.copyWithCount(1);var data=data(result);
            data.putInt("CopperInvestments",investments(result)+1);write(result,data);refresh(result);
            return new ToolmakingMenu.Plan(result,use,ToolmakingMenu.INVEST,use);
        }
        var fitting=fittingFor(material);
        if(fitting==null)return ToolmakingMenu.Plan.says(ToolmakingMenu.NOT_MATERIAL,0);
        if(fitting(pistol,fitting)>0)return ToolmakingMenu.Plan.says(ToolmakingMenu.NOTHING_TO_DO,0);
        if(rank(pistol)<fitting.rank)return ToolmakingMenu.Plan.says(ToolmakingMenu.PISTOL_RANK,fitting.rank);
        if(usedSlots(pistol)>=capacity(pistol))return ToolmakingMenu.Plan.says(ToolmakingMenu.NEEDS_ROOM,Math.max(1,usedSlots(pistol)*3-rank(pistol)));
        var result=pistol.copyWithCount(1);var data=data(result);var fittings=data.getCompound("Fittings");
        fittings.putBoolean(fitting.key(),true);data.put("Fittings",fittings);write(result,data);refresh(result);
        return new ToolmakingMenu.Plan(result,1,ToolmakingMenu.PISTOL_FIT,fitting.ordinal());
    }
    public static void tooltip(ItemStack pistol,List<Component> lines){
        int rank=rank(pistol);
        lines.add(Component.translatable("pistol.mycraft.rank",rank,MAX_RANK).withStyle(ChatFormatting.GOLD));
        lines.add(Component.translatable(rank<MAX_RANK?"pistol.mycraft.practice":"pistol.mycraft.practice_mastered",
                experience(pistol),threshold(rank+1)).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("pistol.mycraft.investments",investments(pistol),MAX_INVESTMENTS,
                usedSlots(pistol),capacity(pistol)).withStyle(ChatFormatting.GRAY));
        for(var fitting:Fitting.values())if(fitting(pistol,fitting)>0)
            lines.add(Component.translatable("pistol.mycraft.fitted",fitting.label()).withStyle(ChatFormatting.DARK_AQUA));
        lines.add(Component.translatable("pistol.mycraft.repair",REPAIR_PER_COPPER).withStyle(ChatFormatting.GRAY));
    }
    public static void fittingTooltip(ItemStack material,List<Component> lines){
        var fitting=fittingFor(material);if(fitting==null)return;
        lines.add(Component.translatable("pistol.mycraft.fitting."+fitting.key()+".hint"));
        lines.add(Component.translatable("pistol.mycraft.fitting.rank",fitting.rank).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable(fitting.advanced?"pistol.mycraft.fitting.advanced":"pistol.mycraft.fitting.basic")
                .withStyle(ChatFormatting.GRAY));
    }
}
