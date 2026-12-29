package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntSupplier;
import dev.zythis.coppermine.MachineItemSides.Face;
import dev.zythis.coppermine.ProjectTableEntity.PortMode;

/** Physical storage belongs to the block. Each viewer has a private preview, cursor and synced pattern mirror. */
public final class ProjectTableMenu extends StationInventoryMenu implements BeltSupplyMenu, StorageTransferMenu, StationNavigationMenu {
    // Includes the scrollbar gutter, so the Transfer and worn gear slots share one column.
    public static final StationPlayerInventory.Layout LAYOUT = new StationPlayerInventory.Layout(184, 8, 158, 216, 92);
    private static final int DRAWER = 10, PLAYER = 37, END_PLAYER = 73;
    private static final int EXTRA_DRAWER = 82, PAGE = ProjectTableEntity.PAGE;
    static final int MAX_DRAWER = PAGE * ProjectTableEntity.maxPages();
    /** Stable read-only network mirror address, independent of later appended controls. */
    public static final int BUFFER_MIRROR=EXTRA_DRAWER+MAX_DRAWER-PAGE;
    /** Alt-click (#243) puts the clicked ingredient into the crafting grid: add the clicked menu slot's index. */
    public static final int TO_GRID=1<<16, TO_GRID_ONE=1<<17;
    /** Ctrl+Shift-click (#243) sends a grid square to the inventory Shift does not: add the square, 0 to 8. */
    public static final int GRID_TO_OTHER=256;
    @Override public boolean beltPlayerSlot(int index){return beltWorkshop() && index>=PLAYER && index<END_PLAYER;}
    public static final int SELECT_DRAWER_PAGE = 1024; // Above side, sort and transfer actions
    public static final int SORT_BY_NAME=70, SORT_BY_COUNT=71;
    public static final int SIDES=4, BACK_TO_DRAWER=5, RESET_SIDES=6, TAKE_BUFFER=7, SET_SIDE_BASE=32;
    /** Preserve the original four-role action addresses when refinery-only roles are added. */
    private static final int LEGACY_PORT_COUNT=4;
    public static final int SET_PRODUCTS_SIDE_BASE=80;
    /** Direct transfer per face (#159): base + face * 4 + flow, where flow mixes {@link #TO_BLOCK} and {@link #FROM_BLOCK}. */
    public static final int SET_TRANSFER_BASE=96;
    public static final int TO_BLOCK=StationItemTransfer.TO_BLOCK, FROM_BLOCK=StationItemTransfer.FROM_BLOCK;
    private static final Face[] FACES=Face.values();
    private static final PortMode[] PORTS=PortMode.values();
    private final ProjectTableEntity table;
    private final Container physical;
    private final Player owner;
    private final TransferDock transferDock;
    private StationPlayerInventory playerInventory;
    private final StationNavigationState navigation;
    private final SimpleContainer result = new SimpleContainer(1), ghosts = new SimpleContainer(9);
    private final SimpleContainer bufferView = new SimpleContainer(1);
    private final DataSlot plant = DataSlot.standalone();
    /** The stack the last single store took, from which slot and when (#482): a double-click's first click may empty it. */
    public boolean hasPlant(){return plant.get()!=0;}
    /** Fitted station modules, one bit per {@link StationModule}. */
    private final DataSlot fitted = DataSlot.standalone();
    public boolean hasModule(StationModule kind){return (fitted.get()&1<<kind.ordinal())!=0;}
    public static final int OPEN_SMELT=9, OPEN_TOOLMAKING=10, OPEN_GRID=11, OPEN_ENGINE=12, OPEN_COORDINATOR=13;
    public static final int OPEN_RESERVES=14;
    private final DataSlot pin = DataSlot.standalone();
    private final Wide mastery = new Wide(), missing = new Wide();
    private final DataSlot selectedPage = DataSlot.standalone(), capacity = DataSlot.standalone();
    private final DataSlot sidePanel=DataSlot.standalone();
    private final DataSlot facing;
    private final DataSlot[] ports=new DataSlot[FACES.length];
    private final DataSlot products;
    /**
     * Exact drawer counts (#250). On the client, the latest known or predicted count of each cell; on the server,
     * the count last sent. They used to be two data slots per possible cell, about ten thousand, and vanilla resends
     * every data slot as its own packet whenever a click arrives after an unseen change. Now one payload carries the
     * installed cells that changed.
     */
    private final int[] counts=new int[MAX_DRAWER];
    private int sentCells;
    /** Where count updates go; tests read them here, a player's connection otherwise. */
    java.util.function.Consumer<DrawerCountsPayload> countSink;
    private int[] filteredCells;
    private boolean usedDrawerFilter;
    private int pickupRefresh = -1;
    /** Client only: the filter panel (#243) lies over the drawer rows, so its slots neither draw nor take clicks. */
    private boolean drawerCovered;
    public void coverDrawer(boolean covered){drawerCovered=covered;}
    public boolean drawerCovered(){return drawerCovered;}
    private Wide stacks,diamondPpm;
    private final Wide[] practice=new Wide[StationPractice.Trade.values().length];
    public int stationLevel(){return StationPractice.level(Arrays.stream(practice).mapToInt(Wide::get).sum());}
    /** Station practice for the progression readout (#140): trades are Mining, Harvest and Building, in that order. */
    public static final int TRADES=StationPractice.Trade.values().length, MINING=StationPractice.Trade.MINING.ordinal();
    public static final int LEVEL_XP=StationPractice.LEVEL_XP, MAX_LEVEL=StationPractice.MAX_LEVEL;
    public static final int BONUS_LEVEL=StationPractice.BONUS_LEVEL, BONUS_MINING_XP=StationPractice.BONUS_MINING_XP;
    public static String tradeKey(int trade){return StationPractice.Trade.values()[trade].name().toLowerCase(java.util.Locale.ROOT);}
    public int tradeXp(int trade){return practice[trade].get();}
    public int stationXp(){return Arrays.stream(practice).mapToInt(Wide::get).sum();}
    /** The viewer's own skill rank for a trade, which sets how much practice each of their crafts adds. */
    public int tradeRank(int trade){return ranks[trade].get();}
    public static int practicePoints(int rank){return StationPractice.points(rank);}
    public boolean diamondBonus(){return StationPractice.unlocked(stationLevel(),tradeXp(MINING));}
    public double diamondPercent(){return diamondPpm.get()/10000.0;}
    /**
     * Vanilla sends menu data as 16-bit values, so a count above 32,767 would wrap. Each wide value travels as two
     * halves and is recombined on the client.
     */
    private final class Wide {
        private final DataSlot lo,hi;
        Wide(){lo=DataSlot.standalone();hi=DataSlot.standalone();}
        Wide(IntSupplier source){lo=readout(()->source.getAsInt()&0xFFFF);hi=readout(()->source.getAsInt()>>>16);}
        int get(){return (hi.get()&0xFFFF)<<16|(lo.get()&0xFFFF);}
        void set(int value){lo.set(value&0xFFFF);hi.set(value>>>16);}
    }
    private int dragGroup=-1, dragKind=-1;
    private final java.util.Set<Integer> dragOrdinary=new java.util.LinkedHashSet<>(), dragCells=new java.util.LinkedHashSet<>();
    private final java.util.Set<Slot> dragBelt=new java.util.LinkedHashSet<>();
    private ItemStack dragCursor=ItemStack.EMPTY;
    private int masteryTick=Integer.MIN_VALUE;
    private long observedRevision = Long.MIN_VALUE;
    private ProjectPlayerIngredients observedIngredients;
    private ProjectCrafting.Plan preview;
    private boolean ready, crafting;
    private final BeltSupplyMenu.Store store=new BeltSupplyMenu.Store();
    private final DataSlot portable=DataSlot.standalone();
    // One ticket per opening and submitted plan. Ordinary inventory broadcasts leave it alone.
    private static final java.util.concurrent.atomic.AtomicInteger NEXT_PLAN = new java.util.concurrent.atomic.AtomicInteger();
    private final Wide transferPlan = new Wide();
    public int transferPlan() { return transferPlan.get(); }
    void advanceTransferPlan() { transferPlan.set(NEXT_PLAN.updateAndGet(n -> n == -1 ? 1 : n + 1)); }
    public static final int OPEN_COMPANION=15, OPEN_REQUEST=16;
    private DataSlot requestable;
    private DataSlot transfers, neighbours;
    private final DataSlot[] ranks=new DataSlot[StationPractice.Trade.values().length];
    /** Whether the workbench shows its Request button (#165): a refinery with a Coordinator and an attached crew. */
    public boolean requestable(){return requestable.get()!=0;}
    public boolean portable(){return portable.get()!=0;}
    public boolean beltWorkshop(){return portable.get()==2;}
    boolean artisanBuffer(){return portable.get()==3;}
    /**
     * Which table a remembered Find belongs to (#390). The belt workshop and a companion's carried table open at
     * {@link BlockPos#ZERO}, so they are named by kind and follow the player between dimensions. Every other table,
     * including a refinery's or an Artisan's, is named by its dimension and place. A client screen only learns the kind
     * after the menu's data arrives, so it asks again once the menu has synced.
     */
    public String findMemoryKey(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension){
        return switch(portable.get()){
            case 1->"carried";
            case 2->"belt";
            default->dimension.location()+" "+pos().getX()+" "+pos().getY()+" "+pos().getZ();
        };
    }

    public ProjectTableMenu(int id, Inventory inv, ProjectTableEntity table) {
        this(id, inv, table, table);
    }
    public ProjectTableMenu(int id, Inventory inv, RegistryFriendlyByteBuf buf) {
        this(id, inv, buf.readBlockPos());
    }
    private ProjectTableMenu(int id, Inventory inv, BlockPos at) {
        this(id, inv, null, clientMirror(at));
        this.at=at;
    }
    private BlockPos at=BlockPos.ZERO;
    /** Where the station stands, so the Item sides view can show its neighbours (#159). */
    public BlockPos pos(){return table!=null?table.getBlockPos():at;}
    public final StationExplorer explorer = new StationExplorer();
    public final StationUpgradeOrder order = new StationUpgradeOrder();
    boolean canExplore(ServerPlayer player) {
        return player.containerMenu == this && player.isAlive() && !player.isSpectator()
                && table != null && !table.portable() && table.getLevel() == player.serverLevel()
                && !crafting && showingSides() && getCarried().isEmpty()
                && StationExplorer.loaded(player.serverLevel(), pos()) && ProjectTableEntity.at(player.level(), pos()) == table
                && stillValid(player);
    }
    private static Container clientMirror(BlockPos pos) {
        // Consume the opening address. Only subsequent server slot updates supply inventory contents.
        return new SimpleContainer(ProjectTableEntity.GRID + MAX_DRAWER);
    }
    private ProjectTableMenu(int id, Inventory inv, ProjectTableEntity table, Container physical) {
        super(ProjectTableContent.MENU.get(), id);
        this.table = table; this.physical = physical; this.owner = inv.player;
        addSlot(new DisplaySlot(result, 0, 141, 34, false){
            @Override public boolean isActive(){return table!=null||!showingSides();}
        });
        for (int i=0; i<9; i++) addPhysical(i, 17 + 18 * (i%3), 16 + 18 * (i/3));
        for (int i=0; i<PAGE; i++) addSlot(new DrawerSlot(i));
        for (int i=0; i<27; i++) addSlot(StationPlayerInventory.playerSlot(inv, 9+i, 8 + 18 * (i%9), 158 + 18 * (i/9),()->playerInventory));
        for (int i=0; i<9; i++) addSlot(StationPlayerInventory.playerSlot(inv, i, 8 + 18*i, 216,()->playerInventory));
        for (int i=0; i<9; i++) addSlot(new DisplaySlot(ghosts, i, -10000, -10000, true));
        // Stable slot IDs prevent a delayed click or transfer for one page from touching another page.
        // Existing workspace/grid, player and ghost slots do not move when a new drawer is fitted.
        for (int i=PAGE; i<MAX_DRAWER; i++) addSlot(new DrawerSlot(i));
        // Append a read-only network mirror. It is never a recipe source, visible inventory slot, or output port.
        addSlot(new Slot(bufferView,0,-10000,-10000){
            @Override public boolean isActive(){return false;}
            @Override public boolean mayPlace(ItemStack s){return false;}
            @Override public boolean mayPickup(Player p){return false;}
            @Override public ItemStack getItem(){return super.getItem().copy();}
            @Override public ItemStack remove(int count){return ItemStack.EMPTY;}
            @Override public void set(ItemStack s){if(table==null)super.set(s);}
        });
        transferDock=new TransferDock(this,owner,()->table==null?null:StorageTransfer.table(table),
            ()->table!=null&&!table.isRemoved(),LAYOUT.mainWidth());
        addSlot(transferDock.slot());
        addDataSlot(pin); addDataSlot(mastery.lo); addDataSlot(missing.lo);
        addDataSlot(capacity); addDataSlot(selectedPage);addDataSlot(sidePanel);
        facing=readout(()->table.front().get2DDataValue());
        for(var face:FACES)ports[face.ordinal()]=readout(()->table.sideMode(face).ordinal());
        stacks=new Wide(()->(int)Math.min(Integer.MAX_VALUE,table.stacksPerSlot()));
        addDataSlot(portable);
        addDataSlot(plant);
        if(table!=null){
            portable.set(table.portableKind());
            plant.set(refinery()!=null?1:0);
        }
        // Appended after every earlier data slot so their positions stay put.
        addDataSlot(table==null?fitted:new DataSlot(){
            public int get(){int bits=0;for(var k:StationModule.values())if(table.hasModule(k))bits|=1<<k.ordinal();return bits;}
            public void set(int value){}
        });
        addDataSlots(transferDock.data());
        products=readout(()->table.supportsProducts()?1:0);
        playerInventory=new StationPlayerInventory(this,inv,PLAYER,
                LAYOUT,
                ()->table==null?ItemStack.EMPTY:table.portableBelt(),
                stack->!playerInventory.sameAsHost()&&!showingSides()&&storeInDrawer(stack));
        for(var slot:playerInventory.slots())addSlot(slot);
        addDataSlots(playerInventory.data());
        navigation=StationNavigationState.forTable(this,owner,()->this.table,
            ()->showingSides()?StationNavigationState.Destination.ROUTING:StationNavigationState.Destination.WORKBENCH,
            destination->{
                if(destination!=StationNavigationState.Destination.WORKBENCH&&destination!=StationNavigationState.Destination.ROUTING)return false;
                explorer.edits.invalidate();
                sidePanel.set(destination==StationNavigationState.Destination.ROUTING?1:0);return true;
            });
        addDataSlots(navigation.data());
        for(var trade:StationPractice.Trade.values())practice[trade.ordinal()]=new Wide(()->table.practice.xp(trade));
        diamondPpm=new Wide(()->(int)Math.round(CopperlineConfig.diamondChance()*1000000));
        requestable=readout(()->WorkshopRequest.unavailable(table).isEmpty()?1:0);
        transfers=readout(()->table.transfers.packed());
        // Looked up only while Item sides is open: low six bits by world direction, then faces that moved last turn.
        neighbours=readout(()->showingSides()&&!table.portable()&&table.getLevel() instanceof ServerLevel sl
                ?table.transfers.inventories(sl)|table.transfers.moving()<<6:0);
        for(var trade:StationPractice.Trade.values())
            ranks[trade.ordinal()]=readout(()->owner instanceof ServerPlayer sp?Math.min(Short.MAX_VALUE,trade.rank(sp)):0);
        // Leave earlier indices untouched. New fabrication lessons start above the first 16 bits.
        addDataSlot(mastery.hi); addDataSlot(missing.hi);
        addDataSlot(transferPlan.lo); addDataSlot(transferPlan.hi);
        if (table != null) advanceTransferPlan();
        ready = true;
        refresh();
    }
    private AdvancedRefineryEntity refinery(){
        if(table.portable())return table.portableRefinery();
        return table.getLevel().getBlockEntity(table.getBlockPos()) instanceof AdvancedRefineryEntity refinery?refinery:null;
    }
    private DataSlot readout(IntSupplier source) {
        return addDataSlot(table==null?DataSlot.standalone():new DataSlot(){
            public int get(){return source.getAsInt();}
            public void set(int value){}
        });
    }
    /** Opens the request view (#165), with a target when one was dragged onto the workbench's Request button. */
    void openRequest(ServerPlayer sp, ItemStack target){
        if(table==null||crafting||sp.containerMenu!=this||!stillValid(sp)||!getCarried().isEmpty())return;
        clearGroupDrag();resetQuickCraft();
        WorkshopRequestMenu.open(sp,table,target);
    }
    public boolean showingSides(){return sidePanel.get()!=0;}
    public Direction front(){return Direction.from2DDataValue(facing.get());}
    public PortMode mode(Face face){
        int ordinal=ports[face.ordinal()].get();
        return ordinal>=0&&ordinal<PORTS.length?PORTS[ordinal]:PortMode.DISABLED;
    }
    public boolean supportsProducts(){return products.get()!=0;}
    public int transferFlow(Face face){return StationItemTransfer.unpack(transfers.get(),face);}
    /** The directions a face's role allows: Input only takes in, the output roles only give out, Off neither. */
    public static int allowedFlows(PortMode mode){return StationItemTransfer.allowed(mode);}
    public boolean neighbourHasItems(Direction side){return (neighbours.get()&1<<side.ordinal())!=0;}
    public boolean transferMoving(Face face){return (neighbours.get()>>6&1<<face.ordinal())!=0;}
    public static int transferButton(Face f,int flow){return SET_TRANSFER_BASE+f.ordinal()*4+flow;}
    private static boolean transferButton(int button){return button>=SET_TRANSFER_BASE&&button<SET_TRANSFER_BASE+FACES.length*4;}
    public ItemStack bufferedOutput(){return bufferView.getItem(0).copy();}
    public static int sideButton(Face f,PortMode m){
        return m==PortMode.PRODUCTS?SET_PRODUCTS_SIDE_BASE+f.ordinal():SET_SIDE_BASE+f.ordinal()*LEGACY_PORT_COUNT+m.ordinal();
    }
    private static boolean sideButton(int button){
        return button>=SET_SIDE_BASE&&button<SET_SIDE_BASE+FACES.length*LEGACY_PORT_COUNT
                ||button>=SET_PRODUCTS_SIDE_BASE&&button<SET_PRODUCTS_SIDE_BASE+FACES.length;
    }
    private void addPhysical(int index, int x, int y) {
        addSlot(new Slot(physical, index, x, y) {
            // Recipe transfers can use Slot directly between destruction and the viewer's next menu tick.
            private boolean live() { return table==null || !table.isRemoved(); }
            // On screen the Item sides view covers the grid (#159). Its contents stay put and keep syncing.
            @Override public boolean isActive() { return live() && (table!=null || !showingSides()); }
            @Override public boolean mayPlace(ItemStack s) { return live() && super.mayPlace(s); }
            @Override public boolean mayPickup(Player p) { return live() && super.mayPickup(p); }
            @Override public ItemStack getItem() { return live()?super.getItem():ItemStack.EMPTY; }
            @Override public ItemStack remove(int n) { return live()?super.remove(n):ItemStack.EMPTY; }
            @Override public void set(ItemStack s) { if (live()) super.set(s); }
            @Override public void setChanged() { super.setChanged(); refresh(); }
        });
    }
    private final class DrawerSlot extends Slot {
        final int ordinal;
        DrawerSlot(int i){this(i,i%PAGE);}
        DrawerSlot(int i,int cell) {
            super(physical,ProjectTableEntity.GRID+i,8+18*(cell%9),90+18*(cell/9));
            ordinal=i;
        }
        boolean installed() {return (table==null || !table.isRemoved()) && ordinal<drawerSlots();}
        @Override public boolean isActive() {
            return !showingSides() && !drawerCovered && installed() && (filteredCells==null?ordinal/PAGE==page():filteredCells[ordinal]>=0);
        }
        // JEI can operate on other installed pages without changing the viewer's selected page.
        @Override public boolean mayPlace(ItemStack s) {return installed()&&(!beltWorkshop()||BeltContent.canStore(owner,s));}
        @Override public boolean mayPickup(Player p) {return installed()&&stillValid(p);}
        @Override public ItemStack getItem() {return table==null?super.getItem().copy():installed()?table.drawerPreview(ProjectTableEntity.GRID+ordinal):ItemStack.EMPTY;}
        // No caller can replace an entire count using a one-stack preview. Network sync writes only the client mirror.
        @Override public void set(ItemStack s) {if(table==null)super.set(s.copy());}
        @Override public ItemStack remove(int n) {return installed()?draw(ordinal,n):ItemStack.EMPTY;}
        @Override public ItemStack safeInsert(ItemStack s,int max){
            if(!installed()||max<=0||s.isEmpty())return s;
            int offered=Math.min(max,s.getCount());var rest=deposit(ordinal,s.copyWithCount(offered));
            s.shrink(offered-rest.getCount());return s;
        }
        @Override public void setChanged() {refresh();}
        int total(){return drawerTotal(ordinal);}
        void restoreTransfer(ItemStack key,int previous){
            if(!installed() || key.isEmpty() || !getItem().isEmpty()&&!ItemStack.isSameItemSameComponents(key,getItem()))return;
            int missing=previous-total();
            while(missing>0){int n=Math.min(missing,key.getMaxStackSize());var left=deposit(ordinal,key.copyWithCount(n));if(!left.isEmpty())break;missing-=n;}
        }
    }
    /** Exact count for an installed zero-based ordinal; representatives, cursors and recipe slots remain physical stacks. */
    public int drawerTotal(int ordinal){
        if(ordinal<0||ordinal>=drawerSlots())return 0;
        return table!=null?(!table.isRemoved()?table.drawerCount(ProjectTableEntity.GRID+ordinal):0):Math.max(0,counts[ordinal]);
    }
    public static int storedCount(Slot s){return s instanceof DrawerSlot d?d.total():0;}
    /** Stacks one drawer slot holds: the base plus every fed Storage Matrix. */
    public long stacksPerSlot(){return table!=null?table.stacksPerSlot():Math.max(ProjectTableEntity.BASE_STACKS,stacks.get());}
    /** How many of {@code s} one drawer slot holds. */
    public int capacityFor(ItemStack s){return ProjectTableEntity.capacity(stacksPerSlot(),s);}
    public static boolean restoreJeiDrawer(Slot s,ItemStack key,int before){
        if(s instanceof DrawerSlot d){d.restoreTransfer(key,before);return true;}return false;
    }
    private int like(ItemStack key){
        for(int i=0;i<drawerSlots();i++)if(ItemStack.isSameItemSameComponents(key,getSlot(drawerMenuSlot(i)).getItem()))return i;
        return -1;
    }
    private void predict(int ord,ItemStack key,int n){
        counts[ord]=n;physical.setItem(ProjectTableEntity.GRID+ord,n==0?ItemStack.EMPTY:key.copyWithCount(Math.min(n,key.getMaxStackSize())));
    }
    private ItemStack deposit(int ordinal,ItemStack stack){
        if(stack.isEmpty()||ordinal<0||ordinal>=drawerSlots())return stack;
        int physicalIndex=ProjectTableEntity.GRID+ordinal;
        if(table!=null)return table.depositDrawer(physicalIndex,stack,false,owner);
        int dest=like(stack);
        if(dest<0){
            if(getSlot(drawerMenuSlot(ordinal)).getItem().isEmpty())dest=ordinal;
            else for(int i=0;i<drawerSlots();i++)if(getSlot(drawerMenuSlot(i)).getItem().isEmpty()){dest=i;break;}
        }
        if(dest<0)return stack;
        int n=(int)Math.max(0,Math.min(stack.getCount(),(long)capacityFor(stack)-drawerTotal(dest)));
        if(n>0)predict(dest,stack,drawerTotal(dest)+n);return stack.copyWithCount(stack.getCount()-n);
    }
    private ItemStack draw(int ordinal,int amount){
        if(amount<=0||ordinal<0||ordinal>=drawerSlots())return ItemStack.EMPTY;
        if(table!=null)return table.withdrawDrawer(ProjectTableEntity.GRID+ordinal,amount,false);
        var key=getSlot(drawerMenuSlot(ordinal)).getItem();int before=drawerTotal(ordinal);
        int n=Math.min(Math.min(amount,before),key.getMaxStackSize());if(key.isEmpty()||n<=0)return ItemStack.EMPTY;
        predict(ordinal,key,before-n);return key.copyWithCount(n);
    }
    public static int drawerMenuSlot(int ordinal) {
        java.util.Objects.checkIndex(ordinal,MAX_DRAWER);
        return ordinal<PAGE ? DRAWER+ordinal : EXTRA_DRAWER+ordinal-PAGE;
    }
    public static boolean isDrawerSlot(Slot s) {return s instanceof ProjectTableMenu.DrawerSlot;}
    public int drawerSlots() {
        return table!=null ? table.drawerSlots() : Math.clamp(capacity.get(), PAGE, MAX_DRAWER);
    }
    public int pages() {return drawerSlots()/PAGE;}
    /** Only this viewer's layout changes. The slot at each immutable network ID keeps its original storage index. */
    public boolean setDrawerView(boolean filtered,int[] ordinals){
        if(ordinals.length>PAGE||!filtered&&ordinals.length!=0||filtered&&showingSides())return false;
        int[] cells=null;
        if(filtered){
            cells=new int[MAX_DRAWER];
            Arrays.fill(cells,-1);
            for(int cell=0;cell<ordinals.length;cell++){
                int ordinal=ordinals[cell];
                if(ordinal<0||ordinal>=drawerSlots()||cells[ordinal]>=0)return false;
                cells[ordinal]=cell;
            }
        }
        if(Arrays.equals(cells,filteredCells))return false;
        filteredCells=cells;
        usedDrawerFilter |= filtered;
        if(table==null){
            for(int ordinal=0;ordinal<MAX_DRAWER;ordinal++){
                int cell=cells==null||cells[ordinal]<0?ordinal%PAGE:cells[ordinal];
                int id=drawerMenuSlot(ordinal);
                Slot old=getSlot(id);
                if(old.x==8+18*(cell%9)&&old.y==90+18*(cell/9))continue;
                var moved=new DrawerSlot(ordinal,cell);
                moved.index=id;
                slots.set(id,moved);
            }
        }
        return true;
    }
    /**
     * The drawer page shown. On the client a requested page shows at once (#250): every page's cells are already
     * there, and their slot addresses don't depend on the page, so a click on it means the same to the server.
     */
    public int page() {return Math.clamp(expectedPage<0?selectedPage.get():expectedPage,0,pages()-1);}
    /** Client only: the page just asked for, or -1 to follow the server. */
    private int expectedPage=-1;
    public void expectPage(int page){if(table==null)expectedPage=page;}
    public List<Slot> transferInventorySlots() {
        var result=new ArrayList<Slot>(drawerSlots()+END_PLAYER-PLAYER);
        for(int i=0;i<drawerSlots();i++) result.add(getSlot(drawerMenuSlot(i)));
        result.addAll(slots.subList(PLAYER,END_PLAYER));
        if(!portable())result.addAll(playerInventory.recipeTransferSlots());
        return result;
    }
    public int matchingDrawerCount(ItemStack sample) {
        int total=0;
        for(int i=0;i<drawerSlots();i++) {
            var s=getSlot(drawerMenuSlot(i)).getItem();
            if(ItemStack.isSameItemSameComponents(sample,s)) total+=drawerTotal(i);
        }
        return total;
    }
    private static class DisplaySlot extends Slot {
        final boolean hidden;
        DisplaySlot(Container inventory, int i, int x, int y, boolean hidden) {
            super(inventory,i,x,y); this.hidden = hidden;
        }
        @Override public boolean mayPlace(ItemStack stack) { return false; }
        @Override public boolean mayPickup(Player player) { return false; }
        @Override public boolean isActive() { return !hidden; }
    }
    public boolean isPinned() { return pin.get() != 0; }
    public int mastery() {return mastery.get();}
    public int missingMastery() {return missing.get();}
    public ItemStack pattern(int index) { return ghosts.getItem(index).copy(); }

    private void refresh() {
        if (!ready || crafting || table == null || !(owner instanceof ServerPlayer sp)) return;
        // Only the preview may reuse this tick's knowledge. Payment rechecks the live plan.
        int tick=sp.server.getTickCount();
        int known=tick==masteryTick?mastery.get():IntegrationPlan.Mastery.earned(sp);
        masteryTick=tick;
        boolean personal=table.isPinned()&&ProjectPlayerIngredients.available(sp,table);
        if(observedRevision == table.revision() && mastery.get()==known
                &&(personal?observedIngredients!=null&&observedIngredients.matches():observedIngredients==null))return;
        mastery.set(known);
        observedRevision = table.revision();
        bufferView.setItem(0,table.isRemoved()?ItemStack.EMPTY:table.bufferedCraft());
        capacity.set(table.drawerSlots());
        // Forget a removed page. Fitting a new drawer later must not revive this viewer's old selection.
        selectedPage.set(page());
        pin.set(table.isPinned() ? 1 : 0);
        for (int i=0; i<9; i++) ghosts.setItem(i, table.pattern(i));
        preview = table.isRemoved() ? null : ProjectCrafting.plan(sp, table, preview == null ? null : preview.recipe().id());
        observedIngredients=personal?(preview==null?ProjectPlayerIngredients.capture(sp,table):preview.personal()):null;
        result.setItem(0, preview == null ? ItemStack.EMPTY : preview.output().copy());
        missing.set(preview==null && !table.isRemoved()?IntegrationPlan.missingForLayout(table,sp.serverLevel(),known):0);
    }
    @Override public StationNavigationState navigation(){return navigation;}
    @Override public TransferDock transferDock(){return transferDock;}
    @Override public StationPlayerInventory playerInventory(){return playerInventory;}
    /** Server-only navigation provenance; the client never supplies an address to reopen. */
    ProjectTableEntity inventoryReturnTarget(){return table;}
    @Override public void removed(Player player) {
        explorer.edits.invalidate();
        super.removed(player);
        if (!player.level().isClientSide) clearContainer(player, transferDock.items());
    }
    @Override public void broadcastChanges() {
        if (crafting) return;
        if (owner instanceof ServerPlayer player) order.broadcast(player, this);
        refresh();
        transferDock.refresh();
        super.broadcastChanges();
        syncCounts(false);
    }
    @Override public void sendAllDataToRemote() {
        super.sendAllDataToRemote();
        syncCounts(true);
    }
    /** Sends the installed cells whose count changed since the last send, or all of them. */
    private void syncCounts(boolean all) {
        if (table == null || countsHeld() || !(owner instanceof ServerPlayer sp)) return;
        int cells = table.isRemoved() ? 0 : Math.min(drawerSlots(), table.getContainerSize() - ProjectTableEntity.GRID);
        var ordinals = new it.unimi.dsi.fastutil.ints.IntArrayList();
        var values = new it.unimi.dsi.fastutil.ints.IntArrayList();
        for (int i = 0; i < Math.max(cells, sentCells); i++) {
            int n = i < cells ? table.drawerCount(ProjectTableEntity.GRID + i) : 0;
            if (!all && n == counts[i]) continue;
            counts[i] = n; ordinals.add(i); values.add(n);
        }
        sentCells = cells;
        if (ordinals.isEmpty()) return;
        var update = new DrawerCountsPayload(containerId, false, ordinals.toIntArray(), values.toIntArray());
        if (countSink != null) countSink.accept(update);
        else if (sp.connection != null && sp.connection.getConnection().channel() != null)
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(sp, update);
    }
    /** The client side of {@link #syncCounts}. */
    void readCounts(int[] ordinals, int[] values) {
        for (int i = 0; i < Math.min(ordinals.length, values.length); i++)
            if (ordinals[i] >= 0 && ordinals[i] < MAX_DRAWER) counts[ordinals[i]] = values[i];
    }
    @Override public boolean stillValid(Player p) {
        if (p != owner) return false;
        if (table == null) return p.level().isClientSide;
        return !table.isRemoved() && table.stillValid(p) && table.canOpen(p);
    }
    @Override public boolean clickMenuButton(Player p, int button) {
        if(StationNavigationState.handles(button)){
            if(crafting)return false;
            clearGroupDrag();resetQuickCraft();return navigation.click(p,button);
        }
        if(StationPlayerInventory.handlesAction(button)){
            if(crafting)return false;
            clearGroupDrag();resetQuickCraft();return playerInventory.click(p,button);
        }
        if(TransferDock.handles(button))return !crafting&&transferDock.click(p,button);
        if (!(p instanceof ServerPlayer sp) || table == null || !stillValid(p) || crafting) return false;
        if(beltPlayerSlot(button-STORE_PLAYER_SLOT))return sp.containerMenu==this&&storePlayerStacks(sp,button-STORE_PLAYER_SLOT,false);
        if(beltPlayerSlot(button-STORE_MATCHING))return sp.containerMenu==this&&storePlayerStacks(sp,button-STORE_MATCHING,true);
        if(button>=TO_GRID&&button<TO_GRID+slots.size()||button>=TO_GRID_ONE&&button<TO_GRID_ONE+slots.size()){
            boolean one=button>=TO_GRID_ONE;
            return sp.containerMenu==this&&fillGrid(p,button-(one?TO_GRID_ONE:TO_GRID),one);
        }
        if(button>=GRID_TO_OTHER&&button<GRID_TO_OTHER+9)return sp.containerMenu==this&&gridToOther(p,button-GRID_TO_OTHER);
        if(button==OPEN_COMPANION&&portable()&&getCarried().isEmpty()&&sp.containerMenu==this){table.openPortableControls(sp);return true;}
        if(button==OPEN_REQUEST){if(crafting)return false;openRequest(sp,ItemStack.EMPTY);return true;}
        if((button==8||button==OPEN_SMELT||button==OPEN_ENGINE)&&hasPlant()&&getCarried().isEmpty()&&sp.containerMenu==this){
            var refinery=refinery();
            if(refinery==null)return false;
            AdvancedWorksContent.openPlant(sp,refinery,button==8?AdvancedRefineryMenu.PLANT:button==OPEN_ENGINE?AdvancedRefineryMenu.ENGINE:AdvancedRefineryMenu.SMELT);
            return true;
        }
        if(portable()&&(button==OPEN_COORDINATOR||button==SIDES||button==RESET_SIDES))return false;
        if(button==OPEN_GRID&&table.hasModule(StationModule.MECHANICAL_CRAFTING)&&getCarried().isEmpty()&&sp.containerMenu==this){
            var refinery=refinery();
            if(refinery==null)return false;
            GridCraftingContent.open(sp,refinery);
            return true;
        }
        if(button==OPEN_TOOLMAKING && getCarried().isEmpty() && sp.containerMenu==this){ToolmakingContent.open(sp,table);return true;}
        if(button==OPEN_COORDINATOR && getCarried().isEmpty() && sp.containerMenu==this && stillValid(sp)){
            return CoordinatorContent.open(sp,table);
        }
        if(button==OPEN_RESERVES && getCarried().isEmpty() && sp.containerMenu==this){
            DrawerReserveMenu.open(sp,table);return true;
        }
        if(button==SIDES||button==BACK_TO_DRAWER){
            if(sp.containerMenu!=this||button==SIDES&&!getCarried().isEmpty())return false;
            explorer.edits.invalidate();
            sidePanel.set(button==SIDES?1:0);broadcastChanges();return true;
        }
        if(button==TAKE_BUFFER||button==RESET_SIDES||sideButton(button)||transferButton(button)){
            if(sp.containerMenu!=this || button!=TAKE_BUFFER&&(portable()||!showingSides()||!getCarried().isEmpty()))return false;
            if(!portable()&&!IntegrationContent.mayModify(sp,table.getBlockPos(),InteractionHand.MAIN_HAND)){
                sp.displayClientMessage(net.minecraft.network.chat.Component.translatable("gui.coppermine.project_table.no_edit"),true);
                return false;
            }
            if(button==TAKE_BUFFER){
                var available=table.bufferedCraft();
                if(available.isEmpty())return false;
                int count=Math.min(available.getCount(),room(getCarried(),available,available.getMaxStackSize()));
                if(count<=0)return false;
                var actual=table.takeBufferedCraft(count,false);
                if(actual.isEmpty())return false;
                setCarried(actual.copyWithCount(getCarried().getCount()+actual.getCount()));
            } else if(button==RESET_SIDES)table.resetSides();
            else if(transferButton(button)){
                int code=button-SET_TRANSFER_BASE;
                if(!table.setTransfer(FACES[code/4],code%4))return false;
            }
            else {
                boolean product=button>=SET_PRODUCTS_SIDE_BASE;
                if(product&&!table.supportsProducts())return false;
                int code=button-(product?SET_PRODUCTS_SIDE_BASE:SET_SIDE_BASE);
                var face=FACES[product?code:code/LEGACY_PORT_COUNT];
                var mode=product?PortMode.PRODUCTS:PORTS[code%LEGACY_PORT_COUNT];
                if(!table.setSideMode(face,mode))return false;
            }
            broadcastChanges();return true;
        }
        if(button==2||button==3 || button>=SELECT_DRAWER_PAGE&&button<SELECT_DRAWER_PAGE+ProjectTableEntity.maxPages()) {
            int next=button>=SELECT_DRAWER_PAGE ? button-SELECT_DRAWER_PAGE : page()+(button==2?-1:1);
            if(showingSides()||!getCarried().isEmpty()||next<0||next>=pages()) return false;
            selectedPage.set(next);broadcastChanges();return true;
        }
        if (button == 1 || button==SORT_BY_NAME || button==SORT_BY_COUNT) {
            if (showingSides()||!getCarried().isEmpty()) return false;
            boolean sorted=ProjectDrawerSort.sort(table,button);
            broadcastChanges();
            return sorted;
        }
        if (button != 0) return false;
        if (!table.isPinned() && !ProjectCrafting.canPin(sp, table)) return false;
        table.setPinned(!table.isPinned());
        broadcastChanges(); return true;
    }
    @Override public boolean canDragTo(Slot slot) { return slot.isActive() && !(slot instanceof DisplaySlot) && super.canDragTo(slot); }
    @Override public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return slot.isActive() && !(slot instanceof DisplaySlot) && super.canTakeItemForPickAll(stack, slot);
    }

    /**
     * An ordinary empty-cursor pickup predicts the selected group on the cursor. Only use that
     * prediction to veto. The normal server click still owns the amount, permissions and stock.
     */
    public boolean refuseStalePickup(ServerboundContainerClickPacket click) {
        if (pickupRefresh >= 0) {
            // A queued stow can otherwise become a withdrawal. On this ordered connection the first
            // click made after our full refresh ends the fence. Vanilla state IDs wrap at 15 bits.
            if (((click.getStateId() - pickupRefresh) & 0x7fff) > ((getStateId() - pickupRefresh) & 0x7fff))
                return true;
            pickupRefresh = -1;
        }
        int index = click.getSlotNum();
        // Keep checking when Find closes, since the old address may also be active without a filter.
        if (!usedDrawerFilter || table == null || portable() || table.owningRefinery() != null || !getCarried().isEmpty()
                || click.getClickType() != ClickType.PICKUP || click.getButtonNum() < 0 || click.getButtonNum() > 1
                || index < 0 || index >= slots.size() || !(getSlot(index) instanceof DrawerSlot drawer)) return false;
        if (drawer.isActive() && ItemStack.isSameItemSameComponents(drawer.getItem(), click.getCarriedItem()))
            return false;

        clearGroupDrag();
        resetQuickCraft();
        broadcastFullState();
        pickupRefresh = getStateId();
        return true;
    }

    @Override public void clicked(int index, int button, ClickType type, Player p) {
        if (!stillValid(p) || p instanceof ServerPlayer&&p.containerMenu!=this || crafting
                || (index>=0 && (index>=slots.size() || !getSlot(index).isActive()))) {
            clearGroupDrag();resetQuickCraft();return;
        }
        // Vanilla otherwise consumes the first pickup after an interrupted quick-craft to cancel the drag.
        if(type!=ClickType.QUICK_CRAFT){clearGroupDrag();resetQuickCraft();}
        else if(getQuickcraftHeader(button)==1?index<0:index!=SLOT_CLICKED_OUTSIDE){
            clearGroupDrag();resetQuickCraft();return;
        }
        else if(index>=0&&playerInventory.isBeltSlot(getSlot(index))){
            // The lower Belt normally consumes its own clicks. A drag must wait for the common
            // release so upper drawer, lower belt and ordinary slots share just one cursor.
            var cell=getSlot(index);
            if(getQuickcraftType(button)==dragKind&&dragKind<=1
                    &&ItemStack.matches(dragCursor,getCarried())&&acceptsBeltDrag(cell,dragCursor))dragBelt.add(cell);
            else {clearGroupDrag();resetQuickCraft();}
            return;
        }
        if(playerInventory.clicked(index,button,type,p)){refresh();return;}
        if (index == 0) {
            // The result is a preview. Every extraction route must pay via the same server transaction.
            if (p instanceof ServerPlayer sp && table != null) {
                if (type == ClickType.QUICK_MOVE) quickMoveStack(p, 0);
                else if ((type == ClickType.PICKUP && (button == 0 || button == 1))
                        || (type == ClickType.SWAP && (button >= 0 && button < 9 || button == 40))
                        || (type == ClickType.THROW && getCarried().isEmpty() && (button == 0 || button == 1)))
                    craft(sp, type, button, preview);
                broadcastChanges();
            }
            return;
        }
        if(type==ClickType.QUICK_CRAFT){
            int phase=getQuickcraftHeader(button),kind=getQuickcraftType(button);
            if(phase==0){
                clearGroupDrag();resetQuickCraft();
                if(!getCarried().isEmpty()&&isValidQuickcraftType(kind,p)){
                    dragKind=kind;dragCursor=getCarried().copy();
                }
            }
            else if(kind!=dragKind||phase>2||!ItemStack.matches(dragCursor,getCarried())){
                clearGroupDrag();resetQuickCraft();return;
            }
            else if(phase==1&&index>=0&&getSlot(index) instanceof DrawerSlot d){
                var key=d.getItem();var cursor=getCarried();
                if(kind<=1&&(key.isEmpty()||ItemStack.isSameItemSameComponents(key,cursor))){if(dragGroup<0)dragGroup=d.ordinal;dragCells.add(d.ordinal);}
                return;
            }else if(phase==1 && index>=0 && acceptsDrag(getSlot(index),getCarried()))dragOrdinary.add(index);
            else if(phase==2 && (dragGroup>=0||!dragBelt.isEmpty())){
                if(dragBelt.stream().allMatch(cell->acceptsBeltDrag(cell,dragCursor)))finishGroupDrag();
                resetQuickCraft();clearGroupDrag();refresh();return;
            }
            if(phase==2)clearGroupDrag();
        }
        if(index>=0 && getSlot(index) instanceof DrawerSlot d && type!=ClickType.PICKUP_ALL && type!=ClickType.QUICK_CRAFT){
            resetQuickCraft();drawerClick(p,d,type,button);refresh();return;
        }
        super.clicked(index, button, type, p);
        refresh();
    }
    private void clearGroupDrag(){
        dragKind=-1;dragGroup=-1;dragCursor=ItemStack.EMPTY;
        dragOrdinary.clear();dragCells.clear();dragBelt.clear();
    }
    private boolean acceptsBeltDrag(Slot cell,ItemStack cursor){
        // BeltSlot checks the live worn stack, current viewer and installed capacity. Never
        // admit a hidden page or turn an incompatible preview into a swap.
        return !portable()&&!showingSides()&&cell.isActive()&&cell.mayPickup(owner)
                &&BeltContent.canStore(owner,cursor)&&canItemQuickReplace(cell,cursor,true);
    }
    // Only a left drag confined to one store gives it the rounding remainder.
    // Ordinary slots and each store get independent shares. Rejected units stay carried.
    private record DragShares(int kind,int held,int cells){
        int perCell(){return kind==0?held/cells:1;}
        int forStore(int selected){return kind==0&&selected==cells?held:perCell()*selected;}
    }
    private void finishGroupDrag(){
        var cursor=getCarried();
        var shares=new DragShares(dragKind,cursor.getCount(),dragOrdinary.size()+dragCells.size()+dragBelt.size());
        int per=shares.perCell();
        for(int id:dragOrdinary){
            var target=getSlot(id);
            if(per>0&&acceptsDrag(target,cursor))cursor=target.safeInsert(cursor,per);
        }
        if(!dragBelt.isEmpty()){
            cursor=dragBelt.iterator().next().safeInsert(cursor,shares.forStore(dragBelt.size()));
        }
        setCarried(cursor);
        if(dragGroup>=0)putCursor(dragGroup,shares.forStore(dragCells.size()));
    }

    /** Final visible totals for the selected cells and any existing group that receives their shares. */
    public record DragPreview(Map<Slot,Integer> totals,int remainder) {}

    /** Read the native selection in the same order mouseReleased will send it. No clicks or deposits. */
    public DragPreview previewDrag(Set<Slot> selected,int kind){
        var cursor=getCarried();
        if(selected.size()<2||selected.size()>cursor.getCount()||kind<0||kind>1||showingSides())return null;
        if(selected.stream().noneMatch(s->isDrawerSlot(s)||playerInventory.isBeltSlot(s)))return null;
        var totals=new java.util.HashMap<Slot,Integer>();
        Slot drawer=null,belt=null;
        int drawers=0,belts=0,ordinary=0;
        for(var cell:selected){
            // Let vanilla prune stale selections rather than preview a different set of packets.
            if(!canDragTo(cell)||!canItemQuickReplace(cell,cursor,true))return null;
            if(cell instanceof DrawerSlot d){
                if(!d.mayPlace(cursor))return null;
                if(drawer==null)drawer=d;
                drawers++;
                totals.put(d,d.total());
            }else if(playerInventory.isBeltSlot(cell)){
                if(!acceptsBeltDrag(cell,cursor))return null;
                if(belt==null)belt=cell;
                belts++;
                totals.put(cell,playerInventory.beltCount(cell));
            }else if(acceptsDrag(cell,cursor))ordinary++;
        }
        int left=cursor.getCount();
        var shares=new DragShares(kind,left,ordinary+drawers+belts);
        for(var cell:selected){
            if(totals.containsKey(cell))continue;
            var before=cell.getItem();
            int added=acceptsDrag(cell,cursor)?Math.min(shares.perCell(),room(before,cursor,cell.getMaxStackSize(cursor))):0;
            totals.put(cell,before.getCount()+added);
            left-=added;
        }
        if(belt!=null){
            var target=playerInventory.beltDepositTarget(belt,cursor);
            left-=previewDeposit(totals,target,playerInventory.beltCount(target),playerInventory.beltCapacity(cursor),shares.forStore(belts));
        }
        if(drawer!=null){
            int match=like(cursor);
            var target=match<0?drawer:getSlot(drawerMenuSlot(match));
            left-=previewDeposit(totals,target,storedCount(target),capacityFor(cursor),shares.forStore(drawers));
        }
        return new DragPreview(Map.copyOf(totals),left);
    }
    private static int previewDeposit(Map<Slot,Integer> totals,Slot cell,int before,int capacity,int offered){
        int moved=Math.min(offered,Math.max(0,capacity-before));
        totals.put(cell,before+moved);
        return moved;
    }
    private boolean acceptsDrag(Slot s,ItemStack cursor){return !cursor.isEmpty() && canDragTo(s) && s.mayPlace(cursor) && room(s.getItem(),cursor,s.getMaxStackSize(cursor))>0;}
    private void putCursor(int ordinal,int limit){
        var cursor=getCarried();int n=Math.min(cursor.getCount(),limit);if(n<=0)return;
        var rest=deposit(ordinal,cursor.copyWithCount(n));setCarried(cursor.copyWithCount(cursor.getCount()-n+rest.getCount()));
    }
    private ItemStack exchange(DrawerSlot slot,ItemStack held,int button){
        var visible=slot.getItem();int available=slot.total();
        if(held.isEmpty())return draw(slot.ordinal,button==1?(visible.getCount()+1)/2:visible.getMaxStackSize());
        if(visible.isEmpty()||ItemStack.isSameItemSameComponents(held,visible)){
            int amount=button==1?1:held.getCount();var rest=deposit(slot.ordinal,held.copyWithCount(amount));
            return held.copyWithCount(held.getCount()-amount+rest.getCount());
        }
        // Reject an invalid swap before displacing the current stack.
        if(!slot.mayPlace(held))return held;
        // Swapping cannot put a hidden reserve on a cursor or in a hotbar slot.
        int where=like(held);
        if(available>visible.getMaxStackSize() || where>=0 && (long)capacityFor(held)-drawerTotal(where)<held.getCount())return held;
        var old=draw(slot.ordinal,available);if(old.isEmpty())return held;
        var rem=deposit(slot.ordinal,held);
        if(!rem.isEmpty()){owner.getInventory().placeItemBackInInventory(old);return rem;}
        return old;
    }
    private void drawerClick(Player p,DrawerSlot d,ClickType type,int button){
        if(!d.isActive()||!d.mayPickup(p))return;
        switch(type){
            case PICKUP -> {
                if(button!=0&&button!=1)return;
                var before=getCarried();setCarried(exchange(d,before,button));
                // A first pickup or a swap puts belt stock on the cursor. A placed drawer lends nothing (#542).
                if(beltWorkshop()&&table!=null&&(before.isEmpty()||!ItemStack.isSameItemSameComponents(before,getCarried())))
                    playerInventory.borrow(stack->stillValid(owner)?deposit(d.ordinal,stack):stack);
            }
            case QUICK_MOVE -> {if(button==0||button==1)quickMoveStack(p,d.index);}
            case SWAP -> {if(button>=0&&button<9||button==40){var inv=p.getInventory();inv.setItem(button,exchange(d,inv.getItem(button),0));inv.setChanged();}}
            case THROW -> {if(getCarried().isEmpty()&&(button==0||button==1)){var take=draw(d.ordinal,button==0?1:d.getItem().getMaxStackSize());if(!take.isEmpty())p.drop(take,true);}}
            case CLONE -> {if(p.getAbilities().instabuild&&getCarried().isEmpty()){var key=d.getItem();if(!key.isEmpty())setCarried(key.copyWithCount(key.getMaxStackSize()));}}
            default -> {}
        }
    }
    @Override public ItemStack quickMoveStack(Player p, int index) {
        if (index < 0 || index >= slots.size() || !getSlot(index).isActive() || !stillValid(p)
                || p instanceof ServerPlayer&&p.containerMenu!=this || crafting) return ItemStack.EMPTY;
        if(playerInventory.handlesQuickMove(index))return playerInventory.quickMove(p,index,s->moveItemStackTo(s,PLAYER,END_PLAYER,true));
        if(index==transferDock.slotIndex())return transferDock.quickMoveOut(p,s->moveItemStackTo(s,PLAYER,END_PLAYER,true));
        if(beltPlayerSlot(index)){
            return moveWithinPlayer(p,index,PLAYER,END_PLAYER);
        }
        if(showingSides() && index>=PLAYER && index<END_PLAYER)return ItemStack.EMPTY;
        if (index == 0) {
            if (!(p instanceof ServerPlayer sp) || table == null || preview == null) return ItemStack.EMPTY;
            var first = preview;
            int max = playerRoom(first.output()) / first.output().getCount();
            boolean made = false;
            for (int i=0; i<max && craft(sp, ClickType.QUICK_MOVE, 0, first); i++) made = true;
            broadcastChanges();
            return made ? first.output().copy() : ItemStack.EMPTY;
        }
        Slot source = slots.get(index);
        if(!source.mayPickup(p))return ItemStack.EMPTY;
        if(source instanceof DrawerSlot d){
            boolean toBelt=playerInventory.showingBelt();
            if(toBelt&&playerInventory.sameAsHost())return ItemStack.EMPTY;
            var key=d.getItem();
            int room=toBelt?playerInventory.beltRoom(key,!portable()&&!hasPlant()):playerRoom(key);
            int n=Math.min(key.getCount(),room);
            if(key.isEmpty()||n<=0)return ItemStack.EMPTY;
            var paid=draw(d.ordinal,n);var before=paid.copy();
            moveToPlayerArea(paid);
            if(!paid.isEmpty())deposit(d.ordinal,paid);
            return before;
        }
        var stack = source.getItem();
        if (stack.isEmpty()) return ItemStack.EMPTY;
        var before = stack.copy();
        boolean moved = index >= PLAYER && index < END_PLAYER
                ? playerInventory.showingBelt()?playerInventory.moveToBelt(stack):storeInDrawer(stack)
                : moveToPlayerArea(stack);
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) source.setByPlayer(ItemStack.EMPTY); else source.setChanged();
        source.onTake(p, stack); return before;
    }
    /** Whether Alt-click can take from this slot: the player's inventory, a drawer group or a Belt tab group. */
    public boolean gridSource(int index){
        if(index<0||index>=slots.size())return false;
        var slot=getSlot(index);
        return index>=PLAYER&&index<END_PLAYER||slot instanceof DrawerSlot||playerInventory.isBeltSlot(slot);
    }
    /**
     * Alt-click (#243). With a pinned pattern, one of the clicked item goes into every square whose pattern wants
     * exactly that item (Alt+right: the first such square only). With a loose grid, a stack (Alt+right: one item)
     * goes into the first empty square. Nothing already in the grid is displaced, and only the clicked slot pays.
     */
    private boolean fillGrid(Player p,int index,boolean one){
        if(!gridSource(index)||!getCarried().isEmpty()||showingSides())return false;
        var source=getSlot(index);
        if(!source.isActive()||!source.mayPickup(p))return false;
        var shown=source.getItem();
        if(shown.isEmpty())return false;
        var key=shown.copyWithCount(1);
        var squares=new ArrayList<Integer>();int want=0;
        for(int i=0;i<9&&(squares.isEmpty()||table.isPinned()&&!one);i++){
            var square=getSlot(1+i);var held=square.getItem();
            if(!square.isActive()||!square.mayPlace(key))continue;
            if(table.isPinned()){
                if(!ItemStack.isSameItemSameComponents(table.pattern(i),key))continue;
                if(!held.isEmpty()&&!ItemStack.isSameItemSameComponents(held,key)||held.getCount()>=square.getMaxStackSize(key))continue;
                squares.add(i);want++;
            }else if(held.isEmpty()){squares.add(i);want=one?1:square.getMaxStackSize(key);}
        }
        if(want<=0)return false;
        clearGroupDrag();resetQuickCraft();
        var taken=source.remove(want);
        if(taken.isEmpty())return false;
        if(!ItemStack.isSameItemSameComponents(taken,key)){refund(p,source,taken);return false;}
        for(int i:squares){
            if(taken.isEmpty())break;
            taken=getSlot(1+i).safeInsert(taken,table.isPinned()?1:taken.getCount());
        }
        refund(p,source,taken);
        source.setChanged();
        refresh();broadcastChanges();return true;
    }
    /** Anything a shortcut took but could not place goes back where it came from, or to the player as a last resort. */
    private static void refund(Player p,Slot source,ItemStack rest){
        if(rest.isEmpty())return;
        rest=source.safeInsert(rest,rest.getCount());
        if(!rest.isEmpty())p.getInventory().placeItemBackInInventory(rest);
    }
    /**
     * Ctrl+Shift-click (#243) a grid square: Shift sends it to the player area, so this sends it to the drawer; with
     * the Belt tab open Shift sends it to the belt, so this sends it to the player's inventory. Whatever does not fit stays.
     */
    private boolean gridToOther(Player p,int square){
        if(!getCarried().isEmpty()||showingSides())return false;
        var source=getSlot(1+square);
        if(!source.isActive()||!source.mayPickup(p)||!source.hasItem())return false;
        clearGroupDrag();resetQuickCraft();
        var stack=source.getItem();
        boolean moved=playerInventory.showingBelt()?moveItemStackTo(stack,PLAYER,END_PLAYER,true):storeInDrawer(stack);
        if(!moved)return false;
        if(stack.isEmpty())source.setByPlayer(ItemStack.EMPTY);else source.setChanged();
        source.onTake(p,stack);
        refresh();broadcastChanges();return true;
    }
    private boolean moveToPlayerArea(ItemStack stack){
        return playerInventory.showingBelt()?playerInventory.moveToBelt(stack):moveItemStackTo(stack,PLAYER,END_PLAYER,true);
    }

    /**
     * Ctrl+Shift-click (#132) stores the clicked player stack in supplies; with {@code matching}, Ctrl+Shift+double-click
     * (#482) stores every stack in the player area with the same item and components, as vanilla's Shift+double-click
     * matches. The cursor is left alone, as Shift-click leaves it. Whatever supplies can't take stays where it was.
     */
    private boolean storePlayerStacks(ServerPlayer p,int index,boolean matching){
        if(showingSides())return false;
        clearGroupDrag();resetQuickCraft();
        boolean moved=store.run(p,this,PLAYER,END_PLAYER,index,matching,this::storeInDrawer);
        if(moved)broadcastChanges();
        return moved;
    }

    /** Prefer existing stacks throughout the drawer, then use empty space starting on this viewer's page. */
    private boolean storeInDrawer(ItemStack stack) {
        int preferred=page()*PAGE;
        for(int i=0;i<PAGE;i++)if(getSlot(drawerMenuSlot(preferred+i)).getItem().isEmpty()){preferred+=i;break;}
        int n=stack.getCount()-deposit(preferred,stack).getCount();
        if(n>0)stack.shrink(n);return n>0;
    }

    private static boolean sameRecipe(ProjectCrafting.Plan a, ProjectCrafting.Plan b) {
        return a != null && b != null && a.recipe().id().equals(b.recipe().id()) && ItemStack.matches(a.output(), b.output());
    }
    private static int room(ItemStack old, ItemStack out, int cap) {
        return old.isEmpty() ? cap : ItemStack.isSameItemSameComponents(old,out) ? Math.max(0,cap-old.getCount()) : 0;
    }
    private int playerRoom(ItemStack out) {
        if(playerInventory.showingBelt())return playerInventory.beltRoom(out);
        int total=0;
        for (int i=PLAYER; i<END_PLAYER; i++) {
            var slot = slots.get(i);
            if (slot.mayPlace(out)) total += room(slot.getItem(), out, slot.getMaxStackSize(out));
        }
        return total;
    }
    private boolean fits(ServerPlayer p, ItemStack out, ClickType kind, int button) {
        int n=out.getCount();
        return switch (kind) {
            case QUICK_MOVE -> playerRoom(out) >= n;
            case PICKUP -> room(getCarried(),out,out.getMaxStackSize()) >= n;
            case SWAP -> room(p.getInventory().getItem(button),out,p.getInventory().getMaxStackSize(out)) >= n;
            case THROW -> true;
            default -> false;
        };
    }
    private void deliver(ServerPlayer p, ItemStack out, ClickType kind, int button) {
        if (out.isEmpty()) return;
        if (kind == ClickType.THROW) { p.drop(out, true); return; }
        // Rare recipe callbacks can change components. Never merge two different stacks or discard a result.
        if (kind == ClickType.PICKUP && fits(p,out,kind,button)) {
            setCarried(out.copyWithCount(getCarried().getCount()+out.getCount())); return;
        }
        if (kind == ClickType.SWAP && fits(p,out,kind,button)) {
            var inv=p.getInventory();
            inv.setItem(button,out.copyWithCount(inv.getItem(button).getCount()+out.getCount())); inv.setChanged(); return;
        }
        if (kind == ClickType.QUICK_MOVE) {
            if(playerInventory.showingBelt())playerInventory.moveToBelt(out);
            else
            for (int pass=0; pass<2; pass++) for (int i=END_PLAYER-1; i>=PLAYER && !out.isEmpty(); i--) {
                var slot = slots.get(i); var old = slot.getItem();
                if (old.isEmpty() != (pass==1) || !slot.mayPlace(out)) continue;
                int take = Math.min(out.getCount(),room(old,out,slot.getMaxStackSize(out)));
                if (take>0) { slot.setByPlayer(out.copyWithCount(old.getCount()+take)); out.shrink(take); }
            }
        }
        if (!out.isEmpty()) p.getInventory().placeItemBackInInventory(out);
    }
    private boolean craft(ServerPlayer p, ClickType kind, int button, ProjectCrafting.Plan advertised) {
        if (crafting || table == null || !stillValid(p) || advertised == null) return false;
        if (!table.beginAutoCraft()) return false;
        crafting = true;
        try {
            long paidRevision=table.revision();
            var current = ProjectCrafting.plan(p, table, advertised.recipe().id());
            if (!sameRecipe(advertised,current) || !fits(p,current.output(),kind,button)) return false;
            // Machine callers and other viewers share this guard through all recipe callbacks and refunds.
            var leftovers = ProjectCrafting.remaining(current,p);
            var output = current.output().copy();
            boolean pinned = table.isPinned();
            var refunds=ProjectCrafting.payManual(table,current,leftovers,paidRevision,p);
            if(refunds==null)return false;
            boolean integrationPlan=current.recipe().value() instanceof IntegrationPlan;
            var prevBench=BuilderSkill.beginProjectTableCraft(pinned,integrationPlan);
            try{
                ProjectCrafting.award(current,output,p,this);
            }finally{
                BuilderSkill.endProjectTableCraft(prevBench);
            }
            deliver(p,output,kind,button);
            for(var stack:refunds)p.getInventory().placeItemBackInInventory(stack);
            if(current.recipe().value() instanceof IntegrationPlan plan) plan.recordCompletion(p);
            if (pinned && !Copperline.has(p,"field/project_table")) Copperline.record(p,"field/project_table");
        } finally {
            table.endAutoCraft();
            crafting = false;
            refresh();
        }
        return true;
    }
}
