package dev.zythis.coppermine;

import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Every kind of round a flintlock can chamber. Metal rounds add damage by metal; special rounds hit like iron rounds and have an
 * effect on impact. A barrel is rated for rounds up to its own core tier (copper 0, bronze/iron/steel 1, diamond 2,
 * netherite 3). The solar charge is never an item a player holds: a Solar Focus seats it from the pistol's stored heat.
 */
public enum FlintlockRound {
    COPPER("copper_cartridge",0,2,Effect.NONE),
    IRON("flintlock_cartridge",0,3,Effect.NONE),
    BRONZE("bronze_cartridge",1,4,Effect.NONE),
    STEEL("steel_cartridge",1,5,Effect.NONE),
    DIAMOND("diamond_cartridge",2,7,Effect.NONE),
    NETHERITE("netherite_cartridge",3,9,Effect.NONE),
    INCENDIARY("incendiary_cartridge",0,3,Effect.FIRE),
    FROST("frost_cartridge",0,3,Effect.FROST),
    VENOM("venom_cartridge",0,3,Effect.VENOM),
    TRACER("tracer_cartridge",0,3,Effect.TRACER),
    BLAST("blast_cartridge",0,3,Effect.BLAST),
    PIERCING("piercing_cartridge",0,3,Effect.PIERCING),
    SHOCK("shock_cartridge",0,3,Effect.SHOCK),
    SOLAR("solar_charge",2,5,Effect.LASER);

    /** What a round does beyond its damage. */
    public enum Effect { NONE, FIRE, FROST, VENOM, TRACER, BLAST, PIERCING, SHOCK, LASER }

    public final String path;
    /** The lowest core tier whose barrel takes this round. */
    public final int tier;
    /** Damage added to the pistol's own. */
    public final float bonus;
    public final Effect effect;

    FlintlockRound(String path,int tier,float bonus,Effect effect){this.path=path;this.tier=tier;this.bonus=bonus;this.effect=effect;}

    public Item item(){return FlintlockContent.round(this);}
    public ItemStack stack(){return new ItemStack(item());}
    public String key(){return name().toLowerCase(Locale.ROOT);}
    public boolean special(){return effect!=Effect.NONE&&effect!=Effect.LASER;}
    public boolean laser(){return effect==Effect.LASER;}
    /** Rounds a player can carry; the solar charge exists only inside a pistol. */
    public boolean carried(){return !laser();}
    public Component label(){return Component.translatable("item.coppermine."+path);}

    public static FlintlockRound of(ItemStack stack){
        if(stack.isEmpty())return null;
        for(var round:values())if(stack.is(round.item()))return round;
        return null;
    }
    public static FlintlockRound byKey(String key){
        for(var round:values())if(round.key().equals(key))return round;
        return null;
    }

    void tooltip(java.util.List<Component> lines){
        // The iron round keeps the hint it has always had.
        lines.add(Component.translatable(this==IRON?"item.coppermine.flintlock_cartridge.hint":"round.coppermine."+key()+".hint")
            .withStyle(ChatFormatting.GRAY));
        String sign=bonus>0?"+":"";
        lines.add(Component.translatable("round.coppermine.stats",sign+(bonus==(int)bonus?String.valueOf((int)bonus):String.valueOf(bonus)),
            Component.translatable("round.coppermine.tier."+tier)).withStyle(ChatFormatting.DARK_AQUA));
    }
}
