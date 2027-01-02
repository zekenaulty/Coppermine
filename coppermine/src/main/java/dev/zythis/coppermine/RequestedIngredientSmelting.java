package dev.zythis.coppermine;

import java.util.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * Bounded, live recipe demand. Only paid kiln work persists; workers renew unpaid requests.
 *
 * <p>A kiln batch costs the same time for one item or a full bay, so each charge is sized for as many complete
 * crafts of the order as the stock supports, and every helpful conversion for every waiting golem shares the batch.
 * A charge never consumes raw stock that the same order needs unfired, and never outgrows what the order can use.
 */
final class RequestedIngredientSmelting {
    private record Demand(List<Ingredient> ingredients, long tick, ConstructionProduction.Request drawing) {}
    record Charge(ItemStack input,KilnFanHeat.Job job){}
    private final AdvancedRefineryEntity host;
    private final Map<UUID,Demand> requests=new LinkedHashMap<>();
    private UUID lastWorker;
    RequestedIngredientSmelting(AdvancedRefineryEntity host){this.host=host;}
    boolean request(UUID worker,List<Ingredient> ingredients){
        return request(worker, ingredients, null);
    }
    boolean request(UUID worker, List<Ingredient> ingredients, ConstructionProduction.Request drawing) {
        if(ingredients.isEmpty()){requests.remove(worker);return false;}
        // The whole demand is needed to protect raw stock the order uses unfired. A planner demand never exceeds MAX_DEMAND.
        if(host.getLevel()==null||host.getLevel().isClientSide||host.isRemoved()||!host.holdsWorkerLease(worker)||ingredients.size()>WorkshopPlanner.MAX_DEMAND)return false;
        requests.put(worker,new Demand(ingredients.stream().filter(in->!in.isEmpty()).toList(),host.getLevel().getGameTime(), drawing));return true;
    }
    void remove(UUID id){requests.remove(id);}
    void clear(){requests.clear();lastWorker=null;}
    boolean pending(){return !requests.isEmpty();}

    /** Every conversion the live orders want now, sized in whole crafts, fitting {@code slots} bay stacks.
     * {@code cooking} is what the bay already holds: its products count as coming, so nothing is fired twice. */
    List<Charge> batch(int slots,List<ItemStack> cooking){
        var level=host.getLevel();var table=host.table();long now=level.getGameTime();
        var bounded=new HashSet<UUID>();
        var building = new HashMap<UUID, ConstructionProduction.Quote>();
        requests.entrySet().removeIf(e->{
            if(now-e.getValue().tick()>3)return true;
            var lease=host.activeWorkerLeases().stream().filter(l->l.workerId().equals(e.getKey())).findFirst().orElse(null);
            var g=lease==null?null:host.worker(level,lease);
            if(g==null||!g.beltMounted()&&!host.getBlockPos().equals(g.locateCandidateWorkstationPos())||g.isPausedByRedstone()||g.workRpm()==0||g.isOverStressed())return true;
            var drawing = e.getValue().drawing();
            if (drawing != null) {
                if (!(g instanceof ArtisanGolemEntity builder)
                        || !(level.getPlayerByUUID(drawing.site().player()) instanceof net.minecraft.server.level.ServerPlayer player))
                    return true;
                var quote = drawing.quote(player, builder, host);
                if (quote.step() == null || quote.step().kind() != WorkshopPlanner.Kind.SMELT) return true;
                building.put(g.workerId(), quote);
                return false;
            }
            var settings=g.productionSettings();
            if(g.stationJob()!=null&&g.stationJob().once()){
                if(g.dispatchPaid()||!table.coordinator().valid(g.stationJob()))return true;
                bounded.add(g.workerId());
            }
            if(settings.policy().counted()){
                if(!g.dispatchPaid()&&g.productionDeficit(host)==0)return true;
                bounded.add(g.workerId());
            }
            return false;
        });
        var charges=new ArrayList<Charge>();if(requests.isEmpty()||slots<=0)return charges;
        // A hypothetical drawer: what the table holds once the charges chosen so far have fired.
        List<ItemStack> supply=new ArrayList<>();
        for(int slot=0;slot<table.drawerSlots();slot++){
            var sample=table.drawerPreview(ProjectTableEntity.GRID+slot);int n=table.automationCount(ProjectTableEntity.GRID+slot);
            if(!sample.isEmpty()&&n>0)add(supply,sample,n);
        }
        var raws=supply.stream().map(ItemStack::copy).toList();
        for(var s:cooking){var job=s.isEmpty()?null:KilnFanHeat.find(level,s);if(job!=null)add(supply,job.output(),s.getCount()*job.output().getCount());}
        var workers=new ArrayList<>(requests.keySet());int start=lastWorker==null?0:Math.floorMod(workers.indexOf(lastWorker)+1,Math.max(1,workers.size()));
        int left=slots;
        for(int w=0;w<workers.size()&&left>0;w++){
            UUID worker=workers.get((start+w)%workers.size());var needs=requests.get(worker).ingredients();
            var quote = building.get(worker);
            if (quote != null) {
                // An assigned drawing owes one priced conversion, regardless of the Artisan's
                // saved personal repeat setting. A paid or shared kiln load gets first refusal.
                var product = quote.step().product();
                if (count(supply, product) > count(raws, product)) continue;
                for (var raw : raws) {
                    if (!raw.isComponentsPatchEmpty() || washFirst(raw) || !quote.payment().getFirst().test(raw)
                            || count(supply, raw) <= 0) continue;
                    var job = KilnFanHeat.find(level, raw);
                    if (job == null || !job.recipe().equals(quote.step().recipe()) || !ItemStack.matches(job.output(), product)) continue;
                    charges.add(new Charge(raw.copyWithCount(1), job));
                    supply = fired(supply, raw, 1, job);
                    left--;
                    lastWorker = worker;
                    break;
                }
                continue;
            }
            for(var raw:raws){
                if(left<=0)break;
                int before=flow(needs,1,supply);if(before==needs.size())break;
                // Preserve the refinery's washing upgrade instead of firing dry piles for half the yield.
                if(washFirst(raw))continue;
                int avail=count(supply,raw);if(avail<=0)continue;
                var job=KilnFanHeat.find(level,raw);if(job==null||needs.stream().noneMatch(in->in.test(job.output())))continue;
                // A conversion must improve the complete order. Raw inputs needed by that same order are protected.
                if(flow(needs,1,fired(supply,raw,1,job))<=before)continue;
                int units=size(needs,supply,raw,avail,job,left,bounded.contains(worker)?1:4096);
                charges.add(new Charge(raw.copyWithCount(units),job));
                supply=fired(supply,raw,units,job);left-=(units+raw.getMaxStackSize()-1)/raw.getMaxStackSize();
                lastWorker=worker;
            }
        }
        return charges;
    }

    static boolean washFirst(ItemStack stack) {
        var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id.getNamespace().equals("coppermine") && id.getPath().endsWith("_fines_pile");
    }

    /** Units of {@code raw} to fire: enough for the most complete crafts the stock allows, at least one. */
    private static int size(List<Ingredient> needs,List<ItemStack> supply,ItemStack raw,int avail,KilnFanHeat.Job job,int slots,int maxCrafts){
        var out=job.output();int per=Math.max(1,out.getCount());
        int k=(int)needs.stream().filter(in->in.test(out)).count();if(k==0)return 1;
        int have=count(supply,out),cap=(int)Math.min(avail,(long)slots*raw.getMaxStackSize());
        int crafts=most(needs,supply,raw,job,k,have,per,cap,maxCrafts);
        if(crafts==0){
            // The rest of the order is still being made elsewhere: fire for the positions this conversion feeds,
            // still leaving every raw the order uses unfired, but never more than one stack ahead.
            var fed=needs.stream().filter(in->in.test(out)||in.test(raw)).toList();
            crafts=most(fed,supply,raw,job,k,have,per,Math.min(cap,raw.getMaxStackSize()),maxCrafts);
        }
        return crafts==0?1:Math.max(1,units(k,crafts,have,per,cap));
    }
    private static int units(int k,int crafts,int have,int per,int cap){
        long want=(long)k*crafts-have;return (int)Math.max(0,Math.min(cap,(want+per-1)/per));
    }
    /** Largest number of complete repeats of {@code needs} after firing just enough for them (binary search). */
    private static int most(List<Ingredient> needs,List<ItemStack> supply,ItemStack raw,KilnFanHeat.Job job,int k,int have,int per,int cap,int maxCrafts){
        int lo=0,hi=(int)Math.min(maxCrafts,((long)cap*per+have)/Math.max(1,k));
        while(lo<hi){
            int mid=(lo+hi+1)>>>1;int u=units(k,mid,have,per,cap);
            if(u>0&&flow(needs,mid,fired(supply,raw,u,job))==needs.size()*mid)lo=mid;else hi=mid-1;
        }
        return lo;
    }

    // ---- counted supply ----
    private static void add(List<ItemStack> supply,ItemStack s,int n){
        for(var e:supply)if(ItemStack.isSameItemSameComponents(e,s)){e.setCount(e.getCount()+n);return;}
        supply.add(s.copyWithCount(n));
    }
    private static int count(List<ItemStack> supply,ItemStack s){
        for(var e:supply)if(ItemStack.isSameItemSameComponents(e,s))return e.getCount();
        return 0;
    }
    private static List<ItemStack> fired(List<ItemStack> supply,ItemStack raw,int units,KilnFanHeat.Job job){
        var copy=new ArrayList<ItemStack>();
        for(var e:supply){var c=e.copyWithCount(e.getCount());if(ItemStack.isSameItemSameComponents(c,raw))c.setCount(Math.max(0,c.getCount()-units));if(c.getCount()>0)copy.add(c);}
        add(copy,job.output(),units*job.output().getCount());return copy;
    }

    /**
     * Positions of {@code needs} fillable when each must be filled {@code repeats} times (max flow, overlap-aware).
     * Equal requirements share one node weighted by their count, and stock no requirement accepts is left out, so a
     * long demand (a full grid, a deep sub-craft) costs about what a short one does.
     */
    static int flow(List<Ingredient> needs,int repeats,List<ItemStack> supply){
        int positions=needs.size();
        if(positions==0)return 0;
        var kinds=new ArrayList<Ingredient>();var counts=new ArrayList<Integer>();
        for(var in:needs){
            int k=0;while(k<kinds.size()&&kinds.get(k)!=in&&!kinds.get(k).equals(in))k++;
            if(k==kinds.size()){kinds.add(in);counts.add(1);}else counts.set(k,counts.get(k)+1);
        }
        // Test each requirement against each stack once; keep only stacks some requirement accepts.
        var useful=new ArrayList<ItemStack>();var accepts=new ArrayList<boolean[]>();
        for(var s:supply){
            var match=new boolean[kinds.size()];boolean any=false;
            for(int i=0;i<kinds.size();i++)any|=match[i]=kinds.get(i).test(s);
            if(any){useful.add(s);accepts.add(match);}
        }
        int L=kinds.size(),T=useful.size(),n=L+T+2,src=n-2,sink=n-1;
        long[][] cap=new long[n][n];
        for(int i=0;i<L;i++){
            cap[src][i]=(long)counts.get(i)*repeats;
            for(int t=0;t<T;t++)if(accepts.get(t)[i])cap[i][L+t]=Long.MAX_VALUE/4;
        }
        for(int t=0;t<T;t++)cap[L+t][sink]=useful.get(t).getCount();
        long total=0;int[] prev=new int[n];
        while(true){
            Arrays.fill(prev,-1);prev[src]=src;var queue=new ArrayDeque<Integer>();queue.add(src);
            while(!queue.isEmpty()&&prev[sink]<0){int u=queue.poll();for(int v=0;v<n;v++)if(prev[v]<0&&cap[u][v]>0){prev[v]=u;queue.add(v);}}
            if(prev[sink]<0)break;
            long push=Long.MAX_VALUE;for(int v=sink;v!=src;v=prev[v])push=Math.min(push,cap[prev[v]][v]);
            for(int v=sink;v!=src;v=prev[v]){cap[prev[v]][v]-=push;cap[v][prev[v]]+=push;}
            total+=push;
        }
        // Report whole satisfied positions: a position counts once all its repeats are filled.
        if(repeats==1)return (int)total;
        int full=0;for(int i=0;i<L;i++)if(cap[src][i]==0)full++;
        return full==L?positions*repeats:(int)Math.min(total,(long)positions*repeats-1);
    }
}
