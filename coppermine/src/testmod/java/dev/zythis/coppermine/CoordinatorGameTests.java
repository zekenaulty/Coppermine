package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static dev.zythis.coppermine.AdvancedWorksGameTests.item;
import static dev.zythis.coppermine.AdvancedWorksGameTests.put;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class CoordinatorGameTests {
    static AdvancedRefineryEntity station(GameTestHelper helper) {
        var at=helper.absolutePos(new BlockPos(4,3,4));
        helper.getLevel().setBlockAndUpdate(at,AdvancedWorksContent.REFINERY.get().defaultBlockState());
        var station=(AdvancedRefineryEntity)helper.getLevel().getBlockEntity(at);
        station.cobbleEnabled=station.deepslateEnabled=station.refiningEnabled=false;
        helper.assertTrue(station.table().installModule(new ItemStack(CoordinatorContent.MODULE.get())), "module rejected");
        return station;
    }
    private static AssemblyGolemEntity assembly(GameTestHelper h, ProjectTableEntity table, Direction face) {
        var at=table.getBlockPos().relative(face.getOpposite());
        h.getLevel().setBlockAndUpdate(at,GolemContent.ASSEMBLY_GOLEM.get().defaultBlockState()
            .setValue(AbstractMechanicalGolemBlock.FACING,face));
        RollCrusherGameTests.motor(h.getLevel(),at.relative(face.getOpposite()),face,256);
        return (AssemblyGolemEntity)h.getLevel().getBlockEntity(at);
    }
    @GameTest(template="test_room",timeoutTicks=600)
    public static void largeQueueSurvivesReloadAndSchedulesPastSatisfiedRows(GameTestHelper h){
        var refinery=station(h);var t=refinery.table();var l=h.getLevel();
        var sheet=new ItemStack(item("create:iron_sheet"));
        var id=WorkshopCoordinator.variants(l,sheet).stream().filter(r->r.getPath().startsWith("pressing/")).findFirst().orElseThrow();
        put(t,"create:iron_sheet",1);put(t,"minecraft:iron_ingot",1);
        h.assertTrue(t.coordinator().limit()==WorkshopCoordinator.BASE
            &&RefineryComponents.install(t,null,new ItemStack(CoordinatorContent.LEDGER.get(),3),true)==3
            &&t.coordinator().limit()==WorkshopCoordinator.LIMIT,"three ledgers did not fill the book to its limit");
        for(int i=1;i<=64;i++)
            h.assertTrue(t.coordinator().add(l,sheet,id,true,i==64?2:1,0)==i,"order rejected "+i);
        h.assertTrue(t.coordinator().add(l,sheet,id,true,3,0)==0,"over capacity");
        t.coordinator().pause(32,true);
        t.loadCustomOnly(t.saveCustomOnly(l.registryAccess()),l.registryAccess());
        var rows=t.coordinator().orders(refinery);
        h.assertTrue(rows.size()==64&&rows.get(31).paused()&&rows.getLast().id()==64,"lost order state");
        AdvancedWorksGameTests.golem(h,t,false,Direction.NORTH);
        h.succeedWhen(()->h.assertTrue(t.countItem(sheet.getItem())==2&&t.countItem(Items.IRON_INGOT)==0,"last order starved"));
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void orderLedgersGrowTheBookWithoutAddingWorkersAndShrinkWithoutLosingOrders(GameTestHelper h){
        var refinery=station(h);var t=refinery.table();var l=h.getLevel();var book=t.coordinator();
        var sheet=new ItemStack(item("create:iron_sheet"));
        var id=WorkshopCoordinator.variants(l,sheet).stream().filter(r->r.getPath().startsWith("pressing/")).findFirst().orElseThrow();
        // A Coordinator alone holds 16 orders and names the ledger when full.
        for(int i=1;i<=WorkshopCoordinator.BASE;i++)h.assertTrue(book.add(l,sheet,id,true,1,0)>0,"base order rejected "+i);
        h.assertTrue(book.add(l,sheet,id,true,1,0)==0&&book.capacityBlock().contains("Order Ledger"),"base book took a 17th order or gave no ledger hint");
        // Ledgers need an Advanced Refinery that already has its Coordinator.
        var ledger=new ItemStack(CoordinatorContent.LEDGER.get());
        var tablePos=h.absolutePos(new BlockPos(1,3,1));
        l.setBlockAndUpdate(tablePos,ProjectTableContent.BLOCK.get().defaultBlockState());
        var plain=(ProjectTableEntity)l.getBlockEntity(tablePos);
        h.assertTrue(plain.installModule(new ItemStack(CoordinatorContent.MODULE.get()))&&!RefineryComponents.checkInstall(plain,ledger).allowed()
            &&plain.coordinator().limit()==WorkshopCoordinator.BASE,"plain Project Table accepted a ledger");
        var barePos=h.absolutePos(new BlockPos(1,3,4));
        l.setBlockAndUpdate(barePos,AdvancedWorksContent.REFINERY.get().defaultBlockState());
        var bare=(AdvancedRefineryEntity)l.getBlockEntity(barePos);
        h.assertTrue(!RefineryComponents.checkInstall(bare.table(),ledger).allowed(),"ledger fitted without a coordinator");
        // Three fit, a fourth is refused, and the crew limit is unchanged.
        int crew=refinery.maxActiveWorkers();
        h.assertTrue(RefineryComponents.install(t,null,new ItemStack(CoordinatorContent.LEDGER.get(),4),true)==3
            &&book.limit()==WorkshopCoordinator.LIMIT&&refinery.maxActiveWorkers()==crew,"ledgers set the wrong capacity or added workers");
        h.assertTrue(!RefineryComponents.checkInstall(t,ledger).allowed(),"fourth ledger accepted");
        h.assertTrue(RefineryComponents.ejectBlockReason(t,RefineryComponents.ComponentId.COORDINATOR_MODULE)!=null,"coordinator ejectable under ledgers");
        for(int i=WorkshopCoordinator.BASE+1;i<=40;i++)h.assertTrue(book.add(l,sheet,id,true,1,0)>0,"ledger order rejected "+i);
        // Shrinking keeps every order, refuses new ones and still allows edits and pauses.
        h.assertTrue(!RefineryComponents.eject(t,null,RefineryComponents.ComponentId.ORDER_LEDGER).isEmpty()
            &&!RefineryComponents.eject(t,null,RefineryComponents.ComponentId.ORDER_LEDGER).isEmpty(),"ledger eject refused");
        h.assertTrue(book.limit()==32&&book.size()==40&&book.add(l,sheet,id,true,1,0)==0&&!book.capacityBlock().isEmpty(),
            "shrunk book lost orders or took more");
        h.assertTrue(book.edit(l,1,sheet,id,true,5,0)&&book.pause(2,true),"over-capacity book refused edits");
        // Reloading the station and packing the refinery keep the ledger and every order.
        t.loadCustomOnly(t.saveCustomOnly(l.registryAccess()),l.registryAccess());
        h.assertTrue(t.orderLedgers()==1&&book.size()==40&&book.limit()==32&&book.orders(refinery).get(1).paused(),"reload lost ledgers or orders");
        var packed=new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get());
        packed.applyComponents(refinery.collectComponents());
        var copyPos=h.absolutePos(new BlockPos(6,3,4));
        l.setBlockAndUpdate(copyPos,AdvancedWorksContent.REFINERY.get().defaultBlockState());
        var copy=(AdvancedRefineryEntity)l.getBlockEntity(copyPos);
        copy.applyComponentsFromItemStack(packed);
        h.assertTrue(copy.table().orderLedgers()==1&&copy.table().coordinator().size()==40&&copy.table().coordinator().limit()==32,
            "packed refinery lost ledgers or orders");
        // Finishing or removing orders reopens the book.
        for(long n=1;n<=9;n++)h.assertTrue(book.remove(n),"remove failed "+n);
        h.assertTrue(book.size()==31&&book.add(l,sheet,id,true,1,0)>0&&book.full(),"book did not reopen under capacity");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void beltRefineryFitsOrderLedgersAfterItsCoordinator(GameTestHelper h){
        var work=BeltGolemGameTests.workshop(h);var p=work.player();var belt=work.belt();
        var ledger=new ItemStack(CoordinatorContent.LEDGER.get());
        h.assertTrue(BeltWorkshop.fit(belt,ledger.copy(),p)==0,"belt took a ledger before its coordinator");
        h.assertTrue(BeltWorkshop.fit(belt,new ItemStack(CoordinatorContent.MODULE.get()),p)==1,"coordinator refused");
        h.assertTrue(BeltWorkshop.live(p,belt).table().coordinator().limit()==WorkshopCoordinator.BASE,"belt coordinator base");
        h.assertTrue(BeltWorkshop.fit(belt,ledger.copy(),p)==1,"belt refinery refused a ledger");
        var live=BeltWorkshop.live(p,belt);
        h.assertTrue(live.table().orderLedgers()==1&&live.table().coordinator().limit()==WorkshopCoordinator.BASE+WorkshopCoordinator.PER_LEDGER,
            "belt book did not grow");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=1200,attempts=3,requiredSuccesses=3)
    public static void stationOrderSplitsSheetCogAndFinalAssemblyAcrossThreeWorkers(GameTestHelper h) {
        var refinery=station(h); var table=refinery.table();
        var press=AdvancedWorksGameTests.golem(h,table,false,Direction.NORTH);
        var artisan=ArtisanGolemGameTests.artisan(h,table,Direction.SOUTH);
        var assembler=assembly(h,table,Direction.WEST);
        put(table,"minecraft:iron_ingot",1); put(table,"create:shaft",1); put(table,"minecraft:oak_planks",1);
        long id=table.coordinator().add(h.getLevel(),new ItemStack(Items.NAUTILUS_SHELL),
            Copperline.id("test/coordinated_shell"),true,1,0);
        h.assertTrue(id>0,"sequenced order rejected");
        h.succeedWhen(()->{
            h.assertTrue(table.countItem(Items.NAUTILUS_SHELL)==1,"waiting for crew: "+table.coordinator().orders(refinery));
            h.assertTrue(press.batches()>0 && artisan.batches()>0 && assembler.batchesCompleted()==1,
                "native jobs did not run on all three specialists: "+press.batches()+"/"+artisan.batches()+"/"+assembler.batchesCompleted()
                    +" · "+table.coordinator().workers(refinery));
            h.assertTrue(table.countItem(Items.IRON_INGOT)==0 && table.countItem(item("create:shaft"))==0
                && table.countItem(Items.OAK_PLANKS)==0,"recipe inputs were not paid");
        });
    }
    @GameTest(template="test_room",timeoutTicks=600)
    public static void personalAndStationPressOrdersShareRationsAndResume(GameTestHelper h) {
        var refinery=station(h); var t=refinery.table();
        var personal=AdvancedWorksGameTests.golem(h,t,false,Direction.NORTH);
        AdvancedWorksGameTests.golem(h,t,false,Direction.SOUTH);
        var sheet=item("create:iron_sheet");
        personal.select(new ItemStack(item("create:copper_sheet")),null);
        personal.configureProduction(new ProductionSettings(ProductionPolicy.KEEP_STOCK,1));
        t.setReserveStacks(new ItemStack(Items.IRON_INGOT),1);
        put(t,"minecraft:iron_ingot",64); put(t,"minecraft:iron_ingot",1); put(t,"minecraft:copper_ingot",3);
        var id=WorkshopCoordinator.variants(h.getLevel(),new ItemStack(sheet)).stream()
            .filter(r->r.getPath().startsWith("pressing/")).findFirst().orElseThrow();
        h.assertTrue(t.coordinator().add(h.getLevel(),new ItemStack(sheet),id,true,3,0)>0,"no sheet order");
        h.runAfterDelay(170,()->{
            h.assertTrue(t.countItem(sheet)==1 && t.countItem(Items.IRON_INGOT)==64,"coordinator spent protected iron or starved");
            h.assertTrue(t.countItem(item("create:copper_sheet"))==1 && t.countItem(Items.COPPER_INGOT)==2,
                "personal stock target was displaced or overproduced");
            t.tryWithdrawMatching(s->s.is(item("create:copper_sheet")),1);
            put(t,"minecraft:iron_ingot",3);
        });
        h.runAfterDelay(380,()->{
            h.assertTrue(t.countItem(sheet)==3 && t.countItem(Items.IRON_INGOT)==65,"keep target or reserve violated on refill");
            h.assertTrue(t.countItem(item("create:copper_sheet"))==1 && t.countItem(Items.COPPER_INGOT)==1,
                "personal stock did not replenish alongside the station order");
            h.succeed();
        });
    }
    @GameTest(template="test_room",timeoutTicks=300)
    public static void stationAndPersonalPressShareTheSameMissingSheet(GameTestHelper h) {
        var refinery=station(h);
        var table=refinery.table();
        var personal=AdvancedWorksGameTests.golem(h,table,false,Direction.NORTH);
        var available=AdvancedWorksGameTests.golem(h,table,false,Direction.SOUTH);
        var sheet=new ItemStack(item("create:iron_sheet"));
        var recipe=WorkshopCoordinator.variants(h.getLevel(),sheet).stream()
            .filter(r->r.getPath().startsWith("pressing/")).findFirst().orElseThrow();
        personal.select(sheet,recipe);
        personal.configureProduction(new ProductionSettings(ProductionPolicy.KEEP_STOCK,1));
        h.assertTrue(table.coordinator().add(h.getLevel(),sheet,recipe,true,1,0)>0,"station order rejected");
        put(table,"minecraft:iron_ingot",8);
        h.runAfterDelay(110,()->{
            h.assertTrue(table.countItem(sheet.getItem())==1 && table.countItem(Items.IRON_INGOT)==7
                && personal.batches()+available.batches()==1,"two order sources used the same deficit");
            table.tryWithdrawMatching(s->s.is(sheet.getItem()),1);
        });
        h.runAfterDelay(230,()->{
            h.assertTrue(table.countItem(sheet.getItem())==1 && table.countItem(Items.IRON_INGOT)==6
                && personal.batches()+available.batches()==2,"refill was missed or counted twice");
            h.succeed();
        });
    }
    @GameTest(template="test_room")
    public static void orderIdentityAndPauseTravelFromPackedTableToRefinery(GameTestHelper h) {
        var level=h.getLevel();var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));
        var player=CopperlineGameTests.actor(level,new GameProfile(UUID.randomUUID(),"Foreman"));
        var at=t.getBlockPos();
        player.setPos(at.getX()+.5,at.getY(),at.getZ()+1.5);
        var hit=new BlockHitResult(Vec3.atCenterOf(at),Direction.UP,at,false);
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(CoordinatorContent.MODULE.get()));
        player.gameMode.useItemOn(player,level,player.getMainHandItem(),InteractionHand.MAIN_HAND,hit);
        h.assertTrue(t.hasModule(StationModule.COORDINATOR) && player.getMainHandItem().isEmpty(),"survival installation failed");
        var sample=new ItemStack(item("create:cogwheel"));
        var recipe=ResourceLocation.parse("create:crafting/kinetics/cogwheel");
        long id=t.coordinator().add(level,sample,recipe,true,91,0);
        h.assertTrue(id>0 && t.coordinator().pause(id,true),"failed to create paused order");
        var packed=net.minecraft.world.level.block.Block.getDrops(t.getBlockState(),level,at,t,player,new ItemStack(Items.IRON_PICKAXE))
            .stream().filter(stack->stack.is(ProjectTableContent.BLOCK.get().asItem())).findFirst().orElseThrow();
        level.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(at.below(),Blocks.STONE.defaultBlockState());
        player.setShiftKeyDown(false);
        player.setItemInHand(InteractionHand.MAIN_HAND,packed);
        var support=new BlockHitResult(Vec3.atCenterOf(at.below()).add(0,.5,0),Direction.UP,at.below(),false);
        player.gameMode.useItemOn(player,level,packed,InteractionHand.MAIN_HAND,support);
        t=(ProjectTableEntity)level.getBlockEntity(at);
        h.assertTrue(t!=null && t.coordinator().orders(t).size()==1,"placement lost the packed order");
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()));
        player.gameMode.useItemOn(player,level,player.getMainHandItem(),InteractionHand.MAIN_HAND,hit);
        var refinery=(AdvancedRefineryEntity)level.getBlockEntity(at);
        var queue=refinery.table().coordinator();
        var order=queue.orders(refinery).getFirst();
        h.assertTrue(refinery.table().hasModule(StationModule.COORDINATOR) && order.id()==id && order.paused()
            && order.keepStock() && order.quantity()==91 && order.recipe().equals(recipe),"lost order during relocation or integration");
        h.assertTrue(queue.remove(id) && queue.orders(refinery).isEmpty(),"relocated order cannot be removed");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=500)
    public static void unloadedPaidWorkerReservesOnlyItsFiniteOrderAfterReload(GameTestHelper h){
        var station=station(h);var t=station.table();var q=t.coordinator();
        var l=h.getLevel();var regs=l.registryAccess();
        var sheet=new ItemStack(item("create:iron_sheet"));
        var id=WorkshopCoordinator.variants(l,sheet).stream().filter(r->r.getPath().startsWith("pressing/")).findFirst().orElseThrow();
        put(t,"minecraft:iron_ingot",4);
        long first=q.add(l,sheet,id,false,1,0,true);
        long second=q.add(l,sheet,id,false,1,0,true);
        h.assertTrue(first>0 && second>first,"finite orders rejected");
        var rows=t.saveCustomOnly(regs).getCompound("Coordinator").getList("Orders",10);
        var paid=WorkshopCoordinator.Job.read(rows.getCompound(0),regs);
        var fresh=WorkshopCoordinator.Job.read(rows.getCompound(1),regs);

        // Preserve a paid but absent press without unloading any GameTest chunks.
        var away=UUID.randomUUID();var far=t.getBlockPos().east(2048);
        h.assertTrue(!l.isLoaded(far) && t.acquireWorkerLease(away,far,"press")==GolemWorkstation.LeaseResult.ACQUIRED,
                "missing off-chunk lease");
        t.rememberPaidOutput(away,java.util.Map.of(ResourceLocation.parse("create:iron_sheet"),1L),paid);
        var data=t.saveCustomOnly(regs);
        var legacy=data.copy();
        var lease=legacy.getList("GolemLeases",10).getCompound(0);
        lease.remove("PaidOrder");lease.remove("PaidVersion");
        t.loadCustomOnly(legacy,regs);
        h.assertTrue(!q.valid(paid),"legacy promise ignored");
        t.loadCustomOnly(data,regs);
        h.assertTrue(!q.valid(paid) && q.valid(fresh),"wrong order reserved after reload");

        var press=AdvancedWorksGameTests.golem(h,t,false,Direction.NORTH);
        h.startSequence().thenWaitUntil(()->h.assertTrue(q.size()==1 && t.countItem(sheet.getItem())==1,
                "new order failed to deliver: "+press.status())).thenIdle(50).thenExecute(()->{
            h.assertTrue(q.orders(station).getFirst().id()==first && t.countItem(Items.IRON_INGOT)==3 && press.batches()==1,
                    "second press paid the reserved order");
            t.releaseWorkerLease(away);
            h.assertTrue(t.depositDrawer(-1,sheet.copy(),false).isEmpty(),"original delivery refused");
            q.delivered(paid,java.util.List.of(sheet));
            h.assertTrue(q.size()==0 && t.countItem(sheet.getItem())==2 && !l.isLoaded(far),"original delivery failed");
        }).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=500)
    public static void removingOrderAndMovingPaidWorkerKeepsExactlyOneResult(GameTestHelper h) {
        var station=station(h); var table=station.table();
        var worker=AdvancedWorksGameTests.golem(h,table,false,Direction.NORTH);
        var pos=worker.getBlockPos();var state=worker.getBlockState();
        put(table,"minecraft:iron_ingot",2);
        for(int i=1;i<table.drawerSlots();i++) {
            var book=new ItemStack(Items.BOOK);
            book.set(DataComponents.CUSTOM_NAME,Component.literal("Drawer "+i));
            h.assertTrue(table.depositDrawer(-1,book,false).isEmpty(),"could not fill fixture");
        }
        var product=new ItemStack(item("create:iron_sheet"));
        var recipe=WorkshopCoordinator.variants(h.getLevel(),product).stream()
            .filter(r->r.getPath().startsWith("pressing/")).findFirst().orElseThrow();
        var queue=table.coordinator();
        long id=queue.add(h.getLevel(),product,recipe,true,1,0);
        int[] stage={0};long[] since={0};
        h.onEachTick(()->{
            var press=(ProcessGolemEntity)h.getLevel().getBlockEntity(pos);
            if(stage[0]==0 && press.dispatchPaid()) {
                h.assertTrue(queue.pause(id,true) && queue.remove(id),"cannot remove paid order");
                var packed=new ItemStack(ProcessGolemContent.PRESS.get());packed.applyComponents(press.collectComponents());
                h.getLevel().setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
                h.getLevel().setBlockAndUpdate(pos,state);
                ((ProcessGolemEntity)h.getLevel().getBlockEntity(pos)).applyComponentsFromItemStack(packed);
                stage[0]=1;since[0]=h.getTick();
            } else if(stage[0]==1 && h.getTick()-since[0]>90) {
                h.assertTrue(press.dispatchPaid() && press.batches()==0 && table.countItem(Items.IRON_INGOT)==1,
                    "paid output lost before space was available: "+press.status());
                int slot=ProjectTableEntity.GRID;
                int end=slot+table.drawerSlots();
                while(slot<end && !table.drawerPreview(slot).is(Items.BOOK))slot++;
                h.assertTrue(slot<end,"no book found to free drawer capacity");
                table.withdrawDrawer(slot,1,false);
                stage[0]=2;since[0]=h.getTick();
            } else if(stage[0]==2 && h.getTick()-since[0]>70) {
                h.assertTrue(press.batches()==1 && !press.dispatchPaid() && table.countItem(product.getItem())==1
                    && table.countItem(Items.IRON_INGOT)==1,"removed order lost, repeated or spent its charge twice");
                h.succeed();
            }
        });
    }
}
