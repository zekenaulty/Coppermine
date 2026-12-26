package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.SeededContainerLoot;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Empty inventory blocks are building supplies; packed contents retain their separate carrier identity. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class EmptyWorkshopStorageGameTests {
    private static ItemStack belt(ServerPlayer player){
        var belt=new ItemStack(BeltContent.BELT.get());BeltContent.identify(belt);
        BeltContent.install(belt,new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
        wear(player,belt);
        return belt;
    }
    static void wear(ServerPlayer player,ItemStack belt){
        if(ModList.get().isLoaded("curios"))top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player).orElseThrow()
                .getStacksHandler("belt").orElseThrow().getStacks().setStackInSlot(0,belt);
        else player.setItemSlot(EquipmentSlot.CHEST,belt);
    }
    private static void attach(ServerPlayer player,AbstractContainerMenu menu){player.containerMenu=menu;menu.broadcastChanges();}
    static int playerSlot(AbstractContainerMenu menu,ServerPlayer player,int inventoryIndex){
        return menu.slots.stream().filter(s->s.container==player.getInventory()&&s.getContainerSlot()==inventoryIndex)
                .findFirst().orElseThrow().index;
    }
    private static void shift(AbstractContainerMenu menu,ServerPlayer player,int inventoryIndex){
        int index=playerSlot(menu,player,inventoryIndex);
        // Beside belt supplies, plain Shift-click stays within the player's inventory (#128), so use the storage gesture.
        if(menu instanceof BeltSupplyMenu supplies&&supplies.beltPlayerSlot(index))menu.clickMenuButton(player,BeltSupplyMenu.STORE_PLAYER_SLOT+index);
        else menu.clicked(index,0,ClickType.QUICK_MOVE,player);
        menu.broadcastChanges();
    }
    private static long count(ServerPlayer player,ItemStack belt,ItemStack key){
        return BeltContent.storage(BeltContent.read(belt),player.registryAccess()).exactCount(key);
    }
    private static void stock(ServerPlayer player,ItemStack belt,ItemStack key,int amount){
        var data=BeltContent.read(belt);var drawer=BeltContent.storage(data,player.registryAccess());
        while(amount>0){int n=Math.min(amount,key.getMaxStackSize());
            if(!BeltContent.insert(drawer,key.copyWithCount(n)).isEmpty())throw new IllegalStateException("Fixture stock did not fit");
            amount-=n;
        }
        BeltContent.saveStorage(belt,data,drawer,player.registryAccess());
    }
    private static ProjectTableEntity blank(GameTestHelper h){
        var table=new ProjectTableEntity(BlockPos.ZERO,ProjectTableContent.BLOCK.get().defaultBlockState());
        table.setLevel(h.getLevel());return table;
    }
    private static ItemStack packed(GameTestHelper h,ProjectTableEntity table){
        var stack=new ItemStack(ProjectTableContent.ITEM.get());table.saveToItem(stack,h.getLevel().registryAccess());return stack;
    }
    private static ProjectTableEntity unpack(GameTestHelper h,ItemStack stack){
        var table=blank(h);var data=stack.get(DataComponents.BLOCK_ENTITY_DATA);
        if(data!=null)data.loadInto(table,h.getLevel().registryAccess());table.applyComponentsFromItemStack(stack);return table;
    }

    @GameTest(template="test_room")
    public static void integratedBeltHotbarAndExplicitStorage(GameTestHelper h){
        for(var item:java.util.List.of(ProjectTableContent.ITEM.get(),AdvancedWorksContent.REFINERY_ITEM.get())){
            var b=new ProjectTableGameTests.Bench(h);var p=b.p;var belt=belt(p);
            BeltWorkshopGameTests.socket(belt);
            h.assertTrue(BeltWorkshop.fit(belt,new ItemStack(item),p)==1,"missing workshop");
            var table=BeltWorkshop.live(p,belt).table();
            var m=new ProjectTableMenu(25,p.getInventory(),table);attach(p,m);
            int main=playerSlot(m,p,9),bar=playerSlot(m,p,0);
            var inv=p.getInventory();inv.setItem(9,new ItemStack(Items.STONE,64));
            m.clicked(main,0,ClickType.QUICK_MOVE,p);
            h.assertTrue(inv.getItem(0).getCount()==64&&inv.getItem(9).isEmpty(),"main to hotbar");
            m.clicked(bar,0,ClickType.QUICK_MOVE,p);
            for(int i=0;i<9;i++)inv.setItem(i,new ItemStack(Items.STONE,i==0?60:64));
            m.clicked(main,0,ClickType.QUICK_MOVE,p);m.clicked(main,0,ClickType.QUICK_MOVE,p);
            h.assertTrue(inv.getItem(9).getCount()==60&&inv.getItem(0).getCount()==64&&table.isEmpty(),"full hotbar leaked items");
            m.clickMenuButton(p,ProjectTableMenu.SELECT_DRAWER_PAGE+1);
            m.setCarried(new ItemStack(Items.APPLE));
            // A carried stack stays on the cursor (#482), as it does for Shift-click.
            h.assertTrue(m.clickMenuButton(p,ProjectTableMenu.STORE_PLAYER_SLOT+main)&&inv.getItem(9).isEmpty()
                    &&table.drawerCount(36)==60&&ItemStack.matches(m.getCarried(),new ItemStack(Items.APPLE)),
                    "explicit transfer missed second page or took the cursor");
            m.setCarried(ItemStack.EMPTY);
            m.clicked(ProjectTableMenu.drawerMenuSlot(27),0,ClickType.QUICK_MOVE,p);
            h.assertTrue(table.isEmpty()&&inv.countItem(Items.STONE)==636,"supply extraction changed total");
        }
        h.succeed();
    }
    /** A belt workbench with an empty drawer, opened by its wearer, with this tick's bench dividend already spent (#275). */
    private static ProjectTableMenu beltBench(GameTestHelper h,ServerPlayer p){
        var belt=belt(p);
        Copperline.child(Copperline.data(p),"Building").putLong("LastStroke",p.server.overworld().getGameTime());
        BeltWorkshopGameTests.socket(belt);
        h.assertTrue(BeltWorkshop.fit(belt,new ItemStack(ProjectTableContent.ITEM.get()),p)==1,"missing workshop");
        var m=new ProjectTableMenu(26,p.getInventory(),BeltWorkshop.live(p,belt).table());attach(p,m);
        return m;
    }

    /** #128 on a belt with no workbench: Shift-click swaps hotbar and inventory, and only the storage gesture fills the belt. */
    @GameTest(template="test_room")
    public static void plainBeltHotbarAndExplicitStorage(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var p=b.p;var belt=belt(p);var inv=p.getInventory();
        var m=new BeltMenu(27,inv,BeltContent.identify(belt),null,null);attach(p,m);
        int main=playerSlot(m,p,9),bar=playerSlot(m,p,0);
        var stone=new ItemStack(Items.STONE);var named=stone.copy();
        named.set(DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("Keepsake"));
        inv.setItem(9,stone.copyWithCount(64));
        m.clicked(main,0,ClickType.QUICK_MOVE,p);
        h.assertTrue(inv.getItem(0).getCount()==64&&inv.getItem(9).isEmpty()&&count(p,belt,stone)==0,"Shift-click left the player's inventory for the belt");
        m.clicked(bar,0,ClickType.QUICK_MOVE,p);
        h.assertTrue(inv.getItem(9).getCount()==64&&inv.getItem(0).isEmpty()&&count(p,belt,stone)==0,"Shift-click on the hotbar did not return the stack");
        for(int i=0;i<9;i++)inv.setItem(i,new ItemStack(Items.DIRT,64));
        m.clicked(main,0,ClickType.QUICK_MOVE,p);
        h.assertTrue(inv.getItem(9).getCount()==64&&count(p,belt,stone)==0,"a full hotbar leaked the stack into the belt");

        inv.setItem(10,stone.copyWithCount(20));inv.setItem(11,named.copyWithCount(5));m.setCarried(new ItemStack(Items.APPLE));
        h.assertTrue(m.clickMenuButton(p,BeltSupplyMenu.STORE_PLAYER_SLOT+main)&&inv.getItem(9).isEmpty()&&inv.getItem(10).getCount()==20
                &&count(p,belt,stone)==64,"the storage click did not store just its own stack");
        h.assertTrue(m.clickMenuButton(p,BeltSupplyMenu.STORE_MATCHING+main)&&inv.getItem(10).isEmpty()&&inv.getItem(11).getCount()==5
                &&count(p,belt,stone)==84&&count(p,belt,named)==0,"the storage double-click missed a match or took another variant");
        h.assertTrue(m.getCarried().is(Items.APPLE),"storing disturbed the cursor");m.setCarried(ItemStack.EMPTY);
        int capacity=BeltContent.storage(BeltContent.read(belt),p.registryAccess()).capacity(stone);
        stock(p,belt,stone,capacity-84-3);inv.setItem(9,stone.copyWithCount(10));
        h.assertTrue(m.clickMenuButton(p,BeltSupplyMenu.STORE_PLAYER_SLOT+main)&&count(p,belt,stone)==capacity&&inv.getItem(9).getCount()==7,
                "a nearly full belt lost or duplicated the excess");
        h.assertFalse(m.clickMenuButton(p,BeltSupplyMenu.STORE_PLAYER_SLOT+main)||inv.getItem(9).getCount()!=7,"a full belt changed the stack");
        h.succeed();
    }

    /** #482: Ctrl+Shift+double-click stores every matching player stack, even after the first click emptied its slot. */
    @GameTest(template="test_room",timeoutTicks=60)
    public static void doubleClickStoresEveryMatchingStack(GameTestHelper h){
        var p=new ProjectTableGameTests.Bench(h).p;var m=beltBench(h,p);var inv=p.getInventory();
        var table=BeltWorkshop.live(p,BeltContent.worn(p)).table();
        var stone=new ItemStack(Items.STONE);
        var named=new ItemStack(Items.STONE,64);named.set(DataComponents.CUSTOM_NAME,Component.literal("Keep"));
        inv.setItem(9,stone.copyWithCount(64));inv.setItem(20,stone.copyWithCount(30));inv.setItem(3,stone.copyWithCount(5));
        inv.setItem(10,new ItemStack(Items.DIRT,64));inv.setItem(11,named.copy());
        inv.setItem(14,new ItemStack(BeltContent.BELT.get()));inv.setItem(15,new ItemStack(BeltContent.BELT.get()));
        var apple=new ItemStack(Items.APPLE,3);m.setCarried(apple.copy());
        int first=playerSlot(m,p,9);
        h.assertTrue(m.clickMenuButton(p,ProjectTableMenu.STORE_PLAYER_SLOT+first)&&inv.getItem(9).isEmpty()
                &&table.physicalSupply(stone)==64,"the first click, carrying apples, did not store its own stone");
        h.assertTrue(m.clickMenuButton(p,ProjectTableMenu.STORE_MATCHING+first),"the double-click on the emptied slot stored nothing");
        h.assertTrue(table.physicalSupply(stone)==99&&inv.getItem(20).isEmpty()&&inv.getItem(3).isEmpty(),
                "the double-click missed plain stone in the backpack or hotbar");
        h.assertTrue(ItemStack.matches(inv.getItem(11),named)&&inv.getItem(10).getCount()==64&&ItemStack.matches(m.getCarried(),apple),
                "the double-click took named stone or dirt, or touched the cursor");
        h.assertTrue(!m.clickMenuButton(p,ProjectTableMenu.STORE_MATCHING+first),"repeating the gesture found something to store");

        // A filled slot is its own template: both named stacks go, nothing else does.
        inv.setItem(12,named.copyWithCount(10));
        h.assertTrue(m.clickMenuButton(p,ProjectTableMenu.STORE_MATCHING+playerSlot(m,p,11))&&inv.getItem(11).isEmpty()
                &&inv.getItem(12).isEmpty()&&table.physicalSupply(named.copyWithCount(1))==74&&inv.getItem(10).getCount()==64,
                "a double-click on named stone stored the wrong stacks");
        // Storage refuses belts, so neither click moves them.
        int beltSlot=playerSlot(m,p,14);
        h.assertTrue(!m.clickMenuButton(p,ProjectTableMenu.STORE_PLAYER_SLOT+beltSlot)&&!m.clickMenuButton(p,ProjectTableMenu.STORE_MATCHING+beltSlot)
                &&inv.getItem(14).is(BeltContent.BELT.get())&&inv.getItem(15).is(BeltContent.BELT.get()),"a belt went into supplies");
        // A store long past is no template for a later double-click on its emptied slot.
        int dirt=playerSlot(m,p,10);inv.setItem(13,new ItemStack(Items.DIRT,7));
        h.assertTrue(m.clickMenuButton(p,ProjectTableMenu.STORE_PLAYER_SLOT+dirt)&&inv.getItem(10).isEmpty(),"dirt was not stored");
        h.runAfterDelay(25,()->{
            h.assertTrue(!m.clickMenuButton(p,ProjectTableMenu.STORE_MATCHING+dirt)&&inv.getItem(13).getCount()==7,
                    "a stale store still worked as a template");
            h.assertTrue(inv.countItem(Items.STONE)==0&&table.physicalSupply(stone)==99&&table.physicalSupply(named.copyWithCount(1))==74,
                    "stone was lost or duplicated");
            h.succeed();
        });
    }

    /** #482: when supplies fill up, the double-click stops and leaves the rest where it was. */
    @GameTest(template="test_room",timeoutTicks=60)
    public static void doubleClickStopsWhenSuppliesAreFull(GameTestHelper h){
        var p=new ProjectTableGameTests.Bench(h).p;var m=beltBench(h,p);var inv=p.getInventory();
        var table=BeltWorkshop.live(p,BeltContent.worn(p)).table();
        int filler=playerSlot(m,p,35),cells=m.drawerSlots(),filled=0;
        // Fill every cell but one with a different item, one each.
        for(var it=net.minecraft.core.registries.BuiltInRegistries.ITEM.iterator();it.hasNext()&&filled<cells-1;){
            var item=it.next();var one=new ItemStack(item);
            if(one.isEmpty()||item==Items.STONE||one.getMaxStackSize()!=64||!BeltContent.canStore(p,one))continue;
            inv.setItem(35,one);
            if(m.clickMenuButton(p,ProjectTableMenu.STORE_PLAYER_SLOT+filler))filled++;else inv.setItem(35,ItemStack.EMPTY);
        }
        h.assertTrue(filled==cells-1&&inv.getItem(35).isEmpty(),"could not fill "+(cells-1)+" cells, only "+filled);
        var stone=new ItemStack(Items.STONE);int room=m.capacityFor(stone),stacks=room/64+1;
        for(int i=0;i<stacks;i++)inv.setItem(9+i,stone.copyWithCount(64));
        h.assertTrue(m.clickMenuButton(p,ProjectTableMenu.STORE_MATCHING+playerSlot(m,p,9)),"the double-click stored nothing");
        h.assertTrue(table.physicalSupply(stone)==room&&inv.countItem(Items.STONE)==stacks*64-room,
                "a full drawer took "+table.physicalSupply(stone)+" of "+stacks*64+" stone for "+room+" room");
        h.assertTrue(!m.clickMenuButton(p,ProjectTableMenu.STORE_MATCHING+playerSlot(m,p,9+stacks-1)),"a full drawer reported a store");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=60)
    public static void freshlyCraftedFurnaceAndTableEnterTheirBeltWorkshopSupplies(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var p=b.p;var belt=belt(p);
        // A bench dividend is delivered to the worn belt first, which here is this table's drawer, so it could take
        // the cell the furnace goes into (#275). Spend this tick's dividend roll up front; the test runs in one tick.
        Copperline.child(Copperline.data(p),"Building").putLong("LastStroke",p.server.overworld().getGameTime());
        BeltWorkshopGameTests.socket(belt);
        h.assertTrue(BeltWorkshop.fit(belt,new ItemStack(ProjectTableContent.ITEM.get()),p)==1,"fixture workshop did not fit");
        var table=BeltWorkshop.live(p,belt).table();var menu=new ProjectTableMenu(24,p.getInventory(),table);attach(p,menu);
        for(int i:new int[]{0,1,2,3,5,6,7,8})table.setItem(i,new ItemStack(Items.COBBLESTONE));
        menu.broadcastChanges();menu.clicked(0,0,ClickType.PICKUP,p);
        var furnace=menu.getCarried().copy();
        h.assertTrue(ItemStack.matches(furnace,new ItemStack(Items.FURNACE))&&furnace.has(DataComponents.CONTAINER)
                &&!furnace.get(DataComponents.CONTAINER).nonEmptyItems().iterator().hasNext(),
                "native furnace recipe did not reproduce the empty default container component");
        menu.clicked(ProjectTableMenu.drawerMenuSlot(0),0,ClickType.PICKUP,p);
        h.assertTrue(menu.getCarried().isEmpty()&&count(p,belt,furnace)==1&&table.physicalSupply(furnace)==1,
                "fresh furnace would not enter the belt-hosted supplies or lost its components");

        table.setItem(1,new ItemStack(Items.COPPER_INGOT));table.setItem(3,new ItemStack(Items.OAK_PLANKS));
        table.setItem(4,new ItemStack(Items.CRAFTING_TABLE));table.setItem(5,new ItemStack(Items.OAK_PLANKS));
        table.setItem(7,new ItemStack(Items.BARREL));menu.broadcastChanges();menu.clicked(0,0,ClickType.PICKUP,p);
        var crafted=menu.getCarried().copy();
        h.assertTrue(ItemStack.matches(crafted,new ItemStack(ProjectTableContent.ITEM.get()))&&!PackedWorkshop.isPacked(crafted),
                "native table recipe produced a packed carrier");
        menu.clicked(playerSlot(menu,p,9),0,ClickType.PICKUP,p);menu.clickMenuButton(p,ProjectTableMenu.STORE_PLAYER_SLOT+playerSlot(menu,p,9));
        h.assertTrue(p.getInventory().getItem(9).isEmpty()&&menu.getCarried().isEmpty()
                &&menu.transferDock().items().isEmpty()&&count(p,belt,crafted)==1&&table.physicalSupply(crafted)==1,
                "fresh table shift-click diverted to Transfer or failed to enter the same belt supplies");
        h.assertTrue(!BeltContent.fits(belt)&&!menu.transferDock().slot().mayPlace(belt.copy())
                &&BeltContent.worn(p)==belt&&count(p,belt,new ItemStack(BeltContent.BELT.get()))==0,
                "allowing empty workshops also allowed the active host belt to contain or dock itself");h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=60)
    public static void emptyInventoryBlocksShiftAndBulkTransferWhileLoadedContentsStayPut(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var p=b.p;var belt=belt(p);
        var menu=new BeltMenu(25,p.getInventory(),BeltContent.identify(belt),null,null);attach(p,menu);
        List<Item> blocks=List.of(Items.FURNACE,Items.BLAST_FURNACE,Items.SMOKER,Items.CHEST,Items.BARREL,
                Items.HOPPER,Items.DISPENSER,Items.DROPPER,ProjectTableContent.ITEM.get(),IntegrationContent.KILN_ITEM.get(),
                AdvancedWorksContent.REFINERY_ITEM.get(),RefinerContent.QUARRY_REFINERY.get().asItem());
        for(var item:blocks){
            p.getInventory().setItem(9,new ItemStack(item,2));shift(menu,p,9);
            h.assertTrue(p.getInventory().getItem(9).isEmpty()&&count(p,belt,new ItemStack(item))==2
                    &&menu.transferDock().items().isEmpty(),"empty block did not use normal belt shift routing: "+item);
        }
        var furnace=new ItemStack(Items.FURNACE);
        int capacity=BeltContent.storage(BeltContent.read(belt),p.registryAccess()).capacity(furnace);
        stock(p,belt,furnace,capacity-3);p.getInventory().setItem(9,new ItemStack(Items.FURNACE,4));shift(menu,p,9);
        h.assertTrue(count(p,belt,furnace)==capacity&&p.getInventory().getItem(9).getCount()==3
                &&menu.transferDock().items().isEmpty(),"partial belt capacity lost or diverted the three excess furnaces");
        long total=capacity+(blocks.size()-1)*2L;var port=StorageTransfer.table(b.table);
        h.assertTrue(StorageTransfer.transfer(p,port,belt,StorageTransfer.Mode.IMPORT).moved()==total,
                "bulk import still treated empty inventory blocks as nested stores");
        for(var item:blocks)h.assertTrue(count(p,belt,new ItemStack(item))==0
                &&b.table.physicalSupply(new ItemStack(item))==(item==Items.FURNACE?capacity:2),"bulk import altered an empty block stack");

        var loadedFurnace=new ItemStack(Items.FURNACE);
        loadedFurnace.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIAMOND,5))));
        var donor=blank(h);donor.depositDrawer(9,new ItemStack(Items.EMERALD,17),false);var loadedTable=packed(h,donor);
        var bundle=new ItemStack(Items.BUNDLE);bundle.set(DataComponents.BUNDLE_CONTENTS,new BundleContents(List.of(new ItemStack(Items.GOLD_INGOT,3))));
        var cargo=new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get());var cargoData=new CompoundTag();cargoData.putInt("Stored",9);
        cargo.set(FanModuleContent.CARGO.get(),CustomData.of(cargoData));
        var loot=new ItemStack(Items.CHEST);loot.set(DataComponents.CONTAINER_LOOT,new SeededContainerLoot(
                ResourceKey.create(Registries.LOOT_TABLE,ResourceLocation.withDefaultNamespace("chests/simple_dungeon")),42));
        var nested=List.of(loadedFurnace,loadedTable,bundle,cargo,loot);
        for(var stack:nested){
            h.assertTrue(!BeltContent.fits(stack)&&b.table.depositDrawer(-1,stack.copy(),false).isEmpty(),"loaded storage guard or fixture failed");
        }
        h.assertTrue(StorageTransfer.transfer(p,port,belt,StorageTransfer.Mode.EXPORT).moved()==total,
                "bulk export lost ordinary blocks or moved a packed inventory into the belt");
        for(var item:blocks)h.assertTrue(count(p,belt,new ItemStack(item))==(item==Items.FURNACE?capacity:2)
                &&b.table.physicalSupply(new ItemStack(item))==0,"bulk round trip changed an empty block's count/components");
        for(var stack:nested)h.assertTrue(b.table.physicalSupply(stack)==1&&count(p,belt,stack)==0,
                "bulk transfer changed or nested loaded inventory data");
        h.assertTrue(p.getInventory().getItem(9).is(Items.FURNACE)&&p.getInventory().getItem(9).getCount()==3
                &&!BeltContent.fits(new ItemStack(Items.SHULKER_BOX)),"overflow or native container nesting rules changed");h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=60)
    public static void packedAndEmptyTablesCanOnlyBeDockedDeliberately(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var p=b.p;var menu=b.open(p);var dock=menu.transferDock();
        p.getInventory().setItem(9,new ItemStack(ProjectTableContent.ITEM.get(),3));shift(menu,p,9);
        h.assertTrue(dock.items().isEmpty()&&p.getInventory().getItem(9).isEmpty()
                &&b.table.physicalSupplyType(ProjectTableContent.ITEM.get())==3,"empty table intercepted ordinary supply shift-click");
        var donor=blank(h);donor.setItem(0,new ItemStack(Items.OAK_LOG,2));donor.setPinned(true);
        donor.depositDrawer(9,new ItemStack(Items.DIAMOND,9),false);var carrier=packed(h,donor);
        carrier.set(DataComponents.CUSTOM_NAME,Component.literal("Travelling supplies"));var before=carrier.copy();
        p.getInventory().setItem(9,carrier);shift(menu,p,9);
        h.assertTrue(dock.items().isEmpty() && b.table.physicalSupply(before) +
                (ItemStack.matches(p.getInventory().getItem(9),before)?1:0)==1,"shift-click lost or auto-docked the packed table");
        if(p.getInventory().getItem(9).isEmpty()){
            for(int i=ProjectTableEntity.GRID;i<b.table.getContainerSize();i++)if(ItemStack.isSameItemSameComponents(b.table.drawerPreview(i),before)){
                p.getInventory().setItem(9,b.table.withdrawDrawer(i,1,false));break;
            }
        }
        menu.clicked(playerSlot(menu,p,9),0,ClickType.PICKUP,p);
        menu.clicked(dock.slotIndex(),0,ClickType.PICKUP,p);
        p.getInventory().setItem(10,new ItemStack(ProjectTableContent.ITEM.get(),2));shift(menu,p,10);
        h.assertTrue(p.getInventory().getItem(10).isEmpty()&&b.table.physicalSupplyType(ProjectTableContent.ITEM.get())==5
                &&ItemStack.matches(dock.slot().getItem(),before),"an occupied dock blocked empty workshop supplies");
        h.assertTrue(menu.clickMenuButton(p,TransferDock.TRANSFER)&&b.table.physicalSupplyType(Items.DIAMOND)==9,
                "packed carrier could no longer import its supplies");
        var unloaded=unpack(h,dock.slot().getItem());
        h.assertTrue(unloaded.physicalSupplyType(Items.DIAMOND)==0&&unloaded.getItem(0).getCount()==2&&unloaded.isPinned()
                &&dock.slot().getItem().getHoverName().getString().equals("Travelling supplies"),"import damaged non-stock packed data");
        menu.clicked(dock.slotIndex(),0,ClickType.PICKUP,p);menu.clicked(playerSlot(menu,p,11),0,ClickType.PICKUP,p);

        var empty=new ItemStack(ProjectTableContent.ITEM.get());menu.setCarried(empty.copy());menu.clicked(dock.slotIndex(),0,ClickType.PICKUP,p);
        h.assertTrue(menu.getCarried().isEmpty()&&ItemStack.matches(dock.slot().getItem(),empty)
                &&menu.clickMenuButton(p,TransferDock.TOGGLE_DIRECTION)&&menu.clickMenuButton(p,TransferDock.TRANSFER),
                "empty table lost deliberate docking/export when its automatic shortcut changed");
        var filled=unpack(h,dock.slot().getItem());
        h.assertTrue(b.table.physicalSupplyType(ProjectTableContent.ITEM.get())==0&&b.table.physicalSupplyType(Items.DIAMOND)==0
                &&filled.physicalSupplyType(ProjectTableContent.ITEM.get())==5&&filled.physicalSupplyType(Items.DIAMOND)==9
                &&dock.slot().getItem().getCount()==1&&!BeltContent.fits(dock.slot().getItem()),
                "deliberate export lost blocks, consumed the carrier or made its loaded contents nestable");h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=60)
    public static void emptyAndCosmeticGolemsStaySuppliesWhilePackedIdentitiesRemainCarriers(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var p=b.p;var belt=belt(p);
        var menu=new BeltMenu(26,p.getInventory(),BeltContent.identify(belt),null,null);attach(p,menu);
        var painted=new ItemStack(ArtisanGolemContent.ITEM.get());painted.set(DataComponents.BASE_COLOR,DyeColor.CYAN);
        var namedWorker=new ItemStack(ArtisanGolemContent.ITEM.get());namedWorker.set(DataComponents.CUSTOM_NAME,Component.literal("Empty worker"));
        var companion=new ItemStack(CompanionContent.COMPANION.get());
        var namedCompanion=companion.copy();namedCompanion.set(DataComponents.CUSTOM_NAME,Component.literal("New companion"));
        var empty=List.of(new ItemStack(ArtisanGolemContent.ITEM.get()),new ItemStack(GardenContent.GARDENER_ITEM.get()),
                new ItemStack(ProcessGolemContent.MIXER_ITEM.get()),painted,namedWorker,companion,namedCompanion);
        for(var stack:empty){
            p.getInventory().setItem(9,stack.copy());shift(menu,p,9);
            h.assertTrue(p.getInventory().getItem(9).isEmpty()&&count(p,belt,stack)==1&&menu.transferDock().items().isEmpty(),"empty or cosmetic golem stopped using ordinary belt storage: "+stack);
        }
        p.getInventory().setItem(9,companion.copy());shift(menu,p,9);
        h.assertTrue(companion.getMaxStackSize()==1&&count(p,belt,companion)==2,"separate fresh companions could not share a counted group");
        var store=BeltContent.storage(BeltContent.read(belt),p.registryAccess());int companionGroup=-1;
        for(int i=0;i<store.size();i++)if(ItemStack.isSameItemSameComponents(store.preview(i),companion)){companionGroup=i;break;}
        h.assertTrue(companionGroup>=0,"companion group disappeared");menu.clicked(companionGroup,0,ClickType.PICKUP,p);
        h.assertTrue(ItemStack.matches(menu.getCarried(),companion)&&count(p,belt,companion)==1,
                "counted companion withdrawal produced an oversized native stack");
        menu.clicked(companionGroup,0,ClickType.PICKUP,p);
        h.assertTrue(menu.getCarried().isEmpty()&&count(p,belt,companion)==2,"returning the single companion changed its identity or count");
        long total=empty.size()+1L;var port=StorageTransfer.table(b.table);
        h.assertTrue(StorageTransfer.transfer(p,port,belt,StorageTransfer.Mode.IMPORT).moved()==total,
                "bulk transfer still banned empty golem families");

        var worker=new ArtisanGolemEntity(BlockPos.ZERO,ArtisanGolemContent.BLOCK.get().defaultBlockState());worker.setLevel(h.getLevel());
        worker.buffer().depositDrawer(9,new ItemStack(Items.DIAMOND,11),false);
        var loaded=new ItemStack(ArtisanGolemContent.ITEM.get());loaded.applyComponents(worker.collectComponents());
        var body=CompanionContent.TYPE.get().create(h.getLevel());h.assertTrue(body!=null,"companion fixture type was missing");
        body.deploy(p,companion);var bound=CompanionRecovery.pack(h.getLevel(),body);
        h.assertTrue(loaded.has(FanModuleContent.CARGO.get())&&!loaded.get(FanModuleContent.CARGO.get()).isEmpty()
                &&bound.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).contains(CompanionRecovery.BOND),
                "fixtures did not capture actual golem cargo and companion recovery identity");
        for(var packed:List.of(loaded,bound))h.assertTrue(!BeltContent.fits(packed)
                &&b.table.depositDrawer(-1,packed.copy(),false).isEmpty(),"packed golem or bound companion became ordinary belt stock");
        h.assertTrue(StorageTransfer.transfer(p,port,belt,StorageTransfer.Mode.EXPORT).moved()==total,
                "bulk export moved a packed golem identity or lost empty golem supplies");
        for(var stack:empty)h.assertTrue(count(p,belt,stack)==(ItemStack.isSameItemSameComponents(stack,companion)?2:1)
                &&b.table.physicalSupply(stack)==0,"empty golem bulk round trip changed count, paint or name");
        h.assertTrue(b.table.physicalSupply(loaded)==1&&b.table.physicalSupply(bound)==1
                &&count(p,belt,loaded)==0&&count(p,belt,bound)==0,"packed golem data was altered or nested during the round trip");
        for(int i=ProjectTableEntity.GRID;i<b.table.getContainerSize();i++)if(ItemStack.isSameItemSameComponents(b.table.drawerPreview(i),loaded)){
            p.getInventory().setItem(9,b.table.withdrawDrawer(i,1,false));break;
        }
        shift(menu,p,9);
        h.assertTrue(p.getInventory().getItem(9).isEmpty()&&menu.transferDock().items().isEmpty()
                &&count(p,belt,loaded)==1,"manual storage lost the Artisan or its loaded buffer");h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=60)
    public static void packedCompanionSurvivesRefineryBeltStorageAndReload(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var p=b.p;var belt=belt(p);
        BeltWorkshopGameTests.socket(belt);
        h.assertTrue(BeltWorkshop.fit(belt,new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()),p)==1,"no belt refinery");
        var work=BeltWorkshop.live(p,belt);
        var menu=new ProjectTableMenu(27,p.getInventory(),work.table());attach(p,menu);
        var fresh=new ItemStack(CompanionContent.COMPANION.get());
        p.getInventory().setItem(9,fresh.copy());menu.clickMenuButton(p,ProjectTableMenu.STORE_PLAYER_SLOT+playerSlot(menu,p,9));
        h.assertTrue(count(p,belt,fresh)==1&&menu.transferDock().items().isEmpty(),"fresh companion missed supplies");
        menu.clicked(ProjectTableMenu.drawerMenuSlot(0),0,ClickType.PICKUP,p);
        var body=CompanionContent.TYPE.get().create(h.getLevel());
        h.assertTrue(ItemStack.matches(fresh,menu.getCarried()),"could not withdraw the fresh companion");
        body.deploy(p,menu.getCarried());menu.setCarried(ItemStack.EMPTY);
        body.setCustomName(Component.literal("Pocket watch"));
        body.workshop().cargo.setStackInSlot(0,new ItemStack(Items.BREAD,7));
        h.assertTrue(body.workshop().fit(new ItemStack(ProjectTableContent.ITEM.get()),false)==1,"no companion table");
        body.workshop().table().depositDrawer(-1,new ItemStack(Items.DIAMOND,4),false);
        var packed=CompanionRecovery.pack(h.getLevel(),body);var before=packed.copy();
        int slot=ProjectTableMenu.drawerMenuSlot(3);
        menu.setCarried(packed);menu.clicked(slot,0,ClickType.PICKUP,p);
        h.assertTrue(menu.getCarried().isEmpty()&&count(p,belt,before)==1&&work.table().physicalSupply(before)==1,
                "packed companion refused by refinery belt supplies");
        BeltWorkshop.forget(p);
        belt=ItemStack.parse(p.registryAccess(),belt.save(p.registryAccess())).orElseThrow();
        wear(p,belt);
        var reloaded=BeltWorkshop.live(p,belt);
        var reopened=new ProjectTableMenu(28,p.getInventory(),reloaded.table());attach(p,reopened);
        reopened.clicked(slot,0,ClickType.PICKUP,p);
        h.assertTrue(ItemStack.matches(before,reopened.getCarried())&&CompanionRecovery.mayDeploy(p,reopened.getCarried())
                &&count(p,belt,before)==0,"withdrawal lost cargo, changed the recovery ticket or duplicated the body");
        reopened.clicked(playerSlot(reopened,p,9),0,ClickType.PICKUP,p);reopened.clickMenuButton(p,ProjectTableMenu.STORE_PLAYER_SLOT+playerSlot(reopened,p,9));
        h.assertTrue(p.getInventory().getItem(9).isEmpty()&&reopened.transferDock().items().isEmpty()
                &&count(p,belt,before)==1,"shift-click diverted a companion to Transfer");
        var plant=new AdvancedRefineryMenu(29,p.getInventory(),reloaded.refinery());attach(p,plant);
        h.assertTrue(plant.clickMenuButton(p,StationPlayerInventory.BELT),"missing belt tab");
        var cell=plant.playerInventory().beltSlot(0);
        plant.clicked(cell.index,0,ClickType.PICKUP,p);
        h.assertTrue(ItemStack.matches(before,plant.getCarried())&&count(p,belt,before)==0,"belt tab lost the packed body");
        plant.clicked(cell.index,0,ClickType.PICKUP,p);
        h.assertTrue(plant.getCarried().isEmpty()&&reloaded.table().physicalSupply(before)==1,"belt tab refused companion");
        h.assertTrue(StorageTransfer.transfer(p,StorageTransfer.table(b.table),belt,StorageTransfer.Mode.IMPORT).moved()==0
                &&count(p,belt,before)==1,"bulk transfer moved a protected companion");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=60)
    public static void rejectedCompanionDoesNotDisplaceBeltStock(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var p=b.p;var belt=belt(p);
        BeltWorkshopGameTests.socket(belt);
        h.assertTrue(BeltWorkshop.fit(belt,new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()),p)==1,"no belt refinery");
        var table=BeltWorkshop.live(p,belt).table();
        var menu=new ProjectTableMenu(30,p.getInventory(),table);attach(p,menu);
        var held=new ItemStack(Items.IRON_INGOT,4);
        table.depositDrawer(ProjectTableEntity.GRID,held,false);
        var body=CompanionContent.TYPE.get().create(h.getLevel());
        body.deploy(p,new ItemStack(CompanionContent.COMPANION.get()));
        var stale=CompanionRecovery.pack(h.getLevel(),body);
        CompanionRecovery.deployed(h.getLevel(),body);
        body.workshop().cargo.setStackInSlot(0,new ItemStack(BeltContent.BELT.get()));
        var nested=CompanionRecovery.pack(h.getLevel(),body);
        var other=CompanionContent.TYPE.get().create(h.getLevel());
        other.deploy(b.viewer("OtherOwner"),new ItemStack(CompanionContent.COMPANION.get()));
        var foreign=CompanionRecovery.pack(h.getLevel(),other);
        for(var rejected:List.of(stale,nested,foreign)){
            menu.setCarried(rejected.copy());
            menu.clicked(ProjectTableMenu.drawerMenuSlot(0),0,ClickType.PICKUP,p);
            h.assertTrue(ItemStack.matches(rejected,menu.getCarried())&&table.physicalSupply(held)==4
                    &&count(p,belt,rejected)==0,"invalid swap displaced stock or nested a belt");
            menu.clicked(ProjectTableMenu.drawerMenuSlot(1),0,ClickType.PICKUP,p);
            h.assertTrue(ItemStack.matches(rejected,menu.getCarried())&&count(p,belt,rejected)==0,
                    "belt accepted a revoked, nested or foreign companion");
        }
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=60)
    public static void emptyBondedCompanionCanBeStoredOrExplicitlyDocked(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var p=b.p;var belt=belt(p);
        var menu=new BeltMenu(31,p.getInventory(),BeltContent.identify(belt),null,null);attach(p,menu);
        var body=CompanionContent.TYPE.get().create(h.getLevel());
        body.deploy(p,new ItemStack(CompanionContent.COMPANION.get()));
        var packed=CompanionRecovery.pack(h.getLevel(),body);
        p.getInventory().setItem(9,packed.copy());shift(menu,p,9);
        h.assertTrue(p.getInventory().getItem(9).isEmpty()&&count(p,belt,packed)==1
                &&menu.transferDock().items().isEmpty(),"empty bonded companion missed belt storage");
        menu.clicked(0,0,ClickType.PICKUP,p);
        menu.clicked(menu.transferDock().slotIndex(),0,ClickType.PICKUP,p);
        h.assertTrue(menu.getCarried().isEmpty()&&count(p,belt,packed)==0
                &&ItemStack.matches(packed,menu.transferDock().slot().getItem()),"deliberate companion docking failed");
        h.succeed();
    }

    /**
     * #482: the storage key is player-configured. Either side's modifier counts, Shift can't be the key, the hints name
     * the bound key, and every lang string matches its fallback so a rebound key reads correctly.
     */
    @GameTest(template="test_room")
    public static void theBeltStorageKeyIsConfigurableAndNamed(GameTestHelper h){
        h.assertTrue(BeltStoreKeys.partner(341)==345&&BeltStoreKeys.partner(345)==341&&BeltStoreKeys.partner(342)==346
                &&BeltStoreKeys.partner(347)==343&&BeltStoreKeys.partner(82)==82,"either side's modifier key should count");
        h.assertTrue(BeltStoreKeys.isShift(340)&&BeltStoreKeys.isShift(344)&&!BeltStoreKeys.isShift(341)&&!BeltStoreKeys.isShift(82),
                "only a Shift key is refused as the storage key");
        h.assertTrue("Ctrl".equals(BeltStoreKeys.shortName(341,false))&&"Ctrl".equals(BeltStoreKeys.shortName(345,true))
                &&"Alt".equals(BeltStoreKeys.shortName(346,false))&&"Cmd".equals(BeltStoreKeys.shortName(343,true))
                &&"Win".equals(BeltStoreKeys.shortName(347,false))&&BeltStoreKeys.shortName(82,false)==null,
                "modifier keys get short names and other keys use their Controls name");
        h.assertTrue(BeltStoreKeys.STORE.startsWith("%s+Shift")&&BeltStoreKeys.STORE_ALL.startsWith("%s+Shift"),
                "the hints must start with the bound key");
        try(var in=EmptyWorkshopStorageGameTests.class.getResourceAsStream("/assets/coppermine/lang/en_us.json")){
            h.assertTrue(in!=null,"the English lang file is not on the classpath");
            var lang=com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in,java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            for(var pair:java.util.List.of(java.util.List.of(BeltStoreKeys.BINDING_KEY,BeltStoreKeys.BINDING),
                    java.util.List.of(BeltStoreKeys.STORE_KEY,BeltStoreKeys.STORE),java.util.List.of(BeltStoreKeys.STORE_ALL_KEY,BeltStoreKeys.STORE_ALL),
                    java.util.List.of(BeltStoreKeys.UNUSABLE_KEY,BeltStoreKeys.UNUSABLE),
                    java.util.List.of(BeltStoreKeys.GRID_BINDING_KEY,BeltStoreKeys.GRID_BINDING),java.util.List.of(BeltStoreKeys.TO_GRID_KEY,BeltStoreKeys.TO_GRID),
                    java.util.List.of(BeltStoreKeys.GRID_UNUSABLE_KEY,BeltStoreKeys.GRID_UNUSABLE),java.util.List.of(BeltStoreKeys.GRID_OTHER_KEY,BeltStoreKeys.GRID_OTHER),
                    java.util.List.of(BeltStoreKeys.GRID_OTHER_BELT_KEY,BeltStoreKeys.GRID_OTHER_BELT)))
                h.assertTrue(lang.has(pair.get(0))&&lang.get(pair.get(0)).getAsString().equals(pair.get(1)),pair.get(0)+" differs from its fallback");
        }catch(java.io.IOException e){
            h.fail("could not read the English lang file: "+e);
        }
        h.succeed();
    }
}
