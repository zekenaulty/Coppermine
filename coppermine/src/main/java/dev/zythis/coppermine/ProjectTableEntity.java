package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import java.util.stream.IntStream;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import dev.zythis.coppermine.MachineItemSides.Face;

/** Native grid slots 0..8; expanded drawer positions 9..251 hold exact counted groups. */
public class ProjectTableEntity extends BaseContainerBlockEntity implements WorldlyContainer, PackedWorkshop.Machine, GolemWorkstation, StationSignalHost {
    /** A workshop may own this same drawer/grid implementation inside its kinetic block entity. */
    /** A detached table whose drawer holds both drawers' stock, for planning only. Never placed or saved. */
    static ProjectTableEntity mergedView(ProjectTableEntity a,ProjectTableEntity b){
        var view=new ProjectTableEntity(a.getBlockPos(),a.getBlockState());
        view.drawer=CountedTableDrawer.concat(a.availableForPlanning(),b.availableForPlanning());
        return view;
    }
    /** Detached payment ledger for ordinary cargo slots. Physical slot capacity is checked on repacking. */
    static ProjectTableEntity cargoView(net.neoforged.neoforge.items.IItemHandler cargo, int slots) {
        var view = new ProjectTableEntity(BlockPos.ZERO, ProjectTableContent.BLOCK.get().defaultBlockState());
        view.drawer = new CountedTableDrawer(slots);
        for (int slot = 0; slot < slots; slot++) view.drawer.migrate(slot, cargo.getStackInSlot(slot));
        return view;
    }
    /** Detached planning view for routine crafting and gardening. Don't advertise named or configured items. */
    static ProjectTableEntity companionInputs(ProjectTableEntity travel, ProjectTableEntity table) {
        travel.drawer = travel.drawer.compactAvailableCopy(item -> item.isComponentsPatchEmpty() ? 0 : Integer.MAX_VALUE);
        if (table != null) {
            var usable = table.drawer.compactAvailableCopy(item ->
                    item.isComponentsPatchEmpty() ? table.protectedUnits(item) : Integer.MAX_VALUE);
            travel.drawer = CountedTableDrawer.concat(travel.drawer, usable);
        }
        return travel;
    }
    /** Detached Builder planning stock, with the same space and protected units as companion planning. */
    ProjectTableEntity builderInputs(java.util.function.Predicate<ItemStack> accepts) {
        var view = new ProjectTableEntity(getBlockPos(), getBlockState());
        var usable = drawer.compactAvailableCopy(item -> accepts.test(item) ? protectedUnits(item) : Integer.MAX_VALUE);
        view.drawer = CountedTableDrawer.concat(view.drawer, usable);
        return view;
    }
    /** First occupied drawer address at or beyond from, or -1 if there is none. */
    int nextSupplySlot(int from) {
        int next = drawer.nextOccupied(Math.max(0, from - GRID));
        return next < 0 ? -1 : next + GRID;
    }
    private CountedTableDrawer availableForPlanning(){
        if(reserves.empty())return drawer;
        return drawer.availableCopy(this::protectedUnits);
    }
    /** A detached copy of this table's stock to try transformations on. Never placed or saved. */
    ProjectTableEntity scratch(){
        var view=new ProjectTableEntity(getBlockPos(),getBlockState());
        view.drawer=drawer.resize(drawer.size());
        view.reserves.copyFrom(reserves);
        return view;
    }
    /** Publish the drawer of a validated, server-thread payment. Grid, modules and ports stay with their own table. */
    void applySupply(ProjectTableEntity paid){
        drawer=paid.drawer;
        setChanged();
    }
    public static ProjectTableEntity at(net.minecraft.world.level.BlockGetter level,BlockPos pos) {
        var be=level.getBlockEntity(pos);
        return be instanceof ProjectTableEntity t?t:be instanceof AdvancedRefineryEntity r?r.table():null;
    }

    /** Consume a complete item order and deposit its results together, or leave every slot unchanged. */
    public boolean transformSupply(List<Ingredient> ingredients,List<ItemStack> outputs,boolean simulate) {
        if(isRemoved()||ingredients.size()>MAX_ORDER)return false;
        var copy=drawer.resize(drawer.size());
        var ordered=new ArrayList<>(ingredients);ordered.removeIf(Ingredient::isEmpty);
        ordered.sort(java.util.Comparator.comparingInt(in->{int n=0;for(int i=0;i<copy.size();i++)if(in.test(copy.preview(i)))n++;return n;}));
        var consumed=new ArrayList<ItemStack>();
        if(!reserveSupply(copy,ordered,consumed))return false;
        for(var stack:consumed)if(stack.hasCraftingRemainingItem()&&!depositSplit(copy,stack.getCraftingRemainingItem()))return false;
        for(var stack:outputs)if(!stack.isEmpty()&&!depositSplit(copy,stack))return false;
        if(!simulate){drawer=copy;setChanged();}
        return true;
    }
    private boolean reserveSupply(CountedTableDrawer stock,List<Ingredient> needs,List<ItemStack> paid){
        if(needs.isEmpty())return true;
        var types=new ArrayList<ItemStack>();
        var counts=new ArrayList<Integer>();
        var slots=new ArrayList<Integer>();
        for(int slot=0;slot<stock.size();slot++){
            int free=spendable(stock,slot);
            if(free>0){types.add(stock.preview(slot));counts.add(free);slots.add(slot);}
        }
        int[] assigned=new int[needs.size()],used=new int[types.size()];
        java.util.Arrays.fill(assigned,-1);
        for(int i=0;i<needs.size();i++)
            if(!augmentSupply(i,needs,types,counts,assigned,used,new boolean[types.size()]))return false;
        for(int group:assigned)paid.add(stock.withdraw(slots.get(group),1,false));
        return true;
    }
    public static final int GRID=9, PAGE=27, PACKED_UNITS=4;
    /** Most positions one order pays at once: a full nine by nine crafting grid. */
    public static final int MAX_ORDER=GridCrafting.CELLS;
    /** Stacks one drawer slot holds before any Storage Matrix is fed. */
    public static final int BASE_STACKS=4;
    /** Items of the actual stack type that fit at the installed depth, bounded even for legacy and custom data. */
    public static int capacity(long stacks,ItemStack s){
        long maxStacks=BASE_STACKS+StorageMatrixItem.MAX_ADDED_STACKS;
        return s.isEmpty()?0:(int)Math.min(64*maxStacks,Math.clamp(stacks,0L,maxStacks)*Math.max(1,s.getMaxStackSize()));
    }

    /** Maximum simultaneously satisfiable recipe positions, including overlapping ingredient tags.
     * The hypothetical transformation never touches stock or the player's crafting grid. */
    int matchingSupplyCount(List<Ingredient> requirements,ItemStack consume,List<ItemStack> expected){
        if(isRemoved()||requirements.size()>16)return -1;
        var copy=drawer.resize(drawer.size());
        if(!consume.isEmpty()){
            boolean found=false;
            for(int i=0;i<copy.size();i++)if(spendable(copy,i)>0&&ItemStack.isSameItemSameComponents(copy.preview(i),consume)){
                copy.withdraw(i,1,false);found=true;break;
            }
            if(!found)return -1;
        }
        for(var s:expected)if(!s.isEmpty()&&!depositSplit(copy,s.copy()))return -1;
        return satisfiedCount(copy,requirements);
    }
    /** Satisfiable positions of {@code needs} after consuming {@code consume} and depositing {@code produce},
     * without touching stock. -1 when that transformation is impossible. Lets a golem refuse a sub-craft that
     * would eat ingredients its own order still needs. */
    int satisfiedAfter(List<Ingredient> needs,List<Ingredient> consume,List<ItemStack> produce){
        if(isRemoved()||needs.size()>WorkshopPlanner.MAX_DEMAND||consume.size()>MAX_ORDER)return -1;
        var copy=drawer.resize(drawer.size());
        var ordered=new ArrayList<>(consume);ordered.removeIf(Ingredient::isEmpty);
        var paid=new ArrayList<ItemStack>();
        if(!ordered.isEmpty()&&!reserveSupply(copy,ordered,paid))return -1;
        for(var stack:paid)if(stack.hasCraftingRemainingItem()&&!depositSplit(copy,stack.getCraftingRemainingItem()))return -1;
        for(var stack:produce)if(!stack.isEmpty()&&!depositSplit(copy,stack.copy()))return -1;
        return satisfiedCount(copy,needs);
    }
    private int satisfiedCount(CountedTableDrawer copy,List<Ingredient> needs){
        var wanted=needs.stream().filter(in->!in.isEmpty()).toList();
        var types=new ArrayList<ItemStack>();var counts=new ArrayList<Integer>();
        for(int i=0;i<copy.size();i++){var sample=copy.preview(i);int n=spendable(copy,i);if(!sample.isEmpty()&&n>0){types.add(sample);counts.add(n);}}
        int[] assignment=new int[wanted.size()],used=new int[types.size()];java.util.Arrays.fill(assignment,-1);
        int matched=0;
        for(int i=0;i<wanted.size();i++)if(augmentSupply(i,wanted,types,counts,assignment,used,new boolean[types.size()]))matched++;
        return matched;
    }
    /** Missing positions for one complete batch after assigning overlapping tags against real stock. */
    List<Ingredient> missingIngredients(List<Ingredient> requirements){
        var needs=requirements.stream().filter(in->!in.isEmpty()).toList();
        var types=new ArrayList<ItemStack>();var counts=new ArrayList<Integer>();
        for(int slot=0;slot<drawer.size();slot++){
            int available=spendable(drawer,slot);
            if(available>0){types.add(drawer.preview(slot));counts.add(available);}
        }
        int[] assigned=new int[needs.size()],used=new int[types.size()];
        java.util.Arrays.fill(assigned,-1);
        var missing=new ArrayList<Ingredient>();
        for(int i=0;i<needs.size();i++){
            if(!augmentSupply(i,needs,types,counts,assigned,used,new boolean[types.size()]))missing.add(needs.get(i));
        }
        return missing;
    }
    static boolean augmentSupply(int need,List<Ingredient> needs,List<ItemStack> types,List<Integer> counts,int[] assigned,int[] used,boolean[] visited){
        for(int group=0;group<types.size();group++){
            if(visited[group]||!needs.get(need).test(types.get(group)))continue;visited[group]=true;
            if(used[group]<counts.get(group)){used[group]++;assigned[need]=group;return true;}
            for(int prior=0;prior<assigned.length;prior++)if(assigned[prior]==group&&augmentSupply(prior,needs,types,counts,assigned,used,visited)){assigned[need]=group;return true;}
        }
        return false;
    }
    private static final int[] NO_SLOTS={};
    private int[] drawerIndices=NO_SLOTS;

    // Query after item registration so the limit includes every loaded mod.
    public static int maxPages() {
        int pages = Math.ceilDiv(net.minecraft.core.registries.BuiltInRegistries.ITEM.size(), PAGE) + 9;
        return pages + (pages & 1);
    }
    private NonNullList<ItemStack> items = NonNullList.withSize(GRID, ItemStack.EMPTY);
    private final DrawerReserves reserves=new DrawerReserves();
    private CountedTableDrawer drawer = newDrawer(PAGE);
    // Historic saves stored only added depth. Credit that investment against the same thresholds.
    private long legacyMatrixStacks;
    private final int[] matrixCounts=new int[StorageMatrixItem.TIER_STACKS.length];
    private int addedDepth;
    private CountedTableDrawer newDrawer(int slots){return new CountedTableDrawer(slots).limit(this::capacity);}
    public long matrixStacks(){return addedDepth;}
    public long stacksPerSlot(){return BASE_STACKS+addedDepth;}
    /** How many of this exact item one drawer slot can accept. */
    public int capacity(ItemStack s){return capacity(stacksPerSlot(),s);}
    private void recomputeDepth(){
        long stacks=Math.min(legacyMatrixStacks,StorageMatrixItem.MAX_ADDED_STACKS);
        for(int tier=0;tier<matrixCounts.length;tier++)stacks+=(long)matrixCounts[tier]*StorageMatrixItem.TIER_STACKS[tier];
        addedDepth=(int)Math.min(stacks,StorageMatrixItem.MAX_ADDED_STACKS);
    }
    int nextMatrixTier(){
        for(int tier=0;tier<matrixCounts.length;tier++)if(addedDepth<StorageMatrixItem.threshold(tier+1))return tier;
        return matrixCounts.length;
    }
    int matrixCount(int tier){return tier>=0&&tier<matrixCounts.length?matrixCounts[tier]:0;}
    int totalInstalledMatrices(){
        int total=0;
        for(int c:matrixCounts)total+=c;
        long rem=legacyMatrixStacks;
        for(int tier=matrixCounts.length-1;tier>=0&&rem>0;tier--){
            int unit=StorageMatrixItem.TIER_STACKS[tier];
            total+=(int)(rem/unit);
            rem%=unit;
        }
        return total;
    }
    int highestRemovableMatrixTier(){
        for(int tier=matrixCounts.length-1;tier>=0;tier--)
            if(matrixCounts[tier]>0||legacyMatrixStacks>=StorageMatrixItem.TIER_STACKS[tier])return tier;
        return -1;
    }
    String matrixEjectBlockReason(){
        int tier=highestRemovableMatrixTier();
        if(tier<0)return "No Storage Matrices installed.";
        long nextStacks=Math.max((long)BASE_STACKS,stacksPerSlot()-StorageMatrixItem.TIER_STACKS[tier]);
        var over=drawer.firstExceedingCapacity(s->capacity(nextStacks,s));
        if(!over.isEmpty()){
            long have=physicalSupply(over);
            int lim=capacity(nextStacks,over);
            return "Withdraw excess "+over.getHoverName().getString()+" ("+have+" > "+lim+") first.";
        }
        for(var subject:reserves.subjects()){
            int keep=reserves.stacks(subject);
            int lim=capacity(nextStacks,subject)/Math.max(1,subject.getMaxStackSize());
            if(keep>lim)return "Lower protected reserve for "+subject.getHoverName().getString()+" ("+keep+" > "+lim+" stacks) first.";
        }
        return null;
    }
    ItemStack ejectMatrix(){
        if(isRemoved()||matrixEjectBlockReason()!=null)return ItemStack.EMPTY;
        int tier=highestRemovableMatrixTier();
        if(tier<0)return ItemStack.EMPTY;
        if(matrixCounts[tier]>0)matrixCounts[tier]--;
        else legacyMatrixStacks=Math.max(0L,legacyMatrixStacks-StorageMatrixItem.TIER_STACKS[tier]);
        recomputeDepth();
        setChanged();
        notifyPorts();
        return new ItemStack(ProjectTableContent.MATRICES.get(tier).get());
    }
    /** Only the next open grade accepts fittings. The caller removes the returned quantity from the held stack. */
    public int feedMatrices(ItemStack held){
        if(isRemoved()||held.isEmpty()||!(held.getItem() instanceof StorageMatrixItem matrix)||matrix.tier!=nextMatrixTier())return 0;
        int toThreshold=StorageMatrixItem.threshold(matrix.tier+1)-addedDepth;
        int count=Math.min(held.getCount(),Math.min(StorageMatrixItem.sockets(matrix.tier)-matrixCounts[matrix.tier],
                Math.ceilDiv(toThreshold,matrix.stacks)));
        if(count<=0)return 0;
        matrixCounts[matrix.tier]+=count;
        recomputeDepth();
        setChanged();
        if(level!=null&&!portable())level.invalidateCapabilities(worldPosition);
        return count;
    }
    private final NonNullList<ItemStack> fittings = NonNullList.create();
    private final NonNullList<ItemStack> pattern = NonNullList.withSize(9, ItemStack.EMPTY);
    private boolean pinned;
    final StationPractice practice=new StationPractice();
    private long revision;
    public enum PortMode {
        STORAGE, INPUT, CRAFTED_OUTPUT, DISABLED, PRODUCTS;
        public String key() { return name().toLowerCase(Locale.ROOT); }
    }
    /** A refinery adds completed process outputs; ordinary tables have only storage and their crafted output. */
    public boolean supportsProducts(){return false;}
    // Omitted faces, including all faces of a pre-0.12 workshop, use the original drawer behavior.
    private final EnumMap<Face,PortMode> ports=new EnumMap<>(Face.class);
    private final List<GolemWorkstation.Lease> workerLeases=new ArrayList<>();
    private final WorkshopCoordinator coordinator = new WorkshopCoordinator(this);
    public WorkshopCoordinator coordinator() {return coordinator;}
    private ItemStack bufferedCraft=ItemStack.EMPTY;
    private boolean crafting;
    public Direction front() { return getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING); }
    final StationItemTransfer transfers=new StationItemTransfer(this);
    /** The face's direct transfer (#159): a mix of {@link StationItemTransfer#TO_BLOCK} and {@code FROM_BLOCK}. */
    public int transferFlow(Face face){return transfers.flow(face);}
    public boolean setTransfer(Face face,int flow){
        if(isRemoved()||portable()||!transfers.set(face,flow))return false;
        setChanged();return true;
    }
    /** This station's own view of one world face. The automated view spends only stock above drawer reserves. */
    net.neoforged.neoforge.items.IItemHandler itemPort(Direction side,boolean automated){
        var plant=owningRefinery();
        return plant!=null?new RefineryItemPort(plant,side,automated):new ProjectTableItemPort(this,side,automated);
    }
    /** The pause is read first, so transfers hold at once. The outputs then drive the channels (#162). */
    void transferTick(){if(level instanceof ServerLevel sl){coordinator.checkBuilder(sl);signals.tick(sl);controls.tick(sl.getGameTime());transfers.tick(sl);channels.tick(sl);}}
    /** The 96 redstone channel endpoints, six faces by sixteen colours (#171). */
    final StationChannels channels=new StationChannels(this);
    public StationChannels channels(){return channels;}
    /** The built-in pause input and status outputs, bound to endpoints (#162). */
    final StationSignals signals=new StationSignals(this);
    /** Installed levers and buttons, bound to endpoints (#212). */
    final StationControls controls=new StationControls(this);
    {channels.addWriter(signals);channels.addWriter(controls);}
    public StationSignals signals(){return signals;}
    @Override public boolean offersSignal(StationSignals.Role role){return !role.refineryOnly || owningRefinery()!=null;}
    @Override public boolean canViewChannels(Player player){return !isRemoved() && stillValid(player) && canOpen(player);}
    public StationControls controls(){return controls;}
    /** Every drawer group holds an item, so a new kind of item has nowhere to go. */
    @Override public boolean drawerFull(){return drawer.occupiedGroups()>=drawer.size();}
    /** A new station joins the conduit networks beside it. One that leaves drops out at their next refresh. */
    @Override public void onLoad(){super.onLoad();if(level instanceof ServerLevel sl)ConduitRedstone.invalidate(sl);}
    public PortMode sideMode(Face face) { return ports.getOrDefault(face,PortMode.STORAGE); }
    public PortMode sideMode(Direction side) { return sideMode(Face.fromWorld(front(),side==null?Direction.UP:side)); }
    public boolean setSideMode(Face face,PortMode mode) {
        if(isRemoved() || mode==null || face==null || mode==PortMode.PRODUCTS&&!supportsProducts() || sideMode(face)==mode) return false;
        if(mode==PortMode.STORAGE) ports.remove(face); else ports.put(face,mode);
        transfers.fit(face);
        setChanged(); notifyPorts(); return true;
    }
    public boolean resetSides() {
        if(ports.isEmpty() && transfers.empty() || isRemoved()) return false;
        ports.clear(); transfers.clear(); setChanged(); notifyPorts(); return true;
    }
    private void notifyPorts() {
        if(!portable()&&level instanceof ServerLevel sl) {
            sl.invalidateCapabilities(worldPosition);
            sl.updateNeighborsAt(worldPosition,getBlockState().getBlock());
        }
    }
    @Override public void setBlockState(BlockState state) {
        var was=getBlockState(); super.setBlockState(state);
        var facing=BlockStateProperties.HORIZONTAL_FACING;
        if(was.hasProperty(facing) && state.hasProperty(facing) && was.getValue(facing)!=state.getValue(facing)) notifyPorts();
    }
    public ItemStack bufferedCraft() { return bufferedCraft.copy(); }
    boolean beginAutoCraft() { if(crafting || isRemoved()) return false; crafting=true; return true; }
    void endAutoCraft() { crafting=false; }
    // All slot deltas and paid leftovers become visible together, before any listener can inspect them.
    void commitCounted(ItemStack[] types,int[] counts,ItemStack rest) {
        commitCounted(types,counts,rest,ItemStack.EMPTY,null);
    }
    void commitCounted(ItemStack[] types,int[] counts,ItemStack rest,ItemStack crafted,ServerPlayer player) {
        if(isRemoved()||types.length!=counts.length||types.length!=0&&types.length!=getContainerSize())throw new IllegalArgumentException("Invalid table transaction");
        if(rest!=null)CountedTableDrawer.legal(rest);
        if(types.length!=0){
            for(int i=0;i<GRID;i++)if(types[i]!=null&&(counts[i]<0||counts[i]>types[i].getMaxStackSize()||(counts[i]==0)!=types[i].isEmpty()))
                throw new IllegalArgumentException("Invalid grid edit");
            drawer.validateEdits(types,counts,GRID);
            for(int i=0;i<GRID;i++)if(types[i]!=null)items.set(i,counts[i]==0?ItemStack.EMPTY:types[i].copyWithCount(counts[i]));
            drawer.applyEdits(types,counts,GRID);
        }
        if(rest!=null)bufferedCraft=rest.copy();
        practice.craft(crafted,1,player);
        setChanged();
    }
    void setBufferedCraft(ItemStack stack) { bufferedCraft=stack.copy(); setChanged(); }
    public ItemStack takeBufferedCraft(int max,boolean simulate) {
        if(isRemoved() || max<=0 || bufferedCraft.isEmpty()) return ItemStack.EMPTY;
        int n=Math.min(max,bufferedCraft.getCount());
        if(simulate) return bufferedCraft.copyWithCount(n);
        var taken=bufferedCraft.split(n);
        if(bufferedCraft.isEmpty()) bufferedCraft=ItemStack.EMPTY;
        setChanged(); return taken;
    }
    public ProjectTableEntity(BlockPos pos, BlockState state) { super(ProjectTableContent.ENTITY.get(), pos, state); }
    public boolean isPinned() { return pinned; }
    public ItemStack pattern(int index) { return pattern.get(index).copy(); }
    public long revision() { return revision; }
    public int drawerSlots() { return drawer.size(); }
    long physicalSupplyType(net.minecraft.world.item.Item item) {return drawer.typeCount(item);}
    public int reserveStacks(ItemStack item){return reserves.stacks(item);}
    public int maxReserveStacks(ItemStack item){return item.isEmpty()?0:capacity(item)/item.getMaxStackSize();}
    public boolean setReserveStacks(ItemStack item,int stacks){
        if(item.isEmpty()||stacks<0||stacks>maxReserveStacks(item))return false;
        if(reserves.set(item,stacks))setChanged();
        return true;
    }
    public long physicalSupply(ItemStack item){return drawer.exactCount(item);}
    public long availableSupply(ItemStack item){return Math.max(0L,physicalSupply(item)-protectedUnits(item));}
    int protectedUnits(ItemStack item){
        return (int)Math.min(Integer.MAX_VALUE,(long)reserveStacks(item)*item.getMaxStackSize());
    }
    /** Each drawer group with what automated work may spend of it, reserves already held back. Read only (#165). */
    List<java.util.Map.Entry<ItemStack,Long>> spendableGroups(){
        var out=new ArrayList<java.util.Map.Entry<ItemStack,Long>>();
        if(isRemoved())return out;
        for(int i=0;i<drawer.size();i++){
            int n=spendable(drawer,i);
            if(n>0)out.add(java.util.Map.entry(drawer.preview(i).copyWithCount(1),(long)n));
        }
        return out;
    }
    private int spendable(CountedTableDrawer source,int slot){
        int n=source.count(slot);
        return n<=0||reserves.empty()?n:Math.max(0,n-protectedUnits(source.preview(slot)));
    }
    public int automationCount(int physicalSlot){return isRemoved()?0:spendable(drawer,physicalSlot-GRID);}
    public ItemStack withdrawAutomated(int physicalSlot,int amount,boolean simulate){
        return withdrawDrawer(physicalSlot,Math.min(amount,automationCount(physicalSlot)),simulate);
    }
    List<ItemStack> reserveSubjects(){return reserves.subjects();}
    String reserveHint(List<Ingredient> missing){
        if(reserves.empty())return "";
        for(var key:reserves.subjects())
            if(physicalSupply(key)>0&&missing.stream().anyMatch(in->in.test(key)))return reserveHint(key);
        return "";
    }
    String reserveHint(ItemStack item){
        int stacks=reserveStacks(item);
        return stacks==0?"":" · Protected "+item.getHoverName().getString()+" ("+stacks+(stacks==1?" stack)":" stacks)");
    }
    public int drawerCount(int physicalSlot) {return isRemoved()?0:drawer.count(physicalSlot-GRID);}
    public ItemStack drawerPreview(int physicalSlot){return isRemoved()?ItemStack.EMPTY:drawer.preview(physicalSlot-GRID);}
    public ItemStack depositDrawer(int preferredPhysicalSlot,ItemStack stack,boolean simulate) {
        return depositDrawer(preferredPhysicalSlot,stack,simulate,null);
    }
    ItemStack depositDrawer(int preferredPhysicalSlot,ItemStack stack,boolean simulate,Player player) {
        if(isRemoved()||stack.isEmpty())return stack;
        if(beltWorkshop!=null&&!BeltContent.canStore(player,stack))return stack;
        if(preferredPhysicalSlot!=-1&&(preferredPhysicalSlot<GRID||preferredPhysicalSlot>=getContainerSize()))return stack;
        var rem=drawer.deposit(preferredPhysicalSlot-GRID,stack,simulate);
        if(!simulate&&rem.getCount()<stack.getCount())setChanged();
        return rem;
    }
    public ItemStack withdrawDrawer(int physicalSlot,int amount,boolean simulate) {
        if(isRemoved())return ItemStack.EMPTY;
        var result=drawer.withdraw(physicalSlot-GRID,amount,simulate);
        if(!simulate&&!result.isEmpty())setChanged();
        return result;
    }
    /**
     * Fitted station modules (crouch-use one on a table or refinery). They are part of the station, not its stock:
     * they stay through packing and the in-place refinery upgrade, and come back on Reset.
     */
    private final java.util.List<ItemStack> modules=new java.util.ArrayList<>();
    final WorkshopSurvey survey = new WorkshopSurvey();
    public java.util.List<ItemStack> modules(){return modules.stream().map(ItemStack::copy).toList();}
    public boolean hasModule(StationModule kind){for(var m:modules)if(StationModule.of(m)==kind)return true;return false;}
    /** Fit one module; false when it is not a module or this kind is already fitted. */
    AdvancedRefineryEntity owningRefinery(){return null;}
    public boolean installModule(ItemStack held){
        var kind=StationModule.of(held);
        if(isRemoved()||kind==null||hasModule(kind))return false;
        if(kind==StationModule.TRANSIT&&portable())return false;
        if(kind==StationModule.COORDINATOR&&carrier!=null)return false;
        if(kind.refineryOnly&&owningRefinery()==null)return false;
        modules.add(held.copyWithCount(1));setChanged();
        var plant=owningRefinery();
        if(plant!=null)plant.onModulesChanged();
        return true;
    }
    /**
     * Order Ledgers fitted to this station's order book (#169). Like modules they belong to the station and travel
     * with it through packing, belts and the in-place refinery upgrade. They count only on an Advanced Refinery.
     */
    private final java.util.List<ItemStack> ledgers=new java.util.ArrayList<>();
    public int orderLedgers(){return ledgers.size();}
    int activeOrderLedgers(){return ledgers.isEmpty()||RefineryComponents.refinery(this)==null?0:ledgers.size();}
    ItemStack ledgerStack(){return ledgers.isEmpty()?ItemStack.EMPTY:ledgers.getLast().copy();}
    boolean installLedger(ItemStack held){
        if(isRemoved()||!held.is(CoordinatorContent.LEDGER.get())||ledgers.size()>=WorkshopCoordinator.MAX_LEDGERS)return false;
        ledgers.add(held.copyWithCount(1));setChanged();
        return true;
    }
    /** Shrinking the book never deletes orders. Over capacity it just refuses new ones until it is back under. */
    ItemStack ejectLedger(){
        if(isRemoved()||ledgers.isEmpty())return ItemStack.EMPTY;
        var removed=ledgers.removeLast();setChanged();
        return removed;
    }
    /**
     * This table's own fluid storage (#172): Create copper Fluid Tanks fitted from the Components rack, behind the
     * same Toolmaking Module gate as a refinery's. A refinery takes the tanks and fluids over when the table is
     * upgraded, so an embedded table's pool stays empty and {@link #fluidPool()} answers the refinery's instead.
     */
    final RefineryFluidPool fluids=RefineryFluidPool.forStation(this::fluidsChanged);
    private int fluidTanksSeen;
    private void fluidsChanged(){
        setChanged();
        if(fluids.installedTanks()!=fluidTanksSeen){
            fluidTanksSeen=fluids.installedTanks();
            if(level!=null&&!portable())level.invalidateCapabilities(worldPosition);
        }
    }
    /** The pool this station's fluid controls act on: its refinery's when it has one, otherwise its own. */
    public RefineryFluidPool fluidPool(){
        var plant=RefineryComponents.refinery(this);
        return plant!=null?plant.fluids:fluids;
    }
    /** Conduits and pipes reach a placed table's pool once it has a tank; a refinery exposes its own port instead. */
    net.neoforged.neoforge.fluids.capability.IFluidHandler fluidPort(){
        if(isRemoved()||portable()||owningRefinery()!=null||!fluids.expanded())return null;
        return new WorkshopFluidPort(this,fluids);
    }
    ItemStack moduleStack(StationModule kind){
        for(var m:modules)if(StationModule.of(m)==kind)return m.copy();
        return ItemStack.EMPTY;
    }
    ItemStack ejectModule(StationModule kind){
        if(isRemoved()||kind==null)return ItemStack.EMPTY;
        for(int i=modules.size()-1;i>=0;i--){
            if(StationModule.of(modules.get(i))!=kind)continue;
            var removed=modules.remove(i);
            if(kind==StationModule.SURVEY_RECEIVER)survey.clear();
            setChanged();
            var plant=owningRefinery();
            if(plant!=null)plant.onModulesChanged();
            return removed;
        }
        return ItemStack.EMPTY;
    }
    public int occupiedDrawerGroups(){return drawer.occupiedGroups();}
    private int fittedDrawerUnits(){int n=0;for(var s:fittings)n+=drawerUnits(s);return n;}
    private int preTableBeltPages(){return beltWorkshop==null?0:Math.max(0,drawerSlots()/PAGE-1-fittedDrawerUnits());}
    int removableDrawerCount(boolean packed){
        return packed?packedBarrelDrawers()+preTableBeltPages()/PACKED_UNITS
            :barrelDrawers()+preTableBeltPages();
    }
    String drawerEjectBlockReason(boolean packed){
        int units=packed?PACKED_UNITS:1;
        if(removableDrawerCount(packed)<=0||drawerSlots()-units*PAGE<PAGE)return "None installed.";
        int nextSlots=drawerSlots()-units*PAGE;
        int groups=drawer.occupiedGroups();
        if(groups>nextSlots)return "Drawer holds "+groups+" item groups; consolidate to "+nextSlots+" or fewer first.";
        return null;
    }
    ItemStack ejectDrawer(boolean packed){
        if(isRemoved()||drawerEjectBlockReason(packed)!=null)return ItemStack.EMPTY;
        int units=packed?PACKED_UNITS:1;
        int nextSlots=drawerSlots()-units*PAGE;
        var shrunk=drawer.shrinkLossless(nextSlots);
        if(shrunk==null)return ItemStack.EMPTY;
        ItemStack returned=ItemStack.EMPTY;
        for(int i=fittings.size()-1;i>=0;i--){
            if(drawerUnits(fittings.get(i))==units){returned=fittings.remove(i);break;}
        }
        if(returned.isEmpty())returned=new ItemStack(packed?ProjectTableContent.PACKED_BARREL_DRAWER.get():ProjectTableContent.BARREL_DRAWER.get());
        drawer=shrunk;
        drawerIndices=NO_SLOTS;
        var plant=owningRefinery();
        if(plant!=null)plant.clampWashCursor();
        setChanged();
        notifyPorts();
        return returned;
    }
    public int barrelDrawers() { return (int) fittings.stream().filter(s -> drawerUnits(s)==1).count(); }
    public int packedBarrelDrawers() { return (int) fittings.stream().filter(s -> drawerUnits(s)==PACKED_UNITS).count(); }
    static int drawerUnits(ItemStack stack) {
        if(stack.isEmpty()) return 0;
        if(stack.is(ProjectTableContent.BARREL_DRAWER.get())) return 1;
        return stack.is(ProjectTableContent.PACKED_BARREL_DRAWER.get()) ? PACKED_UNITS : 0;
    }
    /** For fixtures and installers that have a plain fitting. Gameplay stores the actual stack's components. */
    public boolean installDrawer(boolean packed) {
        return installDrawer(new ItemStack(packed ? ProjectTableContent.PACKED_BARREL_DRAWER.get() : ProjectTableContent.BARREL_DRAWER.get()));
    }
    boolean installDrawer(ItemStack held) {
        int add=drawerUnits(held);
        if(isRemoved() || add==0 || drawerSlots()/PAGE+add>maxPages()) return false;
        drawer=drawer.resize(drawer.size()+add*PAGE);
        fittings.add(held.copyWithCount(1));
        setChanged();
        if(level!=null&&!portable()) level.invalidateCapabilities(worldPosition);
        return true;
    }
    @Override public boolean canResetMachine() { return isEmpty() && bufferedCraft.isEmpty() && !coordinator.configured() && fluids.isEmpty(); }
    @Override public boolean isFactoryDefault() { return practice.total()==0 && canResetMachine() && !pinned && drawerSlots()==PAGE && ports.isEmpty() && transfers.empty() && !channels.hasLabels() && !signals.hasBindings() && controls.isEmpty() && addedDepth==0 && modules.isEmpty() && ledgers.isEmpty() && fluids.installedTanks()==0 && reserves.empty(); }
    @Override public void resetMachine(ServerPlayer player) {
        if (isRemoved() || !canResetMachine()) return;
        // Return the original fitted stacks (including item components) once. Fittings are never drawer stock.
        var removed=new java.util.ArrayList<>(fittings);
        fittings.clear();
        practice.load(new CompoundTag());
        drawer=newDrawer(PAGE);
        for(int tier=0;tier<matrixCounts.length;tier++){
            if(matrixCounts[tier]>0)removed.add(new ItemStack(ProjectTableContent.MATRICES.get(tier).get(),matrixCounts[tier]));
            matrixCounts[tier]=0;
        }
        legacyMatrixStacks=StorageMatrixItem.refundLegacy(legacyMatrixStacks,removed);
        if(legacyMatrixStacks>0)Copperline.say(player,"More legacy matrices remain in the table. Reset again to collect them.");
        recomputeDepth();
        removed.addAll(modules);modules.clear();removed.addAll(ledgers);ledgers.clear();reserves.clear();survey.clear();
        removed.addAll(fluids.clearTanksForReset());fluidTanksSeen=0;
        pattern.clear();
        pinned=false;
        ports.clear();
        transfers.clear();
        channels.clearLabels();
        signals.clear();
        removed.addAll(controls.ejectAll());
        setChanged();
        notifyPorts();
        for (var fitting:removed) player.getInventory().placeItemBackInInventory(fitting);
    }
    /** Move actual grid ingredients into the counted drawer, preserving the pin and any overflow. */
    void stowGrid() {
        var next = drawer.resize(drawer.size());
        var remainder = NonNullList.withSize(GRID, ItemStack.EMPTY);
        boolean moved = false;
        for (int i = 0; i < GRID; i++) {
            var ingredient = items.get(i);
            var left = next.deposit(-1, ingredient, false);
            remainder.set(i, left);
            moved |= left.getCount() < ingredient.getCount();
        }
        if (moved) {
            items = remainder;
            drawer = next;
            setChanged();
        }
    }

    /** Commissioning has checked the empty grid and resolved this recipe on the server. Ghosts only. */
    void workshopPattern(java.util.List<ItemStack> samples) {
        for (int i = 0; i < 9; i++) pattern.set(i, samples.get(i).copyWithCount(1));
        pinned = true;
        setChanged();
    }

    public void setPinned(boolean value) {
        if (value == pinned) return;
        for (int i = 0; i < 9; i++) pattern.set(i, value ? items.get(i).copyWithCount(1) : ItemStack.EMPTY);
        pinned = value;
        setChanged();
    }
    private CompanionGolem carrier;
    private BeltWorkshop beltWorkshop;
    void attachTo(CompanionGolem companion){carrier=companion;controls.rest();}
    void attachTo(BeltWorkshop belt){beltWorkshop=belt;controls.rest();}
    BeltDocks docks(){return beltWorkshop==null||beltWorkshop.table()!=this?null:beltWorkshop.docks;}
    CompanionGolem carrier(){return carrier;}
    ArtisanGolemEntity dockedArtisan(){return null;}
    ItemStack portableBelt(){
        var artisan=dockedArtisan();
        if(artisan!=null&&artisan.docks!=null)return artisan.docks.host.belt();
        return beltWorkshop==null?ItemStack.EMPTY:beltWorkshop.belt();
    }
    boolean portableTransferAccessible(net.minecraft.world.entity.player.Player player){
        if(dockedArtisan()!=null)return dockedArtisan().dockValid(player);
        return beltWorkshop!=null?beltWorkshop.accessible(player)&&beltWorkshop.table()==this
            :carrier!=null&&carrier.canUseWorkshop(player)&&carrier.workshop().table()==this;
    }
    @Override public boolean portable(){return carrier!=null||beltWorkshop!=null||dockedArtisan()!=null;}
    int portableKind(){return beltWorkshop!=null?2:carrier!=null?1:dockedArtisan()!=null?3:0;}
    AdvancedRefineryEntity portableRefinery(){return beltWorkshop!=null?beltWorkshop.refinery():carrier!=null?carrier.workshop().refinery():null;}
    void openPortableControls(ServerPlayer player){if(beltWorkshop!=null)beltWorkshop.openControls(player);else if(carrier!=null)carrier.openControls(player);}
    /** The Work Belt owns one counted drawer; its metadata never contains a second copy. */
    void beltStorage(CountedTableDrawer stock,int depth){
        drawer=stock.limit(this::capacity);
        long known=0;for(int tier=0;tier<matrixCounts.length;tier++)known+=(long)matrixCounts[tier]*StorageMatrixItem.TIER_STACKS[tier];
        legacyMatrixStacks=Math.max(0,depth-known);recomputeDepth();revision++;
    }
    CountedTableDrawer beltStorage(){return drawer;}
    CountedTableDrawer planRefineryOutput(){return drawer.resize(drawer.size());}
    void commitRefineryOutput(CountedTableDrawer planned){
        if(isRemoved()||planned.size()!=drawer.size())throw new IllegalStateException("Invalid refinery drawer transaction");
        drawer=planned;
        setChanged();
    }
    @Override public boolean stillValid(net.minecraft.world.entity.player.Player player){
        if(beltWorkshop!=null)return beltWorkshop.accessible(player)&&beltWorkshop.table()==this;
        return carrier==null?super.stillValid(player):carrier.canUseWorkshop(player)&&carrier.workshop().table()==this;
    }
    @Override public void setChanged() { revision++; if(beltWorkshop!=null)beltWorkshop.changed();else if(!portable())super.setChanged(); }
    @Override public int getContainerSize() { return GRID+drawerSlots(); }
    // BaseContainerBlockEntity stores these nine legal grid stacks in minecraft:container. The large
    // quantities have exactly one owner, in TableDrawerGroups within minecraft:block_entity_data.
    @Override protected NonNullList<ItemStack> getItems() { return items; }
    @Override protected void setItems(NonNullList<ItemStack> slots) {
        if(slots.size()!=GRID)throw new IllegalArgumentException("Unexpected Project Table grid size");
        items=slots;
    }
    @Override public ItemStack getItem(int i){
        if(i<0||isRemoved())return ItemStack.EMPTY;
        return i<GRID?items.get(i):drawer.view(i-GRID);
    }
    @Override public void setItem(int i,ItemStack stack){
        if(isRemoved())return;
        if(i<GRID){CountedTableDrawer.legal(stack);super.setItem(i,stack);return;}
        drawer.setView(i-GRID,stack);setChanged();
    }
    @Override public ItemStack removeItem(int i,int amount){
        if(isRemoved()||i<0||amount<=0)return ItemStack.EMPTY;
        if(i<GRID)return super.removeItem(i,amount);
        var result=drawer.removeLive(i-GRID,amount);
        if(!result.isEmpty())setChanged();
        return result;
    }
    @Override public ItemStack removeItemNoUpdate(int i) {
        if(isRemoved()||i<0)return ItemStack.EMPTY;
        var removed=i<GRID?super.removeItemNoUpdate(i):drawer.removeLive(i-GRID,Integer.MAX_VALUE);
        if(!removed.isEmpty())revision++;
        return removed;
    }
    @Override public boolean isEmpty(){return super.isEmpty()&&drawer.empty();}
    @Override public int countItem(net.minecraft.world.item.Item target){
        long n=0;for(var s:items)if(s.is(target))n+=s.getCount();
        for(int i=0;i<drawer.size();i++)if(drawer.view(i).is(target))n+=drawer.count(i);
        return (int)Math.min(Integer.MAX_VALUE,n);
    }
    @Override public void clearContent(){super.clearContent();drawer=newDrawer(drawerSlots());bufferedCraft=ItemStack.EMPTY;setChanged();}
    @Override protected void applyImplicitComponents(net.minecraft.world.level.block.entity.BlockEntity.DataComponentInput input){
        super.applyImplicitComponents(input);
        // Placed or fitted from its item, never reloaded with its chunk: nothing counted before it was packed may fire.
        controls.rest();
        // Before the counted format, packed tables put their entire physical drawer in vanilla
        // CONTAINER. BlockItem applies fittings first, so every historical physical slot fits here.
        var old=input.get(net.minecraft.core.component.DataComponents.CONTAINER);
        if(old!=null){
            var packed=NonNullList.withSize(getContainerSize(),ItemStack.EMPTY);old.copyInto(packed);
            for(int i=GRID;i<packed.size();i++)drawer.migrate(i-GRID,packed.get(i));
        }
    }
    @Override protected Component getDefaultName() { return Component.translatable("block.coppermine.project_table"); }
    // A station rail replaces the client view directly; the server still removes the previous menu normally.
    @Override public boolean shouldTriggerClientSideContainerClosingOnOpen() { return false; }
    @Override protected AbstractContainerMenu createMenu(int id, Inventory inventory) {
        return new ProjectTableMenu(id, inventory, this);
    }
    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        saveStation(tag,registries,true);
    }
    CompoundTag saveForBelt(HolderLookup.Provider registries){
        var tag=new CompoundTag();
        saveStation(tag,registries,false);
        return tag;
    }
    private void saveStation(CompoundTag tag,HolderLookup.Provider registries,boolean includeStock){
        super.saveAdditional(tag, registries);
        practice.save(tag);
        coordinator.write(tag,registries);
        reserves.write(tag,registries);
        var surveyData = survey.save();
        if (!surveyData.isEmpty()) tag.put("WorkshopSurvey", surveyData);
        if(!ports.isEmpty()) {
            var assignments=new CompoundTag();
            ports.forEach((face,mode)->assignments.putString(face.key(),mode.key()));
            tag.put("TableItemSides",assignments);
        }
        transfers.save(tag);
        channels.save(tag);
        signals.save(tag);
        controls.save(tag, registries);
        if(!bufferedCraft.isEmpty()) tag.put("TableCraftBuffer",bufferedCraft.save(registries));
        if(legacyMatrixStacks>0)tag.putLong("MatrixStacks",legacyMatrixStacks);
        if(java.util.Arrays.stream(matrixCounts).anyMatch(n->n>0))tag.putIntArray("StorageMatrixCounts",matrixCounts.clone());
        if(!modules.isEmpty()){var list=new ListTag();for(var m:modules)list.add(m.save(registries));tag.put("StationModules",list);}
        if(!ledgers.isEmpty()){var list=new ListTag();for(var m:ledgers)list.add(m.save(registries));tag.put("OrderLedgers",list);}
        if(fluids.expanded()||!fluids.isEmpty()){var pool=new CompoundTag();fluids.write(pool,registries);tag.put(RefineryFluidPool.STATION_KEY,pool);}
        if(!fittings.isEmpty()){
            // Fittings are unordered. ContainerHelper's byte-sized slot wraps after 256 entries.
            var list=new ListTag();
            for(var fitting:fittings)list.add(fitting.save(registries));
            tag.put("BarrelDrawerFittings",list);
        }
        ContainerHelper.saveAllItems(tag,items,registries);
        // A portable belt stores its drawer once in Stock, outside the embedded station.
        if(includeStock){
            var groups=drawer.save(registries);
            if(!groups.isEmpty())tag.put("TableDrawerGroups",groups);
        }
        if (pinned) {
            CompoundTag plan = new CompoundTag();
            ContainerHelper.saveAllItems(plan, pattern, registries);
            tag.put("PinnedPlan", plan);
        }
        if (!workerLeases.isEmpty()) {
            var leasesTag = new ListTag();
            for (var lease : workerLeases) {
                var entry = new CompoundTag();
                entry.putUUID("Id", lease.workerId());
                entry.putLong("Pos", lease.workerPos().asLong());
                entry.putString("Role", lease.role());
                if(!lease.pending().isEmpty()){
                    var pending=new CompoundTag();
                    lease.pending().forEach((item,count)->pending.putLong(item.toString(),count));
                    entry.put("PaidOutput",pending);
                }
                if(!lease.pending().isEmpty() || lease.paidOrder()!=0){
                    entry.putLong("PaidOrder",lease.paidOrder());
                    entry.putLong("PaidVersion",lease.paidVersion());
                }
                leasesTag.add(entry);
            }
            tag.put("GolemLeases", leasesTag);
        }
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        practice.load(tag);
        survey.load(tag.getCompound("WorkshopSurvey"), WorkshopSurvey.STATION_LIMIT);
        reserves.read(tag,registries);
        ports.clear();
        var assignments=tag.getCompound("TableItemSides");
        for(var face:Face.values()) for(var mode:PortMode.values())
            if(mode!=PortMode.STORAGE && mode.key().equals(assignments.getString(face.key())))
                ports.put(face,mode==PortMode.PRODUCTS&&!supportsProducts()?PortMode.DISABLED:mode);
        transfers.load(tag);
        channels.load(tag);
        signals.load(tag);
        controls.load(tag, registries);
        bufferedCraft=ItemStack.parseOptional(registries,tag.getCompound("TableCraftBuffer"));
        fittings.clear();
        var savedFittings=tag.contains("BarrelDrawerFittings",Tag.TAG_COMPOUND)
                ? tag.getCompound("BarrelDrawerFittings").getList("Items",Tag.TAG_COMPOUND)
                : tag.getList("BarrelDrawerFittings",Tag.TAG_COMPOUND);
        int units=0;
        for(var entry:savedFittings){
            var stack=ItemStack.parseOptional(registries,(CompoundTag)entry);
            int add=drawerUnits(stack);
            if(add==0 || units+add>=maxPages())continue;
            units+=add;
            fittings.add(stack.copyWithCount(1));
        }
        legacyMatrixStacks=Math.max(0,tag.getLong("MatrixStacks"));
        // A valid old matrix is worth a multiple of four stacks.
        legacyMatrixStacks-=legacyMatrixStacks%StorageMatrixItem.TIER_STACKS[0];
        int[] installed=tag.getIntArray("StorageMatrixCounts");
        for(int i=0;i<matrixCounts.length;i++)matrixCounts[i]=i<installed.length?Math.clamp(installed[i],0,StorageMatrixItem.sockets(i)):0;
        recomputeDepth();
        coordinator.read(tag,registries);
        modules.clear();
        for(var entry:tag.getList("StationModules",Tag.TAG_COMPOUND)){var m=ItemStack.parseOptional(registries,(CompoundTag)entry);if(StationModule.of(m)!=null)modules.add(m);}
        ledgers.clear();
        for(var entry:tag.getList("OrderLedgers",Tag.TAG_COMPOUND)){
            var m=ItemStack.parseOptional(registries,(CompoundTag)entry);
            if(m.is(CoordinatorContent.LEDGER.get())&&ledgers.size()<WorkshopCoordinator.MAX_LEDGERS)ledgers.add(m.copyWithCount(1));
        }
        fluids.read(tag.getCompound(RefineryFluidPool.STATION_KEY),registries);
        fluidTanksSeen=fluids.installedTanks();
        drawer=newDrawer(PAGE*(units+1));
        items=NonNullList.withSize(GRID,ItemStack.EMPTY);
        var old=NonNullList.withSize(getContainerSize(),ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag,old,registries);
        for(int i=0;i<GRID;i++)items.set(i,old.get(i));
        if(tag.contains("TableDrawerGroups",net.minecraft.nbt.Tag.TAG_LIST))drawer.load(tag.getList("TableDrawerGroups",net.minecraft.nbt.Tag.TAG_COMPOUND),registries);
        else for(int i=GRID;i<old.size();i++)drawer.migrate(i-GRID,old.get(i));
        pattern.clear();
        pinned = tag.contains("PinnedPlan", 10);
        if (pinned) ContainerHelper.loadAllItems(tag.getCompound("PinnedPlan"), pattern, registries);
        workerLeases.clear();
        if (tag.contains("GolemLeases", Tag.TAG_LIST)) {
            var leasesTag = tag.getList("GolemLeases", Tag.TAG_COMPOUND);
            for (int i = 0; i < leasesTag.size(); i++) {
                var entry = leasesTag.getCompound(i);
                if (entry.hasUUID("Id") && entry.contains("Pos")) {
                    var pending=new java.util.HashMap<net.minecraft.resources.ResourceLocation,Long>();
                    var paid=entry.getCompound("PaidOutput");
                    for(var key:paid.getAllKeys()){
                        var item=net.minecraft.resources.ResourceLocation.tryParse(key);
                        if(item!=null&&paid.getLong(key)>0)pending.put(item,paid.getLong(key));
                    }
                    workerLeases.add(new GolemWorkstation.Lease(
                            entry.getUUID("Id"),
                            BlockPos.of(entry.getLong("Pos")),
                            entry.getString("Role"),java.util.Map.copyOf(pending),
                            entry.contains("PaidOrder")?entry.getLong("PaidOrder"):pending.isEmpty()?0:-1,
                            entry.getLong("PaidVersion")));
                }
            }
        }
        revision++;
    }

    public void clearWorkerLeasesForPacking() {
        if (!workerLeases.isEmpty()) {
            workerLeases.clear();
            super.setChanged();
        }
    }

    void rememberPaidOutput(UUID id,java.util.Map<net.minecraft.resources.ResourceLocation,Long> pending,WorkshopCoordinator.Job job) {
        boolean finite=job!=null && job.once() && coordinator.owns(job);
        long order=finite?job.orderId():0,version=finite?job.version():0;
        for(int i=0;i<workerLeases.size();i++){
            var lease=workerLeases.get(i);
            if(!lease.workerId().equals(id))continue;
            if(!lease.pending().equals(pending) || lease.paidOrder()!=order || lease.paidVersion()!=version){
                workerLeases.set(i,new Lease(id,lease.workerPos(),lease.role(),java.util.Map.copyOf(pending),order,version));
                setChanged();
            }
            return;
        }
    }

    private void reconcileWorkerLeases() {
        if (level == null || workerLeases.isEmpty()) return;
        boolean changed = workerLeases.removeIf(lease -> {
            if (!level.isLoaded(lease.workerPos())) {
                // Never drop workstation ownership solely because the golem's chunk unloaded.
                return false;
            }
            if (level.getBlockEntity(lease.workerPos()) instanceof AbstractMechanicalGolemEntity golem) {
                return !lease.workerId().equals(golem.workerId())
                        || !worldPosition.equals(golem.locateCandidateWorkstationPos());
            }
            return true;
        });
        if (changed) super.setChanged();
    }

    @Override public BlockPos workstationPos() { return worldPosition; }
    @Override public int maxActiveWorkers() { return 4; }
    @Override public long supplyRevision() { return revision; }

    @Override public GolemWorkstation.LeaseResult acquireWorkerLease(UUID workerId, BlockPos workerPos, String role) {
        if (isRemoved() || workerId == null || workerPos == null) return GolemWorkstation.LeaseResult.INVALID;
        reconcileWorkerLeases();
        String safeRole = role == null ? "golem" : role;
        for (int i = 0; i < workerLeases.size(); i++) {
            var existing = workerLeases.get(i);
            if (existing.workerId().equals(workerId)) {
                if (!existing.workerPos().equals(workerPos) || !existing.role().equals(safeRole)) {
                    workerLeases.set(i, new GolemWorkstation.Lease(workerId, workerPos.immutable(), safeRole));
                    super.setChanged();
                }
                return GolemWorkstation.LeaseResult.ACQUIRED;
            }
        }
        if (workerLeases.size() >= maxActiveWorkers()) {
            return GolemWorkstation.LeaseResult.OCCUPIED;
        }
        workerLeases.add(new GolemWorkstation.Lease(workerId, workerPos.immutable(), safeRole));
        super.setChanged();
        return GolemWorkstation.LeaseResult.ACQUIRED;
    }

    @Override public void releaseWorkerLease(UUID workerId) {
        if (workerId == null || workerLeases.isEmpty()) return;
        if (workerLeases.removeIf(l -> l.workerId().equals(workerId))) {
            super.setChanged();
        }
    }

    @Override public boolean holdsWorkerLease(UUID workerId) {
        if(docks()!=null)return docks().worker(workerId)!=null;
        if (isRemoved() || workerId == null) return false;
        reconcileWorkerLeases();
        for (var l : workerLeases) {
            if (l.workerId().equals(workerId)) return true;
        }
        return false;
    }

    @Override public List<GolemWorkstation.Lease> activeWorkerLeases() {
        if(docks()!=null)return docks().leases();
        reconcileWorkerLeases();
        return List.copyOf(workerLeases);
    }

    @Override public int countAvailableIngredient(Ingredient ingredient) {
        if (isRemoved() || ingredient == null || ingredient.isEmpty()) return 0;
        long total = 0;
        for (int i = 0; i < drawer.size(); i++) {
            ItemStack sample = drawer.preview(i);
            if (!sample.isEmpty() && ingredient.test(sample)) {
                total += spendable(drawer,i);
                if (total >= Integer.MAX_VALUE) return Integer.MAX_VALUE;
            }
        }
        return (int) total;
    }

    @Override public int countAvailableFluidMilliBuckets(SizedFluidIngredient fluidIngredient, FluidStack internalBuffer) {
        if (isRemoved() || fluidIngredient == null) return 0;
        long total = fluids.availableForGolem(fluidIngredient);
        if (internalBuffer != null && !internalBuffer.isEmpty() && fluidIngredient.ingredient().test(internalBuffer)) {
            total += internalBuffer.getAmount();
        }
        for (int i = 0; i < drawer.size(); i++) {
            ItemStack sample = drawer.preview(i);
            if (sample.isEmpty()) continue;
            ItemStack single = sample.copyWithCount(1);
            var fh = single.getCapability(Capabilities.FluidHandler.ITEM);
            if (fh == null) continue;
            FluidStack drained = fh.drain(Integer.MAX_VALUE, FluidAction.SIMULATE);
            if (!drained.isEmpty() && fluidIngredient.ingredient().test(drained)) {
                total += (long) drained.getAmount() * spendable(drawer,i);
                if (total >= Integer.MAX_VALUE) return Integer.MAX_VALUE;
            }
        }
        return (int) total;
    }

    @Override public boolean hasSupplyIngredient(Ingredient ingredient) {
        return countAvailableIngredient(ingredient) > 0;
    }

    @Override public ItemStack tryWithdrawMatching(java.util.function.Predicate<ItemStack> filter, int count) {
        if (isRemoved() || filter == null || count <= 0) return ItemStack.EMPTY;
        for (int i = 0; i < drawer.size(); i++) {
            ItemStack sample = drawer.preview(i);
            if (sample.isEmpty() || spendable(drawer,i) < count || count > sample.getMaxStackSize()) continue;
            if (!filter.test(sample)) continue;
            ItemStack taken = drawer.withdraw(i, count, false);
            if (!taken.isEmpty()) {
                setChanged();
                return taken;
            }
        }
        return ItemStack.EMPTY;
    }

    @Override public ItemStack tryConsumeSupplyIngredient(Ingredient ingredient, int count, boolean returnCraftingRemainder) {
        if (isRemoved() || ingredient == null || ingredient.isEmpty() || count <= 0) return ItemStack.EMPTY;
        for (int i = 0; i < drawer.size(); i++) {
            ItemStack sample = drawer.preview(i);
            if (sample.isEmpty() || !ingredient.test(sample) || spendable(drawer,i) < count) continue;
            if (count > sample.getMaxStackSize()) continue;
            var sim = drawer.resize(drawer.size());
            ItemStack taken = sim.withdraw(i, count, false);
            if (taken.isEmpty() || taken.getCount() != count) continue;
            if (returnCraftingRemainder && taken.hasCraftingRemainingItem()) {
                ItemStack remItem = taken.getCraftingRemainingItem();
                if (!remItem.isEmpty()) {
                    ItemStack remStack = remItem.copyWithCount(count);
                    if (! depositSplit(sim, remStack)) continue;
                }
            }
            drawer = sim;
            setChanged();
            return taken;
        }
        return ItemStack.EMPTY;
    }

    @Override public FluidStack tryConsumeSupplyFluid(SizedFluidIngredient fluidIngredient) {
        if (isRemoved() || fluidIngredient == null || fluidIngredient.amount() <= 0) return FluidStack.EMPTY;
        var pooled = fluids.consumeForGolem(fluidIngredient);
        if (!pooled.isEmpty()) return pooled;
        for (int i = 0; i < drawer.size(); i++) {
            ItemStack sample = drawer.preview(i);
            if (sample.isEmpty() || spendable(drawer,i) < 1) continue;
            ItemStack single = sample.copyWithCount(1);
            var fh = single.getCapability(Capabilities.FluidHandler.ITEM);
            if (fh == null) continue;
            int targetDrain = Math.max(fluidIngredient.amount(), 1000);
            FluidStack drained = fh.drain(targetDrain, FluidAction.EXECUTE);
            if (drained.isEmpty() || !fluidIngredient.ingredient().test(drained)
                    || drained.getAmount() < fluidIngredient.amount()) {
                continue;
            }
            ItemStack emptyContainer = fh.getContainer();
            var sim = drawer.resize(drawer.size());
            ItemStack pulled = sim.withdraw(i, 1, false);
            if (pulled.isEmpty()) continue;
            if (!emptyContainer.isEmpty() && !depositSplit(sim, emptyContainer.copy())) {
                continue;
            }
            drawer = sim;
            setChanged();
            return drained;
        }
        return FluidStack.EMPTY;
    }

    @Override public boolean tryDepositOutputsAtomically(List<ItemStack> outputs) {
        if (isRemoved()) return false;
        if (outputs == null || outputs.isEmpty()) return true;
        var sim = drawer.resize(drawer.size());
        boolean any = false;
        for (ItemStack out : outputs) {
            if (out == null || out.isEmpty()) continue;
            any = true;
            if (!depositSplit(sim, out.copy())) return false;
        }
        if (any) {
            drawer = sim;
            setChanged();
        }
        return true;
    }

    private static boolean depositSplit(CountedTableDrawer target, ItemStack stack) {
        ItemStack remaining = stack.copy();
        int max = Math.max(1, remaining.getMaxStackSize());
        while (!remaining.isEmpty()) {
            int chunk = Math.min(remaining.getCount(), max);
            ItemStack slice = remaining.copyWithCount(chunk);
            if (!target.deposit(-1, slice, false).isEmpty()) return false;
            remaining.shrink(chunk);
        }
        return true;
    }
    // Vanilla's raw Container interface has no simulation flag. Only expose real drawer stacks here.
    @Override public int[] getSlotsForFace(Direction face) {
        var mode=sideMode(face);
        if(isRemoved() || (mode!=PortMode.STORAGE && mode!=PortMode.INPUT))return NO_SLOTS;
        if(drawerIndices.length!=drawerSlots())drawerIndices=IntStream.range(GRID,getContainerSize()).toArray();
        return drawerIndices;
    }
    @Override public boolean canPlaceItem(int slot,ItemStack stack){
        return !isRemoved() && slot>=0 && (beltWorkshop==null||BeltContent.fits(stack)) && (slot<GRID || drawer.rawCanPlace(slot-GRID,stack));
    }
    @Override public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction face) {
        var mode=sideMode(face);
        return slot>=GRID && canPlaceItem(slot,stack) && (mode==PortMode.STORAGE || mode==PortMode.INPUT);
    }
    @Override public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction face) {
        return !isRemoved() && slot>=GRID && slot<getContainerSize() && sideMode(face)==PortMode.STORAGE;
    }
}
