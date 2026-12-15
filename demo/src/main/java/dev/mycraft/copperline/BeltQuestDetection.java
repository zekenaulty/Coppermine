package dev.mycraft.copperline;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.FakePlayer;

/** Read-only ownership evidence for optional quest integration; never a source for item payment. */
public final class BeltQuestDetection {
    // Only ownership-bearing stock matters; refinery progress, filters and other belt settings do not.
    private record StockSnapshot(int pages,ListTag stock) {}
    // Player instances disappear on logout; neither the snapshot nor its value retains their owner.
    private static final Map<ServerPlayer,StockSnapshot> SEEN=new WeakHashMap<>();

    private BeltQuestDetection() {}

    public static long includeBelt(ServerPlayer player,Predicate<ItemStack> matches,long ordinary,long maximum){
        if(ordinary>=maximum)return ordinary;
        var belt=BeltContent.equipped(player);
        if(belt.isEmpty())return ordinary;
        var stock=BeltContent.storage(BeltContent.read(belt),player.registryAccess());
        long total=ordinary;
        for(int i=0;i<stock.size()&&total<maximum;i++){
            var sample=stock.preview(i);
            if(!sample.isEmpty()&&matches.test(sample))total+=Math.min(maximum-total,(long)stock.count(i));
        }
        return total;
    }

    /** Called once per second on the server thread, including when no vanilla slot changed. */
    public static void poll(Iterable<ServerPlayer> players,Consumer<ServerPlayer> schedule){
        for(var player:players){
            if(player instanceof FakePlayer)continue;
            var belt=BeltContent.equipped(player);
            var previous=SEEN.get(player);
            if(belt.isEmpty()){
                if(previous!=null){SEEN.remove(player);schedule.accept(player);}
            }else{
                var data=BeltContent.read(belt); // detached tag; no live inventory references in the cache
                var snapshot=new StockSnapshot(BeltContent.pages(data),data.getList("Stock",10));
                if(!snapshot.equals(previous)){
                    // Save before invoking external code: progress detection cannot recursively replay this change.
                    SEEN.put(player,snapshot);schedule.accept(player);
                }
            }
        }
    }
}
