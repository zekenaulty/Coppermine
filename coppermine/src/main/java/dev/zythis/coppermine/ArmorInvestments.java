package dev.zythis.coppermine;

import java.util.Arrays;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/** The old Units/MetalBonuses/MetalOffsets ledger stays frozen. Investments includes every payment.
 * New stat credits are runs of zero-based payment positions [start,end) per material. A core-only
 * payment leaves a gap. Ten consecutive gains cost the same two integers as a single gain. */
final class ArmorInvestments {
    private ArmorInvestments(){}
    private static final String CREDITS="ArmorCredits";

    // A server reload can leave the single price unchanged while altering a whole Shift batch.
    record Terms(OmniMaterial material,double base,double growth,double falloff,double armorCap){}
    static Terms terms(ItemStack piece,ItemStack offer){
        if(!(piece.getItem() instanceof EquipmentContent.Armor))return null;
        var payment=Metalwork.payment(offer);
        return payment==null?null:new Terms(OmniMaterial.of(payment.item()),CopperlineConfig.investBaseCost(),
            CopperlineConfig.investCostGrowth(),CopperlineConfig.investFalloff(),CopperlineConfig.gearArmorCap());
    }

    static CompoundTag credits(CompoundTag data){return data.getCompound(CREDITS);}

    static double weight(CompoundTag credits,String id){
        var runs=credits.getIntArray(id);
        double total=0;
        for(int i=0;i+1<runs.length;i+=2)
            total+=OmniTool.falloff(runs[i+1])-OmniTool.falloff(runs[i]);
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
        var data=EquipmentProgress.data(paidOnly);
        var credits=credits(data);
        var runs=credits.getIntArray(id);
        int n=runs.length;
        if(n==0||runs[n-1]!=position){
            runs=Arrays.copyOf(runs,n+2);
            runs[n]=position;
        }
        runs[runs.length-1]=position+1;
        credits.putIntArray(id,runs);
        data.put(CREDITS,credits);
        var withStats=paidOnly.copy();
        EquipmentProgress.write(withStats,data);
        EquipmentProgress.refreshDurability(withStats);
        return Metalwork.improved(paidOnly,withStats)?withStats:ItemStack.EMPTY;
    }
}
