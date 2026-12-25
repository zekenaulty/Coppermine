package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Native menu transactions: the visible tabs are different views of one player's existing items. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class StationPlayerInventoryGameTests {
    private static ItemStack belt(ServerPlayer player,int pages) {
        var belt=new ItemStack(BeltContent.BELT.get());BeltContent.identify(belt);
        var data=BeltContent.read(belt);data.putInt("Pages",pages);data.putInt("Depth",2048);BeltContent.write(belt,data);
        wear(player,belt);return belt;
    }
    private static void wear(ServerPlayer player,ItemStack belt) {
        if(ModList.get().isLoaded("curios"))top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player).orElseThrow()
                .getStacksHandler("belt").orElseThrow().getStacks().setStackInSlot(0,belt);
        else player.setItemSlot(EquipmentSlot.CHEST,belt);
    }
    private static void stock(ServerPlayer player,ItemStack belt,int ordinal,ItemStack stack) {
        var data=BeltContent.read(belt);var drawer=BeltContent.storage(data,player.registryAccess());
        for(int left=stack.getCount();left>0;) {
            int amount=Math.min(left,stack.getMaxStackSize());
            if(!drawer.deposit(ordinal,stack.copyWithCount(amount),false).isEmpty())throw new IllegalStateException("Review stock did not fit");
            left-=amount;
        }
        BeltContent.saveStorage(belt,data,drawer,player.registryAccess());
    }
    private static long count(ServerPlayer player,ItemStack belt,net.minecraft.world.item.Item item) {
        return BeltContent.storage(BeltContent.read(belt),player.registryAccess()).typeCount(item);
    }
    private static Slot gear(StationPlayerInventory inventory,String key) {
        return inventory.equipmentSlots().stream().filter(e->e.key().equals(key)).findFirst().orElseThrow().slot();
    }
    private static StationPlayerInventory helper(AbstractContainerMenu menu){return ((StationPlayerMenu)menu).playerInventory();}
    private static void attach(ServerPlayer player,AbstractContainerMenu menu){player.containerMenu=menu;menu.broadcastChanges();}
    private static void choose(GameTestHelper h,ServerPlayer player,AbstractContainerMenu menu,int action) {
        boolean already=action==StationPlayerInventory.BELT&&helper(menu).showingBelt()
                ||action==StationPlayerInventory.INVENTORY&&!helper(menu).showingBelt();
        h.assertTrue(menu.clickMenuButton(player,action)||already,"Personal action was rejected: "+action+" by "+menu.getClass().getSimpleName());
        menu.broadcastChanges();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void embeddedTabsKeepTheTablePatternCursorAndHiddenSlotsSeparate(GameTestHelper h) {
        var b=new ProjectTableGameTests.Bench(h);var belt=belt(b.p,2);stock(b.p,belt,0,new ItemStack(Items.IRON_INGOT,91));
        b.table.setItem(0,new ItemStack(Items.OAK_LOG));b.table.setPinned(true);
        b.p.getInventory().setItem(9,new ItemStack(Items.DIAMOND,3));var m=b.open(b.p);var personal=m.playerInventory();
        int original=m.containerId;int worn=m.slots.size();
        h.assertTrue(!personal.showingBelt()&&m.getSlot(37).isActive()&&!personal.beltSlot(0).isActive(),"wrong initial storage surface");
        m.setCarried(new ItemStack(Items.STICK,7));choose(h,b.p,m,StationPlayerInventory.BELT);
        h.assertTrue(m.containerId==original&&b.p.containerMenu==m&&m.slots.size()==worn&&b.table.isPinned()
                &&m.getSlot(0).getItem().is(Items.OAK_PLANKS)&&m.getCarried().getCount()==7,
                "switching storage reopened the table or changed its crafting/cursor state");
        h.assertTrue(!m.getSlot(37).isActive()&&personal.beltSlot(0).isActive()&&m.getSlot(64).isActive(),"hidden inventory or hotbar exposure is wrong");
        m.clicked(37,0,ClickType.PICKUP,b.p);
        h.assertTrue(b.p.getInventory().getItem(9).getCount()==3&&m.getCarried().is(Items.STICK)&&m.getCarried().getCount()==7,
                "a delayed hidden-inventory click moved items");
        choose(h,b.p,m,StationPlayerInventory.INVENTORY);m.clicked(personal.beltSlot(0).index,0,ClickType.PICKUP,b.p);
        h.assertTrue(count(b.p,belt,Items.IRON_INGOT)==91&&m.getCarried().getCount()==7,"hidden belt storage accepted a click");
        m.removed(b.p);
        h.assertTrue(b.p.getInventory().countItem(Items.STICK)==7&&b.table.isPinned()&&b.table.getItem(0).is(Items.OAK_LOG),
                "closing the shared screen lost the cursor or table state");h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void embeddedBeltCountsPagesAndPartialTransfersConserveTheRealStock(GameTestHelper h) {
        var b=new ProjectTableGameTests.Bench(h);var belt=belt(b.p,2);
        stock(b.p,belt,0,new ItemStack(Items.IRON_INGOT,75000));stock(b.p,belt,27,new ItemStack(Items.DIAMOND,91));
        for(int i=1;i<27;i++)for(int stack=0;stack<4;stack++)b.table.depositDrawer(-1,ProjectTableGameTests.marked(Items.COBBLESTONE,"Full group "+i,64),false);
        for(int n=0;n<3;n++)b.table.depositDrawer(-1,new ItemStack(Items.IRON_INGOT,64),false);
        b.table.depositDrawer(-1,new ItemStack(Items.IRON_INGOT,60),false);
        for(int i=0;i<36;i++)b.p.getInventory().setItem(i,new ItemStack(Items.COBBLESTONE,64));
        b.p.getInventory().setItem(9,new ItemStack(Items.IRON_INGOT,60));var m=b.open(b.p);var personal=m.playerInventory();
        choose(h,b.p,m,StationPlayerInventory.BELT);
        h.assertTrue(personal.beltCount(personal.beltSlot(0))==75000&&personal.beltPages()==2,"large count or page capacity was truncated");
        m.clicked(personal.beltSlot(0).index,0,ClickType.QUICK_MOVE,b.p);m.broadcastChanges();
        h.assertTrue(b.p.getInventory().getItem(9).getCount()==60&&b.table.countItem(Items.IRON_INGOT)==256&&count(b.p,belt,Items.IRON_INGOT)==74996,
                "Belt mode failed to fill the station's last four spaces or silently used hidden player inventory");
        choose(h,b.p,m,StationPlayerInventory.INVENTORY);
        var ironSlot=m.slots.stream().filter(ProjectTableMenu::isDrawerSlot).filter(s->s.getItem().is(Items.IRON_INGOT)).findFirst().orElseThrow();
        m.clicked(ironSlot.index,0,ClickType.QUICK_MOVE,b.p);
        h.assertTrue(b.p.getInventory().getItem(9).getCount()==64&&b.table.countItem(Items.IRON_INGOT)==252,
                "Inventory mode failed to fill the player's last four spaces exactly");
        choose(h,b.p,m,StationPlayerInventory.BELT);
        choose(h,b.p,m,StationPlayerInventory.BELT_NEXT);
        h.assertTrue(personal.beltPage()==1&&!personal.beltSlot(0).isActive()&&personal.beltSlot(27).isActive(),"page slot IDs were reused");
        m.clicked(personal.beltSlot(0).index,0,ClickType.PICKUP,b.p);
        h.assertTrue(m.getCarried().isEmpty()&&count(b.p,belt,Items.IRON_INGOT)==74996,"a hidden earlier page accepted a delayed click");
        m.clicked(personal.beltSlot(27).index,1,ClickType.PICKUP,b.p);
        h.assertTrue(m.getCarried().is(Items.DIAMOND)&&m.getCarried().getCount()==32&&count(b.p,belt,Items.DIAMOND)==59,
                "right-click did not withdraw half of one ordinary stack");
        h.assertTrue(!m.clickMenuButton(b.p,StationPlayerInventory.BELT_PREVIOUS)
                &&!m.clickMenuButton(b.p,StationPlayerInventory.BELT_SORT_COUNT)&&personal.beltPage()==1,"paging or sorting changed storage under a cursor");
        m.clicked(personal.beltSlot(27).index,0,ClickType.PICKUP,b.p);
        h.assertTrue(m.getCarried().isEmpty()&&count(b.p,belt,Items.DIAMOND)==91,"deposit did not restore the withdrawn item");
        choose(h,b.p,m,StationPlayerInventory.BELT_SORT_COUNT);
        h.assertTrue(personal.beltPage()==0&&count(b.p,belt,Items.IRON_INGOT)==74996&&count(b.p,belt,Items.DIAMOND)==91,
                "sorting changed the paid totals");h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void embeddedArmorKeepsNativeValidationAndBindingCurse(GameTestHelper h) {
        var b=new ProjectTableGameTests.Bench(h);var m=b.open(b.p);var personal=m.playerInventory();
        var head=gear(personal,"head");var chest=gear(personal,"chest");var offhand=gear(personal,"offhand");
        m.setCarried(new ItemStack(Items.IRON_HELMET));m.clicked(chest.index,0,ClickType.PICKUP,b.p);
        h.assertTrue(b.p.getItemBySlot(EquipmentSlot.CHEST).isEmpty()&&m.getCarried().is(Items.IRON_HELMET),"helmet entered a chest slot");
        m.clicked(head.index,0,ClickType.PICKUP,b.p);
        h.assertTrue(m.getCarried().isEmpty()&&b.p.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET),"native helmet equip failed");
        m.clicked(head.index,0,ClickType.PICKUP,b.p);
        h.assertTrue(b.p.getItemBySlot(EquipmentSlot.HEAD).isEmpty()&&m.getCarried().is(Items.IRON_HELMET),"native helmet removal failed");
        m.getCarried().enchant(b.p.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.BINDING_CURSE),1);
        m.clicked(head.index,0,ClickType.PICKUP,b.p);
        for(var type:List.of(ClickType.PICKUP,ClickType.QUICK_MOVE,ClickType.THROW,ClickType.SWAP))m.clicked(head.index,0,type,b.p);
        h.assertTrue(m.getCarried().isEmpty()&&b.p.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET)
                &&b.p.getInventory().countItem(Items.IRON_HELMET)==1,"embedded head slot bypassed Binding Curse");
        m.setCarried(new ItemStack(Items.SHIELD));m.clicked(offhand.index,0,ClickType.PICKUP,b.p);
        h.assertTrue(m.getCarried().isEmpty()&&b.p.getOffhandItem().is(Items.SHIELD),"offhand wrote into another inventory slot");h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void embeddedCuriosUseTheExistingAccessoryHandlersAndSlotRules(GameTestHelper h) {
        if(!ModList.get().isLoaded("curios")){h.succeed();return;}
        var b=new ProjectTableGameTests.Bench(h);var m=b.open(b.p);var personal=m.playerInventory();
        b.p.setItemSlot(EquipmentSlot.CHEST,new ItemStack(Items.IRON_CHESTPLATE));
        var back=gear(personal,"curios:back");var charm=gear(personal,"curios:charm");
        m.setCarried(new ItemStack(EquipmentContent.HARNESS.get()));m.clicked(charm.index,0,ClickType.PICKUP,b.p);
        h.assertTrue(m.getCarried().is(EquipmentContent.HARNESS.get())&&charm.getItem().isEmpty(),"back-only harness fitted into a charm slot");
        m.clicked(back.index,0,ClickType.PICKUP,b.p);
        h.assertTrue(m.getCarried().isEmpty()&&EquipmentCurios.find(b.p,EquipmentContent.HARNESS.get())==back.getItem()
                &&b.p.getItemBySlot(EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE),"embedded accessory did not use the original handler or displaced armor");
        m.clicked(back.index,0,ClickType.PICKUP,b.p);
        h.assertTrue(EquipmentCurios.find(b.p,EquipmentContent.HARNESS.get()).isEmpty()&&m.getCarried().is(EquipmentContent.HARNESS.get()),
                "accessory removal copied or stranded the worn item");h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void embeddedBeltReplacementRetiresOldViewsAndNoBeltHasNoStorage(GameTestHelper h) {
        var b=new ProjectTableGameTests.Bench(h);var old=belt(b.p,2);stock(b.p,old,0,new ItemStack(Items.IRON_INGOT,91));
        var m=b.open(b.p);var personal=m.playerInventory();choose(h,b.p,m,StationPlayerInventory.BELT);
        var replacement=new ItemStack(BeltContent.BELT.get());BeltContent.identify(replacement);
        var data=BeltContent.read(replacement);data.putInt("Pages",1);BeltContent.write(replacement,data);
        stock(b.p,replacement,0,new ItemStack(Items.DIAMOND,9));wear(b.p,replacement);
        m.clicked(personal.beltSlot(0).index,0,ClickType.PICKUP,b.p);
        h.assertTrue(m.getCarried().isEmpty()&&count(b.p,old,Items.IRON_INGOT)==91&&count(b.p,replacement,Items.DIAMOND)==9,
                "a stale belt click acted on a replacement's contents");
        m.broadcastChanges();choose(h,b.p,m,StationPlayerInventory.BELT);
        m.clicked(personal.beltSlot(0).index,0,ClickType.PICKUP,b.p);
        h.assertTrue(m.getCarried().is(Items.DIAMOND)&&m.getCarried().getCount()==9,"replacement belt did not become available after refresh");
        m.setCarried(ItemStack.EMPTY);wear(b.p,ItemStack.EMPTY);m.broadcastChanges();
        h.assertTrue(!personal.hasBelt()&&!personal.showingBelt()&&!m.clickMenuButton(b.p,StationPlayerInventory.BELT)
                &&m.getSlot(37).isActive(),"missing belt left a live storage surface");h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void portableEmbeddedStorageAndCraftingShareOneStockBeforeHostPickup(GameTestHelper h) {
        var b=new ProjectTableGameTests.Bench(h);var belt=belt(b.p,1);
        h.assertTrue(BeltWorkshop.fit(belt,new ItemStack(ProjectTableContent.ITEM.get()),b.p)==1,"fixture table did not fit");
        stock(b.p,belt,0,new ItemStack(Items.OAK_PLANKS,8));var work=BeltWorkshop.live(b.p,belt);var table=work.table();
        table.setItem(0,new ItemStack(Items.OAK_PLANKS));table.setItem(3,new ItemStack(Items.OAK_PLANKS));table.setPinned(true);
        table.removeItem(0,1);table.removeItem(3,1);table.setChanged();
        var m=new ProjectTableMenu(19,b.p.getInventory(),table);attach(b.p,m);var personal=m.playerInventory();
        var host=gear(personal,ModList.get().isLoaded("curios")?"curios:belt":"chest");
        h.assertTrue(!personal.locked(host),"worn host did not expose its supported pickup gesture");
        for(var type:List.of(ClickType.QUICK_MOVE,ClickType.THROW,ClickType.SWAP))m.clicked(host.index,0,type,b.p);
        m.clicked(host.index,40,ClickType.SWAP,b.p);
        h.assertTrue(BeltContent.worn(b.p)==belt&&m.getCarried().isEmpty()&&m.stillValid(b.p),"equipment controls detached the active host");
        h.assertTrue(personal.hostSuppliesVisible()&&!m.clickMenuButton(b.p,StationPlayerInventory.BELT)
                &&m.getSlot(37).isActive()&&!personal.beltSlot(0).isActive(),
                "the portable workbench exposed two copies of its supplies or hid the carried inventory");
        m.clicked(personal.beltSlot(0).index,1,ClickType.PICKUP,b.p);
        h.assertTrue(m.getCarried().isEmpty()&&count(b.p,belt,Items.OAK_PLANKS)==8,
                "a delayed click reached the suppressed lower belt view");
        var supply=m.slots.stream().filter(ProjectTableMenu::isDrawerSlot)
                .filter(s->s.isActive()&&s.getItem().is(Items.OAK_PLANKS)).findFirst().orElseThrow();
        m.clicked(supply.index,1,ClickType.PICKUP,b.p);
        h.assertTrue(m.getCarried().is(Items.OAK_PLANKS)&&m.getCarried().getCount()==4
                &&table.countItem(Items.OAK_PLANKS)==4&&count(b.p,belt,Items.OAK_PLANKS)==4,
                "the supplies drawer did not withdraw half of the eight stored planks");
        m.clicked(supply.index,0,ClickType.PICKUP,b.p);m.clicked(0,0,ClickType.PICKUP,b.p);m.broadcastChanges();
        h.assertTrue(m.getCarried().is(Items.STICK)&&m.getCarried().getCount()==4&&table.countItem(Items.OAK_PLANKS)==6
                &&count(b.p,belt,Items.OAK_PLANKS)==6&&personal.beltCount(personal.beltSlot(0))==6,
                "crafting and supplies edits used stale copies of shared stock");
        choose(h,b.p,m,StationPlayerInventory.INVENTORY);m.clicked(37,0,ClickType.PICKUP,b.p);
        var expected=belt.copy();m.clicked(host.index,0,ClickType.PICKUP,b.p);
        h.assertTrue(BeltContent.worn(b.p).isEmpty()&&ItemStack.matches(expected,m.getCarried())
                &&count(b.p,m.getCarried(),Items.OAK_PLANKS)==6&&b.p.getInventory().countItem(Items.STICK)==4,
                "supported host pickup lost the real belt, its paid stock or the earlier crafted output");h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void everyRefineryModeKeepsPersonalStorageButRejectsHiddenMachineSlots(GameTestHelper h) {
        var b=new ProjectTableGameTests.Bench(h);var belt=belt(b.p,2);stock(b.p,belt,0,new ItemStack(Items.DIAMOND,91));
        h.getLevel().setBlockAndUpdate(b.at,AdvancedWorksContent.REFINERY.get().defaultBlockState());
        var plant=(AdvancedRefineryEntity)h.getLevel().getBlockEntity(b.at);
        plant.trayOut.setStackInSlot(0,new ItemStack(Items.IRON_INGOT,17));
        var m=new AdvancedRefineryMenu(20,b.p.getInventory(),plant);attach(b.p,m);var personal=helper(m);
        for(int view=AdvancedRefineryMenu.PLANT;view<=AdvancedRefineryMenu.ENGINE;view++) {
            choose(h,b.p,m,AdvancedRefineryMenu.OPEN_TAB+view);choose(h,b.p,m,StationPlayerInventory.BELT);
            m.clicked(personal.beltSlot(0).index,1,ClickType.PICKUP,b.p);
            h.assertTrue(m.getCarried().is(Items.DIAMOND)&&m.getCarried().getCount()==32,"refinery mode "+view+" lost its embedded belt");
            choose(h,b.p,m,StationPlayerInventory.INVENTORY);
            h.assertTrue(m.getCarried().getCount()==32,"personal tab was blocked or discarded the cursor in refinery mode "+view);
            choose(h,b.p,m,StationPlayerInventory.BELT);m.clicked(personal.beltSlot(0).index,0,ClickType.PICKUP,b.p);
            if(view!=AdvancedRefineryMenu.SMELT) {
                m.clicked(AdvancedRefineryMenu.TRAY_OUT_FIRST,0,ClickType.QUICK_MOVE,b.p);
                h.assertTrue(plant.trayOut.getStackInSlot(0).getCount()==17,"hidden smelting output moved in refinery mode "+view);
            }
        }
        h.assertTrue(count(b.p,belt,Items.DIAMOND)==91,"refinery mode transitions changed belt stock");h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void beltSuppliesAndTheLowerBeltTabCannotShiftTransferIntoThemselves(GameTestHelper h) {
        var b=new ProjectTableGameTests.Bench(h);var belt=belt(b.p,2);stock(b.p,belt,0,new ItemStack(Items.IRON_INGOT,91));
        var m=new BeltMenu(21,b.p.getInventory(),BeltContent.identify(belt),null,null);attach(b.p,m);var personal=helper(m);
        h.assertTrue(personal.hostSuppliesVisible()&&!personal.beltTabAvailable()
                &&!m.clickMenuButton(b.p,StationPlayerInventory.BELT)&&m.getSlot(BeltMenu.GROUPS).isActive(),
                "the supplies screen still exposed a duplicate belt tab");
        m.clicked(personal.beltSlot(0).index,0,ClickType.QUICK_MOVE,b.p);m.broadcastChanges();
        h.assertTrue(count(b.p,belt,Items.IRON_INGOT)==91&&b.p.getInventory().countItem(Items.IRON_INGOT)==0,
                "a delayed lower belt shift-click reached hidden stock");
        m.clicked(0,0,ClickType.QUICK_MOVE,b.p);m.broadcastChanges();
        h.assertTrue(count(b.p,belt,Items.IRON_INGOT)==27&&b.p.getInventory().countItem(Items.IRON_INGOT)==64,
                "the single supplies view did not shift its paid stock to the visible player inventory");
        var host=gear(personal,ModList.get().isLoaded("curios")?"curios:belt":"chest");
        m.clicked(host.index,0,ClickType.PICKUP,b.p);
        h.assertTrue(BeltContent.worn(b.p).isEmpty()&&m.getCarried().is(BeltContent.BELT.get())
                &&count(b.p,m.getCarried(),Items.IRON_INGOT)==27,
                "base belt screen failed to lift its real remaining stock onto the cursor");h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void embeddedGearAndInventoryRemainAvailableWithoutCuriosOrAWornBelt(GameTestHelper h) {
        var b=new ProjectTableGameTests.Bench(h);var m=b.open(b.p);var personal=m.playerInventory();
        h.assertTrue(!personal.hasBelt()&&!m.clickMenuButton(b.p,StationPlayerInventory.BELT),"absent belt exposed storage");
        m.setCarried(new ItemStack(Items.IRON_CHESTPLATE));m.clicked(gear(personal,"chest").index,0,ClickType.PICKUP,b.p);
        h.assertTrue(m.getCarried().isEmpty()&&b.p.getItemBySlot(EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE),"armor unavailable without belt");
        if(!ModList.get().isLoaded("curios"))h.assertTrue(personal.equipmentSlots().stream().filter(e->e.key().startsWith("curios:")).noneMatch(e->e.slot().isActive()),
                "missing optional Curios exposed writable placeholder slots");
        h.succeed();
    }

    /** Closing a screen returns held belt stock to that belt and nothing else (#542). */
    @GameTest(template="test_room",timeoutTicks=40)
    public static void closingReturnsHeldBeltStockAndOnlyThatStock(GameTestHelper h) {
        for(var surface:List.of("supplies","lower tab","belt workbench"))
            for(var ending:List.of("bag full","merged","put down and collected","from the bag","belt gone","belt full")) {
                var b=new ProjectTableGameTests.Bench(h);var belt=belt(b.p,1);var bag=b.p.getInventory();String at=surface+", "+ending;
                if(surface.equals("belt workbench"))
                    h.assertTrue(BeltWorkshop.fit(belt,new ItemStack(ProjectTableContent.ITEM.get()),b.p)==1,"fixture table did not fit");
                // A fitted table adds a page, so fill every cell this belt really has.
                stock(b.p,belt,0,new ItemStack(Items.DIAMOND,40));int cells=BeltContent.pages(BeltContent.read(belt))*27;
                for(int i=1;i<cells;i++)stock(b.p,belt,i,ProjectTableGameTests.marked(Items.BOOK,"Group "+i,1));
                AbstractContainerMenu m=switch(surface){
                    case "supplies"->new BeltMenu(21,bag,BeltContent.identify(belt),null,null);
                    case "lower tab"->b.open(b.p);
                    default->new ProjectTableMenu(19,bag,BeltWorkshop.live(b.p,belt).table());
                };
                attach(b.p,m);if(surface.equals("lower tab"))choose(h,b.p,m,StationPlayerInventory.BELT);
                int cell=m.slots.stream().filter(s->s.isActive()&&s.container!=bag&&s.getItem().is(Items.DIAMOND)).findFirst().orElseThrow().index;
                int hotbar=m.slots.stream().filter(s->s.container==bag&&s.getContainerSlot()==0).findFirst().orElseThrow().index;
                m.clicked(cell,0,ClickType.PICKUP,b.p);
                h.assertTrue(m.getCarried().is(Items.DIAMOND)&&m.getCarried().getCount()==40&&count(b.p,belt,Items.DIAMOND)==0,at+": pickup failed");
                int inBelt=0,inBag=40;
                switch(ending){
                    case "bag full"->{for(int i=0;i<36;i++)bag.setItem(i,new ItemStack(Items.COBBLESTONE,64));inBelt=40;inBag=0;}
                    case "merged"->{m.setCarried(new ItemStack(Items.DIAMOND,50));inBelt=40;inBag=10;}
                    case "put down and collected"->{
                        bag.setItem(1,new ItemStack(Items.DIAMOND,5));
                        m.clicked(hotbar,1,ClickType.PICKUP,b.p);m.clicked(hotbar+2,0,ClickType.PICKUP_ALL,b.p);
                        h.assertTrue(m.getCarried().getCount()==45&&bag.countItem(Items.DIAMOND)==0,at+": the double-click did not collect");
                        inBelt=39;inBag=6;
                    }
                    case "from the bag"->{
                        m.clicked(hotbar,0,ClickType.PICKUP,b.p);m.clicked(hotbar,0,ClickType.PICKUP,b.p);
                        h.assertTrue(m.getCarried().getCount()==40,at+": the bag click failed");
                    }
                    case "belt gone"->wear(b.p,ItemStack.EMPTY);
                    default->{
                        bag.setItem(0,new ItemStack(Items.COAL));
                        if(surface.equals("supplies"))m.clickMenuButton(b.p,BeltSupplyMenu.STORE_PLAYER_SLOT+hotbar);
                        else m.clicked(cell,0,ClickType.SWAP,b.p);
                        h.assertTrue(count(b.p,belt,Items.COAL)==1&&m.getCarried().getCount()==40,at+": the last free cell was not taken");
                    }
                }
                m.removed(b.p);
                h.assertTrue(m.getCarried().isEmpty()&&count(b.p,belt,Items.DIAMOND)==inBelt&&bag.countItem(Items.DIAMOND)==inBag,
                        at+": belt "+count(b.p,belt,Items.DIAMOND)+", bag "+bag.countItem(Items.DIAMOND)+", expected "+inBelt+" and "+inBag);
            }
        h.succeed();
    }

    /** One right-click rule for every belt cell (#536): an empty cursor takes half a stack, a held stack stores one. */
    @GameTest(template="test_room",timeoutTicks=40)
    public static void rightClickMeansTheSameOnSuppliesAndTheLowerBeltTab(GameTestHelper h) {
        for(var surface:List.of("supplies","lower tab")) {
            var b=new ProjectTableGameTests.Bench(h);var belt=belt(b.p,1);
            stock(b.p,belt,0,new ItemStack(Items.DIAMOND,91));stock(b.p,belt,1,new ItemStack(Items.EMERALD,5));
            stock(b.p,belt,2,new ItemStack(Items.COAL,1));stock(b.p,belt,3,new ItemStack(Items.ENDER_PEARL,20));
            AbstractContainerMenu m;int first;
            if(surface.equals("supplies")){m=new BeltMenu(21,b.p.getInventory(),BeltContent.identify(belt),null,null);attach(b.p,m);first=0;}
            else{m=b.open(b.p);choose(h,b.p,m,StationPlayerInventory.BELT);first=helper(m).beltSlot(0).index;}
            var items=List.of(Items.DIAMOND,Items.EMERALD,Items.COAL,Items.ENDER_PEARL);
            int[] stored={91,5,1,20},half={32,3,1,8};
            for(int i=0;i<4;i++) {
                m.clicked(first+i,1,ClickType.PICKUP,b.p);
                h.assertTrue(m.getCarried().is(items.get(i))&&m.getCarried().getCount()==half[i]
                        &&count(b.p,belt,items.get(i))==stored[i]-half[i],surface+" right-click took the wrong share of "+items.get(i));
                m.clicked(first+i,1,ClickType.PICKUP,b.p);
                h.assertTrue(m.getCarried().getCount()==half[i]-1&&count(b.p,belt,items.get(i))==stored[i]-half[i]+1,
                        surface+" right-click with a held stack did not store exactly one "+items.get(i));
                if(!m.getCarried().isEmpty())m.clicked(first+i,0,ClickType.PICKUP,b.p);
                h.assertTrue(m.getCarried().isEmpty()&&count(b.p,belt,items.get(i))==stored[i],surface+" lost or copied "+items.get(i));
            }
            m.removed(b.p);
        }
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void insertBeltUsesEveryPageWithoutChangingTheCursorOnFailure(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);
        var belt=belt(b.p,2);
        var drawer=BeltContent.storage(BeltContent.read(belt),b.p.registryAccess());
        for(int i=0;i<drawer.size()-1;i++){
            var stack=ProjectTableGameTests.marked(Items.BOOK,"Full "+i,1);
            drawer.deposit(i,stack,false);
        }
        BeltContent.saveStorage(belt,BeltContent.read(belt),drawer,b.p.registryAccess());
        var m=b.open(b.p);
        m.setCarried(new ItemStack(Items.DIAMOND,7));
        choose(h,b.p,m,StationPlayerInventory.INSERT_BELT);
        h.assertTrue(m.getCarried().isEmpty()&&count(b.p,belt,Items.DIAMOND)==7&&!helper(m).showingBelt(),
                "insert did not find the final free group from inventory");
        m.setCarried(new ItemStack(Items.COAL,3));
        h.assertTrue(!m.clickMenuButton(b.p,StationPlayerInventory.INSERT_BELT)&&m.getCarried().getCount()==3
                &&count(b.p,belt,Items.COAL)==0,"full belt consumed the cursor");
        m.setCarried(ItemStack.EMPTY);
        var host=new BeltMenu(21,b.p.getInventory(),BeltContent.identify(belt),null,null);
        attach(b.p,host);
        host.setCarried(new ItemStack(Items.DIAMOND,5));
        choose(h,b.p,host,StationPlayerInventory.INSERT_BELT);
        h.assertTrue(host.getCarried().isEmpty()&&count(b.p,belt,Items.DIAMOND)==12&&host.playerInventory().beltPage()==0,
                "open belt did not merge with an off-page group exactly once");
        h.succeed();
    }
}
