package dev.mycraft.copperline;

import java.util.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

/** Bounded, live recipe demand. Only paid kiln work persists; workers renew unpaid requests. */
final class RequestedIngredientSmelting {
    private record Demand(List<Ingredient> ingredients,long tick){}
    record Charge(ItemStack input,KilnFanHeat.Job job){}
    private final AdvancedRefineryEntity host;
    private final Map<UUID,Demand> requests=new LinkedHashMap<>();
    private UUID lastWorker;
    RequestedIngredientSmelting(AdvancedRefineryEntity host){this.host=host;}
    boolean request(UUID worker,List<Ingredient> ingredients){
        if(ingredients.isEmpty()){requests.remove(worker);return false;}
        if(host.getLevel()==null||host.getLevel().isClientSide||host.isRemoved()||!host.refiningEnabled||!host.holdsWorkerLease(worker)||ingredients.size()>16)return false;
        requests.put(worker,new Demand(ingredients.stream().filter(in->!in.isEmpty()).toList(),host.getLevel().getGameTime()));return true;
    }
    void remove(UUID id){requests.remove(id);}
    void clear(){requests.clear();lastWorker=null;}
    Charge next(){
        var level=host.getLevel();var table=host.table();long now=level.getGameTime();
        requests.entrySet().removeIf(e->{
            if(now-e.getValue().tick()>3)return true;
            var lease=host.activeWorkerLeases().stream().filter(l->l.workerId().equals(e.getKey())).findFirst().orElse(null);
            if(lease==null||!level.isLoaded(lease.workerPos()))return true;
            return !(level.getBlockEntity(lease.workerPos()) instanceof AbstractMechanicalGolemEntity g)
                ||!g.workerId().equals(e.getKey())||!host.getBlockPos().equals(g.locateCandidateWorkstationPos())||g.isPausedByRedstone()||g.getSpeed()==0||g.isOverStressed();
        });
        var workers=new ArrayList<>(requests.keySet());int start=lastWorker==null?0:Math.floorMod(workers.indexOf(lastWorker)+1,Math.max(1,workers.size()));
        for(int n=0;n<workers.size();n++){
            UUID worker=workers.get((start+n)%workers.size());var needs=requests.get(worker).ingredients();
            int before=table.matchingSupplyCount(needs,ItemStack.EMPTY,List.of());if(before<0||before==needs.size())continue;
            for(int slot=0;slot<table.drawerSlots();slot++){
                var sample=table.drawerPreview(ProjectTableEntity.GRID+slot);if(sample.isEmpty())continue;
                var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(sample.getItem());
                // Preserve the refinery's washing upgrade instead of firing dry piles for half the yield.
                if(id.getNamespace().equals("mycraft")&&id.getPath().endsWith("_fines_pile"))continue;
                var job=KilnFanHeat.find(level,sample);if(job==null||needs.stream().noneMatch(in->in.test(job.output())))continue;
                // A conversion must improve the complete order. Raw inputs needed by that same order are protected.
                if(table.matchingSupplyCount(needs,sample,List.of(job.output()))<=before)continue;
                lastWorker=worker;return new Charge(sample.copyWithCount(1),job);
            }
        }
        return null;
    }
}
