package dev.zythis.coppermine;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/** A paid portable workshop with one write-through belt inventory, never a world block or kinetic network. */
final class BeltWorkshop {
    private static final Map<UUID,Map<ItemStack,BeltWorkshop>> LIVE=new HashMap<>();
    final BeltDocks docks=new BeltDocks(this);
    private final ServerPlayer owner;
    private final ItemStack belt;
    private ProjectTableEntity table;
    private AdvancedRefineryEntity refinery;
    private boolean loading=true, running, dirty, retired;
    private boolean observe=true;
    private BooleanSupplier access;
    private Consumer<ServerPlayer> returnToBelt;

    private BeltWorkshop(ServerPlayer owner,ItemStack belt){
        this(owner,belt,BeltContent.read(belt));
    }
    private BeltWorkshop(ServerPlayer owner,ItemStack belt,CompoundTag data){
        this.owner=owner;this.belt=belt;
        access=()->BeltContent.equipped(owner)==belt;
        if(data.contains("BeltRefinery",10)){
            refinery=createRefinery();
            refinery.readModule(data.getCompound("BeltRefinery"),owner.registryAccess());
            table=refinery.table();
        }else if(data.contains("BeltTable",10)){
            table=createTable();table.loadAdditional(data.getCompound("BeltTable"),owner.registryAccess());
        }
        if(table!=null)table.beltStorage(BeltContent.storage(data,owner.registryAccess()),data.getInt("Depth"));
        running=refinery!=null&&data.getBoolean("BeltRunning");
        if(refinery!=null)docks.read(data);
        loading=false;dirty=false;
    }

    static BeltWorkshop live(ServerPlayer player,ItemStack belt){
        var sessions=LIVE.computeIfAbsent(player.getUUID(),ignored->new IdentityHashMap<>());
        var existing=sessions.get(belt);
        if(existing!=null&&existing.owner==player&&(existing.table==null||existing.table.getLevel()==player.level()))return existing;
        var next=new BeltWorkshop(player,belt);
        if(existing!=null)existing.retired=true;
        sessions.put(belt,next);
        ShopDiscovery.observeBelt(player,belt);return next;
    }
    static void forget(Player player){LIVE.remove(player.getUUID());}
    static void clear(){LIVE.clear();}
    /** Flush the live workshop before a native equipment removal can copy or shrink its stack. */
    static void flushForRemoval(ServerPlayer player,ItemStack belt){
        var work=LIVE.getOrDefault(player.getUUID(),Map.of()).get(belt);
        if(work!=null&&!work.retired)work.changed();
    }
    /** The removed item owns its saved state; no old menu or refinery callback may write it afterward. */
    static void retireAfterRemoval(ServerPlayer player,ItemStack belt){
        var sessions=LIVE.get(player.getUUID());
        var work=sessions==null?null:sessions.remove(belt);
        if(work!=null)work.retired=true;
        if(sessions!=null&&sessions.isEmpty())LIVE.remove(player.getUUID());
    }
    static boolean hasTable(CompoundTag data){return data.contains("BeltTable",10)||data.contains("BeltRefinery",10);}
    // The workshop tags predate sockets. Reading a legacy belt, including for a preview, never rewrites it.
    static final String SOCKET = "BeltSocket";
    static boolean hasSocket(CompoundTag data){return data.getBoolean(SOCKET)||hasTable(data);}
    static boolean donor(ItemStack item){return item.is(ProjectTableContent.ITEM.get())||RefineryUpgrade.isRefinery(item);}
    /** Called after hand payment or a committed Equipment transaction. Gifts and previews do not teach a sift. */
    static void witness(ServerPlayer player,ItemStack material){
        if(material.is(FoldstoneContent.FITTING.get()))Copperline.record(player,"toolmaking/belt_socket");
        else if(donor(material))Copperline.record(player,"toolmaking/belt_workshop");
    }
    static boolean hasRefinery(CompoundTag data){return data.contains("BeltRefinery",10);}
    ServerPlayer player(){return owner;}
    ItemStack belt(){return belt;}
    ProjectTableEntity table(){return table;}
    AdvancedRefineryEntity refinery(){return refinery;}
    boolean running(){return running;}
    boolean accessible(Player player){
        return !retired&&player==owner&&owner.isAlive()&&!owner.isSpectator()&&LIVE.getOrDefault(owner.getUUID(),Map.of()).get(belt)==this
                &&(table==null||table.getLevel()==owner.level())
                &&access.getAsBoolean();
    }
    void bind(BooleanSupplier access,Consumer<ServerPlayer> returnToBelt){this.access=access;this.returnToBelt=returnToBelt;}
    void openControls(ServerPlayer player){if(accessible(player)&&returnToBelt!=null)returnToBelt.accept(player);}
    void toggleRunning(){if(refinery!=null){running=!running;changed();}}

    private ProjectTableEntity createTable(){
        var next=new ProjectTableEntity(BlockPos.ZERO,ProjectTableContent.BLOCK.get().defaultBlockState());
        next.attachTo(this);next.setLevel(owner.level());return next;
    }
    private AdvancedRefineryEntity createRefinery(){
        var next=new AdvancedRefineryEntity(BlockPos.ZERO,AdvancedWorksContent.REFINERY.get().defaultBlockState());
        next.attachTo(this);return next;
    }
    private <T extends BlockEntity> T unpack(T next,ItemStack item){
        var data=item.get(DataComponents.BLOCK_ENTITY_DATA);
        if(data!=null)data.loadInto(next,owner.registryAccess());
        next.applyComponentsFromItemStack(item);return next;
    }
    static boolean fitting(ItemStack item){
        var module=StationModule.of(item);
        return item.is(BeltContent.CHARGER.get())||item.is(BeltContent.COUPLER.get())||item.is(BeltContent.RECLAMATION.get())||item.is(FoldstoneContent.FITTING.get())||donor(item)
                ||ProjectTableEntity.drawerUnits(item)>0||item.getItem() instanceof StorageMatrixItem
                ||item.is(BeltContent.MAGNET.get())||item.is(BeltContent.FOCUSED.get())||item.is(BeltContent.RESONANT.get())
                ||module==StationModule.TOOLMAKING||module==StationModule.MECHANICAL_CRAFTING||module==StationModule.SURVEY_RECEIVER||module==StationModule.COORDINATOR
                ||item.getItem() instanceof CogCoreItem||RefineryHearth.accepts(item)||RefineryEngines.tier(item)>=0
                ||item.is(com.simibubi.create.AllBlocks.MECHANICAL_CRAFTER.get().asItem())
                ||com.simibubi.create.AllBlocks.FLUID_TANK.isIn(item)
                ||item.is(CoordinatorContent.LEDGER.get())
                ||RefineryMesh.of(item)!=RefineryMesh.NONE;
    }
    static boolean requiresModule(ItemStack item){
        var module=StationModule.of(item);
        return RefineryUpgrade.isRefinery(item)||item.is(BeltContent.COUPLER.get())||item.getItem() instanceof CogCoreItem||RefineryHearth.accepts(item)
                ||RefineryEngines.tier(item)>=0||module==StationModule.MECHANICAL_CRAFTING
                ||com.simibubi.create.AllBlocks.FLUID_TANK.isIn(item)
                ||item.is(com.simibubi.create.AllBlocks.MECHANICAL_CRAFTER.get().asItem())||RefineryMesh.of(item)!=RefineryMesh.NONE;
    }
    /** Mutates only the supplied belt; callers preview a copy and charge the returned number on actual pickup. */
    static int fit(ItemStack belt,ItemStack fitting,ServerPlayer player){
        return fit(belt,fitting,player,true);
    }
    /** Preview fitting does not publish a session or discover an upgrade the player has not paid for. */
    static int previewFit(ItemStack copy,ItemStack fitting,ServerPlayer player){
        return fit(copy,fitting,player,false);
    }
    private static int fit(ItemStack belt,ItemStack fitting,ServerPlayer player,boolean observe){
        if(!belt.is(BeltContent.BELT.get())||fitting.isEmpty())return 0;
        if(RefineryHallJob.packed(fitting))return 0;
        if(fitting.is(FoldstoneContent.FITTING.get()))return BeltContent.install(belt,fitting)!=null?1:0;
        if(donor(fitting)&&!hasSocket(BeltContent.read(belt)))return 0;
        if(player==null)return !hasTable(BeltContent.read(belt))&&BeltContent.install(belt,fitting)!=null?1:0;
        var work=new BeltWorkshop(player,belt);
        work.observe=observe;
        work.loading=true;
        int used=work.fitPart(fitting);
        work.loading=false;
        if(used>0){
            if(observe){
                var sessions=LIVE.get(player.getUUID());
                var old=sessions==null?null:sessions.remove(belt);
                if(old!=null)old.retired=true;
            }
            work.changed();
        }
        return used;
    }

    /** Why this part did not go in (#534). Checks run in the order the player has to satisfy them. */
    static String refusal(ItemStack belt,ItemStack item,ServerPlayer player){
        if(RefineryHallJob.packed(item))return RefineryHallJob.PLACE_FIRST;
        if(item.is(BeltContent.CHARGER.get()))return BeltCharger.installed(belt)?"This belt already has a charger.":"Fit a plain Belt Charger.";
        if(item.is(BeltContent.COUPLER.get()))return SolarCoupler.installed(belt)?"This belt already has a Solar Coupler."
                :"Fit an Advanced Refinery to your belt first.";
        var data=BeltContent.read(belt);var name=item.getHoverName().getString();
        if(item.is(FoldstoneContent.FITTING.get())&&hasSocket(data))return "This Work Belt already has a permanent workshop socket.";
        if(donor(item)&&!hasSocket(data))return "Fit a Stabilized Foldstone Fitting first. Rinse four cobblestone through a mesh in flowing water.";
        int magnet=BeltContent.magnetTier(item),pages=BeltContent.pages(data);
        if(magnet>0){
            if(pages==0)return "Fit a Barrel Drawer or Project Table first.";
            int fitted=BeltContent.tier(data);
            return fitted>=magnet?"Your belt already has "+(fitted==magnet?"this magnet.":"a stronger magnet.")
                    :"Fit a "+new ItemStack(fitted==0?BeltContent.MAGNET.get():BeltContent.FOCUSED.get()).getHoverName().getString()+" first.";
        }
        var work=new BeltWorkshop(player,belt);var table=work.table;var refinery=work.refinery;
        if(item.getItem() instanceof StorageMatrixItem matrix){
            if(table==null&&pages==0)return "Fit a Barrel Drawer or Project Table first.";
            int next=0;
            if(table!=null)next=table.nextMatrixTier();
            else while(next<StorageMatrixItem.TIER_STACKS.length&&data.getInt("Depth")>=StorageMatrixItem.threshold(next+1))next++;
            if(next>=StorageMatrixItem.TIER_STACKS.length)return "Your belt already has every Storage Matrix it can hold.";
            var wanted=ProjectTableContent.MATRICES.get(next).get().getDescription().getString();
            if(matrix.tier<next)return "Your belt needs no more "+name+". Next is "+wanted+".";
            if(matrix.tier>next)return "Fit "+wanted+" first. "+name+" comes later.";
            return "Your belt has no free place for another "+name+".";
        }
        if(ProjectTableEntity.drawerUnits(item)>0)return "Your belt has no room for another drawer.";
        if(item.is(ProjectTableContent.ITEM.get()))return table!=null?"Your belt already has a Project Table."
                :"This Project Table can't go in. Finish its workers' jobs, or make room in the belt for its supplies.";
        if(RefineryUpgrade.isRefinery(item))return refinery!=null?"Your belt already has an Advanced Refinery."
                :"This refinery can't go in while it holds its own setup, fluids or active workers. Empty it first.";
        if(table==null)return "Fit a Project Table to your belt first.";
        if(RefineryFluidPool.isCreateTank(item)){
            if(!RefineryFluidPool.isEmptyCreateTank(item))return StationNotice.Kind.TANK_NOT_EMPTY.text().getString();
            return table.hasModule(StationModule.TOOLMAKING)?"Your belt has no room for another tank.":"Fit a Toolmaking Module to your belt first.";
        }
        var module=StationModule.of(item);
        if(module!=null&&table.hasModule(module))return "Your belt already has a "+name+".";
        if(refinery==null&&(module==null||module.refineryOnly))return "Fit an Advanced Refinery to your belt first.";
        if(item.is(CoordinatorContent.LEDGER.get())&&!table.hasModule(StationModule.COORDINATOR))return "Fit a Workshop Coordinator to your belt first.";
        if(item.is(com.simibubi.create.AllBlocks.MECHANICAL_CRAFTER.get().asItem())&&refinery!=null&&!refinery.gridFitted())
            return "Fit a Mechanical Crafting Module to your belt first.";
        return "Your belt has no free place for another "+name+".";
    }

    static int fitTanks(ItemStack belt,ItemStack tankMaterial,int maxAdd,ServerPlayer player){
        if(!belt.is(BeltContent.BELT.get())||!RefineryFluidPool.isTankItem(tankMaterial)||maxAdd<=0||player==null)return 0;
        var work=new BeltWorkshop(player,belt);
        if(work.table==null)return 0;
        work.observe=false;
        work.loading=true;
        int used=work.table.fluidPool().installTanks(tankMaterial,maxAdd);
        work.loading=false;
        if(used>0)work.changed();
        return used;
    }
    static BeltWorkshop prepareReplacement(ServerPlayer player,ItemStack belt,ItemStack result){
        var next=new BeltWorkshop(player,belt,BeltContent.read(result));
        var old=LIVE.getOrDefault(player.getUUID(),Map.of()).get(belt);
        if(old!=null)next.bind(old.access,old.returnToBelt);
        return next;
    }
    /** Publish only after the same equipped stack receives the prepared components. No old session may flush later. */
    void publishReplacement(){
        var sessions=LIVE.computeIfAbsent(owner.getUUID(),ignored->new IdentityHashMap<>());
        var old=sessions.put(belt,this);
        if(old!=null&&old!=this)old.retired=true;
        ShopDiscovery.observeBelt(owner,belt);
    }
    private int fitPart(ItemStack item){
        if(item.is(BeltContent.CHARGER.get()))return BeltCharger.install(belt,item)?1:0;
        if(item.is(BeltContent.COUPLER.get())||item.is(BeltContent.MAGNET.get())||item.is(BeltContent.FOCUSED.get())||item.is(BeltContent.RESONANT.get()))
            return BeltContent.install(belt,item)==null?0:1;
        if(item.is(ProjectTableContent.ITEM.get())){
            if(table!=null)return 0;
            var next=unpack(createTable(),item);
            if(!next.activeWorkerLeases().isEmpty())return 0;
            if(!mergeBeltStock(next))return 0;
            table=next;return 1;
        }
        if(RefineryUpgrade.isRefinery(item)){
            if(refinery!=null)return 0;
            var next=unpack(createRefinery(),item);
            if(!next.hall.job.empty()||next.generator.hasFuelGenerator()||!next.table().activeWorkerLeases().isEmpty())return 0;
            if(table!=null){
                // A configured donor cannot overwrite another workshop's grid, modules or pending jobs.
                if(!next.table().saveCustomOnly(owner.registryAccess()).equals(createTable().saveCustomOnly(owner.registryAccess())))return 0;
                if(!next.canAdoptTableFluids(table))return 0;
                var saved=table.saveForBelt(owner.registryAccess());
                next.table().loadAdditional(saved,owner.registryAccess());
                next.table().beltStorage(table.beltStorage(),(int)table.matrixStacks());
                next.adoptTableFluids();
            }else if(!mergeBeltStock(next.table()))return 0;
            refinery=next;table=next.table();return 1;
        }
        if(table==null)return BeltContent.install(belt,item)==null?0:1;
        if(item.getItem() instanceof StorageMatrixItem)return table.feedMatrices(item);
        if(ProjectTableEntity.drawerUnits(item)>0)return table.installDrawer(item)?1:0;
        var module=StationModule.of(item);
        if(module==StationModule.TOOLMAKING||module==StationModule.SURVEY_RECEIVER||module==StationModule.COORDINATOR||module==StationModule.MECHANICAL_CRAFTING)
            return (!module.refineryOnly||refinery!=null)&&table.installModule(item)?1:0;
        if(RefineryFluidPool.isCreateTank(item))
            return table.hasModule(StationModule.TOOLMAKING)?table.fluidPool().installTanks(item,1):0;
        if(refinery==null)return 0;
        if(item.is(BeltContent.RECLAMATION.get()))return refinery.installReclamation(item)?1:0;
        if(item.is(CoordinatorContent.LEDGER.get()))return table.hasModule(StationModule.COORDINATOR)&&table.installLedger(item)?1:0;
        if(item.getItem() instanceof CogCoreItem)return refinery.fitCogCore(item)?1:0;
        if(RefineryEngines.tier(item)>=0)return refinery.installEngine(item)?1:0;
        if(RefineryHearth.accepts(item))return refinery.installHearth(item)?1:0;
        if(item.is(com.simibubi.create.AllBlocks.MECHANICAL_CRAFTER.get().asItem()))return Math.max(0,refinery.feedCrafters(1));
        var mesh=RefineryMesh.of(item);
        if(mesh!=RefineryMesh.NONE){
            for(int slot=0;slot<refinery.meshes.getSlots();slot++)if(RefineryMesh.forSlot(slot)==mesh&&refinery.meshes.getStackInSlot(slot).isEmpty()){
                refinery.meshes.setStackInSlot(slot,item.copyWithCount(1));return 1;
            }
        }
        return 0;
    }
    private boolean mergeBeltStock(ProjectTableEntity next){
        var data=BeltContent.read(belt);
        int pages=BeltContent.pages(data)+next.drawerSlots()/ProjectTableEntity.PAGE;
        // The table's intrinsic base page may overlap a full belt. Paid expansion drawers never disappear.
        if(pages>ProjectTableEntity.maxPages()&&BeltContent.pages(data)>0)pages--;
        long depth=(long)data.getInt("Depth")+next.matrixStacks();
        if(pages>ProjectTableEntity.maxPages()||depth>StorageMatrixItem.MAX_ADDED_STACKS)return false;
        for(int slot=0;slot<next.getContainerSize();slot++)
            if(!next.getItem(slot).isEmpty()&&!BeltContent.fits(next.getItem(slot)))return false;
        try{
            var stock=next.beltStorage().merge(BeltContent.storage(data,owner.registryAccess()),pages*ProjectTableEntity.PAGE);
            next.beltStorage(stock,(int)depth);return true;
        }catch(IllegalArgumentException|ArithmeticException overflow){return false;}
    }

    /** Belt gathering, maintenance and filters can mutate the item while its native workshop menu stays open. */
    static void externalChanged(ItemStack belt,CompoundTag data){
        for(var sessions:LIVE.values())for(var work:sessions.values())if(work.belt==belt&&!work.loading&&work.table!=null){
            work.loading=true;
            work.table.beltStorage(BeltContent.storage(data,work.owner.registryAccess()),data.getInt("Depth"));
            work.running=work.refinery!=null&&data.getBoolean("BeltRunning");
            work.loading=false;
        }
    }
    /** Save and observe only the final stock of a synchronous group of edits. */
    boolean batchChanges(BooleanSupplier edits){
        if(loading)return edits.getAsBoolean();
        loading=true;
        try{return edits.getAsBoolean();}
        finally{loading=false;if(dirty)changed();}
    }
    void changed(){
        if(retired)return;
        if(loading){dirty=true;return;}
        if(table==null)return;
        loading=true;
        var data=BeltContent.read(belt);
        data.putInt("Pages",table.drawerSlots()/ProjectTableEntity.PAGE);
        data.putInt("Depth",(int)table.matrixStacks());
        data.put("Stock",table.beltStorage().save(owner.registryAccess()));
        data.remove("BeltTable");data.remove("BeltRefinery");
        if(refinery!=null){
            var plant=new CompoundTag();refinery.writeModule(plant,owner.registryAccess(),true);
            data.put("BeltRefinery",plant);
            data.putBoolean("BeltRunning",running);
        }else{
            var state=table.saveForBelt(owner.registryAccess());
            data.put("BeltTable",state);
        }
        docks.write(data);
        BeltContent.write(belt,data);owner.getInventory().setChanged();
        loading=false;dirty=false;
        if(observe)ShopDiscovery.observeBelt(owner,belt);
    }
    static void tick(ServerPlayer player){
        var belt=BeltContent.equipped(player);
        var sessions=LIVE.get(player.getUUID());
        if(sessions!=null)sessions.values().removeIf(work->!work.accessible(player));
        var data=BeltContent.read(belt);
        if(belt.isEmpty()||!hasTable(data))return;
        var work=live(player,belt);
        if(work.refinery==null)return;
        work.loading=true;work.dirty=false;
        var refinery=work.refinery;
        // A belt held offhand runs its workshop when none is worn, but only a worn belt charges guns.
        boolean couples=data.getBoolean(SolarCoupler.KEY)&&belt!=player.getOffhandItem();
        refinery.hearth.portableTick(0,couples?spare->SolarCoupler.feed(player,spare):null);
        int rpm=0;
        if(work.running&&!HubContent.isHub(player.level())&&refinery.portableNeedsDrive()&&refinery.engines.enabled()){
            float impact=refinery.beltImpact();
            rpm=Integer.highestOneBit(Math.min(refinery.engines.selectedRpm(),(int)(refinery.engines.ratedCapacity()/impact)));
            if(rpm<refinery.engines.minimumRpm())rpm=0;
        }
        work.docks.rpm=rpm;
        refinery.portableTick(rpm);
        work.docks.tick(rpm);
        work.loading=false;if(work.dirty)work.changed();
    }
}
