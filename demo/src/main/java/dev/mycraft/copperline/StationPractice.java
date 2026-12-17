package dev.mycraft.copperline;

import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.component.DataComponents;

/** Small, station-owned counters. Classification and player ranks are read only after payment. */
final class StationPractice {
    enum Trade {
        MINING, HARVEST, BUILDING;
        final TagKey<Item> tag=TagKey.create(Registries.ITEM,Copperline.id("station/"+name().toLowerCase(java.util.Locale.ROOT)));
        int rank(ServerPlayer player){
            return switch(this){
                case MINING -> MiningSkill.rank(player);
                case HARVEST -> HarvestSkill.rank(player);
                case BUILDING -> BuilderSkill.rank(player);
            };
        }
    }
    private final int[] xp=new int[Trade.values().length];
    static Trade category(ItemStack item){
        for(var trade:Trade.values())if(item.is(trade.tag))return trade;
        return item.has(DataComponents.FOOD)?Trade.HARVEST:Trade.BUILDING;
    }
    int xp(Trade trade){return xp[trade.ordinal()];}
    int total(){return xp[0]+xp[1]+xp[2];}
    static final int LEVEL_XP=128, MAX_LEVEL=20, BONUS_LEVEL=5, BONUS_MINING_XP=128;
    static int level(int total){return Math.min(MAX_LEVEL,1+total/LEVEL_XP);}
    /** Practice each paid run adds: one, plus one per ten ranks of the crafter's matching skill, up to five. */
    static int points(int rank){return 1+Math.clamp(rank/10,0,4);}
    void craft(ItemStack output,int runs,ServerPlayer player){
        if(output.isEmpty()||runs<=0)return;
        var trade=category(output);
        int points=player==null?1:points(trade.rank(player));
        xp[trade.ordinal()]=(int)Math.min(1_000_000,xp(trade)+(long)runs*points);
    }
    // One roll per paid mineral wash. Never feed the bonus back through the recipe engine.
    static boolean unlocked(int level,int mining){return level>=BONUS_LEVEL&&mining>=BONUS_MINING_XP;}
    boolean unlocked(){return unlocked(level(total()),xp(Trade.MINING));}
    ItemStack bonus(double roll,double chance){
        if(!unlocked()||roll>=chance)return ItemStack.EMPTY;
        return new ItemStack(Items.DIAMOND);
    }
    void save(CompoundTag tag){
        if(total()==0)return;
        var progress=new CompoundTag();
        for(var trade:Trade.values())progress.putInt(trade.name(),xp(trade));
        tag.put("StationPractice",progress);
    }
    void load(CompoundTag tag){
        var progress=tag.getCompound("StationPractice");
        for(var trade:Trade.values())xp[trade.ordinal()]=Math.clamp(progress.getInt(trade.name()),0,1_000_000);
    }
}
