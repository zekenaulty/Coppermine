package dev.zythis.coppermine;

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
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.nbt.CompoundTag;

public final class BeltMenu extends StationInventoryMenu implements BeltSupplyMenu, StorageTransferMenu, StationNavigationMenu {
    // Includes the scrollbar gutter, so the Transfer and worn gear slots share one column.
    public static final StationPlayerInventory.Layout LAYOUT = new StationPlayerInventory.Layout(184, 8, 142, 200, 92);
    public static final int GROUPS = 27;
    private static final int PLAYER_END=GROUPS+36;
    public static final int OPEN_WORKBENCH=5,OPEN_REFINERY=6,TOGGLE_REFINERY=7,TRANSFER_FLUID=8;
    /** Sort the belt's groups by item ID, by name, or by quantity (largest first); the order the Project Table uses. */
    public static final int SORT_BY_ID=9,SORT_BY_NAME=10,SORT_BY_COUNT=11;
    public static final int CHARGER_INSERT=12, CHARGER_EJECT=13, CHARGER_RESERVE_DOWN=14, CHARGER_RESERVE_UP=15;
    /** Add exactly one BeltCharger flag. Between the two belt storage gesture ranges. */
    public static final int CHARGER_TOGGLE=256, RESERVE_STEP=4_000;
    private static final java.util.List<String> CHARGER_STATUS = java.util.List.of(
            "idle", "paused", "reserve", "missing", "charging", "no_target");
    /** Shows storage page n for SELECT_PAGE+n, the supplies scrollbar's request (#242). Above the transfer dock's actions. */
    public static final int SELECT_PAGE=1024;
    // Keep the existing data-slot budget: the running flag fits alongside the workshop type.
    private static final int WORKSHOP=6+2*GROUPS, PAGE_REVISION=WORKSHOP+1;
    private static final int TABLE=1, REFINERY=2, RUNNING=4;
    // Beyond SELECT_PAGE + any possible registry-sized page index. Button IDs travel as VarInts.
    private static final int CONFIRM_PAGE=1 << 27;
    public static final int GRID=PLAYER_END+1, RESULT=GRID+4;
    private final TransientCraftingContainer grid=new TransientCraftingContainer(this,2,2);
    private final ResultContainer output=new ResultContainer();
    private final Player owner;
    private final BeltSupplyMenu.Store store=new BeltSupplyMenu.Store();
    private final TransferDock transferDock;
    private final StationPlayerInventory playerInventory;
    private final StationNavigationState navigation;
    private final ContainerData reservoirs=new SimpleContainerData(2);
    private final ContainerData charger = new SimpleContainerData(10);
    private final UUID beltId;
    private final ItemStack openedBelt;
    private final InteractionHand beltHand;
    private final InteractionHand terminalHand;
    private final UUID accessToolId;
    private final SimpleContainer visible = new SimpleContainer(GROUPS);
    private final ContainerData state = new SimpleContainerData(PAGE_REVISION+1);
    private int confirmedRevision;
    private int requestedPage = -1, requestedRevision;
    private boolean filters;
    private int page;
    private CustomData shownData;
    private int shownPage=-1;
    private boolean shownFilters;
    /** Display filters (#243) this viewer sent; with any on, the pages lay out {@link #viewGroups} instead of every group. */
    private ItemFilters.Rules viewRules=ItemFilters.Rules.NONE, shownRules=ItemFilters.Rules.NONE;
    private java.util.List<Integer> viewGroups;
    private final DataSlot hiddenGroups=DataSlot.standalone();
    /** Client only: the filter panel lies over the supplies, so they neither draw nor take clicks. */
    private boolean suppliesCovered, chargerCovered;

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
                @Override public boolean isActive() {
                    // The client must still draw the new cells. Both server pickup and quick move check isActive.
                    return (showingSupplies() || radius()>0) && !suppliesCovered && !chargerCovered
                        && (!(owner instanceof ServerPlayer) || confirmedRevision == state.get(PAGE_REVISION));
                }
                @Override public boolean mayPickup(Player player) { return false; }
                @Override public boolean mayPlace(ItemStack stack) { return false; }
            });
        }
        for (int i = 0; i < 27; i++) addSlot(StationPlayerInventory.playerSlot(inventory, i + 9,
            8 + i % 9 * 18, 142 + i / 9 * 18, this::playerInventory));
        for (int i = 0; i < 9; i++) addSlot(StationPlayerInventory.playerSlot(inventory, i,
            8 + i * 18, 200, this::playerInventory));
        addDataSlots(state);
        addDataSlot(hiddenGroups);
        transferDock=new TransferDock(this,owner,()->owner instanceof ServerPlayer server&&!belt().isEmpty()
            ?StorageTransfer.belt(server,belt()):null,()->!belt().isEmpty()&&BeltContent.pages(BeltContent.read(belt()))>0,LAYOUT.mainWidth());
        addSlot(transferDock.slot());addDataSlots(transferDock.data());
        for(int i=0;i<4;i++)addSlot(new Slot(grid,i,8+18*(i%2),94+18*(i/2)){
            @Override public boolean isActive(){return !hasWorkbench() && !chargerCovered;}
            @Override public boolean mayPlace(ItemStack stack){return isActive();}
        });
        addSlot(new ResultSlot(owner,grid,output,0,64,103){
            @Override public boolean isActive(){return !hasWorkbench() && !chargerCovered;}
        });
        playerInventory = new StationPlayerInventory(this, inventory, GROUPS,
            LAYOUT, this::belt, this::storeInHost);
        for (var slot : playerInventory.slots()) addSlot(slot);
        addDataSlots(playerInventory.data());
        navigation=new StationNavigationState(this,owner,this::navigationTable,this::belt,
            ()->showingSupplies()?StationNavigationState.Destination.SUPPLIES:StationNavigationState.Destination.BELT_SETTINGS,
            destination->{
                if(destination==StationNavigationState.Destination.SUPPLIES){filters=false;return true;}
                if(destination==StationNavigationState.Destination.BELT_SETTINGS){filters=true;return true;}
                return false;
            });
        addDataSlots(navigation.data());addDataSlots(reservoirs);addDataSlots(charger);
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
    /** The supplies are on screen, so the storage key with Shift stores a player stack in them, as at a fitted belt's workbench. */
    @Override public boolean beltPlayerSlot(int index){return !chargerCovered&&showingSupplies()&&index>=GROUPS&&index<PLAYER_END;}
    public int water(){return reservoirs.get(0)&0xffff;}
    public int lava(){return reservoirs.get(1)&0xffff;}
    public int pageIndex() { return state.get(0); }
    int pageConfirmation() { return CONFIRM_PAGE + state.get(PAGE_REVISION); }

    /** Client only. The old page can still look confirmed between sending Next and receiving its reply. */
    public void notePageRequest(int action) {
        if (owner instanceof ServerPlayer || !showingSupplies() || !getCarried().isEmpty()) return;
        int from = requestedPage < 0 ? pageIndex() : requestedPage;
        int target = switch (action) {
            case 0 -> from - 1;
            case 1 -> from + 1;
            case SORT_BY_ID, SORT_BY_NAME, SORT_BY_COUNT -> 0;
            default -> action >= SELECT_PAGE ? action - SELECT_PAGE : -1;
        };
        if (target < 0 || target >= pages() || target == from) return;
        // A drag can visit the same page twice before the first reply arrives.
        requestedRevision = nextPageRevision(requestedPage < 0 ? state.get(PAGE_REVISION) : requestedRevision);
        requestedPage = target;
    }

    private static int nextPageRevision(int revision) {
        return (revision + 1) & 0x7fff;
    }

    @Override public void setData(int id, int value) {
        super.setData(id, value);
        if (id == PAGE_REVISION && value == requestedRevision) requestedPage = -1;
    }

    // A server cursor refuses the turn. It can fill and empty again between two renders.
    @Override public void setCarried(ItemStack stack) {
        super.setCarried(stack);
        if (!stack.isEmpty()) requestedPage = -1;
    }

    @Override public void initializeContents(int stateId, java.util.List<ItemStack> items, ItemStack carried) {
        super.initializeContents(stateId, items, carried);
        if (!carried.isEmpty()) requestedPage = -1;
    }

    /** Send once after drawing the changed page, ahead of subsequent clicks on the same connection. */
    public void confirmRenderedPage(java.util.function.IntConsumer send) {
        int revision = state.get(PAGE_REVISION);
        if (owner instanceof ServerPlayer) return;
        if (requestedPage >= pages()) requestedPage = -1; // A filter removed the destination.
        if (confirmedRevision == revision || !getSlot(0).isActive()) return;
        send.accept(pageConfirmation());
        confirmedRevision = revision;
    }
    /** Groups the display filters hide from the supplies, for the panel's count. */
    public int hiddenByFilters() { return hiddenGroups.get(); }
    public void coverSupplies(boolean covered) { suppliesCovered = covered; }
    /** Client only. The overlay also covers the 2×2 grid, which stays intact until the menu closes. */
    public void coverCharger(boolean covered) { chargerCovered = covered; }
    /**
     * Lay the supplies out through these display filters (#243). Only this viewer's layout changes: storage, sorting,
     * pickup and crafting still see every group. Returns to the first page.
     */
    public void setViewRules(ItemFilters.Rules rules) {
        viewRules = rules == null ? ItemFilters.Rules.NONE : rules;
        page = 0;
        broadcastChanges();
    }
    /** The storage group shown in supply cell {@code cell}, or -1 for a blank cell past the filtered list. */
    private int group(int cell) {
        if (viewGroups == null) return page * GROUPS + cell;
        int at = page * GROUPS + cell;
        return at < viewGroups.size() ? viewGroups.get(at) : -1;
    }
    private int viewPages(CompoundTag data) {
        return viewGroups == null ? BeltContent.pages(data) : Math.max(1, Math.ceilDiv(viewGroups.size(), GROUPS));
    }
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
    public boolean hasWorkbench(){return (state.get(WORKSHOP) & (TABLE | REFINERY)) != 0;}
    public boolean hasRefinery(){return (state.get(WORKSHOP) & REFINERY) != 0;}
    public boolean running(){return (state.get(WORKSHOP) & RUNNING) != 0;}
    public boolean hasCharger() { return charger.get(0) != 0; }
    public boolean chargerWorn() { return charger.get(0) == 2; }
    public int chargerFlags() { return charger.get(1); }
    public int chargerEnergy() { return chargerValue(2); }
    public int chargerReserve() { return chargerValue(4); }
    public int chargerCapacity() { return chargerValue(6); }
    public String chargerStatus() { return CHARGER_STATUS.get(charger.get(8)); }
    public int chargerTarget() { return charger.get(9); }
    private int chargerValue(int index) {
        return (charger.get(index) & 0xffff) | ((charger.get(index + 1) & 0xffff) << 16);
    }
    private void chargerValue(int index, int value) {
        charger.set(index, value & 0xffff);
        charger.set(index + 1, value >>> 16);
    }
    private static boolean wearingCharger(ServerPlayer player, ItemStack belt) {
        return belt.getCount() == 1 && BeltCharger.installed(belt) && BeltContent.worn(player) == belt
                && BeltChargingCurios.activeBelt(player, belt);
    }
    private void refreshCharger(ServerPlayer player, ItemStack belt) {
        boolean installed = BeltCharger.installed(belt);
        boolean worn = wearingCharger(player, belt);
        charger.set(0, worn ? 2 : installed ? 1 : 0);
        charger.set(1, installed ? BeltCharger.flags(belt) : 0);
        chargerValue(2, installed ? BeltCharger.energy(belt) : 0);
        chargerValue(4, installed ? BeltCharger.reserve(belt) : 0);
        chargerValue(6, installed ? BeltCharger.capacity(belt) : 0);
        charger.set(8, worn ? Math.max(0, CHARGER_STATUS.indexOf(BeltCharger.status(player))) : 0);
        charger.set(9, worn ? BeltCharger.lastTarget(player) : 0);
    }
    public int count(int slot) {
        return (state.get(6 + 2 * slot) & 0xffff) | ((state.get(7 + 2 * slot) & 0xffff) << 16);
    }

    @Override public void broadcastChanges() {
        var belt = belt();
        if (owner instanceof ServerPlayer player) refreshCharger(player, belt);
        if (!belt.isEmpty()) {
            // The stock component is immutable. Page and filter changes still redraw immediately.
            var component=belt.get(DataComponents.CUSTOM_DATA);
            if(component!=shownData||page!=shownPage||filters!=shownFilters||viewRules!=shownRules){
                refreshPage(belt);
                shownData=component;shownPage=page;shownFilters=filters;shownRules=viewRules;
            }
            var table=navigationTable();var plant=table==null?null:table.portableRefinery();
            reservoirs.set(0,plant==null?0:plant.water.getFluidAmount());
            reservoirs.set(1,plant==null?0:plant.lava.getFluidAmount());
        }
        transferDock.refresh();super.broadcastChanges();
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
        int workshop = BeltWorkshop.hasRefinery(data) ? REFINERY : BeltWorkshop.hasTable(data) ? TABLE : 0;
        state.set(WORKSHOP, workshop | (data.getBoolean("BeltRunning") ? RUNNING : 0));
        var drawer=settings?null:BeltContent.storage(data,owner.registryAccess());
        var before=viewGroups;
        viewGroups=null;int hidden=0;
        if(!settings&&viewRules.active()&&BeltContent.pages(data)>0&&owner instanceof ServerPlayer server){
            var stock=new java.util.ArrayList<ItemStack>();
            for(int g=0;g<BeltContent.pages(data)*GROUPS;g++)stock.add(drawer.count(g)==0?ItemStack.EMPTY:drawer.preview(g));
            var view=ItemFilters.visible(stock,null,viewRules,ItemFilters.forServer(server.server),GROUPS);
            // A click or a delivery must not slide other groups under the pointer (#250); only new rules start afresh.
            viewGroups=before!=null&&viewRules==shownRules?ItemFilters.settle(before,view,stock,GROUPS,true):view.shown();
            hidden=view.hidden();
            page=Math.clamp(page,0,viewPages(data)-1);state.set(0,page);state.set(1,viewPages(data));
        }
        // Compare the final, clamped page. Stock updates on the same page never invalidate a click.
        if (shownPage >= 0 && page != shownPage)
            state.set(PAGE_REVISION, nextPageRevision(state.get(PAGE_REVISION)));
        hiddenGroups.set(hidden);
        for (int i = 0; i < GROUPS; i++) {
            int index = group(i);
            int n = settings || index < 0 ? 0 : drawer.count(index);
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
            // Vanilla's local prediction also calls setCarried. It cannot tell us whether a turn was refused.
            int pending = requestedPage;
            super.clicked(index, button, type, player);
            requestedPage = pending;
            return;
        }
        if (!(player instanceof ServerPlayer)) {
            // An occupied player slot must see the incoming stack for vanilla to predict a swap.
            // Predict only the cursor. The server owns stock, return-on-close and any correction.
            if (type == ClickType.PICKUP && button == 0 && getCarried().isEmpty() && showingSupplies()
                    && player.containerMenu == this && player.isAlive() && !player.isSpectator()
                    && requestedPage < 0 && confirmedRevision == state.get(PAGE_REVISION)) {
                var key = getSlot(index).getItem();
                int amount = Math.min(count(index), Math.min(64, key.getMaxStackSize()));
                if (!key.isEmpty() && amount > 0) setCarried(key.copyWithCount(amount));
            }
            return;
        }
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
            int group = group(index);
            if (button == 1 && group >= 0 && BuildersWand.choose(player, carried, drawer.preview(group))) {
                broadcastChanges();
                return;
            }
            if (carried.isEmpty()) {
                if (group >= 0) {
                    setCarried(button == 1 ? drawer.withdrawHalf(group) : drawer.withdraw(group, 64, false));
                    playerInventory.borrow(stack -> giveBack(belt, group, stack));
                }
            }
            else {
                // As on the other belt screens, a right-click stores one and keeps the rest on the cursor (#536).
                int offer = button == 1 ? 1 : carried.getCount();
                var left = deposit(drawer, carried.copyWithCount(offer));
                setCarried(carried.copyWithCount(carried.getCount() - offer + left.getCount()));
                StationNotice.leftOver(player, left);
            }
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
        // Plain Shift-click keeps its vanilla meaning (#128). Storing takes the storage key too: see beltPlayerSlot.
        if(index >= GROUPS && index < PLAYER_END) return moveWithinPlayer(player, index, GROUPS, PLAYER_END);
        if(!showingSupplies() || index >= GROUPS)return ItemStack.EMPTY;
        var belt = belt();
        var data = BeltContent.read(belt);
        var drawer = BeltContent.storage(data, owner.registryAccess());
        if(playerInventory.showingBelt()&&playerInventory.sameAsHost())return ItemStack.EMPTY;
        int group = group(index);
        if (group < 0) return ItemStack.EMPTY;
        var stack = drawer.withdraw(group, 64, true);
        int before = stack.getCount();
        boolean moved=playerInventory.showingBelt()?playerInventory.moveToBelt(stack)
            :moveItemStackTo(stack, GROUPS, PLAYER_END, true);
        if (!moved) return ItemStack.EMPTY;
        drawer.withdraw(group, before - stack.getCount(), false);
        BeltContent.saveStorage(belt, data, drawer, owner.registryAccess());
        broadcastChanges();
        return ItemStack.EMPTY;
    }

    /** Ctrl+Shift-click a player stack, or double-click for every matching one: the fitted belt's gesture (#128, #482). */
    private boolean storePlayerStacks(ServerPlayer player, int index, boolean matching) {
        var belt = belt();
        if (belt.isEmpty()) return false;
        var data = BeltContent.read(belt);
        var drawer = BeltContent.storage(data, owner.registryAccess());
        resetQuickCraft();
        boolean moved = store.run(player, this, GROUPS, PLAYER_END, index, matching, stack -> {
            int stored = stack.getCount() - deposit(drawer, stack).getCount();
            if (stored > 0) stack.shrink(stored);
            return stored > 0;
        });
        if (!moved) return false;
        BeltContent.saveStorage(belt, data, drawer, owner.registryAccess());
        broadcastChanges();
        return true;
    }

    /** Belt stock left on the cursor returns only to the belt it came from, while this menu can still reach it (#542). */
    private ItemStack giveBack(ItemStack source, int group, ItemStack stack) {
        if (belt() != source || !BeltContent.canStore(owner, stack)) return stack;
        var data = BeltContent.read(source);
        var drawer = BeltContent.storage(data, owner.registryAccess());
        var left = drawer.deposit(group, stack, false);
        BeltContent.saveStorage(source, data, drawer, owner.registryAccess());
        return left;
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
        // Supply previews cannot be collected. A second quick click must still deposit the held stack.
        return slot.container!=visible&&slot.container!=output&&slot.isActive()&&super.canTakeItemForPickAll(stack,slot);
    }

    /** A real cursor transfer. Neither the screen's displayed charge nor an old open belt authorizes payment. */
    private boolean chargerAction(ServerPlayer player, int id) {
        var belt = belt();
        if (!player.isAlive() || player.isSpectator() || !player.inventoryMenu.getCarried().isEmpty()
                || !wearingCharger(player, belt)) return false;
        int capacity = BeltCharger.capacity(belt);
        if (id == CHARGER_INSERT) {
            var stack = getCarried();
            if (capacity != 0 || stack.getCount() != 1 || !stack.is(PowerContent.BATTERIES.getFirst().get().asItem())
                    || !BeltCharger.insert(belt, stack)) return false;
            setCarried(ItemStack.EMPTY);
        } else {
            if (!getCarried().isEmpty()) return false;
            if (id == CHARGER_EJECT) {
                var returned = BeltCharger.eject(belt);
                if (returned.isEmpty()) return false;
                setCarried(returned);
            } else if (id == CHARGER_RESERVE_DOWN || id == CHARGER_RESERVE_UP) {
                int old = BeltCharger.reserve(belt);
                int next = Math.clamp(old + (id == CHARGER_RESERVE_UP ? RESERVE_STEP : -RESERVE_STEP), 0, capacity);
                if (capacity <= 0 || next == old) return false;
                BeltCharger.setReserve(belt, next);
            } else {
                int bit = id - CHARGER_TOGGLE;
                if (Integer.bitCount(bit) != 1 || bit < 1 || bit > BeltCharger.WIND
                        || bit == BeltCharger.ENABLED && capacity == 0 && (BeltCharger.flags(belt) & bit) == 0
                        || bit == BeltCharger.CURIOS && !net.neoforged.fml.ModList.get().isLoaded("curios")) return false;
                BeltCharger.toggle(belt, bit);
            }
        }
        player.getInventory().setChanged();
        broadcastChanges();
        return true;
    }

    @Override public boolean clickMenuButton(Player player, int id) {
        if(StationNavigationState.handles(id))return navigation.click(player,id);
        if(StationPlayerInventory.handlesAction(id))return playerInventory.click(player,id);
        if(TransferDock.handles(id))return transferDock.click(player,id);
        if (!(player instanceof ServerPlayer serverPlayer) || player.containerMenu != this || !stillValid(player)) return false;
        if (id >= CONFIRM_PAGE) {
            if (id != pageConfirmation()) return false;
            confirmedRevision = state.get(PAGE_REVISION);
            return true;
        }
        if (id >= CHARGER_INSERT && id <= CHARGER_RESERVE_UP || id >= CHARGER_TOGGLE && id <= CHARGER_TOGGLE + BeltCharger.WIND)
            return chargerAction(serverPlayer, id);
        if(beltPlayerSlot(id-STORE_PLAYER_SLOT))return storePlayerStacks((ServerPlayer)player,id-STORE_PLAYER_SLOT,false);
        if(beltPlayerSlot(id-STORE_MATCHING))return storePlayerStacks((ServerPlayer)player,id-STORE_MATCHING,true);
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
            if (!getCarried().isEmpty() || !showingSupplies() || wanted >= viewPages(data)) return false;
            page = wanted;
            broadcastChanges();
            return true;
        }
        switch (id) {
            case 0 -> {if(!getCarried().isEmpty())return false;page = Math.max(0, page - 1);}
            case 1 -> {if(!getCarried().isEmpty())return false;page = Math.min(Math.max(0, viewPages(data) - 1), page + 1);}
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
        // Paging and switching views only change this viewer. Rewriting stock would rebuild the live workshop.
        if (id == 3 || id == 4) BeltContent.write(belt, data);
        broadcastChanges();
        return true;
    }

    /** The display filters (#243) a viewer wants on this menu's supplies. Sent on opening and on every change. */
    public record ViewPayload(int menuId, ItemFilters.Rules rules) implements net.minecraft.network.protocol.common.custom.CustomPacketPayload {
        public static final Type<ViewPayload> TYPE = new Type<>(Copperline.id("belt_view"));
        public static final net.minecraft.network.codec.StreamCodec<net.minecraft.network.FriendlyByteBuf, ViewPayload> CODEC =
            net.minecraft.network.codec.StreamCodec.composite(net.minecraft.network.codec.ByteBufCodecs.VAR_INT, ViewPayload::menuId,
                ItemFilters.Rules.CODEC, ViewPayload::rules, ViewPayload::new);
        @Override public Type<ViewPayload> type() { return TYPE; }
        public static void handle(ViewPayload message, net.neoforged.neoforge.network.handling.IPayloadContext context) {
            context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer player && player.containerMenu instanceof BeltMenu menu
                        && menu.containerId == message.menuId() && menu.stillValid(player))
                    menu.setViewRules(message.rules());
            });
        }
    }

    private void reopen(ServerPlayer player){
        if(!stillValid(player))return;
        player.openMenu(new StationMenuProvider((id,inventory,user)->
                new BeltMenu(id,inventory,beltId,beltHand,terminalHand,accessToolId),
                net.minecraft.network.chat.Component.literal("Work Belt")),buffer->{});
    }
}
