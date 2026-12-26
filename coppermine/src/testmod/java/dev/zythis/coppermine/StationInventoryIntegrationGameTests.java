package dev.zythis.coppermine;

import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ServerboundContainerButtonClickPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Paid transfers through the personal section while its host machine or another belt also changes. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class StationInventoryIntegrationGameTests {
    private static ItemStack belt(){
        var item=new ItemStack(BeltContent.BELT.get());BeltContent.identify(item);
        var data=BeltContent.read(item);data.putInt("Pages",1);BeltContent.write(item,data);return item;
    }
    private static void wear(ServerPlayer player,ItemStack item){
        if(ModList.get().isLoaded("curios"))top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player).orElseThrow()
            .getStacksHandler("belt").orElseThrow().getStacks().setStackInSlot(0,item);
        else player.setItemSlot(EquipmentSlot.CHEST,item);
    }
    private static void stock(ServerPlayer player,ItemStack belt,ItemStack stack){
        var data=BeltContent.read(belt);var drawer=BeltContent.storage(data,player.registryAccess());
        if(!BeltContent.insert(drawer,stack).isEmpty())throw new IllegalStateException("Fixture stock did not fit");
        BeltContent.saveStorage(belt,data,drawer,player.registryAccess());
    }
    private static long count(ServerPlayer player,ItemStack belt,Item item){
        return BeltContent.storage(BeltContent.read(belt),player.registryAccess()).typeCount(item);
    }

    private static void packetAction(GameTestHelper h,ServerPlayer player,ToolmakingMenu menu,int action){
        var bytes=new FriendlyByteBuf(Unpooled.buffer());
        try{
            ServerboundContainerButtonClickPacket.STREAM_CODEC.encode(bytes,new ServerboundContainerButtonClickPacket(menu.containerId,action));
            var decoded=ServerboundContainerButtonClickPacket.STREAM_CODEC.decode(bytes);
            h.assertTrue(decoded.containerId()==menu.containerId&&decoded.buttonId()==action,
                "Native button packet changed a signed personal action or equipped quote");
            player.connection.handleContainerButtonClick(decoded);
        }finally{bytes.release();}
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void insertTargetsTheVisibleBeltAndReturnsOnlyExcess(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var player=b.p;
        var worn=belt();wear(player,worn);
        var held=belt();player.setItemInHand(InteractionHand.MAIN_HAND,held);
        var data=BeltContent.read(held);var drawer=BeltContent.storage(data,player.registryAccess());
        var sample=new ItemStack(Items.DIAMOND);int capacity=drawer.capacity(sample);
        var types=new ItemStack[drawer.size()];var counts=new int[drawer.size()];
        types[0]=sample;counts[0]=capacity-2;drawer.applyEdits(types,counts,0);
        BeltContent.saveStorage(held,data,drawer,player.registryAccess());
        var menu=new BeltMenu(42,player.getInventory(),BeltContent.identify(held),InteractionHand.MAIN_HAND,null);
        player.containerMenu=menu;menu.broadcastChanges();
        menu.setCarried(sample.copyWithCount(5));
        h.assertTrue(menu.clickMenuButton(player,StationPlayerInventory.INSERT_BELT)
                &&menu.getCarried().getCount()==3&&count(player,held,Items.DIAMOND)==capacity
                &&count(player,worn,Items.DIAMOND)==0,"partial held deposit lost excess or spilled into worn belt");
        h.assertTrue(menu.clickMenuButton(player,StationPlayerInventory.BELT)
                &&menu.clickMenuButton(player,StationPlayerInventory.INSERT_BELT)
                &&menu.getCarried().isEmpty()&&count(player,worn,Items.DIAMOND)==3,"lower tab ignored the worn belt");
        menu.setCarried(belt());
        h.assertTrue(!menu.clickMenuButton(player,StationPlayerInventory.INSERT_BELT)
                &&menu.getCarried().is(BeltContent.BELT.get()),"insert nested a Work Belt");
        player.containerMenu=player.inventoryMenu;h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void equippedQuotesAndPersonalTabsUseDisjointNativeActions(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var player=b.p;var belt=belt();wear(player,belt);
        stock(player,belt,new ItemStack(Items.DIAMOND,9));
        var gear=new ItemStack(EquipmentContent.HELMET.get());var identity=EquipmentProgress.identity(gear);
        gear.setDamageValue(40);player.setItemSlot(EquipmentSlot.HEAD,gear);
        var menu=new ToolmakingMenu(44,player.getInventory(),b.table);player.containerMenu=menu;menu.broadcastChanges();
        var personal=menu.playerInventory();menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(Items.COPPER_INGOT,32));
        h.assertTrue(menu.clickMenuButton(player,ToolmakingMenu.SELECT_TARGET_BASE+EquippedWorkpiece.Source.HEAD.ordinal()),
            "Equipped helmet was not selectable");
        h.assertTrue(ToolmakingMenu.TARGET_VIEW==39&&menu.getSlot(ToolmakingMenu.TARGET_VIEW).index==39
                &&personal.beltSlot(0).index==40&&!menu.getSlot(ToolmakingMenu.TARGET_VIEW).mayPickup(player),
            "Personal slots displaced the existing nonphysical equipped mirror");
        // Changing the requested work issues genuine quotes without purchasing or mutating the equipped item.
        for(int changes=0;menu.applyAction()<200&&changes<200;changes++)
            h.assertTrue(menu.clickMenuButton(player,menu.investingCore()?ToolmakingMenu.CHOOSE_REPAIR:ToolmakingMenu.CHOOSE_INVEST),
                "A valid work choice failed to issue its quote");
        h.assertTrue(menu.applyAction()==200&&menu.canApply(),"Fixture did not reach the former personal action range");
        var before=gear.copy();int material=menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount();
        for(int action=StationPlayerInventory.INVENTORY;action<=StationPlayerInventory.BELT_SORT_COUNT;action++){
            h.assertTrue(action<0&&StationPlayerInventory.handlesAction(action),"Personal actions left their signed namespace");
            packetAction(h,player,menu,action);
            h.assertTrue(menu.applyAction()==200&&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==material
                    &&ItemStack.matches(before,gear),"A personal tab, page or sort action purchased the equipped quote");
        }
        h.assertTrue(personal.showingBelt()&&count(player,belt,Items.DIAMOND)==9,
            "Signed personal actions did not retain the selected belt and its paid stock");
        for(int expectedAction=200;expectedAction<=206;expectedAction++){
            h.assertTrue(menu.applyAction()==expectedAction&&!StationPlayerInventory.handlesAction(expectedAction)&&menu.canApply(),
                "An equipped quote collided with the personal action namespace");
            var expected=menu.preview();int cost=menu.materialCost();int remaining=menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount();
            packetAction(h,player,menu,expectedAction);
            h.assertTrue(personal.showingBelt()&&player.getItemBySlot(EquipmentSlot.HEAD)==gear
                    &&identity.equals(EquipmentProgress.identity(gear))&&ItemStack.matches(expected,gear)
                    &&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==remaining-cost,
                "Quoted Apply changed the personal tab or did not perform its exact paid in-place work");
            var paid=gear.copy();packetAction(h,player,menu,expectedAction);
            h.assertTrue(personal.showingBelt()&&ItemStack.matches(paid,gear)
                    &&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==remaining-cost,
                "A replayed quote became a tab action or charged a second operation");
        }
        player.containerMenu=player.inventoryMenu;h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void embeddedToolmakingPaysFromItsOwnBeltAndStoresOneRepairedIdentity(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var player=b.p;var belt=belt();wear(player,belt);
        BeltWorkshopGameTests.socket(belt);
        h.assertTrue(BeltWorkshop.fit(belt,new ItemStack(ProjectTableContent.ITEM.get()),player)==1,"Fixture workbench did not fit");
        stock(player,belt,new ItemStack(Items.COPPER_INGOT,8));
        var work=BeltWorkshop.live(player,belt);
        var menu=new ToolmakingMenu(41,player.getInventory(),work.table());player.containerMenu=menu;menu.broadcastChanges();
        var personal=menu.playerInventory();
        var tool=OmniToolGameTests.fresh();tool.setDamageValue(10);var identity=OmniTool.id(tool);
        menu.getSlot(ToolmakingMenu.TOOL).set(tool);
        var head=personal.equipmentSlots().stream().filter(e->e.key().equals("head")).findFirst().orElseThrow().slot();
        menu.setCarried(new ItemStack(Items.IRON_HELMET));menu.clicked(head.index,0,ClickType.PICKUP,player);
        h.assertTrue(menu.getCarried().isEmpty()&&player.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET),
            "Toolmaking lost its native worn equipment slots");
        h.assertTrue(menu.clickMenuButton(player,StationPlayerInventory.BELT),"Toolmaking did not expose the worn belt");
        menu.clicked(personal.beltSlot(0).index,0,ClickType.QUICK_MOVE,player);
        h.assertTrue(count(player,belt,Items.COPPER_INGOT)==0&&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==8
                &&menu.status()==ToolmakingMenu.REPAIR&&menu.preview().getDamageValue()==0,
            "Same-belt material transfer was treated as a self-storage transfer or failed to prepare repair");
        int paid=menu.detail();h.assertTrue(paid>0&&paid<=8,"Repair did not declare a bounded physical cost");
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.QUICK_MOVE,player);menu.broadcastChanges();
        var drawer=BeltContent.storage(BeltContent.read(belt),player.registryAccess());
        var delivered=drawer.preview(0);
        h.assertTrue(menu.preview().isEmpty()&&menu.getSlot(ToolmakingMenu.TOOL).getItem().isEmpty()
                &&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==8-paid
                &&count(player,belt,ToolmakingContent.OMNI_TOOL.get())==1&&identity.equals(OmniTool.id(delivered))
                &&delivered.getDamageValue()==0&&player.getInventory().countItem(ToolmakingContent.OMNI_TOOL.get())==0,
            "Selected Belt output lost, duplicated or failed to pay for the repaired tool");
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.QUICK_MOVE,player);
        h.assertTrue(menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==8-paid
                &&count(player,belt,ToolmakingContent.OMNI_TOOL.get())==1,"Empty repair output charged or duplicated again");
        menu.removed(player);
        h.assertTrue(player.getInventory().countItem(Items.COPPER_INGOT)+count(player,belt,Items.COPPER_INGOT)==8-paid
                &&BeltContent.worn(player)==belt&&player.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET),
            "Closing Toolmaking lost unspent material or detached worn gear");
        var restored=ItemStack.parse(player.registryAccess(),belt.save(player.registryAccess())).orElseThrow();
        var persisted=BeltContent.storage(BeltContent.read(restored),player.registryAccess()).preview(0);
        h.assertTrue(identity.equals(OmniTool.id(persisted))&&persisted.getDamageValue()==0,"Repaired belt output did not persist");
        player.containerMenu=player.inventoryMenu;h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void heldAndWornBeltsExchangePaidStockAndRetireReplacedHosts(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var player=b.p;var worn=belt();wear(player,worn);
        var held=belt();player.setItemInHand(InteractionHand.MAIN_HAND,held);
        stock(player,held,new ItemStack(Items.IRON_INGOT,31));stock(player,worn,new ItemStack(Items.DIAMOND,9));
        var menu=new BeltMenu(42,player.getInventory(),BeltContent.identify(held),InteractionHand.MAIN_HAND,null);
        player.containerMenu=menu;menu.broadcastChanges();var personal=menu.playerInventory();
        h.assertTrue(menu.clickMenuButton(player,StationPlayerInventory.BELT)&&!personal.sameAsHost(),
            "Distinct held and worn belts were treated as one storage owner");
        menu.clicked(0,0,ClickType.QUICK_MOVE,player);
        h.assertTrue(count(player,held,Items.IRON_INGOT)==0&&count(player,worn,Items.IRON_INGOT)==31
                &&count(player,worn,Items.DIAMOND)==9,"Held-to-worn belt transfer duplicated or lost stock");
        menu.clicked(personal.beltSlot(0).index,0,ClickType.QUICK_MOVE,player);
        h.assertTrue(count(player,worn,Items.DIAMOND)==0&&count(player,held,Items.DIAMOND)==9
                &&count(player,worn,Items.IRON_INGOT)==31,"Worn-to-held belt transfer overwrote the other stock owner");
        int heldMenuSlot=BeltMenu.GROUPS+27+player.getInventory().selected;
        menu.clicked(heldMenuSlot,0,ClickType.PICKUP,player);
        menu.clicked(BeltMenu.GROUPS+28,player.getInventory().selected,ClickType.SWAP,player);
        menu.clicked(personal.beltSlot(1).index,player.getInventory().selected,ClickType.SWAP,player);
        h.assertTrue(player.getMainHandItem()==held&&menu.getCarried().isEmpty()&&menu.stillValid(player),
            "A direct or number-key move detached the held host belt");
        var replacement=held.copy();player.setItemInHand(InteractionHand.MAIN_HAND,replacement);
        h.assertTrue(!menu.stillValid(player),"A replacement with the same BeltId revived the old menu");
        menu.clicked(0,0,ClickType.PICKUP,player);menu.quickMoveStack(player,personal.beltSlot(1).index);
        h.assertTrue(menu.getCarried().isEmpty()&&count(player,replacement,Items.DIAMOND)==9
                &&count(player,worn,Items.IRON_INGOT)==31,"Stale held-belt actions changed replacement or worn storage");
        player.containerMenu=player.inventoryMenu;h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void embeddedMechanicalGridUsesSelectedStorageWithoutInventingRecipePlacement(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var player=b.p;var belt=belt();wear(player,belt);
        BeltWorkshopGameTests.socket(belt);
        h.assertTrue(BeltWorkshop.fit(belt,new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()),player)==1,
            "Fixture refinery did not fit");
        var plant=BeltWorkshop.live(player,belt).refinery();
        h.assertTrue(plant.table().installModule(new ItemStack(GridCraftingContent.MODULE.get()))&&plant.feedCrafters(9)==9,
            "Fixture mechanical grid did not fit");
        stock(player,belt,new ItemStack(Items.DIAMOND,9));
        plant.craftGrid.setStackInSlot(0,new ItemStack(Items.OAK_LOG,2));
        plant.craftOut.setStackInSlot(0,new ItemStack(Items.IRON_INGOT,17));
        var menu=new GridCraftingMenu(43,player.getInventory(),plant);player.containerMenu=menu;menu.broadcastChanges();
        var personal=menu.playerInventory();
        h.assertTrue(menu.size()==3&&menu.clickMenuButton(player,StationPlayerInventory.BELT),
            "The fitted crafting stage did not expose its personal storage");
        menu.clicked(GridCraftingMenu.OUT_FIRST,0,ClickType.QUICK_MOVE,player);
        h.assertTrue(plant.craftOut.getStackInSlot(0).isEmpty()&&count(player,belt,Items.IRON_INGOT)==17
                &&player.getInventory().countItem(Items.IRON_INGOT)==0,"Grid output ignored the selected Belt destination");
        menu.clicked(personal.beltSlot(0).index,0,ClickType.QUICK_MOVE,player);
        h.assertTrue(count(player,belt,Items.DIAMOND)==9&&plant.craftGrid.getStackInSlot(0).getCount()==2
                &&plant.craftGrid.getStackInSlot(1).isEmpty(),"Shift transfer invented a mechanical recipe layout");
        menu.clicked(personal.beltSlot(0).index,1,ClickType.PICKUP,player);
        menu.clicked(4,0,ClickType.PICKUP,player);
        h.assertTrue(menu.getCarried().is(Items.DIAMOND)&&menu.getCarried().getCount()==5&&plant.craftGrid.getStackInSlot(4).isEmpty(),
            "An inactive cell beyond the fitted grid accepted a paid item");
        menu.clicked(1,0,ClickType.PICKUP,player);
        h.assertTrue(menu.getCarried().isEmpty()&&plant.craftGrid.getStackInSlot(1).is(Items.DIAMOND)
                &&count(player,belt,Items.DIAMOND)==4,"A chosen active recipe cell could not accept the real cursor stack");
        menu.clicked(1,0,ClickType.QUICK_MOVE,player);
        h.assertTrue(plant.craftGrid.getStackInSlot(1).isEmpty()&&count(player,belt,Items.DIAMOND)==9,
            "Removing the chosen recipe cell did not return its exact stock");
        h.assertTrue(menu.clickMenuButton(player,StationPlayerInventory.INVENTORY),"Grid could not restore ordinary inventory");
        menu.clicked(0,0,ClickType.QUICK_MOVE,player);
        h.assertTrue(plant.craftGrid.getStackInSlot(0).isEmpty()&&player.getInventory().countItem(Items.OAK_LOG)==2
                &&count(player,belt,Items.OAK_LOG)==0,"Grid Inventory mode sent items to the wrong owner");
        var host=personal.equipmentSlots().stream().filter(e->e.key().equals(ModList.get().isLoaded("curios")?"curios:belt":"chest"))
            .findFirst().orElseThrow().slot();
        var beforePickup=belt.copy();
        menu.clicked(host.index,0,ClickType.PICKUP,player);
        h.assertTrue(BeltContent.worn(player).isEmpty()&&ItemStack.matches(beforePickup,menu.getCarried()),
            "The crafting stage did not retain its refinery and paid stock on the cursor");
        player.closeContainer();h.succeed();
    }
}
