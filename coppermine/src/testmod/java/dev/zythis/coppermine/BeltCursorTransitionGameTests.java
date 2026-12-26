package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Native pickup packets and the deferred transition that retains a removed belt on the inventory cursor. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class BeltCursorTransitionGameTests {
    static final class Viewer extends ServerPlayer {
        final List<Packet<?>> sent=new ArrayList<>();
        Viewer(GameTestHelper h) {
            super(h.getLevel().getServer(),h.getLevel(),new GameProfile(UUID.randomUUID(),"BeltCursorQA"),ClientInformation.createDefault());
            var wire=new Connection(PacketFlow.SERVERBOUND);new EmbeddedChannel(wire);
            connection=new ServerGamePacketListenerImpl(server,wire,this,CommonListenerCookie.createInitial(getGameProfile(),false)) {
                @Override public void send(Packet<?> packet){sent.add(packet);}
            };
            setGameMode(GameType.SURVIVAL);setShiftKeyDown(false);setNoGravity(true);
        }
        private List<Packet<?>> unpacked() {
            var result=new ArrayList<Packet<?>>();for(var packet:sent)unpack(packet,result);return result;
        }
        private static void unpack(Packet<?> packet,List<Packet<?>> target) {
            if(packet instanceof ClientboundBundlePacket bundle)for(var nested:bundle.subPackets())unpack(nested,target);
            else target.add(packet);
        }
        long closes(){return unpacked().stream().filter(ClientboundContainerClosePacket.class::isInstance).count();}
        long inventoryTransitions(){return unpacked().stream().filter(packet->packet instanceof ClientboundCustomPayloadPacket custom
            &&custom.payload() instanceof BeltCursorInventoryPayload).count();}
        long atomicTransitions(int sourceId) {
            return sent.stream().filter(packet->{
                if(!(packet instanceof ClientboundBundlePacket bundle))return false;
                var nested=new ArrayList<Packet<?>>();bundle.subPackets().forEach(nested::add);
                return nested.size()==2&&nested.get(0) instanceof ClientboundContainerClosePacket close&&close.getContainerId()==sourceId
                    &&nested.get(1) instanceof ClientboundCustomPayloadPacket custom
                    &&custom.payload() instanceof BeltCursorInventoryPayload open&&open.sourceMenuId()==sourceId;
            }).count();
        }
    }

    private record Fixture(Viewer player,ItemStack belt,AbstractContainerMenu menu,BeltWorkshop workshop) {
        StationPlayerInventory personal(){return ((StationPlayerMenu)menu).playerInventory();}
        Slot beltGear(){return gear(personal());}
    }

    static void wear(ServerPlayer player,ItemStack belt) {
        if(ModList.get().isLoaded("curios"))top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player).orElseThrow()
            .getStacksHandler("belt").orElseThrow().getStacks().setStackInSlot(0,belt);
        else player.setItemSlot(EquipmentSlot.CHEST,belt);
    }
    private static Slot gear(StationPlayerInventory personal) {
        String key=ModList.get().isLoaded("curios")?"curios:belt":"chest";
        return personal.equipmentSlots().stream().filter(entry->entry.key().equals(key)).findFirst().orElseThrow().slot();
    }
    private static int playerSlot(AbstractContainerMenu menu,ServerPlayer player,int index) {
        return menu.slots.stream().filter(slot->slot.container==player.getInventory()&&slot.getContainerSlot()==index)
            .findFirst().orElseThrow().index;
    }
    static ItemStack stockedBelt(Viewer player) {
        var belt=new ItemStack(BeltContent.BELT.get());BeltContent.identify(belt);
        belt.set(DataComponents.CUSTOM_NAME,Component.literal("Cursor conservation belt"));
        var data=BeltContent.read(belt);data.putInt("Pages",2);data.putInt("Depth",2048);data.putInt("Magnet",3);
        BeltContent.write(belt,data);wear(player,belt);
        var stock=BeltContent.storage(data,player.registryAccess());
        if(!stock.deposit(0,new ItemStack(Items.IRON_INGOT,37),false).isEmpty()
                ||!stock.deposit(27,new ItemStack(Items.DIAMOND,3),false).isEmpty())throw new IllegalStateException("Fixture stock did not fit");
        BeltContent.saveStorage(belt,data,stock,player.registryAccess());return belt;
    }
    private static Fixture portable(GameTestHelper h,int view) {
        var player=new Viewer(h);var at=h.absolutePos(new net.minecraft.core.BlockPos(3,3,3));
        player.setPos(at.getX()+.5,at.getY(),at.getZ()+1.5);var belt=stockedBelt(player);
        BeltWorkshop work=null;
        if(view>0) {
            var fitting=view==1?ProjectTableContent.ITEM.get():AdvancedWorksContent.REFINERY_ITEM.get();
            BeltWorkshopGameTests.socket(belt);
            h.assertTrue(BeltWorkshop.fit(belt,new ItemStack(fitting),player)==1,"Portable fixture did not fit");
            h.assertTrue(BeltWorkshop.fit(belt,new ItemStack(ToolmakingContent.MODULE.get()),player)==1,"Fixture Toolmaking did not fit");
            if(view==3)h.assertTrue(BeltWorkshop.fit(belt,new ItemStack(GridCraftingContent.MODULE.get()),player)==1,"Fixture grid did not fit");
            work=BeltWorkshop.live(player,belt);
            work.table().setItem(4,new ItemStack(Items.OAK_LOG));work.table().setPinned(true);
            if(work.refinery()!=null) {
                var plant=work.refinery();plant.water.fill(new FluidStack(Fluids.WATER,1000),FluidAction.EXECUTE);
                plant.lava.fill(new FluidStack(Fluids.LAVA,1000),FluidAction.EXECUTE);
                plant.cobbleEnabled=false;plant.deepslateEnabled=false;plant.refiningEnabled=false;
                plant.trayIn.setStackInSlot(0,new ItemStack(Items.KELP,12));
                plant.trayOut.setStackInSlot(0,new ItemStack(Items.DRIED_KELP,5));
                plant.installEngine(new ItemStack(WaterMillContent.INDUSTRIAL_HEAVY.get()));
                if(view==3)h.assertTrue(plant.feedCrafters(9)==9,"Fixture crafters did not fit");
                work.toggleRunning();plant.setChanged();
            }
            work.changed();
        }
        AbstractContainerMenu menu=switch(view) {
            case 0->new BeltMenu(80,player.getInventory(),BeltContent.identify(belt),null,null);
            case 1->new ProjectTableMenu(81,player.getInventory(),work.table());
            case 2->new AdvancedRefineryMenu(82,player.getInventory(),work.refinery());
            case 3->new GridCraftingMenu(83,player.getInventory(),work.refinery());
            case 4->new ToolmakingMenu(84,player.getInventory(),work.table());
            default->throw new IllegalArgumentException("Unknown fixture view");
        };
        player.containerMenu=menu;menu.broadcastChanges();
        if(view==4) {
            var tool=OmniToolGameTests.fresh();tool.setDamageValue(10);
            menu.getSlot(ToolmakingMenu.TOOL).set(tool);menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(Items.COPPER_INGOT,3));
        }
        var personal=((StationPlayerMenu)menu).playerInventory();
        if(personal.beltTabAvailable())
            h.assertTrue(menu.clickMenuButton(player,StationPlayerInventory.BELT),"Fixture did not show belt storage");
        else h.assertTrue(personal.hostSuppliesVisible()&&!personal.showingBelt(),
            "Fixture did not retain one visible supplies view above ordinary inventory");
        menu.broadcastChanges();player.sent.clear();return new Fixture(player,belt,menu,work);
    }
    private static void pickup(Viewer player,AbstractContainerMenu menu,int slot,int button,ItemStack predictedCursor) {
        player.connection.handleContainerClick(new ServerboundContainerClickPacket(menu.containerId,menu.getStateId(),slot,button,
            ClickType.PICKUP,predictedCursor.copy(),new Int2ObjectOpenHashMap<>()));
    }
    private static int ownedBelts(Viewer player) {
        int count=player.getInventory().countItem(BeltContent.BELT.get());
        if(ModList.get().isLoaded("curios"))count+=EquipmentCurios.slot(player,"belt").getCount();
        if(player.containerMenu.getCarried().is(BeltContent.BELT.get()))count+=player.containerMenu.getCarried().getCount();
        if(player.containerMenu!=player.inventoryMenu&&player.inventoryMenu.getCarried().is(BeltContent.BELT.get()))
            count+=player.inventoryMenu.getCarried().getCount();
        return count;
    }
    private static void preserved(GameTestHelper h,Viewer player,ItemStack expected,ItemStack actual,String reason) {
        h.assertTrue(ItemStack.matches(expected,actual)&&BeltContent.identify(expected).equals(BeltContent.identify(actual)),reason);
        var stock=BeltContent.storage(BeltContent.read(actual),player.registryAccess());
        h.assertTrue(stock.typeCount(Items.IRON_INGOT)==37&&stock.typeCount(Items.DIAMOND)==3,"Belt stock changed: "+reason);
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void placedTableUnequipKeepsTheStationAndShowsNormalPlayerInventory(GameTestHelper h) {
        var bench=new ProjectTableGameTests.Bench(h);var player=new Viewer(h);
        player.setPos(bench.at.getX()+.5,bench.at.getY(),bench.at.getZ()+1.5);
        var belt=stockedBelt(player);var expected=belt.copy();
        bench.table.setItem(4,new ItemStack(Items.OAK_LOG));bench.table.setPinned(true);
        var menu=new ProjectTableMenu(79,player.getInventory(),bench.table);player.containerMenu=menu;menu.broadcastChanges();
        var personal=menu.playerInventory();h.assertTrue(menu.clickMenuButton(player,StationPlayerInventory.BELT),"Belt tab was unavailable");
        player.sent.clear();pickup(player,menu,gear(personal).index,0,expected);
        BeltCursorInventoryTransition.finishPending(player);
        h.assertTrue(player.containerMenu==menu&&menu.stillValid(player)&&!personal.showingBelt()&&!personal.hasBelt()
                &&menu.getSlot(playerSlot(menu,player,9)).isActive()&&!personal.beltSlot(0).isActive(),
            "Unequipping at a placed table closed the station or left belt storage over the ordinary inventory");
        preserved(h,player,expected,menu.getCarried(),"Placed-table pickup changed the belt");
        h.assertTrue(player.closes()==0&&player.inventoryTransitions()==0&&ownedBelts(player)==1
                &&bench.table.isPinned()&&bench.table.getItem(4).is(Items.OAK_LOG),"Placed-table fallback changed crafting or opened standalone inventory");
        pickup(player,menu,personal.beltSlot(0).index,0,expected);
        preserved(h,player,expected,menu.getCarried(),"A delayed hidden belt-cell click changed the cursor");
        pickup(player,menu,playerSlot(menu,player,9),0,ItemStack.EMPTY);
        h.assertTrue(menu.getCarried().isEmpty()&&ownedBelts(player)==1,"The ordinary inventory could not receive the removed belt exactly once");
        preserved(h,player,expected,player.getInventory().getItem(9),"Placing the belt changed its paid state");h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=60)
    public static void everyWornPortableViewDefersCloseAndKeepsOneBeltOnTheInventoryCursor(GameTestHelper h) {
        for(int view=0;view<5;view++) {
            var f=portable(h,view);var player=f.player();var menu=f.menu();var expected=f.belt().copy();
            pickup(player,menu,f.beltGear().index,view%2,expected);
            h.assertTrue(player.containerMenu==menu&&BeltContent.worn(player).isEmpty(),
                "Native pickup switched menus inside the packet handler or left the belt equipped: view "+view);
            preserved(h,player,expected,menu.getCarried(),"Portable pickup changed the belt: view "+view);
            BeltCursorInventoryTransition.finishPending(player);
            h.assertTrue(player.containerMenu==player.inventoryMenu&&menu.getCarried().isEmpty()
                    &&player.closes()==1&&player.inventoryTransitions()==1&&ownedBelts(player)==1,
                "Deferred transition did not close once and transfer one cursor belt: view "+view);
            h.assertTrue(player.atomicTransitions(menu.containerId)==1,
                "Portable close and inventory reopen were not ordered together in one native bundle: view "+view);
            preserved(h,player,expected,player.inventoryMenu.getCarried(),"Inventory transition changed the belt: view "+view);
            if(f.workshop()!=null) {
                h.assertTrue(!f.workshop().accessible(player),"Removed belt left its old workshop accessible");
                f.workshop().table().setItem(4,new ItemStack(Items.DIRT));f.workshop().changed();
                BeltWorkshop.tick(player);
                preserved(h,player,expected,player.inventoryMenu.getCarried(),"A retired workshop or unworn refinery wrote back to the cursor");
            }
            pickup(player,menu,0,0,ItemStack.EMPTY);BeltCursorInventoryTransition.finishPending(player);
            preserved(h,player,expected,player.inventoryMenu.getCarried(),"Stale menu packet or repeated completion changed the inventory cursor");
            h.assertTrue(player.closes()==1&&player.inventoryTransitions()==1&&ownedBelts(player)==1,
                "Repeated completion duplicated the belt or navigation");
            h.assertTrue(player.serverLevel().getEntitiesOfClass(ItemEntity.class,player.getBoundingBox().inflate(3),
                item->item.getItem().is(BeltContent.BELT.get())).isEmpty(),"The transition dropped the belt into the world");
            if(view==4)h.assertTrue(player.getInventory().countItem(ToolmakingContent.OMNI_TOOL.get())==1
                    &&player.getInventory().countItem(Items.COPPER_INGOT)==3,
                "Closing portable Equipment lost or paid its uncommitted inputs");
        }
        h.succeed();
    }

    private static ItemStack otherBelt(Viewer player) {
        var belt=new ItemStack(BeltContent.BELT.get());BeltContent.identify(belt);
        var data=BeltContent.read(belt);data.putInt("Pages",1);BeltContent.write(belt,data);
        var stock=BeltContent.storage(data,player.registryAccess());stock.deposit(0,new ItemStack(Items.GOLD_INGOT,11),false);
        BeltContent.saveStorage(belt,data,stock,player.registryAccess());return belt;
    }

    /** Clicking the worn belt with another one swaps them on every screen (#544). */
    @GameTest(template="test_room",timeoutTicks=60)
    public static void anotherBeltOnTheCursorSwapsWithTheWornOne(GameTestHelper h) {
        for(int view=0;view<5;view++) {
            var f=portable(h,view);var player=f.player();var menu=f.menu();var old=f.belt().copy();
            var other=otherBelt(player);var fresh=other.copy();menu.setCarried(other);
            pickup(player,menu,f.beltGear().index,view%2,old);
            h.assertTrue(ItemStack.matches(fresh,BeltContent.worn(player))&&ownedBelts(player)==2,"The held belt was not put on: view "+view);
            preserved(h,player,old,menu.getCarried(),"The swap changed the old belt: view "+view);
            BeltCursorInventoryTransition.finishPending(player);
            h.assertTrue(player.containerMenu==player.inventoryMenu&&menu.getCarried().isEmpty()&&player.closes()==1
                    &&player.inventoryTransitions()==1&&ownedBelts(player)==2,"The swapped-out belt's screen did not close once: view "+view);
            preserved(h,player,old,player.inventoryMenu.getCarried(),"The transition changed the old belt: view "+view);
            if(f.workshop()!=null) {
                h.assertTrue(!f.workshop().accessible(player),"The old belt left its workshop accessible");
                f.workshop().table().setItem(4,new ItemStack(Items.DIRT));f.workshop().changed();BeltWorkshop.tick(player);
                preserved(h,player,old,player.inventoryMenu.getCarried(),"A retired workshop wrote back to the old belt");
            }
            h.assertTrue(ItemStack.matches(fresh,BeltContent.worn(player)),"The old workshop wrote to the new belt: view "+view);
        }
        // At a placed station the screen stays open and its Belt tab follows the new belt.
        var bench=new ProjectTableGameTests.Bench(h);var player=new Viewer(h);
        player.setPos(bench.at.getX()+.5,bench.at.getY(),bench.at.getZ()+1.5);
        var worn=stockedBelt(player);var old=worn.copy();var menu=new ProjectTableMenu(79,player.getInventory(),bench.table);
        player.containerMenu=menu;menu.broadcastChanges();var personal=menu.playerInventory();
        menu.setCarried(otherBelt(player));pickup(player,menu,gear(personal).index,0,old);BeltCursorInventoryTransition.finishPending(player);
        h.assertTrue(player.containerMenu==menu&&player.closes()==0&&ownedBelts(player)==2
                &&menu.clickMenuButton(player,StationPlayerInventory.BELT)&&personal.beltPages()==1
                &&personal.beltCount(personal.beltSlot(0))==11,"The placed station closed or kept showing the old belt");
        preserved(h,player,old,menu.getCarried(),"A placed-station swap changed the old belt");
        // Binding holds the worn belt, and the held one stays on the cursor.
        var newer=BeltContent.worn(player);
        newer.enchant(player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.BINDING_CURSE),1);
        pickup(player,menu,gear(personal).index,0,old);
        h.assertTrue(BeltContent.worn(player)==newer&&ownedBelts(player)==2,"The swap bypassed Curse of Binding");
        preserved(h,player,old,menu.getCarried(),"A refused swap changed the held belt");h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void removedBeltStoresReequipsAndPersistsWithoutRevivingTheOldWorkshop(GameTestHelper h) {
        var f=portable(h,2);var player=f.player();var expected=f.belt().copy();
        pickup(player,f.menu(),f.beltGear().index,0,expected);BeltCursorInventoryTransition.finishPending(player);
        pickup(player,player.inventoryMenu,playerSlot(player.inventoryMenu,player,9),0,ItemStack.EMPTY);
        h.assertTrue(player.inventoryMenu.getCarried().isEmpty()&&ownedBelts(player)==1,"Vanilla inventory did not receive exactly one belt");
        preserved(h,player,expected,player.getInventory().getItem(9),"Vanilla slot insertion changed belt data");
        var bench=new ProjectTableGameTests.Bench(h);player.setPos(bench.at.getX()+.5,bench.at.getY(),bench.at.getZ()+1.5);
        var table=new ProjectTableMenu(89,player.getInventory(),bench.table);player.containerMenu=table;table.broadcastChanges();
        pickup(player,table,playerSlot(table,player,9),0,expected);pickup(player,table,gear(table.playerInventory()).index,0,ItemStack.EMPTY);
        var worn=BeltContent.worn(player);
        h.assertTrue(table.getCarried().isEmpty()&&ownedBelts(player)==1&&!worn.isEmpty(),"Re-equipping lost or duplicated the real belt");
        preserved(h,player,expected,worn,"Re-equipping changed belt components");
        var fresh=BeltWorkshop.live(player,worn);
        h.assertTrue(fresh!=f.workshop()&&fresh.accessible(player)&&fresh.table().isPinned()
                &&fresh.table().getItem(4).is(Items.OAK_LOG)&&fresh.refinery().trayIn.getStackInSlot(0).getCount()==12
                &&fresh.refinery().trayOut.getStackInSlot(0).getCount()==5&&fresh.running(),
            "Reopening revived the retired session or lost persisted machine work");
        var restored=ItemStack.parse(player.registryAccess(),worn.save(player.registryAccess())).orElseThrow();
        preserved(h,player,expected,restored,"The removed/re-equipped belt did not survive native item serialization");h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void closingBeforeTheDeferredTransitionReturnsTheBeltOnlyOnce(GameTestHelper h) {
        var f=portable(h,1);var player=f.player();var expected=f.belt().copy();
        pickup(player,f.menu(),f.beltGear().index,0,expected);player.closeContainer();
        long closes=player.closes();BeltCursorInventoryTransition.finishPending(player);BeltCursorInventoryTransition.finishPending(player);
        h.assertTrue(player.containerMenu==player.inventoryMenu&&player.inventoryMenu.getCarried().isEmpty()
                &&f.menu().getCarried().isEmpty()&&ownedBelts(player)==1&&player.closes()==closes&&player.inventoryTransitions()==0,
            "Pending completion reopened or duplicated a belt already returned by native close");
        var recovered=player.getInventory().items.stream().filter(stack->stack.is(BeltContent.BELT.get())).findFirst().orElseThrow();
        preserved(h,player,expected,recovered,"Native early close changed the recovered belt");h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void aChangedCursorOrNewMenuCancelsOnlyThePendingTransition(GameTestHelper h) {
        for(boolean changeMenu:List.of(false,true)) {
            var f=portable(h,1);var player=f.player();var expected=f.belt().copy();
            pickup(player,f.menu(),f.beltGear().index,0,expected);
            AbstractContainerMenu current=f.menu();
            if(changeMenu) {
                player.closeContainer();
                var bench=new ProjectTableGameTests.Bench(h);player.setPos(bench.at.getX()+.5,bench.at.getY(),bench.at.getZ()+1.5);
                current=new ProjectTableMenu(90,player.getInventory(),bench.table);player.containerMenu=current;current.broadcastChanges();
            } else {
                // Simulate another authoritative operation moving the exact cursor before the queued task runs.
                player.getInventory().setItem(9,f.menu().getCarried());f.menu().setCarried(new ItemStack(Items.STICK,7));
            }
            var cursor=current.getCarried().copy();long closes=player.closes();
            BeltCursorInventoryTransition.finishPending(player);
            h.assertTrue(player.containerMenu==current&&ItemStack.matches(cursor,current.getCarried())
                    &&player.closes()==closes&&player.inventoryTransitions()==0&&ownedBelts(player)==1,
                "An obsolete transition replaced another cursor/menu or duplicated the belt");
            var recovered=player.getInventory().items.stream().filter(stack->stack.is(BeltContent.BELT.get())).findFirst().orElseThrow();
            preserved(h,player,expected,recovered,"Canceling a stale transition changed the moved belt");
        }
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void unequipRetainsOwnerCursorReplacementAndBindingGuards(GameTestHelper h) {
        var f=portable(h,1);var player=f.player();var menu=f.menu();var expected=f.belt().copy();
        var stranger=new Viewer(h);menu.clicked(f.beltGear().index,0,ClickType.PICKUP,stranger);
        menu.setCarried(new ItemStack(Items.STICK,7));pickup(player,menu,f.beltGear().index,0,menu.getCarried());
        h.assertTrue(BeltContent.worn(player)==f.belt()&&menu.getCarried().is(Items.STICK)&&menu.getCarried().getCount()==7,
            "Another player or full cursor removed the active host");
        menu.setCarried(ItemStack.EMPTY);player.inventoryMenu.setCarried(new ItemStack(Items.DIAMOND,2));
        pickup(player,menu,f.beltGear().index,0,ItemStack.EMPTY);
        h.assertTrue(BeltContent.worn(player)==f.belt()&&menu.getCarried().isEmpty()&&player.inventoryMenu.getCarried().getCount()==2,
            "A second existing inventory cursor was overwritten");
        player.inventoryMenu.setCarried(ItemStack.EMPTY);
        f.belt().enchant(player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.BINDING_CURSE),1);
        pickup(player,menu,f.beltGear().index,0,ItemStack.EMPTY);BeltCursorInventoryTransition.finishPending(player);
        h.assertTrue(player.containerMenu==menu&&BeltContent.worn(player)==f.belt()&&menu.getCarried().isEmpty()
                &&player.closes()==0&&player.inventoryTransitions()==0,"Removing the host bypassed native Binding Curse");
        var replacement=expected.copy();wear(player,replacement);
        pickup(player,menu,f.beltGear().index,0,ItemStack.EMPTY);BeltCursorInventoryTransition.finishPending(player);
        h.assertTrue(BeltContent.worn(player)==replacement&&menu.getCarried().isEmpty()&&player.inventoryTransitions()==0,
            "A copied BeltId authorized a stale workshop to remove the replacement");
        preserved(h,player,expected,replacement,"A stale host click changed replacement stock");h.succeed();
    }
}
