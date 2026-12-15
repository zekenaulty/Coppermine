package dev.mycraft.copperline;

import java.math.BigInteger;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.minecraft.world.entity.player.Player;

/** Combat XP buys whole containers first, then one more HP in every container. */
public final class HeartProgress {
    public static final String COUNT="combat_hearts", STRENGTH="combat_mastery";
    public static final int EXTRA=20, MAX_TIER=32;
    private HeartProgress(){}
    public static boolean isHeart(SkillTrees.Node node){return node.id().equals(COUNT)||node.id().equals(STRENGTH);}
    public static int hp(int extra,int tier){return (10+Math.clamp(extra,0,EXTRA))*(2+Math.clamp(tier,0,MAX_TIER));}

    /** Retain the cost of all other ranks, even in an inconsistent save. Never credit more than was spent. */
    static void migrate(CompoundTag allocation){
        if(allocation.getInt("Format")>=2)return;
        var ranks=allocation.getCompound("Ranks");
        int old=ranks.getInt(STRENGTH);
        if(old<=0)return;
        int count=Math.min(old,EXTRA);
        long spent=Math.max(0,allocation.getLong("Spent"));
        long reserved=0;
        for(var node:SkillTrees.nodes(SkillTrees.Skill.COMBAT)){
            if(isHeart(node))continue;
            int rank=Math.clamp(ranks.getInt(node.id()),0,node.mastery()?Integer.MAX_VALUE:node.maxRank());
            long price=node.mastery()?oldPrice(rank):node.nextCost(0)*rank*(rank+1)/2;
            reserved+=Math.min(spent-reserved,price);
        }
        long charged=Math.min(spent-reserved,oldPrice(old));
        long retained=64L*count*(count+1)/2;
        allocation.putLong("Spent",spent-Math.max(0,charged-retained));
        ranks.putInt(COUNT,count);
        ranks.remove(STRENGTH);
        allocation.putInt("Format",2);
    }
    private static long oldPrice(long rank){
        // Sum of squares, even when a damaged save contains Integer.MAX_VALUE ranks.
        return BigInteger.valueOf(rank).multiply(BigInteger.valueOf(rank+1)).multiply(BigInteger.valueOf(2*rank+1))
            .multiply(BigInteger.valueOf(128)).divide(BigInteger.valueOf(6)).min(BigInteger.valueOf(Long.MAX_VALUE)).longValue();
    }

    public static String limit(Player player,SkillTrees.Node node,int extra,int tier){
        if(!isHeart(node))return "";
        boolean count=node.id().equals(COUNT);
        if(count&&extra>=EXTRA)return "All 30 hearts unlocked.";
        if(!count&&tier>=MAX_TIER)return "Maximum health limit reached.";
        double projected=projected(player,extra+(count?1:0),tier+(count?0:1));
        return !Double.isFinite(projected)||projected>((RangedAttribute)Attributes.MAX_HEALTH.value()).getMaxValue()
            ||(float)projected<=player.getMaxHealth()?"Maximum health limit reached.":"";
    }

    /** Project vanilla's three modifier phases without changing health or touching another mod's modifiers. */
    public static double projected(Player player,int extra,int tier){
        var health=player.getAttribute(Attributes.MAX_HEALTH);
        if(health==null)return Double.NaN;
        double base=health.getBaseValue()+hp(extra,tier)-20;
        double relative=0,multiplier=1;
        for(var modifier:health.getModifiers()){
            if(modifier.id().equals(Copperline.id("passive_veteran")))continue;
            switch(modifier.operation()){
                case ADD_VALUE->base+=modifier.amount();
                case ADD_MULTIPLIED_BASE->relative+=modifier.amount();
                case ADD_MULTIPLIED_TOTAL->multiplier*=1+modifier.amount();
            }
        }
        return base*(1+relative)*multiplier;
    }
}
