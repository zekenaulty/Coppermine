package dev.zythis.coppermine;

import com.mojang.datafixers.util.Pair;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.neoforged.fml.ModList;

/**
 * Per-viewer player controls. Every counted belt group has a permanent menu address; previews own no stock
 * and paid transfers update the real belt. Equipment writes through to native inventory and Curios handlers.
 */
public final class StationPlayerInventory {
    // Native button packets use signed VarInts. Keep personal controls separate from positive quoted actions.
    public static final int INVENTORY=-16, BELT=-15, BELT_PREVIOUS=-14, BELT_NEXT=-13,
            BELT_SORT_ID=-12, BELT_SORT_NAME=-11, BELT_SORT_COUNT=-10, INSERT_BELT=-9;
    /** Shows belt page n for BELT_PAGE-n, the belt tab scrollbar's request (#242). Far below every other station action. */
    public static final int BELT_PAGE=-4096;
    private static final int PAGE=ProjectTableEntity.PAGE, GROUPS=PAGE*ProjectTableEntity.maxPages();
    private static final int MODE=0, PRESENT=1, PAGES=2, SELECTED=3, SAME_HOST=4, LOCKED_GEAR=5,
            LOCKED_PLAYER=6, COUNTS=7;
    private static final EquipmentSlot[] ARMOR={EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET};
    private static final ResourceLocation[] ARMOR_ICONS={InventoryMenu.EMPTY_ARMOR_SLOT_HELMET,
            InventoryMenu.EMPTY_ARMOR_SLOT_CHESTPLATE,InventoryMenu.EMPTY_ARMOR_SLOT_LEGGINGS,InventoryMenu.EMPTY_ARMOR_SLOT_BOOTS};
    private static final String[] CURIO_KEYS={"back","belt","feet","charm"};

    public record Layout(int mainWidth,int playerX,int inventoryY,int hotbarY,int equipmentY) {}
    public record EquippedSlot(Slot slot,Component label,String key) {}

    private final AbstractContainerMenu menu;
    private final Player owner;
    private final int playerStart;
    private final Layout layout;
    private final Supplier<ItemStack> hostBelt;
    private final Predicate<ItemStack> storeInHost;
    private final SimpleContainer visible=new SimpleContainer(GROUPS);
    // The worn belt's group counts used to follow COUNTS as two data slots per possible group (#250).
    private static final int HOST_PRESENT=COUNTS, WORN_GENERATION=HOST_PRESENT+1;
    // A delayed click must not target a replacement belt even if a broadcast has already refreshed the view.
    // One nonnegative short travels in the menu's data slots and back in a signed VarInt button ID.
    private static final int MOVE_INVENTORY=-65536, GENERATION_MASK=0x7fff;
    /** The worn belt's group counts (#250). On the server, sent holds what this viewer was last told. */
    private final int[] counts=new int[GROUPS],sent=new int[GROUPS];
    private int changedThrough;
    /** Where count updates go; tests read them here, the player's connection otherwise. */
    java.util.function.Consumer<DrawerCountsPayload> countSink;
    private final ContainerData state=new SimpleContainerData(WORN_GENERATION+1);
    private final List<Slot> appended=new ArrayList<>();
    private final List<EquippedSlot> equipment=new ArrayList<>();
    private ItemStack observedBelt=ItemStack.EMPTY;
    private CustomData observedData;
    private boolean syncing;
    private ItemStack transferSource=ItemStack.EMPTY;
    private CustomData transferComponent;
    private CountedTableDrawer transferSnapshot;
    private Slot liftingBelt;
    private boolean selectingBeltDrag;

    public StationPlayerInventory(AbstractContainerMenu menu,Inventory inventory,int playerStart,Layout layout,
                                  Supplier<ItemStack> hostBelt,Predicate<ItemStack> storeInHost){
        this.menu=menu;owner=inventory.player;this.playerStart=playerStart;this.layout=layout;
        if(owner instanceof ServerPlayer player)WorkshopCursor.watch(player);
        this.hostBelt=hostBelt;this.storeInHost=storeInHost;
        for(int i=0;i<GROUPS;i++)appended.add(new BeltSlot(i));
        for(int i=0;i<ARMOR.length;i++){
            int ordinal=i;var kind=ARMOR[i];
            Slot slot=new Slot(inventory,39-i,layout.mainWidth()+10,layout.equipmentY()+28+i*18){
                @Override public int getMaxStackSize(){return 1;}
                @Override public int getMaxStackSize(ItemStack stack){return 1;}
                @Override public boolean mayPlace(ItemStack stack){return !nativeLocked(this)&&stack.canEquip(kind,owner);}
                @Override public boolean mayPickup(Player player){
                    return player==owner&&!nativeLocked(this)&&(getItem().isEmpty()||player.isCreative()
                            ||!EnchantmentHelper.has(getItem(),EnchantmentEffectComponents.PREVENT_ARMOR_CHANGE));
                }
                @Override public ItemStack remove(int count){return nativeLocked(this)?ItemStack.EMPTY:super.remove(count);}
                @Override public void setByPlayer(ItemStack stack,ItemStack old){owner.onEquipItem(kind,old,stack);super.setByPlayer(stack,old);}
                @Override public Pair<ResourceLocation,ResourceLocation> getNoItemIcon(){return Pair.of(InventoryMenu.BLOCK_ATLAS,ARMOR_ICONS[ordinal]);}
            };
            addEquipment(slot,"armor."+kind.getName(),switch(kind){case HEAD->"Helmet";case CHEST->"Chestplate";case LEGS->"Leggings";default->"Boots";},kind.getName());
        }
        Slot offhand=new Slot(inventory,40,layout.mainWidth()+10,layout.equipmentY()+100){
            @Override public boolean mayPlace(ItemStack stack){return !nativeLocked(this);}
            @Override public boolean mayPickup(Player player){return player==owner&&!nativeLocked(this);}
            @Override public ItemStack remove(int count){return nativeLocked(this)?ItemStack.EMPTY:super.remove(count);}
            @Override public void setByPlayer(ItemStack stack,ItemStack old){owner.onEquipItem(EquipmentSlot.OFFHAND,old,stack);super.setByPlayer(stack,old);}
            @Override public Pair<ResourceLocation,ResourceLocation> getNoItemIcon(){return Pair.of(InventoryMenu.BLOCK_ATLAS,InventoryMenu.EMPTY_ARMOR_SLOT_SHIELD);}
        };
        addEquipment(offhand,"offhand","Offhand","offhand");
        for(int i=0;i<CURIO_KEYS.length;i++){
            String key=CURIO_KEYS[i];int x=layout.mainWidth()+44,y=layout.equipmentY()+28+i*18;
            Slot slot=ModList.get().isLoaded("curios")?StationPlayerCurios.slot(owner,key,x,y,this::nativeLocked)
                    :new Slot(new SimpleContainer(1),0,x,y){
                        @Override public boolean isActive(){return false;}
                        @Override public boolean mayPlace(ItemStack stack){return false;}
                        @Override public boolean mayPickup(Player player){return false;}
                    };
            addEquipment(slot,"curios."+key,switch(key){case "back"->"Back";case "belt"->"Belt";case "feet"->"Anklet";default->"Charm";},"curios:"+key);
        }
        refresh();
    }

    private void addEquipment(Slot slot,String translation,String fallback,String key){
        appended.add(slot);equipment.add(new EquippedSlot(slot,
                Component.translatableWithFallback("gui.coppermine.player_inventory."+translation,fallback),key));
    }
    public Layout layout(){return layout;}
    public List<Slot> slots(){return List.copyOf(appended);}
    public List<EquippedSlot> equipmentSlots(){return List.copyOf(equipment);}
    public ContainerData data(){return state;}
    public boolean showingBelt(){return state.get(MODE)!=0&&beltTabAvailable();}
    public boolean hasBelt(){return state.get(PRESENT)!=0;}
    public int beltPages(){return state.get(PAGES);}
    public int beltPage(){return state.get(SELECTED);}
    public boolean sameAsHost(){return state.get(SAME_HOST)!=0;}
    /** Keep one interactive view of host stock, with the carried inventory directly below it. */
    public boolean hostSuppliesVisible(){
        return sameAsHost()&&(menu instanceof ProjectTableMenu
                ||menu instanceof BeltMenu belt&&belt.showingSupplies());
    }
    public boolean beltTabAvailable(){return hasBelt()&&!hostSuppliesVisible();}
    public Slot beltSlot(int ordinal){return appended.get(ordinal);}
    public boolean isBeltSlot(Slot slot){return slot instanceof BeltSlot belt&&belt.panel()==this;}
    public int beltCount(Slot slot){return isBeltSlot(slot)?count(((BeltSlot)slot).ordinal):0;}
    // A matching group on any page wins even when full. Use the synchronized counts for
    // quantities and the worn belt's own depth, which can differ from the station's.
    Slot beltDepositTarget(Slot preferred,ItemStack stack){
        for(int i=0;i<beltSlots();i++)
            if(ItemStack.isSameItemSameComponents(visible.getItem(i),stack))return beltSlot(i);
        return preferred;
    }
    int beltCapacity(ItemStack stack){
        var drawer=transferStock(BeltContent.worn(owner));
        return drawer==null?0:drawer.capacity(stack);
    }
    private int count(int ordinal){return counts[ordinal];}
    private void count(int ordinal,int count){
        if(counts[ordinal]==count)return;
        counts[ordinal]=count;
        changedThrough=Math.max(changedThrough,ordinal+1);
    }
    /**
     * Tells this viewer which belt groups' counts changed, in one payload; with all, every group that holds anything.
     * Its menu calls this after each broadcast and when it resends its state. The client never predicts these counts.
     */
    public void sendCounts(boolean all){
        if(!(owner instanceof ServerPlayer sp)||!all&&changedThrough==0)return;
        // A recently removed page can still owe the viewer a zero for an old group.
        int limit=all?Math.max(beltSlots(),changedThrough):changedThrough;
        changedThrough=0;
        var ordinals=new it.unimi.dsi.fastutil.ints.IntArrayList();
        var values=new it.unimi.dsi.fastutil.ints.IntArrayList();
        for(int i=0;i<limit;i++)
            if(counts[i]!=sent[i]||all&&counts[i]!=0){sent[i]=counts[i];ordinals.add(i);values.add(counts[i]);}
        if(ordinals.isEmpty())return;
        var update=new DrawerCountsPayload(menu.containerId,true,ordinals.toIntArray(),values.toIntArray());
        if(countSink!=null)countSink.accept(update);
        else if(sp.connection!=null&&sp.connection.getConnection().channel()!=null)
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(sp,update);
    }
    /** The client side of {@link #sendCounts}. */
    void readCounts(int[] ordinals,int[] values){
        for(int i=0;i<Math.min(ordinals.length,values.length);i++)
            if(ordinals[i]>=0&&ordinals[i]<GROUPS)counts[ordinals[i]]=values[i];
    }

    /** A placed workbench may use the worn belt independently of the selected personal tab or belt page. */
    public List<Slot> recipeTransferSlots(){
        if(!placedWorkbench())return List.of();
        refresh();
        if(!hasBelt()||owner instanceof ServerPlayer&&!active(owner))return List.of();
        return List.copyOf(appended.subList(0,beltSlots()));
    }
    private boolean placedWorkbench(){return menu instanceof ProjectTableMenu table&&!table.portable();}
    private ItemStack transferBelt(){
        return placedWorkbench()&&active(owner)?checkedBelt():ItemStack.EMPTY;
    }
    private CountedTableDrawer transferStock(ItemStack belt){
        if(belt.isEmpty()){transferSource=ItemStack.EMPTY;transferComponent=null;transferSnapshot=null;return null;}
        var component=belt.get(DataComponents.CUSTOM_DATA);
        // CustomData is immutable: live workshop writes replace it. Decode once per change, not once per menu slot.
        if(transferSource!=belt||transferComponent!=component||transferSnapshot==null){
            transferSource=belt;transferComponent=component;
            transferSnapshot=BeltContent.storage(BeltContent.read(belt),owner.registryAccess());
        }
        return transferSnapshot;
    }
    public static boolean isBeltTransferSlot(Slot slot){return slot instanceof BeltSlot belt&&belt.panel().placedWorkbench();}
    public static int beltTransferCount(Slot slot){return slot instanceof BeltSlot belt?belt.transferCount():0;}

    /** The native transfer rollback keeps the original belt identity rather than refunding a replacement worn item. */
    public static BeltTransferSnapshot snapshotJeiBelt(Slot slot){
        if(!(slot instanceof BeltSlot cell))return null;
        var panel=cell.panel();var belt=panel.transferBelt();if(belt.isEmpty())return null;
        var drawer=panel.transferStock(belt);
        int count=drawer.count(cell.ordinal);if(count==0)return null;
        return new BeltTransferSnapshot(panel,belt,cell.ordinal,drawer.preview(cell.ordinal).copyWithCount(1),count);
    }
    public static final class BeltTransferSnapshot {
        private final StationPlayerInventory panel;
        private final ItemStack belt,key;
        private final int ordinal,count;
        private BeltTransferSnapshot(StationPlayerInventory panel,ItemStack belt,int ordinal,ItemStack key,int count){
            this.panel=panel;this.belt=belt;this.ordinal=ordinal;this.key=key;this.count=count;
        }
        public void restore(ItemStack expected){
            if(!ItemStack.isSameItemSameComponents(key,expected))return;
            var data=BeltContent.read(belt);var drawer=BeltContent.storage(data,panel.owner.registryAccess());
            long missing=(long)count-drawer.exactCount(key);
            if(missing<=0)return;
            // Restore paid units even when an older save already exceeded the belt's current capacity.
            // This path is reachable only with a snapshot from the same native JEI removal attempt.
            while(missing>0){int amount=(int)Math.min(missing,key.getMaxStackSize());drawer.migrate(ordinal,key.copyWithCount(amount));missing-=amount;}
            BeltContent.saveStorage(belt,data,drawer,panel.owner.registryAccess());panel.refresh();
        }
    }

    /** Existing player indices are kept in place, including when their main 27 slots are hidden by the Belt tab. */
    public static Slot playerSlot(Inventory inventory,int inventoryIndex,int x,int y,Supplier<StationPlayerInventory> panel){
        return new Slot(inventory,inventoryIndex,x,y){
            private boolean locked(){var p=panel.get();return p!=null&&p.lockedPlayer(inventoryIndex);}
            @Override public boolean isActive(){var p=panel.get();return inventoryIndex<9||p==null||!p.showingBelt();}
            @Override public boolean mayPlace(ItemStack stack){return !locked()&&super.mayPlace(stack);}
            @Override public boolean mayPickup(Player player){return !locked()&&super.mayPickup(player);}
            @Override public ItemStack remove(int count){return locked()?ItemStack.EMPTY:super.remove(count);}
        };
    }

    private boolean host(ItemStack stack){var protectedStack=hostBelt.get();return !stack.isEmpty()&&!protectedStack.isEmpty()&&stack==protectedStack;}
    private boolean lockedPlayer(int index){
        return owner.level().isClientSide?state.get(LOCKED_PLAYER)==index+1:host(owner.getInventory().getItem(index));
    }
    private boolean hostLocked(Slot slot){
        if(!owner.level().isClientSide)return host(slot.getItem());
        if(slot.container==owner.getInventory())return lockedPlayer(slot.getContainerSlot());
        for(int i=0;i<equipment.size();i++)if(equipment.get(i).slot()==slot)return (state.get(LOCKED_GEAR)&(1<<i))!=0;
        return false;
    }
    private boolean wornBelt(Slot slot){
        if(slot==null||!equipment.stream().anyMatch(entry->entry.slot()==slot))return false;
        var stack=slot.getItem();
        return stack.is(BeltContent.BELT.get())&&stack.getCount()==1&&BeltContent.worn(owner)==stack;
    }
    /** A worn belt can be lifted onto an empty cursor; held host items retain their lock. */
    public boolean locked(Slot slot){return hostLocked(slot)&&!wornBelt(slot);}
    private boolean nativeLocked(Slot slot){return slot!=liftingBelt&&hostLocked(slot);}

    /**
     * Native removal retains Curios/armor validation, callbacks and the returned cursor stack. Another belt on the
     * cursor takes the empty slot, and the worn one replaces it on the cursor (#544).
     */
    private void liftWornBelt(Slot slot,Player player){
        if(player!=owner||!player.isAlive()||player.isSpectator()||player.containerMenu!=menu
                ||!menu.stillValid(player)||!player.inventoryMenu.getCarried().isEmpty())return;
        var incoming=menu.getCarried();
        if(!incoming.isEmpty()&&(!incoming.is(BeltContent.BELT.get())||incoming.getCount()!=1))return;
        var belt=slot.getItem();boolean closesHost=hostLocked(slot);
        liftingBelt=slot;
        try{
            if(!slot.mayPickup(player)||!incoming.isEmpty()&&!slot.mayPlace(incoming))return;
            if(player instanceof ServerPlayer server)BeltWorkshop.flushForRemoval(server,belt);
            var taken=slot.safeTake(1,1,player);
            if(taken.isEmpty())return;
            if(!incoming.isEmpty()){
                if(!slot.mayPlace(incoming)){slot.setByPlayer(taken);return;} // Nothing else has seen the slot empty yet.
                slot.setByPlayer(incoming);
            }
            menu.setCarried(taken);
            if(player instanceof ServerPlayer server){
                BeltWorkshop.retireAfterRemoval(server,belt);
                if(closesHost)BeltCursorInventoryTransition.defer(server,menu,taken);
                refresh();menu.broadcastChanges();
            }
        }finally{liftingBelt=null;}
    }

    /** A belt swap ends the old view before any delayed cell click can address the replacement. */
    public void refresh(){
        if(!(owner instanceof ServerPlayer))return;
        var belt=BeltContent.worn(owner);
        boolean swapped=observedBelt!=belt;
        if(swapped){
            state.set(MODE,0);state.set(SELECTED,0);observedBelt=belt;
            state.set(WORN_GENERATION,(state.get(WORN_GENERATION)+1)&GENERATION_MASK);
        }
        var component=belt.get(DataComponents.CUSTOM_DATA);
        boolean changed=swapped||component!=observedData;
        int previousSlots=beltSlots();
        var drawer=changed?transferStock(belt):null;
        int pages=changed?(drawer==null?0:drawer.size()/PAGE):beltPages();
        state.set(PRESENT,belt.isEmpty()?0:1);state.set(PAGES,pages);
        state.set(SELECTED,Math.clamp(beltPage(),0,Math.max(0,pages-1)));
        // An Artisan buffer is a separate drawer, even when the worn belt hosts its menu.
        boolean buffer=menu instanceof ProjectTableMenu table&&table.artisanBuffer();
        // Resolving a held belt validates its item data. Do this once for the entire lock scan.
        var protectedBelt=hostBelt.get();
        state.set(HOST_PRESENT,protectedBelt.isEmpty()?0:1);
        state.set(SAME_HOST,!belt.isEmpty()&&protectedBelt==belt&&!buffer?1:0);
        if(hostSuppliesVisible())state.set(MODE,0);
        int locks=0,playerLock=0;
        if(!protectedBelt.isEmpty()){
            for(int i=0;i<equipment.size();i++)if(equipment.get(i).slot().getItem()==protectedBelt)locks|=1<<i;
            for(int i=0;i<41;i++)if(owner.getInventory().getItem(i)==protectedBelt){playerLock=i+1;break;}
        }
        state.set(LOCKED_GEAR,locks);state.set(LOCKED_PLAYER,playerLock);
        if(!changed)return;
        observedData=component;
        int limit=Math.max(previousSlots,beltSlots());
        for(int i=0;i<limit;i++){
            int count=drawer==null?0:drawer.count(i);var shown=count==0?ItemStack.EMPTY:drawer.preview(i).copyWithCount(1);
            if(!ItemStack.matches(shown,visible.getItem(i)))visible.setItem(i,shown);
            count(i,count);
        }
    }

    // A broadcast reads thousands of slots. Use the mirror refreshed once at its start.
    // Direct JEI operations still revalidate the live belt before each transfer.
    void syncSlots(Runnable broadcast){
        if(syncing){broadcast.run();return;} // Full state sends its initial contents in a nested pass.
        refresh();
        syncing=true;
        try{broadcast.run();}finally{syncing=false;}
    }

    private boolean active(Player player){
        return player==owner&&player instanceof ServerPlayer&&player.isAlive()&&!player.isSpectator()
                &&player.containerMenu==menu&&menu.stillValid(player);
    }
    private ItemStack checkedBelt(){
        var belt=BeltContent.worn(owner);
        if(belt.isEmpty()||belt!=observedBelt){refresh();return ItemStack.EMPTY;}
        return belt;
    }
    public boolean insertIntoHost(){return state.get(HOST_PRESENT)!=0&&!showingBelt();}
    public int moveInventoryAction(){return MOVE_INVENTORY-state.get(WORN_GENERATION);}
    private static boolean moveRequest(int action){return action<=MOVE_INVENTORY&&action>=MOVE_INVENTORY-GENERATION_MASK;}
    public static boolean handlesAction(int action){
        return action>=INVENTORY&&action<=INSERT_BELT||action<=BELT_PAGE&&action>BELT_PAGE-ProjectTableEntity.maxPages()
                ||moveRequest(action);
    }

    private record Deposit(Slot slot, ItemStack original, ItemStack remainder) {}

    private boolean refuseMove(StationNotice.Kind reason) {
        StationNotice.send(owner, reason);
        return false;
    }

    /** Move only the visible main 3×9. The open station, held belt and cursor are never storage targets here. */
    private boolean moveInventory(int action) {
        if (showingBelt() || !menu.getCarried().isEmpty() || !owner.inventoryMenu.getCarried().isEmpty()) return false;
        var belt = checkedBelt();
        if (action != moveInventoryAction()) return refuseMove(StationNotice.Kind.MOVE_CHANGED);
        if (belt.isEmpty() || belt.getCount() != 1) return refuseMove(StationNotice.Kind.MOVE_NO_STORAGE);
        var component = belt.get(DataComponents.CUSTOM_DATA);
        var data = BeltContent.read(belt);
        if (BeltContent.pages(data) == 0) return refuseMove(StationNotice.Kind.MOVE_NO_STORAGE);

        // A private drawer, never the shared transfer preview. As for a manual store, the view filter and
        // magnet pickup rules do not hide physical space. Each deposit merges by item AND components first.
        var drawer = BeltContent.storage(data, owner.registryAccess());
        var deposits = new ArrayList<Deposit>();
        boolean remaining = false, full = false;
        for (int i = 0; i < 27; i++) {
            var slot = menu.getSlot(playerStart + i);
            if (slot.container != owner.getInventory() || slot.getContainerSlot() != 9 + i || !slot.isActive())
                return refuseMove(StationNotice.Kind.MOVE_CHANGED);
            var stack = slot.getItem();
            if (stack.isEmpty()) continue;
            // Packed workers require an individual deposit. Never sweep a nested store or move a locked host.
            if (!slot.mayPickup(owner) || stack == belt || stack.getCount() > stack.getMaxStackSize()
                    || !BeltContent.fits(stack) || !BeltContent.canStore(owner, stack)) {
                remaining = true;
                continue;
            }
            var rest = drawer.deposit(-1, stack, false);
            if (!rest.isEmpty()) remaining = full = true;
            if (rest.getCount() < stack.getCount()) deposits.add(new Deposit(slot, stack.copy(), rest));
        }
        if (deposits.isEmpty()) return refuseMove(full ? StationNotice.Kind.BELT_FULL
                : remaining ? StationNotice.Kind.MOVE_INELIGIBLE : StationNotice.Kind.MOVE_EMPTY);

        // Recheck the live sources and immutable belt data before publishing either side. Saving in place
        // also updates an open BeltWorkshop's drawer, retaining the Curios stack and the menu's host identity.
        for (var deposit : deposits) {
            if (!deposit.slot().mayPickup(owner) || !ItemStack.matches(deposit.slot().getItem(), deposit.original()))
                return refuseMove(StationNotice.Kind.MOVE_CHANGED);
        }
        if (!active(owner) || showingBelt() || !menu.getCarried().isEmpty() || !owner.inventoryMenu.getCarried().isEmpty()
                || action != moveInventoryAction() || BeltContent.worn(owner) != belt || belt.getCount() != 1
                || belt.get(DataComponents.CUSTOM_DATA) != component) return refuseMove(StationNotice.Kind.MOVE_CHANGED);
        BeltContent.saveStorage(belt, data, drawer, owner.registryAccess());
        for (var deposit : deposits) deposit.slot().setByPlayer(deposit.remainder());
        owner.getInventory().setChanged();
        menu.broadcastChanges();
        StationNotice.send(owner, remaining ? StationNotice.Kind.MOVE_PARTIAL : StationNotice.Kind.MOVE_DONE);
        return true;
    }

    public boolean click(Player player,int action){
        if(!handlesAction(action)||!active(player))return false;
        if(moveRequest(action))return moveInventory(action);
        if(action==INSERT_BELT){
            // Resolve the displayed target before refresh can reset a swapped personal belt tab.
            var target=insertIntoHost()?hostBelt.get():checkedBelt();
            var carried=menu.getCarried();
            if(target.isEmpty()||!target.is(BeltContent.BELT.get())||carried.isEmpty())return false;
            boolean moved=BeltContent.canStore(owner,carried)&&moveToBelt(target,carried);
            StationNotice.leftOver(owner,carried);
            if(moved)menu.broadcastChanges();
            return moved;
        }
        refresh();
        if(action==INVENTORY){state.set(MODE,0);menu.broadcastChanges();return true;}
        var belt=checkedBelt();if(belt.isEmpty())return false;
        if(action==BELT){
            if(!beltTabAvailable())return false;
            state.set(MODE,1);menu.broadcastChanges();return true;
        }
        if(!showingBelt()||!menu.getCarried().isEmpty())return false;
        if(action<=BELT_PAGE){
            int page=BELT_PAGE-action;
            if(page>=beltPages())return false;
            state.set(SELECTED,page);menu.broadcastChanges();return true;
        }
        if(action==BELT_PREVIOUS||action==BELT_NEXT){
            int next=beltPage()+(action==BELT_PREVIOUS?-1:1);
            if(next<0||next>=beltPages())return false;
            state.set(SELECTED,next);menu.broadcastChanges();return true;
        }
        if(beltPages()==0)return false;
        var data=BeltContent.read(belt);var drawer=BeltContent.storage(data,owner.registryAccess());
        drawer=drawer.sorted(action==BELT_SORT_NAME?ProjectDrawerSort.BY_NAME:ProjectDrawerSort.BY_ID,action==BELT_SORT_COUNT);
        BeltContent.saveStorage(belt,data,drawer,owner.registryAccess());state.set(SELECTED,0);menu.broadcastChanges();return true;
    }

    /** Only the client's native drag selection may treat these previews as placement targets.
     * Server clicks, swaps and recipe transfers keep their existing validation. */
    public boolean selectBeltDragTargets(java.util.function.BooleanSupplier drag){
        selectingBeltDrag=owner.level().isClientSide&&placedWorkbench()&&showingBelt();
        try{return drag.getAsBoolean();}finally{selectingBeltDrag=false;}
    }

    private final class BeltSlot extends Slot {
        private final int ordinal;
        BeltSlot(int ordinal){
            super(visible,ordinal,layout.playerX()+ordinal%PAGE%9*18,layout.inventoryY()+ordinal%PAGE/9*18);this.ordinal=ordinal;
        }
        StationPlayerInventory panel(){return StationPlayerInventory.this;}
        private boolean transferAvailable(Player player){
            if(player!=owner||!placedWorkbench())return false;
            if(owner.level().isClientSide)return ordinal<beltSlots();
            var stock=transferStock(transferBelt());return stock!=null&&ordinal<stock.size();
        }
        int transferCount(){
            if(!placedWorkbench())return 0;
            if(owner.level().isClientSide)return count(ordinal);
            var stock=transferStock(transferBelt());return stock==null?0:stock.count(ordinal);
        }
        @Override public boolean isActive(){return showingBelt()&&ordinal/PAGE==beltPage()&&ordinal<beltSlots();}
        @Override public boolean mayPlace(ItemStack stack){return selectingBeltDrag&&isActive()&&BeltContent.canStore(owner,stack);}
        @Override public boolean mayPickup(Player player){return transferAvailable(player);}
        @Override public boolean allowModification(Player player){return transferAvailable(player);}
        @Override public ItemStack getItem(){
            if(!syncing&&placedWorkbench()&&!owner.level().isClientSide){
                var stock=transferStock(transferBelt());return stock==null?ItemStack.EMPTY:stock.preview(ordinal);
            }
            var shown=super.getItem();
            return placedWorkbench()&&!shown.isEmpty()?shown.copyWithCount(Math.min(count(ordinal),shown.getMaxStackSize())):shown.copy();
        }
        @Override public ItemStack remove(int amount){
            var belt=transferBelt();if(belt.isEmpty()||amount<=0)return ItemStack.EMPTY;
            var data=BeltContent.read(belt);var drawer=BeltContent.storage(data,owner.registryAccess());
            var taken=drawer.withdraw(ordinal,amount,false);
            if(!taken.isEmpty()){BeltContent.saveStorage(belt,data,drawer,owner.registryAccess());refresh();}
            return taken;
        }
        @Override public ItemStack safeInsert(ItemStack stack,int max){
            var belt=transferBelt();if(belt.isEmpty()||stack.isEmpty()||max<=0||!BeltContent.canStore(owner,stack))return stack;
            var data=BeltContent.read(belt);var drawer=BeltContent.storage(data,owner.registryAccess());
            int left=Math.min(max,stack.getCount()),moved=0;
            while(left>0){
                int offered=Math.min(left,stack.getMaxStackSize());var remainder=drawer.deposit(ordinal,stack.copyWithCount(offered),false);
                int accepted=offered-remainder.getCount();moved+=accepted;left-=accepted;if(accepted<offered)break;
            }
            if(moved>0){BeltContent.saveStorage(belt,data,drawer,owner.registryAccess());stack.shrink(moved);refresh();}
            return stack;
        }
        @Override public void set(ItemStack stack){if(owner.level().isClientSide)super.set(stack.copy());}
    }
    private int beltSlots(){return beltPages()*PAGE;}

    /** Belt stock on the cursor: what it is, how much of the cursor it can be, and the way back into its belt (#542). */
    private ItemStack borrowed=ItemStack.EMPTY;
    private java.util.function.UnaryOperator<ItemStack> giveBack;
    /** The cursor was just filled from a belt cell. The return deposits what it can and answers with the rest. */
    void borrow(java.util.function.UnaryOperator<ItemStack> giveBack){
        borrowed=menu.getCarried().copy();this.giveBack=borrowed.isEmpty()?null:giveBack;
    }
    /** Items merged in from elsewhere never count as belt stock, and an emptied or changed cursor ends the loan. */
    void trimBorrowed(){
        var cursor=menu.getCarried();
        if(borrowed.isEmpty()||cursor.isEmpty()||!ItemStack.isSameItemSameComponents(cursor,borrowed)){borrowed=ItemStack.EMPTY;giveBack=null;}
        else if(cursor.getCount()<borrowed.getCount())borrowed.setCount(cursor.getCount());
    }
    /** Closing the screen. Death and disconnection keep their native handling. */
    void returnBorrowed(ServerPlayer player){
        trimBorrowed();
        if(giveBack!=null&&player==owner&&player.isAlive()&&!player.hasDisconnected()){
            var cursor=menu.getCarried();int lent=borrowed.getCount();
            var left=giveBack.apply(borrowed.copy());
            menu.setCarried(cursor.copyWithCount(cursor.getCount()-lent+left.getCount()));
        }
        borrowed=ItemStack.EMPTY;giveBack=null;
    }
    private ItemStack giveBack(ItemStack belt,int ordinal,ItemStack stack){
        if(BeltContent.worn(owner)!=belt||!BeltContent.canStore(owner,stack))return stack;
        var data=BeltContent.read(belt);var drawer=BeltContent.storage(data,owner.registryAccess());
        var left=drawer.deposit(ordinal,stack,false);
        BeltContent.saveStorage(belt,data,drawer,owner.registryAccess());return left;
    }

    /** Called before the parent's native click handling, including number-key/offhand swaps from another slot. */
    public boolean clicked(int index,int button,ClickType type,Player player){
        trimBorrowed(); // Vanilla shrinks and grows the cursor in place. See the last click's decrease before this one can hide it.
        if(index>=0&&(index>=menu.slots.size()||!menu.getSlot(index).isActive()))return true;
        if(index>=0&&type==ClickType.PICKUP&&(button==0||button==1)&&wornBelt(menu.getSlot(index))){
            var carried=menu.getCarried();
            if(!carried.isEmpty()&&!carried.is(BeltContent.BELT.get()))StationNotice.send(owner,StationNotice.Kind.CURSOR_FULL);
            liftWornBelt(menu.getSlot(index),player);return true;
        }
        if(index>=0&&hostLocked(menu.getSlot(index))){
            if(type==ClickType.PICKUP||type==ClickType.QUICK_MOVE||type==ClickType.SWAP)
                StationNotice.send(owner,wornBelt(menu.getSlot(index))?StationNotice.Kind.WORN_OPEN:StationNotice.Kind.HELD_OPEN);
            return true;
        }
        if(type==ClickType.SWAP&&(button>=0&&button<9||button==40)&&lockedPlayer(button)){
            StationNotice.send(owner,StationNotice.Kind.HELD_OPEN);return true;
        }
        if(index<0||!isBeltSlot(menu.getSlot(index)))return false;
        if(!active(player))return true;
        var belt=checkedBelt();if(belt.isEmpty())return true;
        var cell=(BeltSlot)menu.getSlot(index);if(!cell.isActive())return true;
        if(type==ClickType.QUICK_MOVE){quickMove(player,index,s->false);return true;}
        var data=BeltContent.read(belt);var drawer=BeltContent.storage(data,owner.registryAccess());
        switch(type){
            case PICKUP -> {
                if(button!=0&&button!=1)return true;
                var cursor=menu.getCarried();
                if(cursor.isEmpty()){
                    menu.setCarried(button==1?drawer.withdrawHalf(cell.ordinal):drawer.withdraw(cell.ordinal,64,false));
                    borrow(stack->giveBack(belt,cell.ordinal,stack));
                }
                else if(BeltContent.canStore(owner,cursor)){
                    int offer=button==1?1:cursor.getCount();var remainder=drawer.deposit(cell.ordinal,cursor.copyWithCount(offer),false);
                    menu.setCarried(cursor.copyWithCount(cursor.getCount()-offer+remainder.getCount()));
                }
            }
            case THROW -> {if(menu.getCarried().isEmpty()&&(button==0||button==1)){var taken=drawer.withdraw(cell.ordinal,button==0?1:64,false);if(!taken.isEmpty())player.drop(taken,true);}}
            case CLONE -> {if(player.isCreative()&&menu.getCarried().isEmpty()){var shown=drawer.preview(cell.ordinal);if(!shown.isEmpty())menu.setCarried(shown.copyWithCount(shown.getMaxStackSize()));}}
            case SWAP -> {
                if(button<0||button>=9&&button!=40)return true;
                var held=player.getInventory().getItem(button);
                if(held.isEmpty())player.getInventory().setItem(button,drawer.withdraw(cell.ordinal,64,false));
                else if(BeltContent.canStore(owner,held))player.getInventory().setItem(button,drawer.deposit(cell.ordinal,held,false));
                player.getInventory().setChanged();
            }
            default -> {return true;}
        }
        BeltContent.saveStorage(belt,data,drawer,owner.registryAccess());menu.broadcastChanges();return true;
    }

    public boolean handlesQuickMove(int index){return index>=0&&index<menu.slots.size()&&appended.contains(menu.getSlot(index));}
    /** Equipment returns to the player's ordinary inventory; belt groups enter the parent's visible work area. */
    public ItemStack quickMove(Player player,int index,Predicate<ItemStack> toPlayer){
        if(!active(player)||!handlesQuickMove(index))return ItemStack.EMPTY;
        var source=menu.getSlot(index);if(!source.isActive()||hostLocked(source))return ItemStack.EMPTY;
        if(source instanceof BeltSlot cell){
            var belt=checkedBelt();if(belt.isEmpty())return ItemStack.EMPTY;
            var data=BeltContent.read(belt);var drawer=BeltContent.storage(data,owner.registryAccess());
            var taken=drawer.withdraw(cell.ordinal,64,false);if(taken.isEmpty())return ItemStack.EMPTY;
            var before=taken.copy();
            // Persist payment before a same-belt machine input can update its own live workshop state.
            BeltContent.saveStorage(belt,data,drawer,owner.registryAccess());
            storeInHost.test(taken);
            int moved=before.getCount()-taken.getCount();
            if(!taken.isEmpty()){
                var latest=BeltContent.read(belt);var remaining=BeltContent.storage(latest,owner.registryAccess());
                var refund=remaining.deposit(cell.ordinal,taken,false);
                BeltContent.saveStorage(belt,latest,remaining,owner.registryAccess());
                if(!refund.isEmpty())owner.getInventory().placeItemBackInInventory(refund);
            }
            menu.broadcastChanges();return moved>0?before:ItemStack.EMPTY;
        }
        if(!source.mayPickup(player))return ItemStack.EMPTY;
        var taken=source.remove(source.getItem().getCount());if(taken.isEmpty())return ItemStack.EMPTY;
        var before=taken.copy();toPlayer.test(taken);int moved=before.getCount()-taken.getCount();
        source.setByPlayer(taken,before);
        if(moved>0)source.onTake(player,before.copyWithCount(moved));
        menu.broadcastChanges();return moved>0?before:ItemStack.EMPTY;
    }

    /** Deposit ordinary paid items into the current belt and shrink only the successfully stored portion. */
    public boolean moveToBelt(ItemStack stack){
        if(!active(owner)||stack.isEmpty())return false;
        var belt=checkedBelt();if(belt.isEmpty())return false;
        boolean moved=BeltContent.canStore(owner,stack)&&moveToBelt(belt,stack);
        StationNotice.leftOver(owner,stack);
        return moved;
    }
    private boolean moveToBelt(ItemStack belt,ItemStack stack){
        var data=BeltContent.read(belt);var drawer=BeltContent.storage(data,owner.registryAccess());
        var rest=drawer.deposit(-1,stack,false);int moved=stack.getCount()-rest.getCount();
        if(moved<=0)return false;
        BeltContent.saveStorage(belt,data,drawer,owner.registryAccess());stack.shrink(moved);refresh();return true;
    }
    /** One physical stack at a time bounds a shift-craft batch even when a counted belt has enormous capacity. */
    public int beltRoom(ItemStack stack){
        return beltRoom(stack,false);
    }
    // Only a direct drawer Shift-click asks for feedback. Crafting and preview probes stay silent.
    int beltRoom(ItemStack stack,boolean explainGroupLimit){
        if(!active(owner)||stack.isEmpty()||!BeltContent.canStore(owner,stack))return 0;
        var belt=checkedBelt();if(belt.isEmpty())return 0;
        var drawer=BeltContent.storage(BeltContent.read(belt),owner.registryAccess());
        int count=stack.getMaxStackSize();
        int room=count-drawer.deposit(-1,stack.copyWithCount(count),true).getCount();
        if(explainGroupLimit&&room==0&&drawer.occupiedGroups()<drawer.size()&&drawer.exactCount(stack)>0)
            StationNotice.send(owner,StationNotice.Kind.BELT_FULL);
        return room;
    }
}
