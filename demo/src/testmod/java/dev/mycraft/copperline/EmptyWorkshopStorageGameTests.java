package dev.mycraft.copperline;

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
@GameTestHolder("mycraft") @PrefixGameTestTemplate(false)
public final class EmptyWorkshopStorageGameTests {
    private static ItemStack belt(ServerPlayer player){
        var belt=new ItemStack(BeltContent.BELT.get());BeltContent.identify(belt);
        BeltContent.install(belt,new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
        if(ModList.get().isLoaded("curios"))top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player).orElseThrow()
                .getStacksHandler("belt").orElseThrow().getStacks().setStackInSlot(0,belt);
        else player.setItemSlot(EquipmentSlot.CHEST,belt);
        return belt;
    }
    private static void attach(ServerPlayer player,AbstractContainerMenu menu){player.containerMenu=menu;menu.broadcastChanges();}
    private static int playerSlot(AbstractContainerMenu menu,ServerPlayer player,int inventoryIndex){
        return menu.slots.stream().filter(s->s.container==player.getInventory()&&s.getContainerSlot()==inventoryIndex)
                .findFirst().orElseThrow().index;
    }
    private static void shift(AbstractContainerMenu menu,ServerPlayer player,int inventoryIndex){
        menu.clicked(playerSlot(menu,player,inventoryIndex),0,ClickType.QUICK_MOVE,player);menu.broadcastChanges();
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

    @GameTest(template="test_room",timeoutTicks=60)
    public static void freshlyCraftedFurnaceAndTableEnterTheirBeltWorkshopSupplies(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var p=b.p;var belt=belt(p);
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
        menu.clicked(playerSlot(menu,p,9),0,ClickType.PICKUP,p);shift(menu,p,9);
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
    public static void packedCarriersKeepAutoDockAndEmptyTablesCanBeDockedDeliberately(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var p=b.p;var menu=b.open(p);var dock=menu.transferDock();
        p.getInventory().setItem(9,new ItemStack(ProjectTableContent.ITEM.get(),3));shift(menu,p,9);
        h.assertTrue(dock.items().isEmpty()&&p.getInventory().getItem(9).isEmpty()
                &&b.table.physicalSupplyType(ProjectTableContent.ITEM.get())==3,"empty table intercepted ordinary supply shift-click");
        var donor=blank(h);donor.setItem(0,new ItemStack(Items.OAK_LOG,2));donor.setPinned(true);
        donor.depositDrawer(9,new ItemStack(Items.DIAMOND,9),false);var carrier=packed(h,donor);
        carrier.set(DataComponents.CUSTOM_NAME,Component.literal("Travelling supplies"));var before=carrier.copy();
        p.getInventory().setItem(9,carrier);shift(menu,p,9);
        h.assertTrue(p.getInventory().getItem(9).isEmpty()&&ItemStack.matches(dock.slot().getItem(),before)
                &&b.table.physicalSupply(before)==0,"loaded table entered supplies or its packed data changed on docking");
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
            h.assertTrue(p.getInventory().getItem(9).isEmpty()&&count(p,belt,stack)==1&&menu.transferDock().items().isEmpty()
                    &&!StorageTransfer.shouldAutoDock(stack),"empty or cosmetic golem stopped using ordinary belt storage: "+stack);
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
        for(var packed:List.of(loaded,bound))h.assertTrue(!BeltContent.fits(packed)&&StorageTransfer.shouldAutoDock(packed)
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
        h.assertTrue(p.getInventory().getItem(9).isEmpty()&&ItemStack.matches(menu.transferDock().slot().getItem(),loaded)
                &&count(p,belt,loaded)==0,"loaded golem did not retain its packed cargo when automatically docked");h.succeed();
    }
}
