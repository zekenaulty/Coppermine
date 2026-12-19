package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.items.SlotItemHandler;

/** Shares the refinery's process, engine rack, kiln bay and personal smelting controls between client and server. */
public final class AdvancedRefineryMenu extends AbstractContainerMenu implements StorageTransferMenu, StationPlayerMenu, StationNavigationMenu {
    public static final int PLANT=0,KILN=1,SMELT=2,ENGINE=3,FLUIDS=4,OVERFLOW=5,OPEN_GRID=6,EJECT_CORE=7;
    public static final int ENGINE_ENABLE=8,ENGINE_REVERSE=9,ENGINE_SLOWER=10,ENGINE_FASTER=11,
            ENGINE_EJECT=12,OPEN_TAB=16;
    public static final int SELECT_COBBLE_ROUTE=24;
    public static final int FILL_WATER=32,DRAIN_WATER=33,FILL_LAVA=34,DRAIN_LAVA=35,TOGGLE_BELT=36,OPEN_OVERFLOW=37;
    public static final int INSTALL_FLUID_TANK=50,INSTALL_FLUID_TANK_BULK=51,EJECT_FLUID_TANK=52,EXCHANGE_POOL_CONTAINER=53;
    private static final AdvancedRefineryEntity.CobbleRoute[] COBBLE_ROUTES=AdvancedRefineryEntity.CobbleRoute.values();
    private static final int RACKS=17,ENABLED=21,REVERSED=22,RPM=23,MIN_RPM=24,MAX_RPM=25,
            SHAFT=26,GENERATED=27,RATED_SU=28,LOAD_SU=30,BUDGET_SU=32,COORDINATOR=34,HEARTH=35,HEAT=36,MOBILE=37,GENERATOR=38,COBBLE_ROUTE=39,ACTIVE_MESH=40,
            BELT_RUNNING=41,BELT_EQUIPPED=42,IN_HUB=43,DEMAND=44,DATA_COUNT=45;
    public static final int OPEN_COORDINATOR=20,EJECT_HEARTH=21,OPEN_COMPANION=22,INSTALL_ENGINE=23,OPEN_COMPONENTS=28;
    public boolean coordinatorFitted(){return data.get(COORDINATOR)!=0;}
    /** The Mechanical Crafting Module is fitted: the Craft tab shows. */
    public boolean gridFitted(){return data.get(15)!=0;}
    private final AdvancedRefineryEntity plant;
    public final RefineryOverflow.View overflow=new RefineryOverflow.View();
    private final Player owner;
    private final TransferDock transferDock;
    private final StationPlayerInventory playerInventory;
    private final StationNavigationState navigation;
    private final BlockPos pos;
    private final ContainerData data;
    /** Synced by the navigation buttons so the engine view cannot shift-click into hidden trays. */
    public int view;
    public static final int MESHES=RefineryMesh.SLOTS,PLAYER_FIRST=MESHES,BAY_FIRST=PLAYER_FIRST+36,BAY_COLUMNS=8,
        TRAY_IN_FIRST=BAY_FIRST+AdvancedRefineryEntity.KILN_BAY,TRAY_OUT_FIRST=TRAY_IN_FIRST+AdvancedRefineryEntity.TRAY,
        SLOT_COUNT=TRAY_OUT_FIRST+AdvancedRefineryEntity.TRAY;
    /** Mesh slot spacing: every weave the refinery knows gets a slot. */
    public static int meshX(int i){int span=160/MESHES;return 12+span*i+(span-18)/2;}
    public AdvancedRefineryMenu(int id,Inventory inv,RegistryFriendlyByteBuf buf){this(id,inv,buf.readBlockPos(),null);view=buf.isReadable()?buf.readByte():PLANT;}
    public AdvancedRefineryMenu(int id,Inventory inv,AdvancedRefineryEntity be){this(id,inv,be.getBlockPos(),be);}
    private AdvancedRefineryMenu(int id,Inventory inv,BlockPos at,AdvancedRefineryEntity be){
        super(AdvancedWorksContent.PLANT_MENU.get(),id);pos=at;plant=be;owner=inv.player;
        var mesh=be==null?new net.neoforged.neoforge.items.ItemStackHandler(MESHES):be.meshes;
        for(int i=0;i<MESHES;i++){final int slot=i;addSlot(new SlotItemHandler(mesh,i,meshX(i),32){
            @Override public boolean mayPlace(ItemStack s){return be==null?RefineryMesh.of(s)==RefineryMesh.forSlot(slot):super.mayPlace(s);}
            @Override public boolean isActive(){return view==PLANT;}
        });}
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(StationPlayerInventory.playerSlot(inv,
            9+row*9+col,12+18*col,142+18*row,this::playerInventory));
        for(int col=0;col<9;col++)addSlot(StationPlayerInventory.playerSlot(inv,col,12+18*col,200,this::playerInventory));
        // The batch in the installed kiln: shown, never handled. Results return to the shared drawer or the tray.
        var bay=be==null?new net.neoforged.neoforge.items.ItemStackHandler(AdvancedRefineryEntity.KILN_BAY):be.kilnBay;
        for(int i=0;i<AdvancedRefineryEntity.KILN_BAY;i++)addSlot(new SlotItemHandler(bay,i,21+18*(i%BAY_COLUMNS),20+18*(i/BAY_COLUMNS)){
            @Override public boolean mayPlace(ItemStack s){return false;}
            @Override public boolean mayPickup(Player p){return false;}
            @Override public boolean isActive(){return view==KILN;}
        });
        var in=be==null?new net.neoforged.neoforge.items.ItemStackHandler(AdvancedRefineryEntity.TRAY):be.trayIn;
        var out=be==null?new net.neoforged.neoforge.items.ItemStackHandler(AdvancedRefineryEntity.TRAY):be.trayOut;
        for(int i=0;i<AdvancedRefineryEntity.TRAY;i++)addSlot(new SlotItemHandler(in,i,22+18*(i%3),24+18*(i/3)){
            @Override public boolean mayPlace(ItemStack s){return be==null||super.mayPlace(s);}
            @Override public boolean isActive(){return view==SMELT;}
        });
        for(int i=0;i<AdvancedRefineryEntity.TRAY;i++)addSlot(new SlotItemHandler(out,i,112+18*(i%3),24+18*(i/3)){
            @Override public boolean mayPlace(ItemStack s){return false;}
            @Override public boolean isActive(){return view==SMELT;}
        });
        data=be==null?new SimpleContainerData(DATA_COUNT):new ContainerData(){
            public int get(int i){
                if(i==BELT_RUNNING)return be.beltWorkshop()!=null&&be.beltWorkshop().running()?1:0;
                if(i==BELT_EQUIPPED)return be.beltWorkshop()!=null&&BeltContent.equipped(owner)==be.beltWorkshop().belt()?1:0;
                if(i==IN_HUB)return be.beltWorkshop()!=null&&HubContent.isHub(owner.level())?1:0;
                if(i==DEMAND)return be.beltWorkshop()!=null&&be.portableNeedsDrive()?1:0;
                if(i==ACTIVE_MESH)return be.activeMesh().ordinal();
                if(i==COBBLE_ROUTE)return be.cobbleRoute().ordinal();
                if(i==MOBILE)return be.portableKind();
                if(i==HEARTH)return be.hearth.empty()?0:1;
                if(i==GENERATOR)return be.generator.empty()?0:1;
                if(i==HEAT)return be.workshopHeat().ordinal();
                if(i==COORDINATOR)return be.table().hasModule(StationModule.COORDINATOR)?1:0;
                if(i>=RACKS&&i<RACKS+4)return be.engines.count(i-RACKS);
                if(i>=RATED_SU){
                    float su=i<BUDGET_SU?(i<LOAD_SU?be.engines.ratedCapacity():be.networkLoad()):be.networkBudget();
                    return Float.floatToIntBits(su)>>>((i%2)*16)&0xffff;
                }
                return switch(i){
                case ENABLED->be.engines.enabled()?1:0;case REVERSED->be.engines.reversed()?1:0;
                case RPM->be.engines.selectedRpm();case MIN_RPM->be.engines.minimumRpm();case MAX_RPM->be.engines.maximumRpm();
                case SHAFT->Math.round(be.operatingRpm());case GENERATED->Math.round(be.beltWorkshop()!=null?be.operatingRpm():be.getGeneratedSpeed());
                case 16->be.driveMultiplier();case 15->be.gridFitted()?1:0;case 14->be.trayStacks();case 13->be.andesiteEnabled?1:0;case 10->be.kilnStacks();case 11->be.kilnItems();case 12->be.kilnProgress();case 0->be.water.getFluidAmount();case 1->be.lava.getFluidAmount();case 2->Math.round(Math.abs(be.operatingRpm()));case 3->be.cobbleEnabled?1:0;case 4->be.deepslateEnabled?1:0;case 5->be.refiningEnabled?1:0;case 6->be.heatTicks();case 7->be.table().drawerSlots();case 8->be.isOverStressed()?1:0;default->be.redstonePaused()?1:0;};}
            public void set(int i,int v){}public int getCount(){return DATA_COUNT;}
        };addDataSlots(data);
        transferDock=new TransferDock(this,inv.player,()->plant==null?null:StorageTransfer.table(plant.table()),
            ()->plant!=null&&!plant.isRemoved(),186);
        addSlot(transferDock.slot());addDataSlots(transferDock.data());
        playerInventory=new StationPlayerInventory(this,inv,PLAYER_FIRST,
            new StationPlayerInventory.Layout(186,12,142,200,92),
            ()->plant==null?ItemStack.EMPTY:plant.table().portableBelt(),this::storeInInputs);
        for(var slot:playerInventory.slots())addSlot(slot);
        addDataSlots(playerInventory.data());
        navigation=StationNavigationState.forTable(this,owner,()->plant==null?null:plant.table(),
            ()->switch(view){case ENGINE->StationNavigationState.Destination.ENGINES;
                case FLUIDS->StationNavigationState.Destination.FLUIDS;
                case KILN,SMELT->StationNavigationState.Destination.SMELT;default->StationNavigationState.Destination.REFINE;},
            destination->{
                int next=switch(destination){case REFINE->PLANT;case SMELT->SMELT;case FLUIDS->FLUIDS;case ENGINES->ENGINE;default->-1;};
                if(next<0)return false;view=next;return true;
            });
        addDataSlots(navigation.data());
        // Rail navigation changes a view without reopening the menu. Keep active slots synchronized too.
        addDataSlot(new DataSlot(){public int get(){return view;}public void set(int value){view=Math.clamp(value,PLANT,OVERFLOW);}});
    }
    public boolean hearthFitted(){return data.get(HEARTH)!=0;}
    public boolean generatorFitted(){return data.get(GENERATOR)!=0;}
    public boolean mobile(){return data.get(MOBILE)!=0;}
    public boolean beltWorkshop(){return data.get(MOBILE)==2;}
    public boolean beltRunning(){return data.get(BELT_RUNNING)!=0;}
    public boolean beltEquipped(){return data.get(BELT_EQUIPPED)!=0;}
    public boolean inHub(){return data.get(IN_HUB)!=0;}
    public boolean needsDrive(){return data.get(DEMAND)!=0;}
    /** Only the authoritative menu can identify its shared table for an inventory return visit. */
    ProjectTableEntity inventoryReturnTarget(){return plant==null?null:plant.table();}
    public AdvancedRefineryEntity.CobbleRoute cobbleRoute(){
        int ordinal=data.get(COBBLE_ROUTE);
        return ordinal>=0&&ordinal<COBBLE_ROUTES.length?COBBLE_ROUTES[ordinal]:AdvancedRefineryEntity.CobbleRoute.GRAVEL_CRUSH;
    }
    public RefineryMesh activeMesh(){
        int ordinal=data.get(ACTIVE_MESH);var kinds=RefineryMesh.values();
        return ordinal>=0&&ordinal<kinds.length?kinds[ordinal]:RefineryMesh.NONE;
    }
    public static int routeButton(AdvancedRefineryEntity.CobbleRoute route){return SELECT_COBBLE_ROUTE+route.ordinal();}
    public com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel heatLevel(){var values=com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel.values();return values[Math.clamp(data.get(HEAT),0,values.length-1)];}
    public int value(int i){return data.get(i);}
    public int engineCount(int tier){return data.get(RACKS+tier);}
    public boolean enginesEnabled(){return data.get(ENABLED)!=0;}
    public boolean enginesReversed(){return data.get(REVERSED)!=0;}
    public int engineRpm(){return data.get(RPM);}
    public int minimumRpm(){return data.get(MIN_RPM);}
    public int maximumRpm(){return data.get(MAX_RPM);}
    public int shaftRpm(){return (short)data.get(SHAFT);}
    public int generatedRpm(){return (short)data.get(GENERATED);}
    // Vanilla transports menu data as signed shorts. Keep the complete Create float, including large networks.
    private float stress(int i){return Float.intBitsToFloat((data.get(i)&0xffff)|(data.get(i+1)<<16));}
    public float ratedCapacity(){return stress(RATED_SU);}
    public float networkLoad(){return stress(LOAD_SU);}
    public float networkBudget(){return stress(BUDGET_SU);}
    @Override public boolean stillValid(Player p){return p==owner&&(plant==null?p.level().isClientSide:plant.accessibleTo(p));}
    @Override public StationNavigationState navigation(){return navigation;}
    @Override public TransferDock transferDock(){return transferDock;}
    @Override public StationPlayerInventory playerInventory(){return playerInventory;}
    @Override public void sendAllDataToRemote(){super.sendAllDataToRemote();playerInventory.sendCounts(true);}
    @Override public void broadcastChanges(){transferDock.refresh();playerInventory.refresh();super.broadcastChanges();playerInventory.sendCounts(false);
        if(plant!=null&&owner instanceof ServerPlayer sp&&sp.containerMenu==this)
            overflow.update(sp,containerId,plant.overflowView());
    }
    @Override public void removed(Player player){super.removed(player);if(!player.level().isClientSide)clearContainer(player,transferDock.items());}
    @Override public boolean clickMenuButton(Player p,int button){
        if(StationNavigationState.handles(button))return navigation.click(p,button);
        if(StationPlayerInventory.handlesAction(button))return playerInventory.click(p,button);
        if(TransferDock.handles(button))return transferDock.click(p,button);
        if(!(p instanceof ServerPlayer sp)||!stillValid(p)||p.containerMenu!=this||!sp.isAlive()||sp.isSpectator())return false;
        if(button==INSTALL_ENGINE){
            if(!canInstallEngine()||!sp.inventoryMenu.getCarried().isEmpty()
                    ||!mobile()&&!IntegrationContent.mayModify(sp,pos,InteractionHand.MAIN_HAND))return false;
            var mill=getCarried();
            if(!plant.installEngine(mill))return false;
            setCarried(mill.copyWithCount(mill.getCount()-1));
            broadcastChanges();
            return true;
        }
        if(button==INSTALL_FLUID_TANK||button==INSTALL_FLUID_TANK_BULK){
            if(view!=FLUIDS||!canInstallFluidTank()||!sp.inventoryMenu.getCarried().isEmpty()
                    ||!mobile()&&!IntegrationContent.mayModify(sp,pos,InteractionHand.MAIN_HAND))return false;
            var carried=getCarried();
            int used=RefineryComponents.install(plant.table(),sp,carried,button==INSTALL_FLUID_TANK_BULK);
            if(used<=0)return false;
            setCarried(carried.copyWithCount(carried.getCount()-used));
            broadcastChanges();
            return true;
        }
        if(button==EXCHANGE_POOL_CONTAINER){
            if(view!=FLUIDS||!sp.inventoryMenu.getCarried().isEmpty()
                    ||!mobile()&&!IntegrationContent.mayModify(sp,pos,InteractionHand.MAIN_HAND))return false;
            return exchangePoolContainer(sp);
        }
        if(button>=FILL_WATER&&button<=DRAIN_LAVA){
            if(view!=FLUIDS||!sp.inventoryMenu.getCarried().isEmpty()
                    ||!mobile()&&!IntegrationContent.mayModify(sp,pos,InteractionHand.MAIN_HAND))return false;
            return exchangeBucket(sp,button);
        }
        if(!getCarried().isEmpty())return false;
        // Trays and Kiln are views, like the common rail. Inspection does not need machine-edit permission.
        if(button>=OPEN_TAB&&button<=OPEN_TAB+ENGINE){
            if(!sp.inventoryMenu.getCarried().isEmpty())return false;
            view=button-OPEN_TAB;broadcastChanges();return true;
        }
        if(button==OPEN_OVERFLOW&&view==PLANT){
            view=OVERFLOW;broadcastChanges();return true;
        }
        if(button==OPEN_COMPONENTS){
            if(!sp.inventoryMenu.getCarried().isEmpty())return false;
            return StationComponentsMenu.open(sp,plant.table());
        }
        if(!mobile()&&!IntegrationContent.mayModify(sp,pos,InteractionHand.MAIN_HAND))return false;
        var mode=RefineryOverflow.Mode.button(button);
        if(mode!=null){
            if(view!=OVERFLOW||!plant.setOverflow(mode))return false;
            broadcastChanges();return true;
        }
        if(button==TOGGLE_BELT){
            if(view!=FLUIDS||plant.beltWorkshop()==null)return false;
            plant.beltWorkshop().toggleRunning();broadcastChanges();return true;
        }
        if(button==EJECT_FLUID_TANK){
            if(view!=FLUIDS)return false;
            String blocked=plant.fluids.tankEjectBlockReason();
            if(blocked!=null){sp.displayClientMessage(net.minecraft.network.chat.Component.literal(blocked),true);return false;}
            var out=plant.fluids.ejectTank();
            if(out.isEmpty())return false;
            sp.getInventory().placeItemBackInInventory(out);
            broadcastChanges();return true;
        }
        if(button>=SELECT_COBBLE_ROUTE&&button<SELECT_COBBLE_ROUTE+COBBLE_ROUTES.length){
            if(view!=PLANT||!plant.setCobbleRoute(COBBLE_ROUTES[button-SELECT_COBBLE_ROUTE]))return false;
            broadcastChanges();return true;
        }
        if(button==OPEN_COMPANION&&mobile()){plant.openPortableControls(sp);return true;}
        if(button==EJECT_HEARTH){
            // One button returns the hearth first, then the generator.
            if(view!=PLANT||plant.hearth.empty()&&plant.generator.empty())return false;
            // A hearth holding ThermoCells stays; Components ejects the cells first.
            var out=plant.hearth.empty()||!plant.thermalCells.empty()?plant.generator.remove():plant.hearth.remove();
            if(out.isEmpty())return false;
            sp.getInventory().placeItemBackInInventory(out);broadcastChanges();return true;
        }
        if(button==OPEN_COORDINATOR)return !mobile()&&CoordinatorContent.open(sp,plant.table());
        if(button>=ENGINE_ENABLE&&button<OPEN_TAB){
            if(view!=ENGINE)return false;
            if(button>=ENGINE_EJECT){
                var removed=plant.removeEngine(button-ENGINE_EJECT);
                if(removed.isEmpty())return false;
                sp.getInventory().placeItemBackInInventory(removed);
            }else{
                var rack=plant.engines;
                int rpm=rack.selectedRpm();
                if(button==ENGINE_SLOWER)rpm=Math.max(rack.minimumRpm(),rpm/2);
                if(button==ENGINE_FASTER)rpm=Math.min(rack.maximumRpm(),rpm*2);
                plant.setEngineControls(button==ENGINE_ENABLE?!rack.enabled():rack.enabled(),
                        button==ENGINE_REVERSE?!rack.reversed():rack.reversed(),rpm);
            }
            broadcastChanges();return true;
        }
        if(button==0){sp.openMenu(plant.table(),pos);return true;}
        if(button==OPEN_GRID){if(plant.gridFitted())GridCraftingContent.open(sp,plant);return true;}
        if(button==EJECT_CORE){
            for(int i=AdvancedWorksContent.COG_CORES.size()-1;i>=0;i--){
                var ejected=plant.removeCogCoreTier(i);
                if(ejected.isEmpty())continue;
                sp.getInventory().placeItemBackInInventory(ejected);break;
            }
            broadcastChanges();return true;
        }
        if(button==4){if(mobile())return false;if(plant.canResetMachine())plant.resetMachine(sp);else sp.displayClientMessage(net.minecraft.network.chat.Component.literal("Empty the drawer and smelting tray, finish pending work and drain both reservoirs before resetting. Fitted parts are returned."),true);broadcastChanges();return true;}
        if((button<1||button>3)&&button!=5)return false;plant.control(button);broadcastChanges();return true;
    }
    /** A button addresses one tank and direction. A delayed second click cannot reverse the first. */
    public boolean canInstallEngine(){
        int tier=RefineryEngines.tier(getCarried());
        return view==ENGINE&&!getCarried().isEmpty()&&tier>=0&&engineCount(tier)<RefineryEngines.LIMIT;
    }
    public int installedFluidTanks(){return plant!=null?plant.fluids.installedTanks():overflow.data().getInt("FluidTanks");}
    public int poolUsedVolume(){return plant!=null?plant.fluids.usedVolume():overflow.data().contains("PoolUsed")?overflow.data().getInt("PoolUsed"):value(0)+value(1);}
    public int poolTotalCapacity(){return plant!=null?plant.fluids.totalCapacity():overflow.data().contains("PoolCapacity")?overflow.data().getInt("PoolCapacity"):RefineryFluidPool.BASE_CAPACITY;}
    public int poolUsedTypes(){return plant!=null?plant.fluids.usedDistinctTypes():overflow.data().contains("TypesUsed")?overflow.data().getInt("TypesUsed"):(value(0)>0?1:0)+(value(1)>0?1:0);}
    public int poolMaxTypes(){return plant!=null?plant.fluids.maxDistinctTypes():overflow.data().contains("MaxTypes")?overflow.data().getInt("MaxTypes"):RefineryFluidPool.BASE_TYPES;}
    public int waterAmount(){return plant!=null?plant.water.getFluidAmount():overflow.data().contains("PoolWater")?overflow.data().getInt("PoolWater"):value(0);}
    public int lavaAmount(){return plant!=null?plant.lava.getFluidAmount():overflow.data().contains("PoolLava")?overflow.data().getInt("PoolLava"):value(1);}
    public boolean fluidToolmakingFitted(){return plant!=null?plant.table().hasModule(StationModule.TOOLMAKING):overflow.data().getBoolean("FluidToolmaking");}
    public boolean canInstallFluidTank(){
        return view==FLUIDS&&fluidToolmakingFitted()&&RefineryFluidPool.isTankItem(getCarried())
            &&installedFluidTanks()<RefineryFluidPool.MAX_TANKS;
    }
    public boolean canEjectFluidTank(){
        return view==FLUIDS&&getCarried().isEmpty()&&installedFluidTanks()>0
            &&(plant!=null?plant.fluids.tankEjectBlockReason()==null:!overflow.data().contains("TankEjectBlock"));
    }
    public boolean canExchangePoolContainer(){
        if(view!=FLUIDS||getCarried().isEmpty())return false;
        var cursor=getCarried();
        if(cursor.getCount()>1&&owner.getInventory().getFreeSlot()<0)return false;
        return cursor.copyWithCount(1).getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.ITEM)!=null;
    }
    public boolean canExchangeBucket(int action){
        if(view!=FLUIDS||action<FILL_WATER||action>DRAIN_LAVA)return false;
        boolean water=action==FILL_WATER||action==DRAIN_WATER;
        int amount=water?waterAmount():lavaAmount();
        var cursor=getCarried();
        if(action==DRAIN_WATER||action==DRAIN_LAVA)
            return cursor.is(Items.BUCKET)&&amount>=1000&&(cursor.getCount()==1||owner.getInventory().getFreeSlot()>=0);
        if(!cursor.is(water?Items.WATER_BUCKET:Items.LAVA_BUCKET)||cursor.getCount()!=1)return false;
        if(installedFluidTanks()<=0){
            int capacity=water?AdvancedRefineryEntity.OPERATING:AdvancedRefineryEntity.LAVA_CAPACITY;
            return capacity-amount>=1000;
        }
        boolean alreadyPresent=amount>0;
        if(!alreadyPresent&&poolUsedTypes()>=poolMaxTypes())return false;
        return poolTotalCapacity()-poolUsedVolume()>=1000;
    }
    private boolean exchangePoolContainer(ServerPlayer player){
        if(!canExchangePoolContainer())return false;
        var cursor=getCarried();
        int free=player.getInventory().getFreeSlot();
        var single=cursor.copyWithCount(1);
        var result=FluidUtil.tryEmptyContainer(single,plant.fluids,Integer.MAX_VALUE,player,true);
        if(!result.isSuccess())result=FluidUtil.tryFillContainer(single,plant.fluids,Integer.MAX_VALUE,player,true);
        if(!result.isSuccess())return false;
        if(cursor.getCount()==1)setCarried(result.getResult());
        else{
            cursor.shrink(1);
            player.getInventory().setItem(free,result.getResult());
            player.getInventory().setChanged();
        }
        broadcastChanges();return true;
    }
    private boolean exchangeBucket(ServerPlayer player,int action){
        if(!canExchangeBucket(action))return false;
        var tank=action==FILL_WATER||action==DRAIN_WATER?plant.water:plant.lava;
        var cursor=getCarried();
        int free=player.getInventory().getFreeSlot();
        var result=cursor.is(Items.BUCKET)
            ?FluidUtil.tryFillContainer(cursor.copyWithCount(1),tank,1000,player,true)
            :FluidUtil.tryEmptyContainer(cursor,tank,1000,player,true);
        if(!result.isSuccess())return false;
        if(cursor.getCount()==1)setCarried(result.getResult());
        else{
            cursor.shrink(1);
            player.getInventory().setItem(free,result.getResult());
            player.getInventory().setChanged();
        }
        broadcastChanges();return true;
    }
    @Override public void clicked(int index,int button,ClickType type,Player player){
        if(!stillValid(player)||player instanceof ServerPlayer&&player.containerMenu!=this||index>=slots.size()
                ||index>=0&&!getSlot(index).isActive())return;
        if(playerInventory.clicked(index,button,type,player))return;
        super.clicked(index,button,type,player);
    }
    @Override public boolean canDragTo(Slot slot){return slot.isActive()&&super.canDragTo(slot);}
    @Override public boolean canTakeItemForPickAll(ItemStack stack,Slot slot){
        return slot.isActive()&&super.canTakeItemForPickAll(stack,slot);
    }
    /** The selected machine view alone owns shift transfers; hidden trays and meshes are never destinations. */
    private boolean storeInInputs(ItemStack stack){
        if(view==PLANT&&RefineryMesh.of(stack)!=RefineryMesh.NONE)return moveItemStackTo(stack,0,MESHES,false);
        return view==SMELT&&moveItemStackTo(stack,TRAY_IN_FIRST,TRAY_OUT_FIRST,false);
    }
    @Override public ItemStack quickMoveStack(Player p,int index){
        if(!(p instanceof ServerPlayer)||p.containerMenu!=this||!stillValid(p)||index<0||index>=slots.size()
                ||!getSlot(index).isActive())return ItemStack.EMPTY;
        if(playerInventory.handlesQuickMove(index))
            return playerInventory.quickMove(p,index,s->moveItemStackTo(s,PLAYER_FIRST,BAY_FIRST,true));
        if(!getSlot(index).mayPickup(p))return ItemStack.EMPTY;
        if(index==transferDock.slotIndex())return transferDock.quickMoveOut(p,s->moveItemStackTo(s,PLAYER_FIRST,BAY_FIRST,true));
        if(index>=SLOT_COUNT||index>=BAY_FIRST&&index<TRAY_IN_FIRST)return ItemStack.EMPTY;
        var slot=slots.get(index);var s=slot.getItem();if(s.isEmpty())return ItemStack.EMPTY;var copy=s.copy();
        boolean moved;
        if(playerInventory.showingBelt())moved=playerInventory.moveToBelt(s);
        else if(index<PLAYER_FIRST||index>=TRAY_IN_FIRST)moved=moveItemStackTo(s,PLAYER_FIRST,BAY_FIRST,true);
        else moved=storeInInputs(s);
        if(!moved)return ItemStack.EMPTY;
        if(s.isEmpty())slot.setByPlayer(ItemStack.EMPTY);else slot.setChanged();
        slot.onTake(p,s);return copy;
    }
}
