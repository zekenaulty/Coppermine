package dev.mycraft.copperline;

import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class BeltMenu extends AbstractContainerMenu implements StorageTransferMenu, StationPlayerMenu, StationNavigationMenu {
    public static final int GROUPS = 27;
    private static final int PLAYER_END=GROUPS+36;
    public static final int OPEN_WORKBENCH=5,OPEN_REFINERY=6,TOGGLE_REFINERY=7,TRANSFER_FLUID=8;
    /** Sort the belt's groups by item ID, by name, or by quantity (largest first); the order the Project Table uses. */
    public static final int SORT_BY_ID=9,SORT_BY_NAME=10,SORT_BY_COUNT=11;
    /** Shows storage page n for SELECT_PAGE+n, the supplies scrollbar's request (#242). Above the transfer dock's actions. */
    public static final int SELECT_PAGE=1024;
    private static final int WORKSHOP=6+2*GROUPS,RUNNING=WORKSHOP+1;
    public static final int GRID=PLAYER_END+1, RESULT=GRID+4;
    private final TransientCraftingContainer grid=new TransientCraftingContainer(this,2,2);
    private final ResultContainer output=new ResultContainer();
    private final Player owner;
    private final TransferDock transferDock;
    private final StationPlayerInventory playerInventory;
    private final StationNavigationState navigation;
    private final ContainerData reservoirs=new SimpleContainerData(2);
    private final UUID beltId;
    private final ItemStack openedBelt;
    private final InteractionHand beltHand;
    private final InteractionHand terminalHand;
    private final UUID accessToolId;
    private final SimpleContainer visible = new SimpleContainer(GROUPS);
    private final ContainerData state = new SimpleContainerData(RUNNING+1);
    private boolean filters;
    private int page;
    private CustomData shownData;
    private int shownPage=-1;
    private boolean shownFilters;

    public BeltMenu(int id, Inventory inventory, RegistryFriendlyByteBuf ignored) {
        this(id, inventory, null, null, null);
    }

    BeltMenu(int id, Inventory inventory, UUID beltId, InteractionHand beltHand, InteractionHand terminalHand) {
        this(id,inventory,beltId,beltHand,terminalHand,null);
    }

    BeltMenu(int id, Inventory inventory, UUID beltId, InteractionHand beltHand, InteractionHand terminalHand, UUID accessToolId) {
        super(BeltContent.MENU.get(), id);
        owner = inventory.player;
        this.beltId = beltId;
        this.beltHand = beltHand;
        this.terminalHand = terminalHand;
        this.accessToolId = accessToolId;
        openedBelt = beltHand == null ? BeltContent.equipped(owner) : owner.getItemInHand(beltHand);
        for (int i = 0; i < GROUPS; i++) {
            addSlot(new Slot(visible, i, 8 + i % 9 * 18, 38 + i / 9 * 18) {
                @Override public boolean isActive() { return showingSupplies() || radius()>0; }
                @Override public boolean mayPickup(Player player) { return false; }
                @Override public boolean mayPlace(ItemStack stack) { return false; }
            });
        }
        for (int i = 0; i < 27; i++) addSlot(StationPlayerInventory.playerSlot(inventory, i + 9,
            8 + i % 9 * 18, 142 + i / 9 * 18, this::playerInventory));
        for (int i = 0; i < 9; i++) addSlot(StationPlayerInventory.playerSlot(inventory, i,
            8 + i * 18, 200, this::playerInventory));
        addDataSlots(state);
        transferDock=new TransferDock(this,owner,()->owner instanceof ServerPlayer server&&!belt().isEmpty()
            ?StorageTransfer.belt(server,belt()):null,()->!belt().isEmpty()&&BeltContent.pages(BeltContent.read(belt()))>0,176);
        addSlot(transferDock.slot());addDataSlots(transferDock.data());
        for(int i=0;i<4;i++)addSlot(new Slot(grid,i,8+18*(i%2),94+18*(i/2)){
            @Override public boolean isActive(){return !hasWorkbench();}
            @Override public boolean mayPlace(ItemStack stack){return isActive();}
        });
        addSlot(new ResultSlot(owner,grid,output,0,64,103){
            @Override public boolean isActive(){return !hasWorkbench();}
        });
        playerInventory = new StationPlayerInventory(this, inventory, GROUPS,
            new StationPlayerInventory.Layout(184, 8, 142, 200, 92), this::belt, this::storeInHost);
        for (var slot : playerInventory.slots()) addSlot(slot);
        addDataSlots(playerInventory.data());
        navigation=new StationNavigationState(this,owner,this::navigationTable,this::belt,
            ()->showingSupplies()?StationNavigationState.Destination.SUPPLIES:StationNavigationState.Destination.BELT_SETTINGS,
            destination->{
                if(destination==StationNavigationState.Destination.SUPPLIES){filters=false;return true;}
                if(destination==StationNavigationState.Destination.BELT_SETTINGS){filters=true;return true;}
                return false;
            });
        addDataSlots(navigation.data());addDataSlots(reservoirs);
        if(owner instanceof ServerPlayer)broadcastChanges();
    }

    /** All ordinary entry points use the fitted workbench; the portable return callback opens only belt controls. */
    static void openWorkshopOrSupplies(ServerPlayer player,UUID id,InteractionHand hand,InteractionHand terminal,UUID toolId){
        var item=hand==null?BeltContent.equipped(player):player.getItemInHand(hand);
        if(accessBelt(player,item,id,hand,terminal,toolId).isEmpty())return;
        java.util.function.Consumer<ServerPlayer> controls=user->user.openMenu(new StationMenuProvider(
            (container,inventory,viewer)->new BeltMenu(container,inventory,id,hand,terminal,toolId),
            net.minecraft.network.chat.Component.literal("Work Belt")),buffer->{});
        if(BeltWorkshop.hasTable(BeltContent.read(item))){
            var work=BeltWorkshop.live(player,item);
            work.bind(()->!accessBelt(player,item,id,hand,terminal,toolId).isEmpty(),controls);
            if(work.table()!=null&&work.table().canOpen(player)){
                player.openMenu(work.table(),net.minecraft.core.BlockPos.ZERO);return;
            }
        }
        controls.accept(player);
    }

    private ItemStack belt() {
        return accessBelt(owner,openedBelt,beltId,beltHand,terminalHand,accessToolId);
    }
    private static ItemStack accessBelt(Player owner,ItemStack openedBelt,UUID beltId,InteractionHand beltHand,
                                        InteractionHand terminalHand,UUID accessToolId){
        if (terminalHand != null) {
            var access = owner.getItemInHand(terminalHand);
            if (accessToolId == null ? !access.is(BeltContent.TERMINAL.get())
                    : !accessToolId.equals(OmniTool.id(access))
                        || !OmniTool.is(access)) return ItemStack.EMPTY;
        }
        var belt = beltHand == null ? BeltContent.equipped(owner) : owner.getItemInHand(beltHand);
        if (!belt.is(BeltContent.BELT.get()) || belt != openedBelt) return ItemStack.EMPTY;
        var data = BeltContent.read(belt);
        return data.hasUUID("BeltId") && data.getUUID("BeltId").equals(beltId) ? belt : ItemStack.EMPTY;
    }

    private ProjectTableEntity navigationTable(){
        if(!(owner instanceof ServerPlayer server))return null;
        var item=belt();if(item.isEmpty()||!BeltWorkshop.hasTable(BeltContent.read(item)))return null;
        var work=BeltWorkshop.live(server,item);work.bind(()->stillValid(server),this::reopen);return work.table();
    }

    @Override public boolean stillValid(Player player) {
        return player == owner && (player.level().isClientSide || !belt().isEmpty());
    }

    @Override public StationNavigationState navigation(){return navigation;}
    public boolean showingSupplies(){return !hasWorkbench()&&!editingFilters();}
    public int water(){return reservoirs.get(0)&0xffff;}
    public int lava(){return reservoirs.get(1)&0xffff;}
    public int pageIndex() { return state.get(0); }
    @Override public StationPlayerInventory playerInventory(){return playerInventory;}
    @Override public TransferDock transferDock(){return transferDock;}
    @Override public void slotsChanged(net.minecraft.world.Container changed){
        if(changed!=grid||!(owner instanceof ServerPlayer player)||hasWorkbench())return;
        var level=player.serverLevel();
        var input=grid.asCraftInput();
        var recipe=level.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING,input,level);
        var result=ItemStack.EMPTY;
        if(recipe.isPresent()&&output.setRecipeUsed(level,player,recipe.get())){
            var made=recipe.get().value().assemble(input,level.registryAccess());
            if(made.isItemEnabled(level.enabledFeatures()))result=made;
        }
        output.setItem(0,result);
    }
    @Override public void removed(Player player){
        super.removed(player);
        if(!player.level().isClientSide){
            clearContainer(player,grid);
            output.clearContent();
            clearContainer(player,transferDock.items());
        }
    }
    public int pages() { return state.get(1); }
    public int radius() { return state.get(2); }
    public boolean pickup() { return state.get(3) != 0; }
    public int filterMode() { return state.get(4); }
    public boolean editingFilters() { return state.get(5) != 0; }
    public boolean hasWorkbench(){return state.get(WORKSHOP)>0;}
    public boolean hasRefinery(){return state.get(WORKSHOP)>1;}
    public boolean running(){return state.get(RUNNING)!=0;}
    public int count(int slot) {
        return (state.get(6 + 2 * slot) & 0xffff) | ((state.get(7 + 2 * slot) & 0xffff) << 16);
    }

    @Override public void broadcastChanges() {
        var belt = belt();
        if (!belt.isEmpty()) {
            // The stock component is immutable. Page and filter changes still redraw immediately.
            var component=belt.get(DataComponents.CUSTOM_DATA);
            if(component!=shownData||page!=shownPage||filters!=shownFilters){
                refreshPage(belt);
                shownData=component;shownPage=page;shownFilters=filters;
            }
            var table=navigationTable();var plant=table==null?null:table.portableRefinery();
            reservoirs.set(0,plant==null?0:plant.water.getFluidAmount());
            reservoirs.set(1,plant==null?0:plant.lava.getFluidAmount());
        }
        transferDock.refresh();playerInventory.refresh();super.broadcastChanges();
    }

    private void refreshPage(ItemStack belt){
        var data = BeltContent.read(belt);
        state.set(0, page);
        state.set(1, BeltContent.pages(data));
        state.set(2, BeltContent.RADII[BeltContent.tier(data)]);
        state.set(3, data.getBoolean("Pickup") ? 1 : 0);
        state.set(4, data.getInt("FilterMode"));
        boolean settings=filters||BeltWorkshop.hasTable(data);
        state.set(5, settings ? 1 : 0);
        state.set(WORKSHOP,BeltWorkshop.hasRefinery(data)?2:BeltWorkshop.hasTable(data)?1:0);
        state.set(RUNNING,data.getBoolean("BeltRunning")?1:0);
        var drawer=settings?null:BeltContent.storage(data,owner.registryAccess());
        for (int i = 0; i < GROUPS; i++) {
            int index = page * GROUPS + i;
            int n = settings ? 0 : drawer.count(index);
            ItemStack shown = ItemStack.EMPTY;
            if (settings && BeltContent.tier(data)>0) {
                var key = ResourceLocation.tryParse(data.getCompound("Filter").getString(Integer.toString(i)));
                if (key != null && BuiltInRegistries.ITEM.containsKey(key)) shown = new ItemStack(BuiltInRegistries.ITEM.get(key));
            } else if (!settings && n > 0) shown = drawer.preview(index).copyWithCount(1);
            if (!ItemStack.matches(shown, visible.getItem(i))) visible.setItem(i, shown);
            state.set(6 + 2 * i, n & 0xffff);
            state.set(7 + 2 * i, n >>> 16);
        }
    }

    @Override public void clicked(int index, int button, ClickType type, Player player) {
        if (!stillValid(player) || player instanceof ServerPlayer && player.containerMenu != this || index >= slots.size()
                || index >= 0 && !getSlot(index).isActive()) return;
        if (playerInventory.clicked(index, button, type, player)) return;
        if (index < 0 || index >= GROUPS) {
            super.clicked(index, button, type, player);
            return;
        }
        if (!(player instanceof ServerPlayer) || player.containerMenu != this) return;
        var belt = belt();
        var data = BeltContent.read(belt);
        if (type == ClickType.QUICK_MOVE) {
            quickMoveStack(player, index);
            return;
        }
        if (type != ClickType.PICKUP) return;
        if (editingFilters()) {
            if(BeltContent.tier(data)==0)return;
            var entries = Copperline.child(data, "Filter");
            if (button == 1) entries.remove(Integer.toString(index));
            else if (!getCarried().isEmpty()) entries.putString(Integer.toString(index),
                BuiltInRegistries.ITEM.getKey(getCarried().getItem()).toString());
            BeltContent.write(belt, data);
        } else {
            var drawer = BeltContent.storage(data, owner.registryAccess());
            var carried = getCarried();
            // Right-clicking a stored block with a Builder's Wand on the cursor chooses it and leaves the stock alone (#222).
            if (button == 1 && BuildersWand.choose(player, carried, drawer.preview(page * GROUPS + index))) {
                broadcastChanges();
                return;
            }
            if (carried.isEmpty()) setCarried(drawer.withdraw(page * GROUPS + index, button == 1 ? 1 : 64, false));
            else setCarried(deposit(drawer, carried));
            BeltContent.saveStorage(belt, data, drawer, owner.registryAccess());
        }
        broadcastChanges();
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (!(player instanceof ServerPlayer) || player.containerMenu != this || !stillValid(player)
                || index < 0 || index >= slots.size() || !getSlot(index).isActive())
            return ItemStack.EMPTY;
        if(index>=GRID&&index<=RESULT){
            var slot=getSlot(index);var stack=slot.getItem();
            if(stack.isEmpty()||!slot.mayPickup(player))return ItemStack.EMPTY;
            var before=stack.copy();
            if(!moveItemStackTo(stack,GROUPS,PLAYER_END,index==RESULT))return ItemStack.EMPTY;
            if(index==RESULT)slot.onQuickCraft(stack,before);
            if(stack.isEmpty())slot.setByPlayer(ItemStack.EMPTY);else slot.setChanged();
            slot.onTake(player,stack);
            if(index==RESULT&&!stack.isEmpty())player.drop(stack,false);
            return before;
        }
        if (playerInventory.handlesQuickMove(index))
            return playerInventory.quickMove(player, index, stack -> moveItemStackTo(stack, GROUPS, PLAYER_END, true));
        if(index==transferDock.slotIndex())return transferDock.quickMoveOut(player,s->moveItemStackTo(s,GROUPS,PLAYER_END,true));
        if (index >= GROUPS && index < PLAYER_END && !getSlot(index).mayPickup(player)) return ItemStack.EMPTY;
        if(index >= GROUPS && index < PLAYER_END && playerInventory.showingBelt()) {
            var source=getSlot(index);var stack=source.getItem();var before=stack.copy();
            if(!playerInventory.moveToBelt(stack))return ItemStack.EMPTY;
            if(stack.isEmpty())source.setByPlayer(ItemStack.EMPTY);else source.setChanged();
            source.onTake(player,stack);broadcastChanges();return before;
        }
        if(!showingSupplies())return ItemStack.EMPTY;
        var belt = belt();
        var data = BeltContent.read(belt);
        var drawer = BeltContent.storage(data, owner.registryAccess());
        if (index < GROUPS) {
            if(playerInventory.showingBelt()&&playerInventory.sameAsHost())return ItemStack.EMPTY;
            int group = page * GROUPS + index;
            var stack = drawer.withdraw(group, 64, true);
            int before = stack.getCount();
            boolean moved=playerInventory.showingBelt()?playerInventory.moveToBelt(stack)
                :moveItemStackTo(stack, GROUPS, PLAYER_END, true);
            if (!moved) return ItemStack.EMPTY;
            drawer.withdraw(group, before - stack.getCount(), false);
        } else {
            var source = slots.get(index);
            var stack = source.getItem();
            var remainder = deposit(drawer, stack);
            if (remainder == stack) return ItemStack.EMPTY;
            source.set(remainder);
        }
        BeltContent.saveStorage(belt, data, drawer, owner.registryAccess());
        broadcastChanges();
        return ItemStack.EMPTY;
    }

    private ItemStack deposit(CountedTableDrawer drawer, ItemStack stack) {
        return BeltContent.canStore(owner, stack) ? drawer.deposit(-1, stack, false) : stack;
    }

    /** A held belt can exchange with a different worn belt; identical storage is never its own destination. */
    private boolean storeInHost(ItemStack stack){
        if(!showingSupplies()||playerInventory.sameAsHost()||stack.isEmpty())return false;
        var host=belt();if(host.isEmpty())return false;
        var data=BeltContent.read(host);var drawer=BeltContent.storage(data,owner.registryAccess());
        int moved=stack.getCount()-deposit(drawer,stack).getCount();
        if(moved<=0)return false;
        BeltContent.saveStorage(host,data,drawer,owner.registryAccess());stack.shrink(moved);return true;
    }

    @Override public boolean canDragTo(Slot slot){return slot.isActive()&&super.canDragTo(slot);}
    @Override public boolean canTakeItemForPickAll(ItemStack stack,Slot slot){
        return slot.container!=output&&slot.isActive()&&super.canTakeItemForPickAll(stack,slot);
    }

    @Override public boolean clickMenuButton(Player player, int id) {
        if(StationNavigationState.handles(id))return navigation.click(player,id);
        if(StationPlayerInventory.handlesAction(id))return playerInventory.click(player,id);
        if(TransferDock.handles(id))return transferDock.click(player,id);
        if (!(player instanceof ServerPlayer) || player.containerMenu != this || !stillValid(player)) return false;
        var belt = belt();
        var data = BeltContent.read(belt);
        if(id>=OPEN_WORKBENCH&&id<=TRANSFER_FLUID){
            if(player.containerMenu!=this||!(player instanceof ServerPlayer server)||!BeltWorkshop.hasTable(data))return false;
            var work=BeltWorkshop.live(server,belt);
            work.bind(()->stillValid(server),this::reopen);
            if(id==TRANSFER_FLUID){
                if(work.refinery()==null||getCarried().isEmpty()||getCarried().getCount()!=1)return false;
                var port=work.refinery().portableFluidPort();
                var transfer=net.neoforged.neoforge.fluids.FluidUtil.tryEmptyContainer(getCarried(),port,1000,server,true);
                if(!transfer.isSuccess())transfer=net.neoforged.neoforge.fluids.FluidUtil.tryFillContainer(getCarried(),port,1000,server,true);
                if(!transfer.isSuccess())return false;
                setCarried(transfer.getResult());work.changed();broadcastChanges();return true;
            }
            if(!getCarried().isEmpty())return false;
            if(id==OPEN_WORKBENCH){server.openMenu(work.table(),net.minecraft.core.BlockPos.ZERO);return true;}
            if(work.refinery()==null)return false;
            if(id==OPEN_REFINERY)AdvancedWorksContent.openPlant(server,work.refinery(),AdvancedRefineryMenu.PLANT);
            else {work.toggleRunning();broadcastChanges();}
            return true;
        }
        if (id >= SELECT_PAGE) {
            int wanted = id - SELECT_PAGE;
            if (!getCarried().isEmpty() || !showingSupplies() || wanted >= BeltContent.pages(data)) return false;
            page = wanted;
            broadcastChanges();
            return true;
        }
        switch (id) {
            case 0 -> {if(!getCarried().isEmpty())return false;page = Math.max(0, page - 1);}
            case 1 -> {if(!getCarried().isEmpty())return false;page = Math.min(Math.max(0, BeltContent.pages(data) - 1), page + 1);}
            case 2 -> { if (BeltContent.tier(data) == 0 || hasWorkbench() || !getCarried().isEmpty()) return false; filters = !filters; }
            case 3 -> { if (!editingFilters() || BeltContent.tier(data)==0) return false; data.putInt("FilterMode", (data.getInt("FilterMode") + 1) % 3); }
            case 4 -> { if (BeltContent.tier(data) == 0) return false; data.putBoolean("Pickup", !data.getBoolean("Pickup")); }
            case SORT_BY_ID, SORT_BY_NAME, SORT_BY_COUNT -> {
                if (!showingSupplies() || !getCarried().isEmpty() || BeltContent.pages(data) == 0) return false;
                var drawer = BeltContent.storage(data, owner.registryAccess());
                drawer = drawer.sorted(id == SORT_BY_NAME ? ProjectDrawerSort.BY_NAME : ProjectDrawerSort.BY_ID, id == SORT_BY_COUNT);
                page = 0;
                BeltContent.saveStorage(belt, data, drawer, owner.registryAccess());
                broadcastChanges();
                return true;
            }
            default -> { return false; }
        }
        BeltContent.write(belt, data);
        broadcastChanges();
        return true;
    }

    private void reopen(ServerPlayer player){
        if(!stillValid(player))return;
        player.openMenu(new StationMenuProvider((id,inventory,user)->
                new BeltMenu(id,inventory,beltId,beltHand,terminalHand,accessToolId),
                net.minecraft.network.chat.Component.literal("Work Belt")),buffer->{});
    }
}
