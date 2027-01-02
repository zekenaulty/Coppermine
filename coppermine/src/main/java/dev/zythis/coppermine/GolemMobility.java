package dev.zythis.coppermine;

import java.util.*;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

/** The dock is the sole owner of cargo and equipment. A walking entity carries only a revocable trip identity. */
public final class GolemMobility {
    public enum Mode { FETCH, DELIVER, FLUID, GARDEN }
    public enum Phase { DOCKED, OUTBOUND, RETURNING, STRANDED }
    /** New manual station links remember the installation, not just the coordinates. */
    public record Port(BlockPos pos, Direction face, UUID receiver) {
        public Port(BlockPos pos, Direction face) { this(pos, face, null); }
        private static final String KEY = "CoppermineDeliveryReceiver";

        static Port link(ServerLevel level, BlockPos at, Direction face) {
            var host = level.getBlockEntity(at);
            if (host == null || StationEndpoint.storage(level, at) == null) return new Port(at.immutable(), face);
            var data = host.getPersistentData();
            if (!data.hasUUID(KEY)) {
                data.putUUID(KEY, UUID.randomUUID());
                host.setChanged();
            }
            return new Port(at.immutable(), face, data.getUUID(KEY));
        }

        boolean current(ServerLevel level) {
            if (!level.isLoaded(pos)) return false;
            if (receiver == null) return StationEndpoint.storage(level, pos) == null;
            var host = level.getBlockEntity(pos);
            return host != null && !host.isRemoved() && host.getPersistentData().hasUUID(KEY)
                    && receiver.equals(host.getPersistentData().getUUID(KEY));
        }
    }
    private record VillageOrder(UUID id, Port port) {}
    final AbstractMechanicalGolemEntity dock;
    private UUID owner,mobileId,trip;
    private Phase phase=Phase.DOCKED;
    private Mode mode=Mode.FETCH;
    private boolean enabled;
    // Belongs to this paid trip only. Never switch on the recurring route.
    private boolean singleDelivery;
    private boolean waitingAtDrawer;
    static final String ROUTE_PAUSED = "Keep route and destination ticking";
    boolean sendingOnce() { return singleDelivery; }
    private String status="Mobility off";
    private long nextCheck;
    private long startedAt=-1;
    private int cursor;
    private String portDimension="";
    private Port destination, returnTo;
    private VillageOrder villageOrder;
    private ItemStack cargo=ItemStack.EMPTY,sample=ItemStack.EMPTY;
    private ItemStack radio=ItemStack.EMPTY;
    private boolean clientRadioFitted;
    private final WorkshopSurvey readings=new WorkshopSurvey();
    private FluidStack fluid=FluidStack.EMPTY;
    private List<Ingredient> demand=List.of();
    private final List<ItemStack> harvestCargo=new ArrayList<>();
    private final List<Port> ports=new ArrayList<>();
    public final ItemStackHandler fittings=new ItemStackHandler(2){
        @Override public int getSlotLimit(int slot){return 1;}
        @Override public boolean isItemValid(int slot,ItemStack item){return slot==0?item.getItem() instanceof EquipmentContent.BatteryItem:RefineryEngines.tier(item)>=0;}
        @Override public ItemStack insertItem(int slot,ItemStack item,boolean simulate){return away()?item:super.insertItem(slot,item,simulate);}
        @Override public ItemStack extractItem(int slot,int amount,boolean simulate){return away()?ItemStack.EMPTY:super.extractItem(slot,amount,simulate);}
        @Override protected void onContentsChanged(int slot){touch();if(dock.hasNetwork())dock.getOrCreateNetwork().updateStressFor(dock,dock.calculateStressApplied());}
    };
    GolemMobility(AbstractMechanicalGolemEntity dock){this.dock=dock;}
    public boolean away(){return phase!=Phase.DOCKED;}
    public boolean enabled(){return enabled;}
    public Phase phase(){return phase;}
    public Mode mode(){return mode;}
    public String status(){return status;}
    public List<Port> ports(){return List.copyOf(ports);}
    public ItemStack sample(){return sample.copy();}
    public ItemStack cargo(){return cargo.copy();}
    public int charge(){return fittings.getStackInSlot(0).isEmpty()?0:DriveBattery.charge(fittings.getStackInSlot(0));}
    public List<net.minecraft.network.chat.Component> report(){
        if(fittings.getStackInSlot(0).isEmpty()&&!enabled&&radio.isEmpty()&&!clientRadioFitted)return List.of();
        var out=new ArrayList<net.minecraft.network.chat.Component>();
        int capacity=fittings.getStackInSlot(0).isEmpty()?0:DriveBattery.capacity(fittings.getStackInSlot(0));
        String cost = ROUTE_PAUSED.equals(status) ? "route paused · 0 DU/t"
                : waitingAtDrawer ? "waiting at drawer · 0 DU/t" : away() ? "travel 2 DU/t" : "dock winding + engine";
        out.add(net.minecraft.network.chat.Component.literal("Spring "+charge()+"/"+capacity+" DU · "+cost));
        out.add(net.minecraft.network.chat.Component.literal((villageOrder == null ? mode : "VILLAGE ORDER")+" · "+status));
        if(destination!=null)out.add(net.minecraft.network.chat.Component.literal("Port "+destination.pos().toShortString()+" · "+destination.face().getName()));
        if(!radio.isEmpty()||clientRadioFitted)out.add(net.minecraft.network.chat.Component.literal("Survey radio fitted · port visits report to the paired workshop"));
        if(away()&&startedAt>=0&&dock.getLevel()!=null)out.add(net.minecraft.network.chat.Component.literal("Trip elapsed "+GolemWorkReport.elapsed(dock.getLevel().getGameTime()-startedAt)));
        return out;
    }
    public boolean empty(){return !enabled&&owner==null&&sample.isEmpty()&&ports.isEmpty()&&fittings.getStackInSlot(0).isEmpty()&&fittings.getStackInSlot(1).isEmpty()&&cargo.isEmpty()&&fluid.isEmpty()&&harvestCargo.isEmpty();}
    public float stress(){return fittings.getStackInSlot(0).isEmpty()?0:4;}
    void owner(ServerPlayer player){if(owner==null)owner=player.getUUID();}
    boolean installRadio(ServerPlayer player, ItemStack held) {
        if (away() || !GolemRadio.paired(held, player) || owner != null && !owner.equals(player.getUUID())) return false;
        owner(player);
        var old = radio;
        radio = held.copyWithCount(1);
        if (!player.getAbilities().instabuild) held.shrink(1);
        if (!old.isEmpty()) player.getInventory().placeItemBackInInventory(old);
        touch();
        Copperline.say(player, "Radio fitted. This worker will report the ports it reaches.");
        return true;
    }
    boolean villageAssigned() { return villageOrder != null; }
    private boolean building() {
        return dock instanceof ArtisanGolemEntity a && (a.buildOrder() != null || a.builder.active());
    }
    void request(List<Ingredient> missing){
        demand=List.copyOf(missing);
        if(!building()&&villageOrder==null&&demand.isEmpty()&&sample.isEmpty()&&mode==Mode.FETCH&&phase==Phase.OUTBOUND)returnHome("Order changed · returning to dock");
    }
    public void sample(ItemStack item){if(!away()){sample=item.copyWithCount(1);touch();}}
    public void configure(ServerPlayer player){
        if (building() || singleDelivery) return;
        owner(player);enabled=!enabled;if(!enabled&&away())returnHome("Returning · mobility disabled");touch();
    }
    public void nextMode(){if(away())return;do{mode=Mode.values()[(mode.ordinal()+1)%Mode.values().length];}while(mode==Mode.GARDEN&&!(dock instanceof GardenerGolemEntity)||mode==Mode.FLUID&&basin()==null);touch();}
    boolean mine(ServerPlayer viewer) { return viewer.getUUID().equals(owner); }
    boolean localPorts() { return portDimension.equals(level().dimension().location().toString()); }

    public boolean register(ServerPlayer player,BlockPos pos,Direction face){
        owner(player);
        if(away()||!mine(player)||dock.getLevel()!=player.level()||!pos.closerThan(dock.getBlockPos(),CopperlineConfig.mobileRange())||!permitted(pos)
                ||!IntegrationContent.mayModify(player,pos,InteractionHand.MAIN_HAND)||!IntegrationContent.mayModify(player,dock.getBlockPos(),InteractionHand.MAIN_HAND))return false;
        String dimension=level().dimension().location().toString();
        if(!ports.isEmpty()&&!portDimension.equals(dimension))return false;
        portDimension=dimension;
        if (!ports.removeIf(port -> port.pos().equals(pos) && port.face() == face)) {
            if (ports.size() >= 8) return false;
            ports.add(Port.link(level(), pos, face));
        }
        nextCheck=0;touch();return true;
    }
    public void clearPorts(){if(!away()){ports.clear();portDimension="";touch();}}
    boolean assignVillageDelivery(ServerPlayer player, UUID order, Port port) {
        if (away() || building() || dock.getLevel() != player.level() || dock.dispatchPaid()
                || owner != null && !owner.equals(player.getUUID())
                || !port.pos().closerThan(dock.getBlockPos(), CopperlineConfig.mobileRange())
                || !IntegrationContent.mayModify(player, dock.getBlockPos(), InteractionHand.MAIN_HAND)
                || !IntegrationContent.mayModify(player, port.pos(), InteractionHand.MAIN_HAND)
                || !level().hasChunkAt(port.pos()) || !level().getBlockState(port.pos()).is(net.minecraft.world.level.block.Blocks.BARREL))
            return false;
        owner(player);
        villageOrder = new VillageOrder(order, port);
        nextCheck = 0;
        state("Village dispatch queued");
        touch();
        return true;
    }

    private VillageIndustry.Delivery villageDelivery() {
        return villageOrder == null || owner == null ? null : VillageIndustry.delivery(level(), owner,
            villageOrder.id(), dock.workerId(), dock.getBlockPos(), villageOrder.port().pos());
    }

    private ServerLevel level(){return (ServerLevel)dock.getLevel();}
    private void touch(){dock.setChanged();if(dock.getLevel()!=null&&!dock.getLevel().isClientSide)dock.sendData();}
    void state(String line){if(!line.equals(status)){status=line;touch();}}
    private boolean permitted(BlockPos pos){
        if(owner==null||!GolemOperator.ticking(level(), pos))return false;
        if(HubContent.isHub(level()))return false;
        var player=FakePlayerFactory.get(level(),new GameProfile(owner,"CopperlineWorker"));
        var table=ProjectTableEntity.at(level(),pos);
        return GolemOperator.ownerAccess(player, level(), pos)
                && IntegrationContent.mayModify(player,pos,InteractionHand.MAIN_HAND)&&(table==null||table.canOpen(player));
    }
    boolean allowed(BlockPos pos){
        if(!permitted(pos))return false;
        var state=level().getBlockState(pos);
        return state.is(GolemReach.STORAGE)||state.is(GolemReach.CONVEYORS)||state.is(GolemReach.FLUID_SOURCES)
                ||ProjectTableEntity.at(level(),pos)!=null||dock instanceof GardenerGolemEntity&&level().getBlockEntity(pos) instanceof GardenPotEntity;
    }
    ProjectTableEntity table(){var p=dock.locateCandidateWorkstationPos();return p==null?null:ProjectTableEntity.at(dock.getLevel(),p);}
    // An ordinary Deliver route repeats while enabled. A coordinate is not authority to replace its recipient.
    private boolean mayDeliver(Port port) {
        if (!localPorts() || !port.current(level()) || !ports.contains(port)
                || !port.pos().closerThan(dock.getBlockPos(), CopperlineConfig.mobileRange())
                || !permitted(dock.getBlockPos()) || !allowed(port.pos())) return false;
        var recipient = StationEndpoint.storage(level(), port.pos());
        var player = level().getServer().getPlayerList().getPlayer(owner);
        if (player != null && (!IntegrationContent.mayWorkAt(player, level(), port.pos())
                || !IntegrationContent.mayWorkAt(player, level(), dock.getBlockPos()))) return false;
        return recipient == null || StationEndpoint.canOperate(
                FakePlayerFactory.get(level(), new GameProfile(owner, "CopperlineWorker")), recipient);
    }
    private boolean wants(ItemStack item){return !item.isEmpty()&&(!sample.isEmpty()?item.is(sample.getItem()):demand.stream().anyMatch(in->in.test(item)));}
    public void tick(){
        var battery=fittings.getStackInSlot(0);long now=level().getGameTime();
        if (!radio.isEmpty() && now % 40 == 0) {
            var operator = level().getServer().getPlayerList().getPlayer(owner);
            if (operator != null && GolemRadio.transmit(operator, radio, readings)) dock.setChanged();
        }
        int engine=RefineryEngines.tier(fittings.getStackInSlot(1));
        int rate=engine<0?0:8*(engine+1);
        if(!away()&&!dock.isOverStressed()&&Math.abs(dock.getSpeed())>=32)rate+=Math.min(256,(int)(Math.abs(dock.getSpeed())*CopperlineConfig.windingRate()));
        if(!battery.isEmpty()&&rate>0&&DriveBattery.receive(battery,rate)>0){dock.setChanged();if(now%20==0)dock.sendData();}
        if(away() || building())return;
        if(now<nextCheck)return;nextCheck=now+40;
        var civic = villageDelivery();
        if (villageOrder != null && (civic == null || civic.remaining() == 0)) {
            if (VillageIndustry.dispatcher(level(), owner) == null) { state("Village order · cannot verify dispatcher"); return; }
            villageOrder = null;
            touch();
        }
        boolean civicTrip = villageOrder != null;
        Mode operation = civicTrip ? Mode.DELIVER : mode;
        if(!enabled && !civicTrip){state("Mobility off");return;}
        if(dock.isPausedByRedstone()){state("Redstone paused");return;}
        var table=table();
        if(table==null||!permitted(table.getBlockPos())||!permitted(dock.getBlockPos())){state("Connect an accessible workstation");return;}
        if(!cargo.isEmpty()||!fluid.isEmpty()||!harvestCargo.isEmpty()){unload();return;}
        if(dock.dispatchPaid()){state("Finish paid work before departure");return;}
        var destinations = civicTrip ? List.of(villageOrder.port()) : ports;
        if(destinations.isEmpty()){state("Register storage or fluid ports with Omni-Tool Link mode");return;}
        if(!civicTrip&&!portDimension.equals(level().dimension().location().toString())){state("Registered ports belong to another dimension · clear and register here");return;}
        if(operation==Mode.FETCH&&sample.isEmpty()&&demand.isEmpty()){state("Ready · waiting for an ingredient request");return;}
        var front=dock.getBlockPos().relative(dock.facing());
        if(!GolemOperator.ticking(level(), front)||!level().getBlockState(front).getCollisionShape(level(),front).isEmpty()){
            state("Front exit blocked · clear "+front.toShortString());return;
        }
        boolean charging=false, replaced=false;
        for(int n=0;n<destinations.size();n++){
            var port=destinations.get(Math.floorMod(cursor++,destinations.size()));
            if (!civicTrip && operation == Mode.DELIVER && level().isLoaded(port.pos()) && !port.current(level())) {
                replaced = true;
                continue;
            }
            if(!allowed(port.pos())||!port.pos().closerThan(dock.getBlockPos(),CopperlineConfig.mobileRange()))continue;
            long sourceRevision = table.revision();
            int deliverySlot=-1;
            ItemStack delivery=ItemStack.EMPTY;
            if(operation==Mode.DELIVER){
                var target = civicTrip ? civic.sample() : sample;
                if(target.isEmpty()){state("Choose a delivery item");return;}
                if(!level().getBlockState(port.pos()).is(GolemReach.STORAGE)&&ProjectTableEntity.at(level(),port.pos())==null)continue;
                if (!civicTrip && (!mayDeliver(port) || table == ProjectTableEntity.at(level(), port.pos()))) continue;
                for (int i = ProjectTableEntity.GRID; i < table.getContainerSize(); i++) {
                    var held = table.drawerPreview(i);
                    if (civicTrip ? !held.is(target.getItem()) : !ItemStack.isSameItemSameComponents(held, target)) continue;
                    var trial=table.withdrawAutomated(i,civicTrip ? Math.min(16, civic.remaining()) : 16,true);
                    var handler=level().getCapability(Capabilities.ItemHandler.BLOCK,port.pos(),port.face());
                    if(trial.isEmpty()||handler==null||net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(handler,trial,true).getCount()==trial.getCount())continue;
                    deliverySlot=i;delivery=trial;break;
                }
                if(deliverySlot<0)continue;
            }else if(operation==Mode.FETCH){
                var state=level().getBlockState(port.pos());
                if(!state.is(GolemReach.STORAGE)&&!state.is(GolemReach.CONVEYORS)&&ProjectTableEntity.at(level(),port.pos())==null)continue;
                var handler=level().getCapability(Capabilities.ItemHandler.BLOCK,port.pos(),port.face());if(handler==null)continue;
                var sourceTable=ProjectTableEntity.at(level(),port.pos());
                if(sourceTable==table)continue;
                boolean found=false;
                for(int i=0;i<Math.min(handler.getSlots(),4096);i++){
                    var trial=handler.extractItem(i,1,true);
                    if(wants(trial)&&(sourceTable==null||sourceTable.availableSupply(trial)>0)&&table.depositDrawer(-1,trial,true).isEmpty()){found=true;break;}
                }
                if(!found)continue;
            }else if(operation==Mode.GARDEN){
                if(dock instanceof GardenerGolemEntity gardener&&!gardener.canTravelForHarvest(table)){state("Harvest order satisfied or cleared");return;}
                if(!(level().getBlockEntity(port.pos()) instanceof GardenPotEntity pot)||!(pot.hasOutputs()||pot.ready()&&!pot.needsReplant()))continue;
            }else{
                if(!level().getBlockState(port.pos()).is(GolemReach.FLUID_SOURCES)||fluidLoad(port).isEmpty())continue;
            }
            if(charge()<reserve(port.pos())){charging=true;state("Charging · need "+reserve(port.pos())+" drive units for trip and return");continue;}
            if (deliverySlot >= 0) {
                if (table != table() || !permitted(table.getBlockPos())) continue;
                if (!civicTrip) {
                    var operator = level().getServer().getPlayerList().getPlayer(owner);
                    if (!enabled || mode != Mode.DELIVER || !mayDeliver(port)
                            || operator != null && !IntegrationContent.mayWorkAt(operator, level(), table.getBlockPos())
                            || !ItemStack.isSameItemSameComponents(delivery, sample)
                            || table.revision() != sourceRevision) continue;
                }
                var nowAvailable = table.withdrawAutomated(deliverySlot, delivery.getCount(), true);
                if (!ItemStack.matches(nowAvailable, delivery)) continue;
                cargo = table.withdrawAutomated(deliverySlot, delivery.getCount(), false);
                if (cargo.isEmpty()) continue;
                if (!civicTrip) returnTo = Port.link(level(), table.getBlockPos(), dock.facing());
            }
            launch(port, front, now);
            return;
        }
        if(charging)return;
        if (replaced) {state("Receiver changed or unverified · clear and relink ports");return;}
        state("Waiting · no registered port has the requested supply or space");
    }
    private boolean launch(Port port, BlockPos front, long now) {
        destination = port;
        trip = UUID.randomUUID();
        mobileId = UUID.randomUUID();
        var worker = MobileGolemContent.TYPE.get().create(level());
        if (worker != null) {
            worker.setUUID(mobileId);
            worker.bind(dock, trip);
            worker.moveTo(Vec3.atBottomCenterOf(front), dock.facing().toYRot(), 0);
            if (level().noCollision(worker) && level().addFreshEntity(worker)) {
                phase = Phase.OUTBOUND;
                startedAt = now;
                dock.setActiveBlockState(false);
                state("Travelling to " + port.pos().toShortString());
                touch();
                return true;
            }
        }
        unload();
        state("Front exit has no room");
        return false;
    }

    private boolean readyForOneTrip(ServerPlayer player, NextBatch next) {
        return mine(player) && dock.workerId().equals(next.worker()) && !dock.isRemoved() && !dock.dispatchPaid()
                && !dock.isPausedByRedstone() && !building() && !away() && !enabled && !villageAssigned()
                && mode == Mode.DELIVER && ports.size() == 1 && mayDeliver(next.port())
                && cargo.isEmpty() && fluid.isEmpty() && harvestCargo.isEmpty()
                && ItemStack.isSameItemSameComponents(sample, NextBatch.bricks()) && charge() >= reserve(next.port().pos());
    }

    /** Pay only after both live endpoints agree. No other trip, sample or user can supply this instruction. */
    boolean sendOnce(ServerPlayer player, ProjectTableEntity home, NextBatch next) {
        var port = next.port();
        var pos = port.pos();
        var level = level();
        var front = dock.getBlockPos().relative(dock.facing());
        if (player.level() != level || !GolemOperator.ticking(level, pos) || !GolemOperator.ticking(level, front)
                || !level.getBlockState(front).getCollisionShape(level, front).isEmpty()) return false;
        var store = StationEndpoint.storage(level, pos);
        if (store == null || store == home || store != level.getBlockEntity(pos)
                || !(store instanceof ProjectTableEntity || store instanceof net.minecraft.world.level.block.entity.BarrelBlockEntity)
                || !port.current(level) || !mayDeliver(port)) return false;
        var handler = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, port.face());
        if (handler == null || handler.getSlots() == 0) return false;
        var offer = NextBatch.bricks();
        long source = home.revision();
        long target = store instanceof ProjectTableEntity other ? other.revision() : 0;
        var left = store instanceof ProjectTableEntity other ? other.depositDrawer(-1, offer.copy(), true)
                : net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(handler, offer.copy(), true);
        if (!left.isEmpty() || !next.stillNeeded(player, home) || !readyForOneTrip(player, next)) return false;
        if (!permitted(home.getBlockPos()) || !Blueprints.access(player, home.getBlockPos())
                || !Blueprints.access(player, pos) || !Blueprints.access(player, dock.getBlockPos())
                || !home.canOpen(player) || table() != home || home.protectedUnits(offer) != next.floor()) return false;
        if (!port.current(level) || level.getBlockEntity(pos) != store || NextBatch.plainCount(store) != 0
                || store instanceof ProjectTableEntity other && other.getSlotsForFace(port.face()).length == 0) return false;
        for (int slot = ProjectTableEntity.GRID; slot < home.getContainerSize(); slot++) {
            if (!ItemStack.matches(offer, home.withdrawAutomated(slot, NextBatch.SIZE, true))) continue;
            if (home.revision() != source || !port.current(level) || level.getBlockEntity(pos) != store
                    || store instanceof ProjectTableEntity other && other.revision() != target) return false;
            cargo = home.withdrawAutomated(slot, NextBatch.SIZE, false);
            if (cargo.isEmpty()) return false;
            returnTo = Port.link(level, home.getBlockPos(), dock.facing());
            singleDelivery = true;
            if (launch(port, front, level.getGameTime())) return true;
            singleDelivery = false;
            touch();
            return false;
        }
        return false;
    }

    static int reserve(BlockPos from,BlockPos to){return 512+from.distManhattan(to)*160;}
    int reserve(BlockPos to){return reserve(dock.getBlockPos(),to);}
    boolean owns(MobileGolem worker){return away()&&worker.getUUID().equals(mobileId)&&Objects.equals(trip,worker.trip())&&dock.workerId().equals(worker.worker());}
    Vec3 home(){return Vec3.atBottomCenterOf(dock.getBlockPos().relative(dock.facing()));}
    public void recall(){if(away())returnHome("Recall · returning to dock");}
    void returnHome(String line){phase=Phase.RETURNING;state(line);touch();}
    boolean launchBuilder(BlockPos exit) {
        if (away()) return false;
        var worker = MobileGolemContent.TYPE.get().create(level());
        if (worker == null) return false;
        var token = UUID.randomUUID();
        worker.bind(dock, token);
        worker.moveTo(Vec3.atBottomCenterOf(exit), dock.facing().toYRot(), 0);
        if (!level().noCollision(worker) || !level().addFreshEntity(worker)) return false;
        mobileId = worker.getUUID();
        trip = token;
        phase = Phase.OUTBOUND;
        startedAt = level().getGameTime();
        dock.setActiveBlockState(false);
        touch();
        return true;
    }
    // Only explicit cancellation can reclaim an absent body. Any unloaded projection
    // must present its original trip and worker UUID again before making another move.
    boolean recallBuilder() {
        if (mobileId != null && level().getEntity(mobileId) instanceof MobileGolem mobile
                && owns(mobile) && mobile.isAlive() && !mobile.isNoAi() && phase != Phase.STRANDED) {
            recall();
            return false;
        }
        phase = Phase.DOCKED;
        mobileId = trip = null;
        state("Construction stopped · supplies recovered");
        touch();
        return true;
    }

    void dockBuilder(MobileGolem worker) {
        phase = Phase.DOCKED;
        mobileId = trip = null;
        worker.discard();
        state("Docked · winding Spring Cell");
        touch();
    }
    boolean routeTicking(MobileGolem worker) {
        if (dock instanceof ArtisanGolemEntity artisan && artisan.builder.active()) {
            var target = phase == Phase.OUTBOUND ? artisan.builder.target() : artisan.builder.exit();
            return target == null || GolemOperator.ticking(level(), target) && worker.buildMotion.nextStepTicking(level(), target);
        }
        // A saved port outside the registration radius is invalid even when its chunk
        // is absent. Turn back before probing it, then check the actual return route.
        if (phase == Phase.OUTBOUND && destination != null
                && !destination.pos().closerThan(dock.getBlockPos(), CopperlineConfig.mobileRange()))
            returnHome("Port out of range · returning with cargo safe");
        boolean outbound = phase == Phase.OUTBOUND && destination != null;
        var approach = outbound ? destination.pos().relative(destination.face()) : dock.getBlockPos().relative(dock.facing());
        if (!GolemOperator.ticking(level(), approach) || outbound && !GolemOperator.ticking(level(), destination.pos()))
            return false;
        boolean arrived = outbound
                ? worker.position().distanceToSqr(Vec3.atBottomCenterOf(approach)) < .64 && visiblePort(worker)
                : worker.position().distanceToSqr(home()) < .75;
        return arrived || worker.routeLoaded(level(), approach);
    }

    void step(MobileGolem worker){
        if(!owns(worker)){worker.discard();return;}
        // The trip already paid for its arrival. A full or protected drawer can take
        // arbitrarily long to reopen. Keep the same body and load without winding it down.
        if (waitingAtDrawer && phase == Phase.RETURNING && worker.position().distanceToSqr(home()) < .75) {
            redock(worker);
            return;
        }
        waitingAtDrawer = false;
        if (ROUTE_PAUSED.equals(status))
            state(phase == Phase.OUTBOUND ? "Route resumed" : "Returning to workstation");
        if(!DriveBattery.spend(fittings.getStackInSlot(0),2)){phase=Phase.STRANDED;worker.getNavigation().stop();worker.setDeltaMovement(Vec3.ZERO);state("Stranded · spring empty · fit an engine before departure");return;}
        dock.setChanged();
        if(charge()<512&&phase==Phase.OUTBOUND)returnHome("Return reserve low · returning to dock");
        if(phase==Phase.STRANDED){phase=Phase.RETURNING;touch();}
        if(phase==Phase.OUTBOUND&&(worker.tripTicks()>1000||worker.distanceToSqr(home())>Math.pow(CopperlineConfig.mobileRange()+4,2)))returnHome("Return reserve · returning to dock");
        if (dock instanceof ArtisanGolemEntity artisan && artisan.builder.active()) {
            artisan.builder.step(worker);
            if (level().getGameTime() % 20 == 0) dock.sendData();
            return;
        }
        if(phase==Phase.OUTBOUND&&destination!=null){
            if (villageOrder != null && villageDelivery() == null) {
                returnHome("Village order unavailable · returning with cargo safe");
                return;
            }
            boolean ordinaryDelivery = villageOrder == null && mode == Mode.DELIVER;
            if (ordinaryDelivery ? !mayDeliver(destination) : !allowed(destination.pos())) {
                returnHome("Port unavailable · returning with cargo safe");
                return;
            }
            var approach=destination.pos().relative(destination.face());
            if(worker.position().distanceToSqr(Vec3.atBottomCenterOf(approach))<.64&&visiblePort(worker)){
                visit();returnHome("Returning to workstation");return;
            }
            worker.route(approach);
        }else{
            if(worker.position().distanceToSqr(home())<.75){
                redock(worker);
                return;
            }
            worker.route(dock.getBlockPos().relative(dock.facing()));
        }
        if(worker.pathFailures()>=3){
            if(phase==Phase.OUTBOUND){returnHome(worker.pathBlocker()+" · returning to dock");worker.resetFailures();}
            else{worker.getNavigation().stop();state("Return blocked at "+worker.blockPosition().toShortString()+" · "+worker.pathBlocker());}
        }
        if(level().getGameTime()%20==0)dock.sendData();
        if(level().getGameTime()%20==0)worker.refreshEquipment(dock);
    }
    private void redock(MobileGolem worker) {
        if (cargo.isEmpty()) returnTo = null;
        waitingAtDrawer = !unload();
        if (waitingAtDrawer) {
            worker.getNavigation().stop();
            state("Docked · make room or restore original table access");
            return;
        }
        singleDelivery = false;
        phase = Phase.DOCKED;
        mobileId = trip = null;
        destination = null;
        nextCheck = level().getGameTime() + 40;
        state("Docked · charging and ready");
        worker.discard();
        touch();
    }

    private boolean visiblePort(MobileGolem worker){
        var end=Vec3.atCenterOf(destination.pos()).relative(destination.face(),.49);
        var hit=level().clip(new net.minecraft.world.level.ClipContext(worker.getEyePosition(),end,
                net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,worker));
        return hit.getType()==net.minecraft.world.phys.HitResult.Type.MISS||hit.getBlockPos().equals(destination.pos());
    }
    private void visit(){
        if(destination==null||!permitted(dock.getBlockPos())||!allowed(destination.pos()))return;
        var station = table();
        if (station == null || !permitted(station.getBlockPos())) return;
        if (!radio.isEmpty()) {
            var world = level();
            var pos = destination.pos();
            readings.put(WorkshopSurvey.glimpse(world, pos, world.getBlockState(pos)),
                    WorkshopSurvey.GOLEM_LIMIT, WorkshopSurvey.now(world));
        }
        Mode operation = villageOrder == null ? mode : Mode.DELIVER;
        var civic = villageDelivery();
        if (villageOrder != null && (civic == null || civic.remaining() < cargo.getCount() || !cargo.is(civic.sample().getItem())
                || !level().getBlockState(destination.pos()).is(net.minecraft.world.level.block.Blocks.BARREL))) return;
        if(operation==Mode.DELIVER&&!level().getBlockState(destination.pos()).is(GolemReach.STORAGE)&&ProjectTableEntity.at(level(),destination.pos())==null)return;
        if(operation==Mode.FLUID&&!level().getBlockState(destination.pos()).is(GolemReach.FLUID_SOURCES))return;
        if(operation==Mode.FETCH&&!level().getBlockState(destination.pos()).is(GolemReach.STORAGE)&&!level().getBlockState(destination.pos()).is(GolemReach.CONVEYORS)&&ProjectTableEntity.at(level(),destination.pos())==null)return;
        if(operation==Mode.GARDEN){
            var table=table();
            if(dock instanceof GardenerGolemEntity gardener&&table!=null&&charge()>=80&&level().getBlockEntity(destination.pos()) instanceof GardenPotEntity pot){
                var items=gardener.collectRemote(pot,table);
                if(!items.isEmpty()){DriveBattery.spend(fittings.getStackInSlot(0),80);harvestCargo.addAll(items);dock.beginStockCharge(table);}
            }
        }else if(operation==Mode.FLUID){
            var candidate=fluidLoad(destination);
            var source=level().getCapability(Capabilities.FluidHandler.BLOCK,destination.pos(),destination.face());
            if(source!=null&&!candidate.isEmpty())fluid=source.drain(candidate,IFluidHandler.FluidAction.EXECUTE);
        }else{
            var handler=level().getCapability(Capabilities.ItemHandler.BLOCK,destination.pos(),destination.face());if(handler==null)return;
            if(operation==Mode.DELIVER){
                if (villageOrder == null && ((!enabled && !singleDelivery) || !mayDeliver(destination)
                        || !ItemStack.isSameItemSameComponents(sample, cargo))) return;
                int before = cargo.getCount();
                if (singleDelivery) {
                    var operator = GolemOperator.at(level(), owner);
                    var store = StationEndpoint.storage(level(), destination.pos());
                    if (operator == null || store == null || store != level().getBlockEntity(destination.pos())
                            || !Blueprints.access(operator, destination.pos()) || !Blueprints.access(operator, dock.getBlockPos())
                            || returnTo == null || !returnTo.current(level()) || !Blueprints.access(operator, returnTo.pos())
                            || !permitted(returnTo.pos()) || !permitted(dock.getBlockPos())
                            || !ItemStack.isSameItemSameComponents(cargo, NextBatch.bricks())) return;
                    int missing = NextBatch.SIZE - (int) Math.min(NextBatch.SIZE, NextBatch.plainCount(store));
                    if (missing <= 0) return;
                    int give = Math.min(missing, before);
                    var rest = net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(handler, cargo.copyWithCount(give), false);
                    cargo.shrink(give - rest.getCount());
                } else cargo=net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(handler,cargo,false);
                if (villageOrder != null) VillageIndustry.delivered(level(), owner, villageOrder.id(), dock.workerId(),
                    dock.getBlockPos(), destination.pos(), before - cargo.getCount());
            }
            else if(cargo.isEmpty()){
                var table=table();if(table==null)return;
                var sourceTable=ProjectTableEntity.at(level(),destination.pos());
                for(int i=0;i<Math.min(4096,handler.getSlots());i++){
                    var trial=handler.extractItem(i,16,true);if(!wants(trial))continue;
                    // Side permissions are still resolved by the port. Existing protected stock cannot fund travel.
                    if(sourceTable!=null){
                        int available=(int)Math.min(16,sourceTable.availableSupply(trial));
                        if(available<=0)continue;
                        trial=handler.extractItem(i,Math.min(available,trial.getCount()),true);
                        if(trial.isEmpty())continue;
                    }
                    int fits=trial.getCount()-table.depositDrawer(-1,trial,true).getCount();
                    if(fits<=0)continue;
                    cargo=handler.extractItem(i,fits,false);break;
                }
            }
        }
        touch();
    }
    private net.neoforged.neoforge.fluids.capability.templates.FluidTank basin(){
        return dock instanceof ArtisanGolemEntity a?a.tank:dock instanceof ProcessGolemEntity p?p.tank:null;
    }
    private FluidStack fluidLoad(Port port){
        var tank=basin();var source=level().getCapability(Capabilities.FluidHandler.BLOCK,port.pos(),port.face());
        if(tank==null||source==null)return FluidStack.EMPTY;
        for(int i=0;i<Math.min(source.getTanks(),4096);i++){
            var held=source.getFluidInTank(i);
            if(held.isEmpty())continue;
            var drained=source.drain(held.copyWithAmount(Math.min(1000,held.getAmount())),IFluidHandler.FluidAction.SIMULATE);
            int fits=tank.fill(drained,IFluidHandler.FluidAction.SIMULATE);
            if(fits>0)return drained.copyWithAmount(fits);
        }
        return FluidStack.EMPTY;
    }
    private boolean unload(){
        if (cargo.isEmpty() && fluid.isEmpty() && harvestCargo.isEmpty()) return true;
        var table=table();
        if (!permitted(dock.getBlockPos()) || table != null && !permitted(table.getBlockPos())) return false;
        if (!cargo.isEmpty() && table != null) {
            if (returnTo != null) {
                if (!returnTo.pos().equals(table.getBlockPos()) || !returnTo.current(level())
                        || !permitted(returnTo.pos()) || !permitted(dock.getBlockPos())) return false;
                var operator = level().getServer().getPlayerList().getPlayer(owner);
                if (operator != null && (!IntegrationContent.mayWorkAt(operator, level(), returnTo.pos())
                        || !IntegrationContent.mayWorkAt(operator, level(), dock.getBlockPos()))) return false;
            }
            cargo = table.depositDrawer(-1, cargo, false);
            if (cargo.isEmpty()) returnTo = null;
            touch();
        }
        var tank=basin();if(!fluid.isEmpty()&&tank!=null){int filled=tank.fill(fluid,IFluidHandler.FluidAction.EXECUTE);fluid.shrink(filled);touch();}
        if(table!=null&&!harvestCargo.isEmpty()){
            var remainder = new ArrayList<ItemStack>();
            var delivered=new ArrayList<ItemStack>();
            int retained = 0;
            for (var item : harvestCargo) {
                var left = table.depositDrawer(-1, item, false);
                retained += item.getCount() - left.getCount();
                if(item.getCount()>left.getCount())delivered.add(item.copyWithCount(item.getCount()-left.getCount()));
                if (!left.isEmpty()) remainder.add(left);
            }
            VillageSchematics.produced(dock, "garden", retained);
            harvestCargo.clear();harvestCargo.addAll(remainder);
            if(retained>0){
                if(dock instanceof GardenerGolemEntity gardener)gardener.harvestDelivered(delivered,harvestCargo.isEmpty());
                dock.publishPaid(table);touch();
            }
        }
        return cargo.isEmpty()&&fluid.isEmpty()&&harvestCargo.isEmpty();
    }
    boolean hasHarvest(){return !harvestCargo.isEmpty();}
    List<ItemStack> harvestOutputs(){return harvestCargo.stream().map(ItemStack::copy).toList();}
    /** Packing revokes the old walking projection. Cargo and equipment remain with this one worker item. */
    void relocated(){waitingAtDrawer=false;singleDelivery=false;phase=Phase.DOCKED;mobileId=null;trip=null;destination=null;returnTo=null;villageOrder=null;nextCheck=0;enabled=false;status="Relocated · confirm ports before enabling";}
    void write(CompoundTag tag,HolderLookup.Provider regs){
        write(tag, regs, false);
    }
    void write(CompoundTag tag,HolderLookup.Provider regs,boolean clientPacket){
        if(empty())return;
        var t=new CompoundTag();t.put("Fittings",fittings.serializeNBT(regs));t.putBoolean("Enabled",enabled);t.putString("Mode",mode.name());t.putString("Phase",phase.name());t.putString("Status",status);t.putString("PortDimension",portDimension);t.putLong("Started",startedAt);
        if(owner!=null)t.putUUID("Owner",owner);if(mobileId!=null)t.putUUID("Mobile",mobileId);if(trip!=null)t.putUUID("Trip",trip);
        if (singleDelivery) t.putBoolean("SingleDelivery", true);
        if (waitingAtDrawer) t.putBoolean("WaitingAtDrawer", true);
        if (returnTo != null && !cargo.isEmpty()) t.put("ReturnTo", savePort(returnTo));
        if (villageOrder != null) {
            var order = savePort(villageOrder.port());
            order.putUUID("Id", villageOrder.id());
            t.put("VillageOrder", order);
        }
        if(!cargo.isEmpty())t.put("Cargo",cargo.save(regs));if(!sample.isEmpty())t.put("Sample",sample.save(regs));if(!fluid.isEmpty())t.put("Fluid",fluid.save(regs));
        if (!radio.isEmpty()) {
            if (clientPacket) t.putBoolean("RadioFitted", true);
            else { t.put("Radio", radio.save(regs)); t.put("Survey", readings.save()); }
        }
        var harvest=new ListTag();for(var item:harvestCargo)harvest.add(item.save(regs));t.put("HarvestCargo",harvest);
        var list=new ListTag();for(var port:ports)list.add(savePort(port));t.put("Ports",list);if(destination!=null)t.put("Destination",savePort(destination));tag.put("Mobility",t);
    }
    static CompoundTag savePort(Port p){var t=new CompoundTag();t.putLong("Pos",p.pos().asLong());t.putString("Face",p.face().getName());if(p.receiver()!=null)t.putUUID("Receiver",p.receiver());return t;}
    static Port readPort(CompoundTag t){var face=Direction.byName(t.getString("Face"));return new Port(BlockPos.of(t.getLong("Pos")),face==null?Direction.UP:face,t.hasUUID("Receiver")?t.getUUID("Receiver"):null);}
    void read(CompoundTag tag,HolderLookup.Provider regs){
        var t=tag.getCompound("Mobility");
        if(t.contains("Fittings"))fittings.deserializeNBT(regs,t.getCompound("Fittings"));else fittings.setSize(2);
        singleDelivery=t.getBoolean("SingleDelivery");
        waitingAtDrawer=t.getBoolean("WaitingAtDrawer");
        enabled=t.getBoolean("Enabled");
        try{mode=Mode.valueOf(t.getString("Mode"));phase=Phase.valueOf(t.getString("Phase"));}catch(IllegalArgumentException ignored){mode=Mode.FETCH;phase=Phase.DOCKED;}
        owner=t.hasUUID("Owner")?t.getUUID("Owner"):null;mobileId=t.hasUUID("Mobile")?t.getUUID("Mobile"):null;trip=t.hasUUID("Trip")?t.getUUID("Trip"):null;status=t.getString("Status");
        returnTo = t.contains("ReturnTo") ? readPort(t.getCompound("ReturnTo")) : null;
        var order = t.getCompound("VillageOrder");
        villageOrder = order.hasUUID("Id") ? new VillageOrder(order.getUUID("Id"), readPort(order)) : null;
        portDimension=t.getString("PortDimension");
        startedAt=t.contains("Started")?t.getLong("Started"):-1;
        cargo=ItemStack.parseOptional(regs,t.getCompound("Cargo"));sample=ItemStack.parseOptional(regs,t.getCompound("Sample"));fluid=FluidStack.parseOptional(regs,t.getCompound("Fluid"));
        clientRadioFitted=t.getBoolean("RadioFitted");
        radio=ItemStack.parseOptional(regs,t.getCompound("Radio"));readings.load(t.getCompound("Survey"),WorkshopSurvey.GOLEM_LIMIT);
        harvestCargo.clear();for(var item:t.getList("HarvestCargo",10)){var stack=ItemStack.parseOptional(regs,(CompoundTag)item);if(!stack.isEmpty())harvestCargo.add(stack);}
        ports.clear();for(var entry:t.getList("Ports",10))if(ports.size()<8)ports.add(readPort((CompoundTag)entry));destination=t.contains("Destination")?readPort(t.getCompound("Destination")):null;
    }
}
