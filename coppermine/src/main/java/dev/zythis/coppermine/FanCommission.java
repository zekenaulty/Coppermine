package dev.zythis.coppermine;

import com.simibubi.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour;
import com.simibubi.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour.TransportedResult;
import com.simibubi.create.content.kinetics.belt.transport.TransportedItemStack;
import com.simibubi.create.content.kinetics.fan.processing.AllFanProcessingTypes;
import com.simibubi.create.content.kinetics.fan.processing.FanProcessingType;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

/** The mark belongs to the native depot that really processed the sample. The player
 * may read the plate long after the item has left. No machine or player is polled. */
public final class FanCommission {
    private FanCommission(){}
    static final String KEY="CopperlineFanTrials", WET="fanworks/water_trial", HOT="fanworks/lava_trial";
    public static void completed(Level level,FanProcessingType type,TransportedItemStackHandlerBehaviour handler,TransportedItemStack input,TransportedResult result){
        if(level.isClientSide || result.doesNothing() || result.getOutputs()==null || result.getOutputs().isEmpty()
                || !(handler.blockEntity instanceof DepotBlockEntity depot))return;
        var washed = Items.AIR;
        int bit=0;
        var inputId = BuiltInRegistries.ITEM.getKey(input.stack.getItem());
        String path = inputId.getPath();
        if (type == AllFanProcessingTypes.SPLASHING && inputId.getNamespace().equals("coppermine")
                && (path.endsWith("_fines") || path.endsWith("_fines_pile"))) {
            String metal = path.substring(0, path.lastIndexOf("_fines"));
            var expected = Copperline.id("washed_" + metal + (path.endsWith("_pile") ? "_grain_pile" : "_grain"));
            washed = result.getOutputs().stream().map(t -> t.stack.getItem())
                .filter(item -> expected.equals(BuiltInRegistries.ITEM.getKey(item))).findFirst().orElse(Items.AIR);
            if (washed != Items.AIR) bit = 1;
        }
        if (type == AllFanProcessingTypes.SPLASHING && input.stack.is(com.simibubi.create.AllItems.WHEAT_FLOUR.get())
                && result.getOutputs().stream().anyMatch(t -> t.stack.is(com.simibubi.create.AllItems.DOUGH.get())))
            washed = com.simibubi.create.AllItems.DOUGH.get();
        if (type == AllFanProcessingTypes.SPLASHING) VillageSchematics.produced(depot, "sluicing", input.stack.getCount(), washed);
        if(type==AllFanProcessingTypes.BLASTING && input.stack.is(Items.SAND) && result.getOutputs().stream().anyMatch(t->t.stack.is(Items.GLASS)))bit=2;
        if (bit == 2) VillageSchematics.produced(depot, "blasting", 1, Items.GLASS);
        if(bit==0)return;
        var data=depot.getPersistentData();int old=data.getInt(KEY);
        if((old&bit)==0){data.putInt(KEY,old|bit);depot.setChanged();}
    }
    static void read(ServerPlayer player,DepotBlockEntity depot){
        var flags=depot.getPersistentData().getInt(KEY);
        if(flags==0){Copperline.say(player,"The depot plate is blank. Wash metal fines or blast sand into glass here with an Encased Fan, then read it again with paper or an Omni-Tool.");return;}
        if((flags&1)!=0)Copperline.record(player,WET);
        if((flags&2)!=0)Copperline.record(player,HOT);
        String receipt=flags==3?"The depot bears both service marks. Both fan trials are in your folio.":
                (flags==1?"Wash trial recorded.":"Glass trial recorded.");
        if((flags&2)!=0&&!IntegrationPlan.Mastery.KILN.in(IntegrationPlan.Mastery.earned(player)))
            receipt+=" Complete the kiln trial to use the Thermal Exchanger drawing at your Project Table.";
        Copperline.say(player,receipt);
    }
}
