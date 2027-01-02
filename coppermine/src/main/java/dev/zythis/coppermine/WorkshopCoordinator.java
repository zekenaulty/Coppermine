package dev.zythis.coppermine;

import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import com.simibubi.create.content.processing.sequenced.SequencedAssemblyRecipe;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.GameRules;

/** Persistent station intentions. A dispatch selects a native worker recipe; only the worker can pay or deliver it. */
public final class WorkshopCoordinator {
    /** Orders a fitted Workshop Coordinator holds on its own. */
    public static final int BASE = 16;
    /** Orders each Order Ledger adds on an Advanced Refinery, placed or belt-mounted. */
    public static final int PER_LEDGER = 16;
    public static final int MAX_LEDGERS = 3;
    /** The largest order book any station can hold. Loading never keeps more than this. */
    public static final int LIMIT = BASE + PER_LEDGER * MAX_LEDGERS;
    public record OrderView(long id, ItemStack target, ResourceLocation recipe, boolean keepStock, int quantity,
                            boolean paused, long stock, long pending, String status, boolean once) {}
    public record WorkerView(BlockPos pos, String name, String role, String status, long orderId) {}
    public record Job(UUID station, long orderId, ItemStack target, ResourceLocation recipe, boolean keepStock,
                      int quantity, int knowledge, long version, boolean once, UUID issuer,
                      List<Ingredient> buildingInputs) {
        // A Builder hint pays in the claiming tick or expires. Never persist an unpaid allocation.
        public Job(UUID station, long orderId, ItemStack target, ResourceLocation recipe, boolean keepStock,
                   int quantity, int knowledge, long version, boolean once, UUID issuer) {
            this(station, orderId, target, recipe, keepStock, quantity, knowledge, version, once, issuer, null);
        }
        public Job(UUID station,long orderId,ItemStack target,ResourceLocation recipe,boolean keepStock,int quantity,int knowledge,long version,boolean once){
            this(station,orderId,target,recipe,keepStock,quantity,knowledge,version,once,null);
        }
        public Job(UUID station,long orderId,ItemStack target,ResourceLocation recipe,boolean keepStock,int quantity,int knowledge,long version){
            this(station,orderId,target,recipe,keepStock,quantity,knowledge,version,false);
        }
        CompoundTag save(HolderLookup.Provider regs) {
            var tag = new CompoundTag();
            tag.putUUID("Station", station);
            if (issuer != null) tag.putUUID("Issuer", issuer);
            tag.putLong("Order", orderId); tag.putLong("Version",version);
            tag.put("Target", target.save(regs));
            tag.putString("Recipe", recipe.toString());
            tag.putBoolean("Keep", keepStock);
            if(once)tag.putBoolean("Once",true);
            tag.putInt("Quantity", quantity);
            tag.putInt("Knowledge", knowledge);
            return tag;
        }
        static Job read(CompoundTag tag, HolderLookup.Provider regs) {
            if (!tag.hasUUID("Station")) return null;
            var item = ItemStack.parseOptional(regs, tag.getCompound("Target"));
            var recipe = ResourceLocation.tryParse(tag.getString("Recipe"));
            if (item.isEmpty() || recipe == null || tag.getLong("Order") <= 0) return null;
            return new Job(tag.getUUID("Station"), tag.getLong("Order"), item.copyWithCount(1), recipe,
                tag.getBoolean("Keep"), Math.max(1, tag.getInt("Quantity")), tag.getInt("Knowledge"),tag.getLong("Version"),tag.getBoolean("Once"),
                tag.hasUUID("Issuer") ? tag.getUUID("Issuer") : null);
        }
    }
    private record Entry(Job job, boolean paused) {}
    private final ProjectTableEntity table;
    private final List<Entry> queue = new ArrayList<>();
    private final Map<Long,String> reasons = new HashMap<>();
    private UUID stationId = UUID.randomUUID();
    private long nextId = 1;
    private int cursor;
    private NextBatch preference;
    private long choiceVersion;

    NextBatch preference() { return preference; }
    long choiceVersion() { return choiceVersion; }
    Job standing(long id) {
        int i = index(id);
        return i < 0 || queue.get(i).paused ? null : queue.get(i).job;
    }
    void prefer(NextBatch next) {
        preference = next;
        choiceVersion++;
        table.setChanged();
    }
    private void forget(long id) {
        if (preference != null && preference.order() == id) prefer(null);
    }
    void checkBuilder(ServerLevel level) {
        if (preference != null && level.getGameTime() % 20 == 0 && level.isLoaded(preference.builder())
                && !preference.assigned(level)) prefer(null);
    }
    void beforePaving(net.minecraft.server.level.ServerPlayer player, ConstructionJob job) {
        var next = preference;
        if (next == null || !next.path().equals(job) || table.availableSupply(NextBatch.bricks()) == 0) return;
        prefer(null);
        if (!next.pickup(player, table)) Copperline.say(player, "Trip changed · normal paving resumes.");
    }
    private Collection<RecipeHolder<?>> catalog;
    private final Map<ResourceLocation,Task> tasks=new HashMap<>();
    private record SupplyRequest(UUID worker, Job order, List<Ingredient> inputs, long expires) {}
    private final Map<UUID,SupplyRequest> supplies=new LinkedHashMap<>();
    private long nextSupply=-1;

    // Only a hint to recheck a Builder's drawing on the partner's next poll. No player or world
    // references, ingredient reservation or persistent order. Paid batches live on the worker.
    private record BuilderHelp(UUID partner, ConstructionProduction.Request drawing, long expires) {}
    private final Map<UUID,BuilderHelp> building = new LinkedHashMap<>();

    void noteDrawing(ArtisanGolemEntity builder, AbstractMechanicalGolemEntity partner, ConstructionProduction.Request drawing) {
        long now = table.getLevel().getGameTime();
        building.values().removeIf(b -> b.expires < now);
        building.put(builder.workerId(), new BuilderHelp(partner == null ? null : partner.workerId(), drawing, now + 10));
    }

    List<ConstructionSupply.Assignment> otherDrawings(ServerLevel level, GolemWorkstation station,
            List<AbstractMechanicalGolemEntity> crew, ArtisanGolemEntity current) {
        if (building.isEmpty()) return List.of();
        var lots = new LinkedHashMap<ConstructionSupply.Site, ConstructionSupply.Assignment>();
        for (var member : crew) {
            if (member == current || !(member instanceof ArtisanGolemEntity builder)) continue;
            var hint = building.get(builder.workerId());
            if (hint == null || hint.expires < level.getGameTime()) continue;
            var drawing = hint.drawing;
            var owner = GolemOperator.at(level, drawing.site().player());
            if (owner != null && drawing.current(owner, builder, station))
                lots.put(drawing.site(), new ConstructionSupply.Assignment(drawing.site(), drawing.parts(), Map.of()));
        }
        return List.copyOf(lots.values());
    }

    // Consume the one-shot request, not the live bill. A second lot may try to
    // spend this one's finished parts before the kiln or worker starts paying.
    private ConstructionProduction.Request takeHelp(UUID worker, BuilderHelp hint) {
        building.put(worker, new BuilderHelp(null, hint.drawing, hint.expires));
        return hint.drawing;
    }

    private Job builderHelp(AbstractMechanicalGolemEntity worker, GolemWorkstation station, ServerLevel level,
                            List<AbstractMechanicalGolemEntity> crew) {
        if (building.isEmpty()) return null;
        building.values().removeIf(b -> b.expires < level.getGameTime());
        for (var member : crew) {
            if (!(member instanceof ArtisanGolemEntity builder)) continue;
            var hint = building.get(builder.workerId());
            if (hint == null || !worker.workerId().equals(hint.partner)) continue;
            var drawing = takeHelp(builder.workerId(), hint);
            var owner = GolemOperator.at(level, drawing.site().player());
            if (owner == null || !GolemOperator.ticking(level, worker.getBlockPos())
                    || !Blueprints.access(owner, worker.getBlockPos(), true)) continue;
            var quote = drawing.quote(owner, builder, station);
            if (quote.maker() != worker) continue;
            var step = quote.step();
            var product = step.product().copyWithCount(1);
            long held = ProductionSettings.physical(station, level, product) + ProductionSettings.pending(station, level, product);
            if (held >= Integer.MAX_VALUE) continue;
            // Same keep-stock helper as a native ingredient request. An unpaid hint expires
            // immediately, so the next poll must check the assignment again before paying.
            return new Job(stationId, nextSupply--, product, step.recipe(), true, (int) held + 1,
                    IntegrationPlan.Mastery.earned(owner), 1, false, owner instanceof GolemOperator ? drawing.site().player() : ProductionMastery.issuer(owner), quote.payment());
        }
        return null;
    }

    /** Unpaid personal orders advertise missing materials at their own table. They are reissued after loading. */
    void requestSupply(AbstractMechanicalGolemEntity worker, ItemStack target, List<Ingredient> inputs, int knowledge) {
        if(target.isEmpty() || inputs.isEmpty() || inputs.size()>ProjectTableEntity.MAX_ORDER)return;
        var previous=supplies.get(worker.workerId());
        if(previous==null && supplies.size()>=16)return;
        long id=previous==null?nextSupply--:previous.order.orderId;
        var order=new Job(stationId,id,target.copyWithCount(1),Copperline.id("workshop/supply"),true,1,knowledge,1,false,worker.productionIssuer());
        supplies.put(worker.workerId(),new SupplyRequest(worker.workerId(),order,List.copyOf(inputs),table.getLevel().getGameTime()+80));
        if(previous==null || !previous.inputs.equals(inputs))
            WorkshopActivityEvent.post(worker,table.getBlockPos(),WorkshopActivityEvent.Kind.SUPPLY_REQUESTED,
                    target,null,GolemWorkReport.items(table.missingIngredients(inputs)));
    }
    void cancelSupply(UUID worker){supplies.remove(worker);}
    private SupplyRequest supply(long id) {
        return supplies.values().stream().filter(r->r.order.orderId==id).findFirst().orElse(null);
    }

    WorkshopCoordinator(ProjectTableEntity table) { this.table = table; }

    /** Includes probabilistic Create operations. Plans for intermediate parts rely only on guaranteed products. */
    public static List<ResourceLocation> variants(ServerLevel level, ItemStack target) {
        if (target.isEmpty()) return List.of();
        var ids = new TreeSet<ResourceLocation>();
        for (var p : WorkshopPlanner.producersFor(level, target.getItem()))
            if (p.kind() != WorkshopPlanner.Kind.SMELT && selectable(p)) ids.add(p.id());
        for (var recipe : SequencedAssemblyHelper.findRecipesForProduct(level, target.getItem())) ids.add(recipe.id());
        for (var type : List.of(AllRecipeTypes.MIXING, AllRecipeTypes.PRESSING, AllRecipeTypes.COMPACTING)) {
            for (var holder : level.getRecipeManager().getAllRecipesFor(type.getType())) {
                if (holder.value() instanceof ProcessingRecipe<?,?> r && AllRecipeTypes.CAN_BE_AUTOMATED.test(holder)
                    && r.getRollableResults().stream().anyMatch(o -> o.getStack().is(target.getItem()))) ids.add(holder.id());
            }
        }
        return ids.stream().sorted(Comparator.comparingInt((ResourceLocation id)->WorkshopRecipePolicy.priority(level,id,target))
                .thenComparing(ResourceLocation::toString)).toList();
    }
    private static boolean selectable(WorkshopPlanner.Producer p) {
        if (p.kind() != WorkshopPlanner.Kind.PROCESS) return true;
        var type = p.holder().value().getType();
        return type == AllRecipeTypes.MIXING.getType() || type == AllRecipeTypes.PRESSING.getType()
            || type == AllRecipeTypes.COMPACTING.getType() || type == AllRecipeTypes.CUTTING.getType()
            || type == AllRecipeTypes.DEPLOYING.getType() || net.minecraft.core.registries.BuiltInRegistries.RECIPE_TYPE.getKey(type).equals(ResourceLocation.fromNamespaceAndPath("create","item_application"));
    }
    boolean enabled(){
        return table.hasModule(StationModule.COORDINATOR)||table.docks()!=null&&table.docks().available();
    }
    /**
     * How many orders the book accepts. Capacity only limits queued intentions: execution stays bounded by the
     * attached workers, one job each. A book left above a reduced capacity keeps every order and only refuses new ones.
     */
    public int limit(){
        if(!table.hasModule(StationModule.COORDINATOR))return 1;
        return BASE+PER_LEDGER*Math.min(MAX_LEDGERS,table.activeOrderLedgers());
    }
    public int size(){return queue.size();}
    public boolean full(){return queue.size()>=limit();}
    /** Distinct orders an attached worker is carrying out right now, helpers on intermediate parts included. */
    public int running(GolemWorkstation ws){
        var ids=new HashSet<Long>();
        for(var w:attached(ws)){
            var job=w.stationJob();
            if(job!=null&&job.orderId>0&&stationId.equals(job.station)&&index(job.orderId)>=0)ids.add(job.orderId);
        }
        return ids.size();
    }
    /** Why a new order would be refused for capacity, or empty when the book has room. */
    public String capacityBlock(){
        if(!full())return "";
        int n=limit();
        if(!table.hasModule(StationModule.COORDINATOR))return "One order at a time. Fit a Workshop Coordinator for "+BASE+".";
        String book="Order book full ("+queue.size()+"/"+n+"). ";
        if(RefineryComponents.refinery(table)==null)
            return book+"Finish or remove an order, or upgrade to an Advanced Refinery for Order Ledgers.";
        if(table.activeOrderLedgers()<MAX_LEDGERS)
            return book+"Finish or remove an order, or fit an Order Ledger for "+PER_LEDGER+" more.";
        return book+"Finish or remove an order first.";
    }

    boolean owns(Job job){
        int i=index(job.orderId);
        return i>=0&&stationId.equals(job.station)&&queue.get(i).job.version==job.version;
    }
    /** Only final products actually handed over by this order pay down a finite request. */
    void delivered(Job job,List<ItemStack> outputs){
        if(job==null||!job.once||!stationId.equals(job.station))return;
        int i=index(job.orderId);if(i<0)return;
        var entry=queue.get(i);var j=entry.job;
        if(j.version!=job.version||!j.recipe.equals(job.recipe)||!j.once)return;
        long count=outputs.stream().filter(s->s.is(j.target.getItem())).mapToLong(ItemStack::getCount).sum();
        if(count==0)return;
        if(count>=j.quantity){remove(j.orderId);return;}
        var next=new Job(j.station,j.orderId,j.target,j.recipe,false,j.quantity-(int)count,j.knowledge,j.version,true,j.issuer);
        queue.set(i,new Entry(next,entry.paused));table.setChanged();
    }
    private Job validated(ServerLevel level, long id, ItemStack target, ResourceLocation recipe, boolean keep, int qty, int knowledge, long version, boolean once, UUID issuer) {
        // A finite request delivers once and then leaves the book: belt docks and Advanced Refineries take them (#165).
        if (!enabled() || once&&(keep||table.docks()==null&&RefineryComponents.refinery(table)==null) || qty < 1 || recipe == null
                || !variants(level,target).contains(recipe)) return null;
        return new Job(stationId,id,target.getItem().getDefaultInstance(),recipe,keep,qty,knowledge,version,once,issuer);
    }
    public long add(ServerLevel level, ItemStack target, ResourceLocation recipe, boolean keep, int qty, int knowledge) {
        return add(level,target,recipe,keep,qty,knowledge,false);
    }
    public long add(ServerLevel level,ItemStack target,ResourceLocation recipe,boolean keep,int qty,int knowledge,boolean once){
        return add(level,target,recipe,keep,qty,knowledge,once,null);
    }
    long add(ServerLevel level,ItemStack target,ResourceLocation recipe,boolean keep,int qty,int knowledge,boolean once,UUID issuer){
        if (queue.size() >= limit() || nextId == Long.MAX_VALUE) return 0;
        Job job = validated(level,nextId,target,recipe,keep,qty,knowledge,1,once,issuer);
        if (job == null) return 0;
        nextId++;
        queue.add(new Entry(job,false));
        table.setChanged();
        return job.orderId();
    }
    private int index(long id) {
        for (int i = 0; i < queue.size(); i++) if (queue.get(i).job.orderId == id) return i;
        return -1;
    }
    public boolean edit(ServerLevel level,long id, ItemStack target, ResourceLocation recipe, boolean keep, int qty, int knowledge) {
        return edit(level,id,target,recipe,keep,qty,knowledge,false);
    }
    public boolean edit(ServerLevel level,long id,ItemStack target,ResourceLocation recipe,boolean keep,int qty,int knowledge,boolean once){
        return edit(level,id,target,recipe,keep,qty,knowledge,once,null);
    }
    boolean edit(ServerLevel level,long id,ItemStack target,ResourceLocation recipe,boolean keep,int qty,int knowledge,boolean once,UUID issuer){
        int i = index(id);
        if (i < 0) return false;
        Job job = validated(level,id,target,recipe,keep,qty,knowledge,queue.get(i).job.version+1,once,issuer);
        if (job == null) return false;
        forget(id);
        queue.set(i,new Entry(job,queue.get(i).paused));
        reasons.remove(id);
        table.setChanged();
        return true;
    }
    public boolean pause(long id, boolean paused) {
        int i = index(id);
        if (i < 0) return false;
        if (paused) forget(id);
        queue.set(i,new Entry(queue.get(i).job,paused)); table.setChanged(); return true;
    }
    public boolean remove(long id) {
        int i = index(id);
        if (i < 0) return false;
        forget(id);
        queue.remove(i); reasons.remove(id); table.setChanged(); return true;
    }
    boolean configured(){return !queue.isEmpty();}
    void clear(){preference=null;choiceVersion++;queue.clear();supplies.clear();building.clear();reasons.clear();cursor=0;stationId=UUID.randomUUID();nextId=1;nextSupply=-1;}
    void write(CompoundTag tag,HolderLookup.Provider regs) {
        if (nextId == 1 && queue.isEmpty()) return;
        var data = new CompoundTag(); var list = new ListTag();
        for (var entry : queue) {
            var row = entry.job.save(regs); row.putBoolean("Paused",entry.paused); list.add(row);
        }
        data.put("Orders",list); data.putUUID("Id",stationId);
        data.putLong("Next", nextId); data.putInt("Cursor",cursor);
        if (preference != null) data.put("NextBatch", preference.save());
        tag.put("Coordinator",data);
    }
    void read(CompoundTag tag,HolderLookup.Provider regs) {
        clear();
        var data=tag.getCompound("Coordinator");
        if (!data.hasUUID("Id")) return;
        if (data.contains("NextBatch")) preference = NextBatch.read(data.getCompound("NextBatch"));
        stationId=data.getUUID("Id"); nextId=Math.max(1,data.getLong("Next")); cursor=Math.max(0,data.getInt("Cursor"));
        for (var t:data.getList("Orders",Tag.TAG_COMPOUND)) {
            if (queue.size() >= LIMIT) break;
            var row=(CompoundTag)t; var job=Job.read(row,regs);
            if(job==null || !job.station.equals(stationId) || index(job.orderId)>=0)continue;
            queue.add(new Entry(job,row.getBoolean("Paused")));
            nextId=Math.max(nextId,job.orderId==Long.MAX_VALUE?Long.MAX_VALUE:job.orderId+1);
        }
    }

    private List<AbstractMechanicalGolemEntity> attached(GolemWorkstation ws) {
        var level=table.getLevel();
        var workers=new ArrayList<AbstractMechanicalGolemEntity>();
        if(level==null)return workers;
        for(var lease:ws.activeWorkerLeases()) {
            var w=ws.worker(level,lease);
            if(w!=null&&(w.beltMounted()||ws.workstationPos().equals(w.locateCandidateWorkstationPos())))workers.add(w);
        }
        return workers;
    }
    /** The workers attached to this station right now, for the read-only request plan (#165). */
    List<AbstractMechanicalGolemEntity> crew(GolemWorkstation ws){return attached(ws);}

    /** A Builder cannot claim its own posted order. Include that one Artisan in its own bill,
     * otherwise keep the ordinary attached worker, specialty, power and personal-order checks. */
    AbstractMechanicalGolemEntity builderWorker(GolemWorkstation ws, List<AbstractMechanicalGolemEntity> crew,
            ArtisanGolemEntity builder, WorkshopPlanner.Producer p, int knowledge) {
        var task = new Task(p.id(), p, p.holder(), p.kind(), p.inputs());
        AbstractMechanicalGolemEntity best = null;
        for (var w : crew) {
            // A sequencer buys later steps independently. Only the Artisan's single-charge
            // assembly can honour a Builder's exact inputs for the whole recipe at this point.
            if (w instanceof AssemblyGolemEntity) continue;
            if (w.mobility.away() || w.dispatchPaid() || w.stationJob() != null || w.isPausedByRedstone()
                    || w.workRpm() == 0 || w.isOverStressed()) continue;
            if (w != builder && (!w.dispatchReadiness().equals("Ready") || !w.preparing().isEmpty())) continue;
            if (!requirements(w, task, ws, knowledge).isEmpty()) continue;
            if (best == null || rank(w, task) < rank(best, task)
                    || w == builder && rank(w, task) == rank(best, task)) best = w;
        }
        return best;
    }
    /**
     * Whether this crew could run an operation: null when no worker's role covers it, "" when one is fit to run it
     * now, otherwise the first missing requirement (a tool, heat, a grid size, a lesson). The request plan uses the
     * same rules dispatch does, so a preview never promises work the coordinator would refuse.
     */
    String fitness(ServerLevel level,ResourceLocation recipe,GolemWorkstation ws,List<AbstractMechanicalGolemEntity> crew,int knowledge){
        var t=task(level,recipe);
        return t==null?null:fitness(t,ws,crew,knowledge);
    }
    String fitness(WorkshopPlanner.Producer p,GolemWorkstation ws,List<AbstractMechanicalGolemEntity> crew,int knowledge){
        return fitness(new Task(p.id(),p,p.holder(),p.kind(),p.inputs()),ws,crew,knowledge);
    }
    private String fitness(Task t,GolemWorkstation ws,List<AbstractMechanicalGolemEntity> crew,int knowledge){
        String why=null;
        for(var w:crew){
            if(rank(w,t)>=100)continue;
            String need=requirements(w,t,ws,knowledge);
            if(need.isEmpty())return "";
            if(why==null)why=need;
        }
        return why;
    }
    /** The ingredients and product count of a requestable recipe, as dispatch reads them. */
    record Recipe(WorkshopPlanner.Kind kind,List<Ingredient> inputs,int makes,WorkshopPlanner.Producer producer){}
    static Recipe recipe(ServerLevel level,ResourceLocation id,ItemStack target){
        var t=describe(level,id);
        if(t==null)return null;
        int makes=0;
        if(t.producer!=null){
            for(var out:t.producer.outputs())if(out.is(target.getItem()))makes+=out.getCount();
        }else if(t.holder!=null&&t.kind!=WorkshopPlanner.Kind.ASSEMBLY){
            for(var out:WorkshopPlanner.outputsOf(level,t.holder))if(out.is(target.getItem()))makes+=out.getCount();
        }
        return new Recipe(t.kind,t.inputs,Math.max(1,makes),t.producer);
    }
    public List<WorkerView> workers(GolemWorkstation ws) {
        var list = new ArrayList<WorkerView>();
        for(var w:attached(ws)) {
            var job=w.stationJob(); String status=w.dispatchAvailability();
            String action=w.reportAction();
            if((job!=null || !status.equals("Ready")) && !status.equals(action))status+= " · "+action;
            list.add(new WorkerView(w.getBlockPos(),w.getName().getString(),w.workerRole(),status,
                job!=null && job.station.equals(stationId)?job.orderId:0));
        }
        return list;
    }
    public List<OrderView> orders(GolemWorkstation ws) {
        var attached=attached(ws); var list=new ArrayList<OrderView>();
        for (var entry:queue) {
            var j=entry.job;
            long stock=ProductionSettings.physical(ws,table.getLevel(),j.target);
            long pending=ProductionSettings.pending(ws,table.getLevel(),j.target);
            String status=reasons.getOrDefault(j.orderId,"Queued");
            var working=attached.stream().filter(w->{
                var job=w.stationJob();
                if(job==null || !job.station.equals(stationId) || job.orderId!=j.orderId)return false;
                // Pause is reported before unpaid assignments clear. Paid helpers can make a different product for this version.
                return !entry.paused || (job.version==j.version && w.dispatchPaid());
            }).findFirst();
            if(entry.paused) status=working.isPresent()?"Paused · finishing paid work":"Paused";
            else if(working.isPresent()) {
                var w=working.get();
                status=w.getName().getString()+" · "+w.stationJob().target.getHoverName().getString()+" · "+w.reportAction();
            } else if(j.keepStock && stock>=j.quantity) status="Stock satisfied";
            else if(j.keepStock && stock+pending>=j.quantity) status="Waiting for pending delivery";
            else if(attached.isEmpty())status="Attach a powered crafting golem";
            else if(table.getLevel() instanceof ServerLevel level){
                var operation=task(level,j.recipe);
                if(operation==null)status="Recipe unavailable";
                else {
                    var capable=attached.stream().filter(w->rank(w,operation)<100).toList();
                    if(capable.isEmpty())status="Missing a worker for "+operation.kind.name().toLowerCase(Locale.ROOT);
                    else if(capable.stream().noneMatch(w->w.dispatchAvailability().equals("Ready") && requirements(w,operation,ws,j.knowledge).isEmpty())){
                        var w=capable.getFirst();String reason=w.dispatchAvailability();
                        if(reason.equals("Ready"))reason=requirements(w,operation,ws,j.knowledge);
                        status=w.getName().getString()+" · "+reason;
                    }
                }
            }
            list.add(new OrderView(j.orderId,j.target.copy(),j.recipe,j.keepStock,j.quantity,entry.paused,stock,pending,status,j.once));
        }
        return list;
    }

    private record Task(ResourceLocation id, WorkshopPlanner.Producer producer, RecipeHolder<?> holder,
                        WorkshopPlanner.Kind kind,List<Ingredient> inputs){}
    private Task task(ServerLevel level,ResourceLocation id) {
        var current=level.getRecipeManager().getRecipes();
        if(current!=catalog){catalog=current;tasks.clear();}
        if(tasks.containsKey(id))return tasks.get(id);
        var task=describe(level,id);
        if(tasks.size()>=LIMIT*2)tasks.clear();
        tasks.put(id,task);
        return task;
    }
    private static Task describe(ServerLevel level,ResourceLocation id) {
        var p=WorkshopPlanner.producer(level,id);
        var h=level.getRecipeManager().byKey(id).orElse(null);
        if(h!=null && h.value() instanceof SequencedAssemblyRecipe seq) {
            var ins=new ArrayList<Ingredient>();ins.add(seq.getIngredient());
            for(int i=0;i<Math.min(256,SequencedAssemblyHelper.totalSteps(seq)) && ins.size()<=ProjectTableEntity.MAX_ORDER;i++) {
                var spec=SequencedAssemblyHelper.describeStep(seq,i);
                if(spec.requiresItem() && (!spec.keepHeldItem() || !ins.contains(spec.itemIngredient())))ins.add(spec.itemIngredient());
            }
            return new Task(id,p,h,WorkshopPlanner.Kind.ASSEMBLY,List.copyOf(ins));
        }
        if(p!=null)return new Task(id,p,h,p.kind(),p.inputs());
        if(h!=null && h.value() instanceof ProcessingRecipe<?,?> r)
            return new Task(id,null,h,WorkshopPlanner.Kind.PROCESS,r.getIngredients());
        return null;
    }
    private static int rank(AbstractMechanicalGolemEntity w,Task t) {
        if(w instanceof AssemblyGolemEntity)return t.kind==WorkshopPlanner.Kind.ASSEMBLY?0:100;
        if(w instanceof ProcessGolemEntity proc) {
            if(t.kind==WorkshopPlanner.Kind.PROCESS && t.holder!=null) {
                var type=t.holder.value().getType();
                if(proc.mixer()?type==AllRecipeTypes.MIXING.getType():type==AllRecipeTypes.PRESSING.getType()||type==AllRecipeTypes.COMPACTING.getType())return 0;
            }
            if(proc.mixer() && (t.kind==WorkshopPlanner.Kind.CRAFT||t.kind==WorkshopPlanner.Kind.FABRICATE||t.kind==WorkshopPlanner.Kind.GRID))return 2;
            return 100;
        }
        if(!(w instanceof ArtisanGolemEntity))return 100;
        if(t.kind==WorkshopPlanner.Kind.ASSEMBLY)return 2;
        if(t.producer==null || !selectable(t.producer) || t.kind==WorkshopPlanner.Kind.SMELT)return 100;
        return t.kind==WorkshopPlanner.Kind.PROCESS?2:0;
    }
    private String requirements(AbstractMechanicalGolemEntity w,Task t,GolemWorkstation ws,int knowledge) {
        if(rank(w,t)>=100)return "Missing capable worker";
        if(t.kind==WorkshopPlanner.Kind.CRAFT && table.getLevel().getGameRules().getBoolean(GameRules.RULE_LIMITED_CRAFTING))
            return "Limited crafting is enabled";
        if(t.kind==WorkshopPlanner.Kind.GRID && GridCrafting.size(t.holder.value())>AbstractMechanicalGolemEntity.gridAt(ws))return "Needs a larger powered crafting grid";
        if(t.kind==WorkshopPlanner.Kind.FABRICATE && t.holder.value() instanceof IntegrationPlan plan && plan.missing(knowledge)!=0)
            return GolemFabrication.missingLesson(plan,knowledge);
        if(w instanceof ArtisanGolemEntity && t.kind==WorkshopPlanner.Kind.ASSEMBLY && t.inputs.size()>ProjectTableEntity.MAX_ORDER)
            return "Needs a supported Assembly Golem";
        if(t.kind==WorkshopPlanner.Kind.PROCESS && t.holder.value() instanceof ProcessingRecipe<?,?> p) {
            var reason=w.dispatchProcessBlocker(p,ws);
            if(!reason.isEmpty())return reason;
        }
        if(w instanceof ArtisanGolemEntity && (t.kind==WorkshopPlanner.Kind.STRIP || t.kind==WorkshopPlanner.Kind.PROCESS) && t.producer!=null) {
            var reason=w.nativeBlocker(t.producer,ws);if(!reason.isEmpty())return reason;
        }
        return "";
    }
    private boolean eligible(AbstractMechanicalGolemEntity w,Task task,GolemWorkstation ws,Job order) {
        if (rank(w,task)>=100 || !w.dispatchReadiness().equals("Ready") || w.dispatchPaid()) return false;
        var active=w.stationJob();
        if(active!=null && (!active.station.equals(order.station) || active.orderId!=order.orderId
                || active.version!=order.version || !active.recipe.equals(task.id)))return false;
        return requirements(w,task,ws,order.knowledge).isEmpty();
    }
    /** Same worker, knowledge and recipe checks as dispatch, without claiming a job or moving its cursor. */
    boolean canStart(GolemWorkstation ws, OrderView order, List<AbstractMechanicalGolemEntity> crew) {
        int slot = index(order.id());
        if (slot < 0 || !enabled() || queue.get(slot).paused || !(table.getLevel() instanceof ServerLevel level))
            return false;
        var job = queue.get(slot).job;
        var operation = task(level, job.recipe);
        return operation != null && job.recipe.equals(order.recipe()) && crew.stream()
                .anyMatch(w -> !w.mobility.away() && eligible(w, operation, ws, job));
    }

    private boolean best(AbstractMechanicalGolemEntity candidate,Task task,GolemWorkstation ws,List<AbstractMechanicalGolemEntity> crew,Job order) {
        if(!eligible(candidate,task,ws,order))return false;
        int rank=rank(candidate,task);
        return crew.stream().noneMatch(other->other!=candidate && eligible(other,task,ws,order)
                && (rank(other,task)<rank || rank(other,task)==rank && other.getBlockPos().asLong()<candidate.getBlockPos().asLong()));
    }
    // A worker can load later than its station, including after a profile change. The live job takes
    // precedence. Legacy leases only recorded promised items, so wait for their owner on a matching target.
    private boolean finalBatchInFlight(Job order,List<GolemWorkstation.Lease> leases){
        var level=table.getLevel();
        if(level==null)return false;
        for(var lease:leases){
            var worker=table.worker(level,lease);
            if(worker!=null){
                var job=worker.stationJob();
                if(job!=null && job.once && job.station.equals(order.station) && job.orderId==order.orderId
                        && job.version==order.version && worker.dispatchPaid())return true;
            }else if(lease.paidOrder()==order.orderId && lease.paidVersion()==order.version)return true;
            else if(lease.paidOrder()<0 && lease.pending().containsKey(
                    net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(order.target.getItem())))return true;
        }
        return false;
    }
    /** Whether an unpaid assignment can continue against the current settings. Paid work belongs to the worker. */
    boolean valid(Job j) {
        // A line can be installed while a helper is still unpaid.
        if (table.getLevel() instanceof ServerLevel level && WorkshopSupply.connected(level,table)) {
            var request = supply(j.orderId);
            int slot = index(j.orderId);
            var parent = request != null ? request.order : slot < 0 ? null : queue.get(slot).job;
            if (parent != null && !parent.target.is(j.target.getItem())) {
                var root = request == null ? task(level,parent.recipe) : null;
                var inputs = request != null ? request.inputs : root == null ? List.<Ingredient>of() : root.inputs;
                if (WorkshopSupply.find(level,table,table.missingIngredients(inputs)) != null) return false;
            }
        }
        if(j.orderId<0){
            var request=supply(j.orderId);
            return stationId.equals(j.station) && request!=null && request.expires>=table.getLevel().getGameTime()
                    && !table.missingIngredients(request.inputs).isEmpty();
        }
        int i=index(j.orderId);
        return stationId.equals(j.station) && enabled() && i>=0 && !queue.get(i).paused && queue.get(i).job.version==j.version
                && (!j.once || !finalBatchInFlight(j,table.activeWorkerLeases()));
    }
    Job claim(AbstractMechanicalGolemEntity worker,GolemWorkstation ws,ServerLevel level) {
        if(!worker.dispatchAvailability().equals("Ready"))return null;
        var crew=attached(ws);
        supplies.values().removeIf(r->r.expires<level.getGameTime() || crew.stream().noneMatch(w->w.workerId().equals(r.worker)));
        for(var request:List.copyOf(supplies.values())){
            if(request.worker.equals(worker.workerId()))continue;
            var help=choose(worker,ws,level,crew,request.order,null,request.inputs,false);
            if(help!=null)return help;
        }
        var buildingJob = builderHelp(worker, ws, level, crew);
        if (buildingJob != null) return buildingJob;
        if(queue.isEmpty() || !enabled())return null;
        var leases=ws.activeWorkerLeases();
        // Keep recipe planning bounded to two attempts per worker poll, regardless of board size.
        int start=worker.dispatchCursor<0?cursor:worker.dispatchCursor;
        int attempts=0;
        for(int offset=0;offset<queue.size() && attempts<2;offset++) {
            int i=(start+offset)%queue.size();var entry=queue.get(i);var order=entry.job;
            worker.dispatchCursor=(i+1)%queue.size();
            if(entry.paused)continue;
            var t=task(level,order.recipe);
            if(t==null) { reasons.put(order.orderId,"Recipe unavailable");continue; }
            boolean capable=crew.stream().anyMatch(w->rank(w,t)<100);
            if(!capable){reasons.put(order.orderId,"Missing a worker for "+t.kind.name().toLowerCase(Locale.ROOT));continue;}
            boolean helped=false;
            for(var other:crew) {
                var active=other.stationJob();
                if(other instanceof AssemblyGolemEntity assembly && active!=null && active.station.equals(stationId)
                    && active.orderId==order.orderId && active.version==order.version && active.recipe.equals(order.recipe)){
                    var remaining=assembly.remainingStationInputs();
                    if(!remaining.isEmpty()) {
                        var help=choose(worker,ws,level,crew,order,t,remaining,false);
                        if(help!=null){cursor=(i+1)%queue.size();return help;}
                        helped=true;
                        break;
                    }
                }
            }
            if(helped)attempts++;
            // A finite request can have helpers, but only one worker pays the next final batch.
            if(order.once && finalBatchInFlight(order,leases)){
                reasons.put(order.orderId,"Waiting for paid delivery");
                continue;
            }
            if(attempts>=2 || order.keepStock && new ProductionSettings(ProductionPolicy.KEEP_STOCK,order.quantity).deficit(ws,level,order.target)<=0)continue;
            attempts++;
            var job=choose(worker,ws,level,crew,order,t,t.inputs,true);
            if(job!=null) {cursor=(i+1)%queue.size(); return job;}
        }
        return null;
    }
    private Job choose(AbstractMechanicalGolemEntity worker,GolemWorkstation ws,ServerLevel level,List<AbstractMechanicalGolemEntity> crew,Job order,Task root,List<Ingredient> inputs,boolean allowRoot) {
        boolean direct=allowRoot && best(worker,root,ws,crew,order);
        if(inputs.size()>ProjectTableEntity.MAX_ORDER) {
            if(direct && worker instanceof AssemblyGolemEntity)return order;
            reasons.put(order.orderId,"Sequence exceeds coordinated planning limit");return null;
        }
        var missing=table.missingIngredients(inputs);
        if(missing.isEmpty() && direct)return order;
        // Decide before a missing part becomes a separate helper job. Other orders remain eligible.
        if (ws == table && !missing.isEmpty() && WorkshopSupply.connected(level, table)) {
            var supply = WorkshopSupply.find(level, table, missing);
            if (supply != null) {
                reasons.put(order.orderId, supply.status());
                return null;
            }
        }
        if(missing.isEmpty()){
            if(!allowRoot)return null;
            String why=crew.stream().filter(w->rank(w,root)<100).map(w->{
                String availability=w.dispatchAvailability();
                return availability.equals("Ready")?requirements(w,root,ws,order.knowledge):availability;
            }).filter(s->!s.isEmpty()).findFirst().orElse("Waiting for worker");
            reasons.put(order.orderId,why); return null;
        }
        // Count promised parts in a simulation. Payment always reads the actual protected drawer again.
        var projected=table.scratch();
        for(var lease:ws.activeWorkerLeases())for(var e:lease.pending().entrySet()) {
            var item=net.minecraft.core.registries.BuiltInRegistries.ITEM.get(e.getKey());
            if(item==net.minecraft.world.item.Items.AIR)continue;
            int left=(int)Math.min(e.getValue(),WorkshopPlanner.MAX_DEMAND);
            while(left>0){
                int batch=Math.min(item.getDefaultInstance().getMaxStackSize(),left);
                if(!projected.depositDrawer(-1,new ItemStack(item,batch),false).isEmpty())break;
                left-=batch;
            }
        }
        var stock=WorkshopPlanner.tableStock(projected);
        class CrewAbilities implements WorkshopPlanner.Abilities {
            String helper="";
            public ItemStack goal(){return order.target;}
            public boolean runs(WorkshopPlanner.Producer p) {return crew.stream().anyMatch(w->rank(w,new Task(p.id(),p,p.holder(),p.kind(),p.inputs()))<100);}
            public boolean mayDispatch(WorkshopPlanner.Producer p){
                var operation=new Task(p.id(),p,p.holder(),p.kind(),p.inputs());
                if(best(worker,operation,ws,crew,order))return true;
                if(helper.isEmpty())crew.stream().filter(w->w!=worker && eligible(w,operation,ws,order)).findFirst()
                    .ifPresent(w->helper=w.getName().getString()+" can make "+p.outputs().getFirst().getHoverName().getString());
                // Explain a blocked intermediate on the order itself. A sheet request can need a hot mixer first.
                if(helper.isEmpty()&&table.docks()!=null&&operation.kind==WorkshopPlanner.Kind.PROCESS){
                    for(var member:crew){
                        if(rank(member,operation)>=100||!member.dispatchReadiness().equals("Ready"))continue;
                        String why=requirements(member,operation,ws,order.knowledge);
                        if(!why.isEmpty()){helper=p.outputs().getFirst().getHoverName().getString()+" · "+why;break;}
                    }
                }
                return false;
            }
            public boolean fires(){return false;}
            public int grid(){return AbstractMechanicalGolemEntity.gridAt(ws);}
            public List<Ingredient> fluidNeeds(WorkshopPlanner.Producer p){
                if(p.fluids().isEmpty())return List.of();
                var operation=new Task(p.id(),p,p.holder(),p.kind(),p.inputs());
                // requirements() checks the executing worker's tank, reachable fluid, heat and buckets.
                return crew.stream().anyMatch(w->eligible(w,operation,ws,order))?List.of():null;
            }
        }
        var abilities=new CrewAbilities();
        var result=WorkshopPlanner.planWithBlocker(level,stock,inputs,abilities);
        var step=result.step();
        if(step!=null && !step.product().is(order.target.getItem())) {
            var product=step.product(); long current=ProductionSettings.physical(ws,level,product);
            int shortage=(int)projected.missingIngredients(step.demand()).stream().filter(in->in.test(product)).count();
            long target=current+ProductionSettings.pending(ws,level,product)+Math.max(1,shortage);
            return new Job(stationId,order.orderId,product.copyWithCount(1),step.recipe(),true,(int)Math.min(Integer.MAX_VALUE,target),order.knowledge,order.version,false,order.issuer);
        }
        if(projected.missingIngredients(inputs).isEmpty()){
            reasons.put(order.orderId,"Waiting for paid ingredients");return null;
        }
        if(!abilities.helper.isEmpty()){
            reasons.put(order.orderId,abilities.helper);return null;
        }
        reasons.put(order.orderId,result.blocker().isEmpty()?"Supply "+GolemWorkReport.ingredient(missing.getFirst())
            +table.reserveHint(missing):result.blocker());
        // No payable crew operation exists here. Let the native worker fetch stock or ask its kiln to fire.
        return direct?order:null;
    }
}
