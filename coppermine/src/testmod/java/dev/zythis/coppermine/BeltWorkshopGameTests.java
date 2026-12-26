package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Real portable inventory, native menu payments and right-click dispatch, with one persisted owner of stock. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class BeltWorkshopGameTests {
    /** Fixtures outside the socket payment tests supply a real fitting before the first workshop. */
    static void socket(ItemStack belt) {
        if (BeltContent.install(belt, new ItemStack(FoldstoneContent.FITTING.get())) == null)
            throw new IllegalStateException("Could not seat the fixture belt's workshop socket");
    }

    private static ItemStack belt(ServerPlayer player){
        var belt=new ItemStack(BeltContent.BELT.get());BeltContent.identify(belt);
        BeltContent.install(belt,new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
        socket(belt);
        player.setItemInHand(InteractionHand.OFF_HAND,belt);return belt;
    }
    private static BeltMenu menu(ServerPlayer player,ItemStack belt){
        var menu=new BeltMenu(8,player.getInventory(),BeltContent.identify(belt),InteractionHand.OFF_HAND,null);
        player.containerMenu=menu;menu.broadcastChanges();return menu;
    }
    private static ToolmakingMenu equipment(ProjectTableGameTests.Bench bench){
        var menu=new ToolmakingMenu(7,bench.p.getInventory(),bench.table);bench.p.containerMenu=menu;return menu;
    }
    private static void stock(ServerPlayer player,ItemStack belt,ItemStack item){
        var data=BeltContent.read(belt);var drawer=BeltContent.storage(data,player.registryAccess());
        if(!BeltContent.insert(drawer,item).isEmpty())throw new IllegalStateException("test stock did not fit");
        BeltContent.saveStorage(belt,data,drawer,player.registryAccess());
    }

    @GameTest(template="test_room")
    public static void starterBeltCraftsWithoutFittings(GameTestHelper h){
        var p=new ProjectTableGameTests.Bench(h).p;
        var belt=new ItemStack(BeltContent.BELT.get());
        p.setItemInHand(InteractionHand.OFF_HAND,belt);
        var m=menu(p,belt);
        m.setCarried(new ItemStack(Items.OAK_LOG));
        m.clicked(BeltMenu.GRID,0,ClickType.PICKUP,p);
        m.clicked(BeltMenu.RESULT,0,ClickType.PICKUP,p);
        h.assertTrue(m.getCarried().is(Items.OAK_PLANKS)&&m.getCarried().getCount()==4,"missing planks");
        for(int i=0;i<4;i++)m.clicked(BeltMenu.GRID+i,1,ClickType.PICKUP,p);
        h.assertTrue(m.getCarried().isEmpty()&&m.getSlot(BeltMenu.RESULT).getItem().is(Items.CRAFTING_TABLE),"no table");
        for(int i=0;i<36;i++)p.getInventory().setItem(i,new ItemStack(Items.DIRT,64));
        m.clicked(BeltMenu.RESULT,0,ClickType.QUICK_MOVE,p);
        h.assertTrue(m.getSlot(BeltMenu.GRID).hasItem()&&p.getInventory().countItem(Items.CRAFTING_TABLE)==0,"full inventory charged");
        p.getInventory().setItem(0,ItemStack.EMPTY);
        m.clicked(BeltMenu.RESULT,0,ClickType.QUICK_MOVE,p);
        h.assertTrue(p.getInventory().countItem(Items.CRAFTING_TABLE)==1&&!m.getSlot(BeltMenu.RESULT).hasItem(),"shift craft failed");
        p.getInventory().setItem(1,ItemStack.EMPTY);
        m.getSlot(BeltMenu.GRID).set(new ItemStack(Items.OAK_LOG,2));
        m.removed(p);
        var reopened=menu(p,belt);
        h.assertTrue(p.getInventory().countItem(Items.OAK_LOG)==2&&!reopened.getSlot(BeltMenu.GRID).hasItem()
                &&!reopened.getSlot(BeltMenu.RESULT).hasItem(),"close/reopen lost or duplicated ingredients");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void equipmentChargesOneGiftedSocketOnlyOnPickup(GameTestHelper h){
        var bench=new ProjectTableGameTests.Bench(h);var player=bench.p;
        var belt=new ItemStack(BeltContent.BELT.get());var original=belt.copy();
        var menu=equipment(bench);
        menu.getSlot(ToolmakingMenu.TOOL).set(belt);
        menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(ProjectTableContent.ITEM.get()));
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,player);
        h.assertTrue(menu.status()==ToolmakingMenu.SOCKET_NEEDED&&menu.getCarried().isEmpty()
                &&menu.getSlot(ToolmakingMenu.MATERIAL).hasItem()&&ItemStack.matches(original,belt),
                "a bare Work Belt took a table or changed its identity during a refused preview");
        var gift=new ItemStack(FoldstoneContent.FITTING.get(),2);
        menu.getSlot(ToolmakingMenu.MATERIAL).set(gift);
        h.assertTrue(menu.materialCost()==1&&BeltWorkshop.hasSocket(BeltContent.read(menu.preview()))
                &&ItemStack.matches(original,belt)&&gift.getCount()==2&&!Copperline.has(player,"toolmaking/belt_socket"),
                "quoting a socket charged a fitting, changed a blank belt or taught a lesson");
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,player);
        var paid=menu.getCarried();menu.setCarried(ItemStack.EMPTY);
        var data=BeltContent.read(paid);
        h.assertTrue(paid.is(BeltContent.BELT.get())&&data.getBoolean(BeltWorkshop.SOCKET)&&!BeltWorkshop.hasTable(data)
                &&BeltContent.pages(data)==0&&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==1
                &&Copperline.has(player,"toolmaking/belt_socket")&&!Copperline.has(player,FoldstoneContent.DISCOVERY),
                "socket payment, capacity or gifted discovery was wrong");
        menu.getSlot(ToolmakingMenu.TOOL).set(paid);
        h.assertTrue(menu.status()==ToolmakingMenu.SOCKET_INSTALLED&&menu.preview().isEmpty()&&menu.materialCost()==0,
                "a duplicate socket was payable");
        var recipient=bench.viewer("Recipient");
        var restored=ItemStack.parse(recipient.registryAccess(),paid.save(recipient.registryAccess())).orElseThrow();
        h.assertTrue(BeltWorkshop.fit(restored,new ItemStack(ProjectTableContent.ITEM.get()),recipient)==1
                &&BeltWorkshop.hasTable(BeltContent.read(restored))&&!Copperline.has(recipient,FoldstoneContent.DISCOVERY),
                "a gifted socket stopped working after serialization or granted discovery");
        h.succeed();
    }

    private static void useOnBench(ProjectTableGameTests.Bench bench,ItemStack stack){
        bench.p.setItemInHand(InteractionHand.MAIN_HAND,stack);
        var hit=new BlockHitResult(Vec3.atCenterOf(bench.at),Direction.UP,bench.at,false);
        var event=new PlayerInteractEvent.RightClickBlock(bench.p,InteractionHand.MAIN_HAND,bench.at,hit);
        NeoForge.EVENT_BUS.post(event);
        bench.h.assertTrue(event.isCanceled(),"belt fitting reached the world block");
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void bareBeltCannotSkipSocketWithDirectRefinery(GameTestHelper h){
        var bench=new ProjectTableGameTests.Bench(h);var p=bench.p;
        var belt=new ItemStack(BeltContent.BELT.get());
        p.setItemInHand(InteractionHand.OFF_HAND,belt);p.setShiftKeyDown(true);
        bench.table.installModule(new ItemStack(ToolmakingContent.MODULE.get()));
        var donor=new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get());
        var before=belt.copy();
        useOnBench(bench,donor);
        h.assertTrue(ItemStack.matches(belt,before)&&donor.getCount()==1&&!Copperline.has(p,"toolmaking/belt_workshop"),
                "Toolmaking bypassed payment for a direct refinery");
        var parts=new ItemStack(FoldstoneContent.FITTING.get(),2);
        useOnBench(bench,parts);useOnBench(bench,parts);
        h.assertTrue(parts.getCount()==1&&BeltWorkshop.hasSocket(BeltContent.read(belt))
                &&Copperline.has(p,"toolmaking/belt_socket"),"hand fitting charged zero or twice");
        useOnBench(bench,donor);
        h.assertTrue(donor.isEmpty()&&BeltWorkshop.hasRefinery(BeltContent.read(belt))
                &&Copperline.has(p,"toolmaking/belt_workshop")&&!Copperline.has(p,FoldstoneContent.DISCOVERY)
                &&h.getLevel().getBlockEntity(bench.at)==bench.table,"the direct refinery lost its donor or paid a sift");
        p.setShiftKeyDown(false);h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void oldWorkshopsCarryTheirSocketThroughUpgradeAndRecovery(GameTestHelper h){
        var p=new ProjectTableGameTests.Bench(h).p;
        for(boolean refinery:new boolean[]{false,true}){
            var belt=belt(p);
            var donor=refinery?AdvancedWorksContent.REFINERY_ITEM.get():ProjectTableContent.ITEM.get();
            h.assertTrue(BeltWorkshop.fit(belt,new ItemStack(donor),p)==1,"legacy workshop fixture failed");
            stock(p,belt,new ItemStack(Items.IRON_INGOT,29));
            CustomData.update(DataComponents.CUSTOM_DATA,belt,data->data.remove(BeltWorkshop.SOCKET));
            var before=belt.copy();
            h.assertTrue(BeltWorkshop.hasSocket(BeltContent.read(belt))
                    &&BeltWorkshop.fit(belt,new ItemStack(FoldstoneContent.FITTING.get()),p)==0&&ItemStack.matches(belt,before),
                    "legacy workshop lost entitlement or a refused payment changed its tags");
            if(!refinery)h.assertTrue(BeltWorkshop.fit(belt,new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()),p)==1,
                    "legacy table needed a second fitting to upgrade");
            var work=BeltWorkshop.live(p,belt);
            BeltWorkshop.flushForRemoval(p,belt);BeltWorkshop.retireAfterRemoval(p,belt);
            var restored=ItemStack.parse(p.registryAccess(),belt.save(p.registryAccess())).orElseThrow();
            p.setItemInHand(InteractionHand.OFF_HAND,restored);
            h.assertTrue(BeltContent.read(restored).getBoolean(BeltWorkshop.SOCKET)
                    &&BeltWorkshop.live(p,restored).table().countItem(Items.IRON_INGOT)==29
                    &&!work.accessible(p)&&p.getInventory().countItem(FoldstoneContent.FITTING.get())==0,
                    "legacy upgrade or belt swap lost stock, kept a stale session or refunded a fitting");
        }
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void equipmentFitsAnEarlyTableAndRechecksTheRefineryGate(GameTestHelper h){
        var bench=new ProjectTableGameTests.Bench(h);var player=bench.p;var belt=belt(player);
        belt.set(DataComponents.CUSTOM_NAME,Component.literal("Prospector's workshop"));
        stock(player,belt,new ItemStack(Items.COPPER_INGOT,37));
        player.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
        var original=belt.copy();var menu=equipment(bench);
        menu.getSlot(ToolmakingMenu.TOOL).set(belt);
        menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(ProjectTableContent.ITEM.get(),2));
        h.assertTrue(menu.status()==ToolmakingMenu.BELT_FIT&&!menu.preview().isEmpty()
                &&ItemStack.matches(original,menu.getSlot(ToolmakingMenu.TOOL).getItem()),"early table fitting was gated or mutated its preview source");
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,player);
        var fitted=menu.getCarried();menu.setCarried(ItemStack.EMPTY);
        h.assertTrue(BeltWorkshop.hasTable(BeltContent.read(fitted))&&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==1
                &&BeltContent.pages(BeltContent.read(fitted))==2&&fitted.getHoverName().equals(original.getHoverName())
                &&BeltContent.identify(fitted).equals(BeltContent.identify(original)),"table pickup lost identity, capacity or donor payment");
        menu.getSlot(ToolmakingMenu.TOOL).set(fitted);
        menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get(),2));
        h.assertTrue(menu.status()==ToolmakingMenu.NEEDS_MODULE&&menu.preview().isEmpty(),"plain Equipment fitted a refinery");
        bench.table.installModule(new ItemStack(ToolmakingContent.MODULE.get()));menu.broadcastChanges();
        h.assertTrue(!menu.preview().isEmpty(),"Toolmaking did not unlock the belt refinery");
        bench.table.resetMachine(player);
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,player);
        h.assertTrue(menu.getCarried().isEmpty()&&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==2,
                "removing Toolmaking left a payable stale refinery preview");
        bench.table.installModule(new ItemStack(ToolmakingContent.MODULE.get()));menu.broadcastChanges();
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,player);
        fitted=menu.getCarried();
        h.assertTrue(BeltWorkshop.hasRefinery(BeltContent.read(fitted))&&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==1
                &&BeltContent.storage(BeltContent.read(fitted),player.registryAccess()).typeCount(Items.COPPER_INGOT)==37,
                "refinery pickup lost belt stock or charged the wrong donor count");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void rightClickBeltFittingWinsOverWorldRefineryConversionAndHonorsGate(GameTestHelper h){
        var bench=new ProjectTableGameTests.Bench(h);var player=bench.p;var belt=belt(player);
        BeltWorkshop.fit(belt,new ItemStack(ProjectTableContent.ITEM.get()),player);
        var donor=new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get());
        player.setItemInHand(InteractionHand.MAIN_HAND,donor);player.setShiftKeyDown(true);
        var hit=new BlockHitResult(Vec3.atCenterOf(bench.at),Direction.UP,bench.at,false);
        var denied=new PlayerInteractEvent.RightClickBlock(player,InteractionHand.MAIN_HAND,bench.at,hit);
        NeoForge.EVENT_BUS.post(denied);
        h.assertTrue(denied.isCanceled()&&!donor.isEmpty()&&!BeltWorkshop.hasRefinery(BeltContent.read(belt))
                &&h.getLevel().getBlockEntity(bench.at)==bench.table,"offhand belt bypassed the Toolmaking gate or converted its source station");
        bench.table.installModule(new ItemStack(ToolmakingContent.MODULE.get()));
        var allowed=new PlayerInteractEvent.RightClickBlock(player,InteractionHand.MAIN_HAND,bench.at,hit);
        NeoForge.EVENT_BUS.post(allowed);
        h.assertTrue(allowed.isCanceled()&&donor.isEmpty()&&BeltWorkshop.hasRefinery(BeltContent.read(belt))
                &&h.getLevel().getBlockEntity(bench.at)==bench.table,"right-click did not fit exactly one refinery into the belt");
        player.setShiftKeyDown(false);h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void pinnedPortableCraftingSharesExternalBeltStockAndSavesOnce(GameTestHelper h){
        var bench=new ProjectTableGameTests.Bench(h);var player=bench.p;var belt=belt(player);
        BeltWorkshop.fit(belt,new ItemStack(ProjectTableContent.ITEM.get()),player);
        var work=BeltWorkshop.live(player,belt);var table=work.table();
        table.setItem(0,new ItemStack(Items.OAK_PLANKS));table.setItem(3,new ItemStack(Items.OAK_PLANKS));table.setPinned(true);
        table.removeItem(0,1);table.removeItem(3,1);table.setChanged();
        var menu=new ProjectTableMenu(9,player.getInventory(),table);player.containerMenu=menu;menu.broadcastChanges();
        h.assertTrue(menu.getSlot(0).getItem().isEmpty(),"empty pinned plan fabricated a free result");
        stock(player,belt,new ItemStack(Items.OAK_PLANKS,8));menu.broadcastChanges();
        h.assertTrue(menu.getSlot(0).getItem().is(Items.STICK),"external gathering did not refresh the pinned portable preview");
        menu.clicked(0,0,ClickType.PICKUP,player);
        h.assertTrue(menu.getCarried().is(Items.STICK)&&menu.getCarried().getCount()==4
                &&BeltContent.storage(BeltContent.read(belt),player.registryAccess()).typeCount(Items.OAK_PLANKS)==6,
                "portable native craft did not consume exactly two shared planks");
        var saved=BeltContent.read(belt);
        h.assertTrue(!saved.getCompound("BeltTable").contains("TableDrawerGroups"),"table metadata duplicated the belt's counted inventory");
        var restored=ItemStack.parse(player.registryAccess(),belt.save(player.registryAccess())).orElseThrow();
        player.setItemInHand(InteractionHand.OFF_HAND,restored);
        h.assertTrue(!menu.stillValid(player),"replacing the actual belt stack left the old menu valid");
        var reopened=BeltWorkshop.live(player,restored);
        h.assertTrue(reopened.table().isPinned()&&reopened.table().countItem(Items.OAK_PLANKS)==6,
                "pinned grid or paid remaining stock changed during item round trip");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void packedTableStockAndLateBeltPagesSurviveRefineryUpgrade(GameTestHelper h){
        var bench=new ProjectTableGameTests.Bench(h);var player=bench.p;var belt=belt(player);
        stock(player,belt,new ItemStack(Items.IRON_INGOT,31));
        var donorTable=new ProjectTableEntity(BlockPos.ZERO,ProjectTableContent.BLOCK.get().defaultBlockState());
        donorTable.setLevel(h.getLevel());donorTable.installDrawer(false);
        donorTable.setItem(0,new ItemStack(Items.OAK_LOG));donorTable.setPinned(true);
        donorTable.depositDrawer(-1,new ItemStack(Items.IRON_INGOT,9),false);
        donorTable.depositDrawer(ProjectTableEntity.GRID+30,new ItemStack(Items.DIAMOND,3),false);
        donorTable.practice.craft(new ItemStack(Items.TORCH),128,null);
        var donor=new ItemStack(ProjectTableContent.ITEM.get());donorTable.saveToItem(donor,player.registryAccess());
        h.assertTrue(BeltWorkshop.fit(belt,donor,player)==1,"packed table could not join the belt");
        var work=BeltWorkshop.live(player,belt);
        h.assertTrue(work.table().drawerSlots()==81&&work.table().countItem(Items.IRON_INGOT)==40
                &&work.table().countItem(Items.DIAMOND)==3&&work.table().isPinned(),"paid stock, late addresses or page capacity were lost");
        h.assertTrue(BeltWorkshop.fit(belt,new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()),player)==1,
                "shared late-page stock blocked an otherwise valid refinery upgrade");
        work=BeltWorkshop.live(player,belt);
        h.assertTrue(work.refinery()!=null&&work.table().drawerSlots()==81&&work.table().countItem(Items.DIAMOND)==3
                &&work.table().countItem(Items.IRON_INGOT)==40&&work.table().getItem(0).is(Items.OAK_LOG)
                &&work.table().isPinned(),"refinery conversion lost the paid portable table");
        BeltWorkshop.forget(player);
        h.assertTrue(BeltWorkshop.live(player,belt).table().practice.xp(StationPractice.Trade.MINING)==128,
                "packed table lost Mining XP after belt fitting, refinery conversion and reload");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void fullyExpandedBeltStillAcceptsCraftingWithoutDiscardingPaidPages(GameTestHelper h){
        var bench=new ProjectTableGameTests.Bench(h);var player=bench.p;var belt=belt(player);
        for(int n=1;n<ProjectTableEntity.maxPages();n++)BeltContent.install(belt,new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
        stock(player,belt,new ItemStack(Items.DIAMOND,17));
        var before=belt.copy();
        var packed=new ProjectTableEntity(BlockPos.ZERO,ProjectTableContent.BLOCK.get().defaultBlockState());
        packed.setLevel(h.getLevel());packed.installDrawer(false);
        var donor=new ItemStack(ProjectTableContent.ITEM.get());packed.saveToItem(donor,player.registryAccess());
        h.assertTrue(BeltWorkshop.fit(belt,donor,player)==0&&ItemStack.matches(before,belt),
                "over-capacity paid drawer fitting was silently discarded or changed the original belt");
        h.assertTrue(BeltWorkshop.fit(belt,new ItemStack(ProjectTableContent.ITEM.get()),player)==1,
                "a fully expanded belt could not gain the plain table's crafting capability");
        var table=BeltWorkshop.live(player,belt).table();
        h.assertTrue(table.drawerSlots()==ProjectTableEntity.maxPages()*ProjectTableEntity.PAGE&&table.countItem(Items.DIAMOND)==17,
                "adding crafting changed the existing full belt's capacity or supplies");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void fluidButtonsConserveBucketsAndPortableStorageRejectsItself(GameTestHelper h){
        var bench=new ProjectTableGameTests.Bench(h);var player=bench.p;var belt=belt(player);
        BeltWorkshop.fit(belt,new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()),player);
        var menu=menu(player,belt);var work=BeltWorkshop.live(player,belt);
        menu.setCarried(new ItemStack(Items.WATER_BUCKET));
        h.assertTrue(menu.clickMenuButton(player,BeltMenu.TRANSFER_FLUID)&&menu.getCarried().is(Items.BUCKET)
                &&work.refinery().water.getFluidAmount()==1000,"water bucket did not fill the real reservoir exactly once");
        menu.setCarried(new ItemStack(Items.LAVA_BUCKET));
        h.assertTrue(menu.clickMenuButton(player,BeltMenu.TRANSFER_FLUID)&&menu.getCarried().is(Items.BUCKET)
                &&work.refinery().lava.getFluidAmount()==1000,"lava bucket did not preserve its empty container");
        h.assertTrue(menu.clickMenuButton(player,BeltMenu.TRANSFER_FLUID)&&menu.getCarried().is(Items.WATER_BUCKET)
                &&work.refinery().water.isEmpty(),"empty bucket did not drain the actual stored fluid");
        var table=work.table();
        h.assertTrue(!table.canPlaceItem(0,belt)&&!table.depositDrawer(-1,belt,false).isEmpty()
                &&!table.canPlaceItem(ProjectTableEntity.GRID,belt),"portable workshop accepted a nested Work Belt");
        var packed=new ItemStack(ProjectTableContent.ITEM.get());
        bench.table.depositDrawer(-1,new ItemStack(Items.DIAMOND),false);
        bench.table.saveToItem(packed,player.registryAccess());
        h.assertTrue(!table.depositDrawer(-1,packed,false).isEmpty(),"portable shared drawer accepted nested block storage");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=380)
    public static void refineryNeedsRunPowerAndWornBeltBeforeProcessing(GameTestHelper h){
        var bench=new ProjectTableGameTests.Bench(h);var player=bench.p;var belt=belt(player);
        BeltWorkshop.fit(belt,new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()),player);
        var work=BeltWorkshop.live(player,belt);var plant=work.refinery();
        plant.water.fill(new FluidStack(Fluids.WATER,1000),FluidAction.EXECUTE);
        plant.lava.fill(new FluidStack(Fluids.LAVA,1000),FluidAction.EXECUTE);
        plant.cobbleEnabled=false;plant.deepslateEnabled=false;plant.refiningEnabled=false;plant.setChanged();
        plant.trayIn.setStackInSlot(0,new ItemStack(Items.KELP));
        h.startSequence().thenExecuteFor(20,()->BeltWorkshop.tick(player)).thenExecute(()->{
            h.assertTrue(plant.trayOut.getStackInSlot(0).isEmpty()&&plant.operatingRpm()==0,"paused belt refinery processed for free");
            work.toggleRunning();
        }).thenExecuteFor(20,()->BeltWorkshop.tick(player)).thenExecute(()->{
            h.assertTrue(plant.trayOut.getStackInSlot(0).isEmpty()&&plant.operatingRpm()==0,"running refinery bypassed the paid engine rack");
            plant.installEngine(new ItemStack(WaterMillContent.INDUSTRIAL_HEAVY.get()));
        }).thenExecuteFor(320,()->BeltWorkshop.tick(player)).thenExecute(()->{
            h.assertTrue(plant.trayOut.getStackInSlot(0).is(Items.DRIED_KELP),"powered worn refinery did not finish the ordinary smelting recipe");
            var before=BeltContent.read(belt);
            player.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
            BeltWorkshop.tick(player);
            h.assertTrue(before.equals(BeltContent.read(belt)),"unequipped belt kept processing");
            player.setItemInHand(InteractionHand.OFF_HAND,belt);
            BeltWorkshop.forget(player);
            var reopened=BeltWorkshop.live(player,belt);
            h.assertTrue(reopened.refinery().trayOut.getStackInSlot(0).is(Items.DRIED_KELP)
                    &&reopened.refinery().engines.count(3)==1&&reopened.running(),"refinery results, fitted engine or Run setting failed item reload");
        }).thenSucceed();
    }
}
