package dev.zythis.coppermine;

import java.util.Arrays;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** The per-material credit ledger shared by armor (#740), firearms (#899) and accessories (#954), kept in each item's own progress data.
 * The old Units/MetalBonuses/MetalOffsets ledger (CopperInvestments/MetalBonuses/MetalOffsets on a firearm) stays
 * frozen. Investments (Metals on a firearm) includes every payment.
 * New stat credits are runs of zero-based payment positions [start,end) per material. A core-only
 * payment leaves a gap. Ten consecutive gains cost the same two integers as a single gain.
 *
 * Armor pieces record new credits in ArmorGrowth, valued by ArmorCurve from the actual payment position (#1007). Their
 * ArmorCredits stay frozen at the earlier curve, so no piece loses armor it already earned. */
final class ArmorInvestments {
    private ArmorInvestments(){}
    private static final String CREDITS="ArmorCredits",GROWTH="ArmorGrowth";

    // A reload can change the payment item, its loose value or how much room an earlier
    // metal leaves under a cap. Snapshot the data map, never retain the mutable registry view.
    record Terms(Metalwork.Payment payment,Map<ResourceKey<Item>,OmniMaterial> materials,
                 double base,double growth,double falloff,double armorCap,double toughnessCap,ArmorCurve curve){}
    static Terms terms(ItemStack piece,ItemStack offer){
        if(!Metalwork.independent(piece)||offer.isEmpty())return null;
        // Laminate has no metal payment, but existing metals determine how many plates still fit under the cap.
        return new Terms(Metalwork.payment(offer),Map.copyOf(BuiltInRegistries.ITEM.getDataMap(OmniMaterial.MAP)),
            CopperlineConfig.investBaseCost(),
            CopperlineConfig.investCostGrowth(),CopperlineConfig.investFalloff(),CopperlineConfig.gearArmorCap(),
            CopperlineConfig.gearToughnessCap(),ArmorCurve.configured());
    }

    static boolean reachable(OmniMaterial.Core core){
        // Compare before multiplying. Even a data-defined tier at Integer.MAX_VALUE cannot wrap.
        return core.tier()>=0&&core.tier()<=EquipmentProgress.MAX_RANK/2;
    }

    static CompoundTag credits(CompoundTag data){return data.getCompound(CREDITS);}
    static CompoundTag growth(CompoundTag data){return data.getCompound(GROWTH);}

    /** The share of the new armor curve these credited positions cover. */
    static double curveWeight(CompoundTag growth,String id,OmniMaterial metal){
        var runs=growth.getIntArray(id);
        var curve=ArmorCurve.configured();
        double pace=ArmorCurve.pace(metal),total=0;
        for(int i=0;i+1<runs.length;i+=2)total+=curve.weight(pace*runs[i+1])-curve.weight(pace*runs[i]);
        return total;
    }

    static double weight(CompoundTag credits,String id){
        var runs=credits.getIntArray(id);
        double total=0;
        for(int i=0;i+1<runs.length;i+=2)
            total+=OmniTool.falloff(runs[i+1])-OmniTool.falloff(runs[i]);
        return total;
    }

    /** Every stat credit in this ledger, across all materials. */
    static int total(CompoundTag data){
        int total=0;
        for(var ledger:new CompoundTag[]{credits(data),growth(data)})
            for(var id:ledger.getAllKeys())total+=count(ledger,id);
        return total;
    }

    static int count(CompoundTag credits,String id){
        var runs=credits.getIntArray(id);
        int total=0;
        for(int i=0;i+1<runs.length;i+=2)total+=runs[i+1]-runs[i];
        return total;
    }

    /** Compare against the very same payment without a stat credit. Neither a newly earned
     * core nor catching up an old durability component should make a no-op look profitable. */
    static ItemStack credit(ItemStack paidOnly,String id,int position){
        boolean pistol=PistolProgression.is(paidOnly);
        var data=pistol?PistolProgression.data(paidOnly):EquipmentProgress.data(paidOnly);
        String ledger=paidOnly.getItem() instanceof EquipmentContent.Armor?GROWTH:CREDITS;
        var credits=data.getCompound(ledger);
        var runs=credits.getIntArray(id);
        int n=runs.length;
        if(n==0||runs[n-1]!=position){
            runs=Arrays.copyOf(runs,n+2);
            runs[n]=position;
        }
        runs[runs.length-1]=position+1;
        credits.putIntArray(id,runs);
        data.put(ledger,credits);
        var withStats=paidOnly.copy();
        if(pistol){
            PistolProgression.write(withStats,data);
            PistolProgression.refresh(withStats);
        }else{
            EquipmentProgress.write(withStats,data);
            EquipmentProgress.refreshDurability(withStats);
        }
        return Metalwork.improved(paidOnly,withStats)?withStats:ItemStack.EMPTY;
    }
}
