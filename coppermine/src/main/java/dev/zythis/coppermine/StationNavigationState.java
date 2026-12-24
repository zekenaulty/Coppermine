package dev.zythis.coppermine;

import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;

/**
 * One navigation model for every view of a station. The server supplies both capabilities and the selected view;
 * a client asks for a destination, never a different block address or belt. Negative actions stay separate from
 * ordinary machine buttons, Transfer, and the Equipment bench's positive quoted purchase actions.
 */
public final class StationNavigationState {
    private static final int ACTION_BASE=-128;
    public enum Destination {
        WORKBENCH("workbench","Workbench","Craft by hand, pin a recipe and manage this station's supplies."),
        SUPPLIES("supplies","Supplies","Browse the belt's stored items. Left-click takes a stack; right-click takes half."),
        BELT_SETTINGS("belt_controls","Belt","Adjust collection filters, nearby pickup and the fitted refinery's power and fluids."),
        COMPANION("companion","Companion","Open this companion's modes, fittings and separate cargo bay."),
        RESERVES("reserves","Reserves","Keep whole stacks available for the player while automated work uses the remaining supplies."),
        REFINE("refine","Refine","Install meshes and choose the refinery's production lanes."),
        SMELT("smelt","Smelt","Use the furnace trays and inspect the shared kiln batch."),
        FLUIDS("fluids","Fluids","Fill or drain this station's fluid storage with buckets and other containers."),
        ENGINES("engines","Engines","Set the refinery gearbox and inspect its stress load and capacity."),
        PRODUCTION("production","Production","Manage stock targets and orders for this station's crew."),
        EQUIPMENT("equipment","Equipment","Repair equipment and fit upgrades. A Toolmaking Module enables advanced work."),
        GRID("grid","Craft grid","Use the fitted mechanical crafters for larger recipes."),
        ROUTING("routing","Item sides","Choose where this station accepts supplies and releases products."),
        GOLEMS("golems","Golems","Dock workers, install pots and request finished goods."),
        COMPONENTS("components","Components","Install, inspect and eject station modules, storage expansions, drive cores and subsystems."),
        CHANNELS("channels","Channels","See the sixteen redstone channels on each face's conduit network and label them.");

        private final String key,label,help;
        Destination(String key,String label,String help){this.key=key;this.label=label;this.help=help;}
        public String key(){return key;}
        public String label(){return label;}
        public String help(){return help;}
        public int action(){return ACTION_BASE+ordinal();}
        private int bit(){return 1<<ordinal();}
    }
    private static final Destination[] DESTINATIONS=Destination.values();
    private final AbstractContainerMenu menu;
    private final Player owner;
    private final Supplier<ProjectTableEntity> table;
    private final Supplier<ItemStack> belt;
    private final Supplier<Destination> selected;
    private final Predicate<Destination> local;
    private final int[] mirror={0,-1}; // No view until the server names one.
    private final ContainerData data=new ContainerData(){
        @Override public int get(int i){
            if(!(owner instanceof ServerPlayer))return mirror[i];
            return i==0?capabilities():selected.get().ordinal();
        }
        @Override public void set(int i,int value){mirror[i]=value;}
        @Override public int getCount(){return 2;}
    };

    StationNavigationState(AbstractContainerMenu menu,Player owner,Supplier<ProjectTableEntity> table,
                           Supplier<ItemStack> belt,Supplier<Destination> selected,Predicate<Destination> local){
        this.menu=menu;this.owner=owner;this.table=table;this.belt=belt;this.selected=selected;this.local=local;
    }
    static StationNavigationState forTable(AbstractContainerMenu menu,Player owner,Supplier<ProjectTableEntity> table,
                                            Supplier<Destination> selected,Predicate<Destination> local){
        return new StationNavigationState(menu,owner,table,()->{
            var host=table.get();return host==null?ItemStack.EMPTY:host.portableBelt();
        },selected,local);
    }
    public ContainerData data(){return data;}
    public int availableMask(){return data.get(0);}
    public boolean available(Destination destination){return destination!=null&&(availableMask()&destination.bit())!=0;}
    public Destination current(){return DESTINATIONS[Math.clamp(data.get(1),0,DESTINATIONS.length-1)];}
    /** False on a client until the server has said which view is open; {@link #current} reads Workbench until then. */
    public boolean known(){return data.get(1)>=0;}
    /** Where the Station tab leads: the last task used, or a default if this station doesn't have it (#546). */
    public Destination task(Destination last){
        if(available(last))return last;
        return (current()==Destination.FLUIDS||current()==Destination.ENGINES)&&available(Destination.REFINE)
            ?Destination.REFINE:Destination.WORKBENCH;
    }
    public static boolean handles(int action){return action>=ACTION_BASE&&action<ACTION_BASE+DESTINATIONS.length;}

    private int capabilities(){
        var host=table.get();var item=belt.get();
        boolean workshop=host!=null&&!host.isRemoved();
        if(workshop&&host.dockedArtisan()!=null)
            return Destination.WORKBENCH.bit()|Destination.GOLEMS.bit();
        var refinery=workshop?refinery(host):null;
        int mask=0;
        if(workshop){
            // Channels opens on a belt or companion too, to set controls up; nothing is driven or operated there (#213).
            mask|=Destination.WORKBENCH.bit()|Destination.RESERVES.bit()|Destination.EQUIPMENT.bit()|Destination.COMPONENTS.bit()|Destination.CHANNELS.bit();
            if(!host.portable()){
                mask|=Destination.ROUTING.bit();
                if(host.hasModule(StationModule.COORDINATOR))mask|=Destination.PRODUCTION.bit();
            }else if(item.isEmpty())mask|=Destination.COMPANION.bit();
            else if(host.docks()!=null&&host.docks().valid(owner)){
                mask|=Destination.GOLEMS.bit();
                if(host.hasModule(StationModule.COORDINATOR))mask|=Destination.PRODUCTION.bit();
            }
            if(refinery!=null){
                mask|=Destination.REFINE.bit()|Destination.SMELT.bit()|Destination.FLUIDS.bit()|Destination.ENGINES.bit();
                if(host.hasModule(StationModule.MECHANICAL_CRAFTING))mask|=Destination.GRID.bit();
            }else if(host.fluids.expanded())mask|=Destination.FLUIDS.bit();
        }else if(!item.isEmpty())mask|=Destination.SUPPLIES.bit();
        if(!item.isEmpty()&&(BeltContent.fittedMagnetTier(item)>0||refinery!=null))
            mask|=Destination.BELT_SETTINGS.bit();
        return mask;
    }
    static AdvancedRefineryEntity refinery(ProjectTableEntity host){
        if(host==null)return null;
        if(host.owningRefinery()!=null)return host.owningRefinery();
        if(host.portable())return host.portableRefinery();
        return host.getLevel()!=null&&host.getLevel().getBlockEntity(host.getBlockPos()) instanceof AdvancedRefineryEntity plant
            &&plant.table()==host?plant:null;
    }

    public boolean click(Player player,int action){
        if(!handles(action)||player!=owner||!(player instanceof ServerPlayer server)||server.containerMenu!=menu
                ||!server.isAlive()||server.isSpectator()||!menu.stillValid(server)
                ||!menu.getCarried().isEmpty()||!server.inventoryMenu.getCarried().isEmpty())return false;
        var destination=DESTINATIONS[action-ACTION_BASE];
        if(!available(destination))return false;
        if(local.test(destination)){menu.broadcastChanges();return true;}
        var host=table.get();
        if(host==null||host.isRemoved()||!host.stillValid(server)||!host.canOpen(server))return false;
        var refinery=refinery(host);
        switch(destination){
            case WORKBENCH -> server.openMenu(host,host.getBlockPos());
            case RESERVES -> DrawerReserveMenu.open(server,host);
            case EQUIPMENT -> ToolmakingContent.open(server,host);
            case COMPONENTS -> StationComponentsMenu.open(server,host);
            case CHANNELS -> {return StationChannelsMenu.open(server,host);}
            case BELT_SETTINGS,COMPANION -> host.openPortableControls(server);
            case REFINE,SMELT,FLUIDS,ENGINES -> {
                if(refinery==null&&destination==Destination.FLUIDS)return StationFluidsMenu.open(server,host);
                if(refinery==null)return false;
                AdvancedWorksContent.openPlant(server,refinery,switch(destination){
                    case REFINE->AdvancedRefineryMenu.PLANT;case SMELT->AdvancedRefineryMenu.SMELT;
                    case FLUIDS->AdvancedRefineryMenu.FLUIDS;
                    default->AdvancedRefineryMenu.ENGINE;
                });
            }
            case GRID -> {
                if(refinery==null||!refinery.gridFitted())return false;
                GridCraftingContent.open(server,refinery);
            }
            case PRODUCTION -> {return CoordinatorContent.open(server,host);}
            case GOLEMS -> {return BeltDockMenu.open(server,host.dockedArtisan()!=null?host.dockedArtisan().docks:host.docks(),-1);}
            case ROUTING -> {
                server.openMenu(host,host.getBlockPos());
                if(!(server.containerMenu instanceof ProjectTableMenu workbench))return false;
                return workbench.clickMenuButton(server,ProjectTableMenu.SIDES);
            }
            default -> {return false;}
        }
        return server.containerMenu!=menu;
    }
}
