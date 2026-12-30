package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.press.MechanicalPressBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.ConduitDomain.ITEM;
import static net.minecraft.core.Direction.*;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class WorkshopPressSupplyGameTests {
    private static final ResourceLocation LEDGER = Copperline.id("order_ledger");

    private static final class Line {
        final GameTestHelper h;
        final ServerLevel level;
        final ProjectTableEntity table;
        final ArtisanGolemEntity angus;
        final ServerPlayer player;
        final BlockPos source;
        final DepotBlockEntity depot;
        final MechanicalPressBlockEntity press;
        final CopperlineConduitEntity pull, push;
        final ItemStack ledger = new ItemStack(CoordinatorContent.LEDGER.get());

        Line(GameTestHelper h) { this(h,true); }
        Line(GameTestHelper h, boolean ledgerInputs) {
            this.h=h;
            level=h.getLevel();
            table=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));
            angus=ArtisanGolemGameTests.artisan(h,table,SOUTH);
            player=VillageBoardGameTests.viewer(level,"Maker");
            player.setPos(Vec3.atCenterOf(angus.getBlockPos()));
            source=table.getBlockPos().east(); // diagonal, in direct reach
            level.setBlockAndUpdate(source, AllBlocks.DEPOT.getDefaultState());
            depot=(DepotBlockEntity)level.getBlockEntity(source);
            level.setBlockAndUpdate(source.above(2),AllBlocks.MECHANICAL_PRESS.getDefaultState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING,EAST));
            press=(MechanicalPressBlockEntity)level.getBlockEntity(source.above(2));
            pull=pipe(source.south());
            push=pipe(table.getBlockPos().south());
            var from=pull.port(ITEM,NORTH);
            from.extract=true;
            from.extractFilter.items[0]=AllItems.BRASS_SHEET.asStack();
            push.port(ITEM,NORTH).insert=true;
            pull.portsChanged();
            push.portsChanged();
            if (!ledgerInputs) return;
            put(table,new ItemStack(Items.BOOK));
            put(table,AllItems.ELECTRON_TUBE.asStack());
            put(table,AllItems.PRECISION_MECHANISM.asStack());
        }

        CopperlineConduitEntity pipe(BlockPos pos) {
            level.setBlockAndUpdate(pos,SolarThermalContent.CONDUIT.get().defaultBlockState());
            return (CopperlineConduitEntity) level.getBlockEntity(pos);
        }

        void personal(ItemStack target) {
            angus.commission(player);
            angus.select(target,null);
            angus.configureProduction(ProductionSettings.NEW_ORDER);
        }
        void put(ProjectTableEntity where, ItemStack stack) {
            h.assertTrue(where.depositDrawer(-1,stack,false).isEmpty(),"stage "+stack);
        }
        void feed() {
            h.assertTrue(depot.getHeldItem().isEmpty(),"occupied Depot");
            depot.setHeldItem(AllItems.BRASS_INGOT.asStack());
        }
        void power() { RollCrusherGameTests.motor(level,source.above(2).east(),WEST,32); }
        ArtisanGolemMenu menu() {
            var menu=new ArtisanGolemMenu(7,player.getInventory(),angus);
            player.containerMenu=menu;
            return menu;
        }
        int sheets() { return table.countItem(AllItems.BRASS_SHEET.get()); }
        String trace() {
            return "tick="+h.getTick()+" rpm="+press.getSpeed()+" depot="+depot.getHeldItem()
                    +" table="+table.countItem(AllItems.BRASS_INGOT.get())+"/"+sheets()+"/"+table.countItem(ledger.getItem())
                    +" buffer="+angus.buffer().countItem(AllItems.BRASS_INGOT.get())+"/"+angus.buffer().countItem(AllItems.BRASS_SHEET.get())
                    +" fetched="+angus.fetched()+" prepared="+angus.subCrafts()+" pending="+angus.pendingUnits(ledger)
                    +" batches="+angus.batches()+" "+angus.status();
        }
        void intact() {
            h.assertTrue(table.countItem(Items.BOOK)==1 && table.countItem(AllItems.ELECTRON_TUBE.get())==1
                    && table.countItem(AllItems.PRECISION_MECHANISM.get())==1 && angus.fetched()==0
                    && angus.pendingUnits(ledger)==0 && table.countItem(ledger.getItem())==0,trace());
        }
        void waiting(String why) {
            intact();
            h.assertTrue(angus.status().contains(why) && angus.subCrafts()==0 && angus.remainingCrafts()==1
                    && sheets()==0 && table.countItem(AllItems.BRASS_INGOT.get())==0,trace());
            LogUtils.getLogger().info("Press supply {}",trace());
        }
        void finished(long prepared, int spare) {
            h.assertTrue(angus.fetched()==0 && angus.subCrafts()==prepared && angus.batches()==1
                    && angus.pendingUnits(ledger)==0 && angus.remainingCrafts()==0
                    && table.countItem(ledger.getItem())==1 && sheets()==spare
                    && table.countItem(AllItems.BRASS_INGOT.get())==0 && table.countItem(Items.BOOK)==0
                    && table.countItem(AllItems.ELECTRON_TUBE.get())==0 && table.countItem(AllItems.PRECISION_MECHANISM.get())==0
                    && level.getEntitiesOfClass(ItemEntity.class,new AABB(table.getBlockPos()).inflate(2)).isEmpty(),trace());
            LogUtils.getLogger().info("Press supply {}",trace());
        }
    }

    @GameTest(template="test_room",batch="press_supply",timeoutTicks=680)
    public static void artisanWaitsForTwoActualPressStrokes(GameTestHelper h) {
        var l=new Line(h);
        l.personal(l.ledger);
        int[] strokes={0};
        h.startSequence().thenExecuteAfter(30,()->{
            l.waiting("Press stopped");
            l.feed();
        }).thenExecuteAfter(80,()->{
            l.waiting("Press stopped");
            h.assertTrue(AllItems.BRASS_INGOT.isIn(l.depot.getHeldItem()),l.trace());
            l.power();
        }).thenExecuteFor(180,()->{
            if(l.press.pressingBehaviour.running && AllItems.BRASS_INGOT.isIn(l.depot.getHeldItem())) strokes[0]++;
            l.intact();
        }).thenExecute(()->{
            l.intact();
            h.assertTrue(strokes[0]>0 && l.depot.getHeldItem().isEmpty() && l.sheets()==1
                    && l.angus.status().contains("1 Brass Sheet"),l.trace());
            LogUtils.getLogger().info("First stroke {} {}",strokes[0],l.trace());
            strokes[0]=0;
            l.feed();
        }).thenExecuteFor(180,()->{
            if(l.press.pressingBehaviour.running && AllItems.BRASS_INGOT.isIn(l.depot.getHeldItem())) strokes[0]++;
            h.assertTrue(l.angus.fetched()==0 && l.table.countItem(AllItems.BRASS_INGOT.get())==0,l.trace());
        }).thenExecuteAfter(60,()->{
            h.assertTrue(strokes[0]>0 && l.depot.getHeldItem().isEmpty() && l.angus.buffer().isEmpty(),l.trace());
            LogUtils.getLogger().info("Second stroke {}",strokes[0]);
            l.finished(0,0);
        }).thenSucceed();
    }

    @GameTest(template="test_room",batch="press_supply",timeoutTicks=480)
    public static void artisanMakesSheetsOnlyFromOfferedBufferAndKeepsLateOutput(GameTestHelper h) {
        var l=new Line(h);
        l.personal(l.ledger);
        l.feed();
        l.put(l.angus.buffer(),AllItems.BRASS_INGOT.asStack(2));
        h.startSequence().thenExecuteAfter(45,()->{
            l.waiting("Press stopped");
            var menu=l.menu();
            h.assertTrue(menu.canMakeHere() && menu.clickMenuButton(l.player,ArtisanGolemMenu.MAKE_HERE),l.trace());
        }).thenExecuteAfter(160,()->{
            l.finished(2,0);
            h.assertTrue(l.angus.buffer().isEmpty() && AllItems.BRASS_INGOT.isIn(l.depot.getHeldItem()),l.trace());
            l.power();
        }).thenExecuteAfter(210,()->{
            l.finished(2,1);
            h.assertTrue(l.angus.buffer().isEmpty() && l.depot.getHeldItem().isEmpty(),l.trace());
        }).thenSucceed();
    }

    @GameTest(template="test_room",batch="press_supply",timeoutTicks=320)
    public static void artisanChecksFiltersChannelsAndSharedDestination(GameTestHelper h) {
        var l=new Line(h);
        l.personal(l.ledger);
        l.feed();
        var from=l.pull.port(ITEM,NORTH);
        var to=l.push.port(ITEM,NORTH);
        to.insertChannel=1;
        l.push.portsChanged();
        h.startSequence().thenExecuteAfter(35,()->{
            l.waiting("channels");
            to.insertChannel=0;
            to.insertFilter.items[0]=new ItemStack(Items.APPLE);
            l.push.portsChanged();
        }).thenExecuteAfter(30,()->{
            l.waiting("table filter");
            to.insertFilter.items[0]=ItemStack.EMPTY;
            from.extractFilter.items[0]=new ItemStack(Items.APPLE);
            l.pull.portsChanged();
        }).thenExecuteAfter(30,()->{
            l.waiting("extract filter");
            from.extractFilter.items[0]=AllItems.BRASS_INGOT.asStack();
            from.extractFilter.deny=true;
            l.pull.portsChanged();
            l.level.setBlockAndUpdate(l.table.getBlockPos().south(2),Blocks.CHEST.defaultBlockState());
            l.push.port(ITEM,SOUTH).insert=true;
            l.push.portsChanged();
        }).thenExecuteAfter(35,()->{
            l.waiting("shared");
            var menu=l.menu();
            h.assertTrue(!menu.canMakeHere() && !menu.clickMenuButton(l.player,ArtisanGolemMenu.MAKE_HERE)
                    && AllItems.BRASS_INGOT.isIn(l.depot.getHeldItem()),l.trace());
            l.push.port(ITEM,SOUTH).insert=false;
            l.push.portsChanged();
            var other=l.pipe(l.source.east());
            other.port(ITEM,WEST).extract=true;
            other.portsChanged();
        }).thenExecuteAfter(30,()->{
            l.waiting("shared Depot");
            l.level.removeBlock(l.source.east(),false);
            from.control=ConduitPort.Control.NEVER;
            l.pull.portsChanged();
        }).thenExecuteAfter(30,()->{
            l.waiting("extraction off");
            from.control=ConduitPort.Control.ALWAYS;
            l.pull.portsChanged();
        }).thenExecuteAfter(30,()->l.waiting("Press stopped")).thenSucceed();
    }

    @GameTest(template="test_room",batch="press_supply",timeoutTicks=300)
    public static void filterWithoutPressStillAllowsIndependentWork(GameTestHelper h) {
        var l=new Line(h);
        l.level.removeBlock(l.source.above(2),false);
        l.personal(l.ledger);
        l.put(l.table,AllItems.BRASS_INGOT.asStack(2));
        h.runAfterDelay(240,()->{
            l.finished(2,0);
            h.succeed();
        });
    }

    @GameTest(template="test_room",batch="artisan_supply",timeoutTicks=300)
    public static void dedicatedIronOutletDoesNotClaimBrassForTheLedger(GameTestHelper h) {
        var l=new Line(h);
        l.pull.port(ITEM,NORTH).extractFilter.items[0]=AllItems.IRON_SHEET.asStack();
        l.pull.portsChanged();
        l.personal(l.ledger);
        l.put(l.table,AllItems.BRASS_INGOT.asStack(2));
        h.runAfterDelay(240,()->{
            l.finished(2,0);
            h.assertTrue(l.depot.getHeldItem().isEmpty() && !l.menu().canMakeHere(),l.trace());
            h.succeed();
        });
    }

    @GameTest(template="test_room",batch="press_supply",timeoutTicks=300)
    public static void explicitPressingLeavesAnotherLinesDepotAlone(GameTestHelper h) {
        var l=new Line(h);
        l.level.removeBlock(l.push.getBlockPos(),false);
        l.level.setBlockAndUpdate(l.source.south(2),Blocks.BARREL.defaultBlockState());
        l.pull.port(ITEM,SOUTH).insert=true;
        l.pull.portsChanged();
        l.feed();
        l.personal(AllItems.BRASS_SHEET.asStack());
        h.startSequence().thenExecuteAfter(80,()->{
            h.assertTrue(l.angus.fetched()==0 && l.sheets()==0 && AllItems.BRASS_INGOT.isIn(l.depot.getHeldItem()),l.trace());
            l.put(l.table,AllItems.BRASS_INGOT.asStack());
        }).thenExecuteAfter(110,()->{
            h.assertTrue(l.angus.fetched()==0 && l.sheets()==1 && l.angus.batches()==1
                    && l.table.countItem(AllItems.BRASS_INGOT.get())==0 && AllItems.BRASS_INGOT.isIn(l.depot.getHeldItem()),l.trace());
        }).thenSucceed();
    }

    @GameTest(template="test_room",batch="press_supply",timeoutTicks=420)
    public static void overrideChecksReserveOrderAndArrivalBeforeDebit(GameTestHelper h) {
        var l=new Line(h);
        var raw=AllItems.BRASS_INGOT.asStack();
        l.put(l.angus.buffer(),raw.copyWithCount(2));
        l.put(l.table,raw.copyWithCount(2));
        l.personal(l.ledger);
        h.assertTrue(l.angus.buffer().setReserveStacks(raw,1),"protect buffer");
        ArtisanGolemMenu[] stale={null};
        h.startSequence().thenExecuteAfter(45,()->{
            l.intact();
            stale[0]=l.menu();
            h.assertTrue(stale[0].canMakeHere() && !stale[0].clickMenuButton(l.player,ArtisanGolemMenu.MAKE_HERE),l.trace());
            l.angus.configureProduction(ProductionSettings.NEW_ORDER);
        }).thenExecuteAfter(45,()->{
            l.intact();
            h.assertTrue(l.angus.buffer().setReserveStacks(raw,0),"unprotect buffer");
            h.assertTrue(!stale[0].clickMenuButton(l.player,ArtisanGolemMenu.MAKE_HERE),"old menu accepted for replacement order");
            h.assertTrue(l.menu().clickMenuButton(l.player,ArtisanGolemMenu.MAKE_HERE),l.trace());
        }).thenWaitUntil(()->h.assertTrue(AllItems.BRASS_SHEET.isIn(l.angus.preparing()),l.trace()))
          .thenExecute(()->l.put(l.table,AllItems.BRASS_SHEET.asStack(2))) // staged arrival during preparation
          .thenExecuteAfter(140,()->{
              h.assertTrue(l.angus.buffer().countItem(raw.getItem())==2 && l.table.countItem(raw.getItem())==2
                      && l.angus.fetched()==0 && l.angus.subCrafts()==0 && l.angus.batches()==1
                      && l.table.countItem(l.ledger.getItem())==1 && l.sheets()==0 && l.angus.preparing().isEmpty(),l.trace());
          }).thenSucceed();
    }

    @GameTest(template="test_room",batch="press_supply",timeoutTicks=540)
    public static void stationSkipsStoppedSupplierAndWorksElsewhere(GameTestHelper h) {
        var l=new Line(h);
        var table=l.table;
        h.assertTrue(table.installModule(new ItemStack(CoordinatorContent.MODULE.get())),"Coordinator");
        var orders=table.coordinator();
        h.assertTrue(orders.add(l.level,l.ledger,LEDGER,true,1,0)>0,"Ledger");
        h.assertTrue(orders.add(l.level,new ItemStack(Items.CRAFTING_TABLE),
                ResourceLocation.withDefaultNamespace("crafting_table"),true,1,0)>0,"Crafting Table");
        l.put(table,new ItemStack(Items.OAK_PLANKS,4));
        l.put(table,AllItems.BRASS_INGOT.asStack(2));
        l.feed();
        h.startSequence().thenExecuteAfter(220,()->{
            l.intact();
            var row=orders.orders(table).getFirst();
            h.assertTrue(row.status().contains("Press stopped") && row.pending()==0 && table.countItem(Items.CRAFTING_TABLE)==1
                    && table.countItem(Items.OAK_PLANKS)==0 && table.countItem(AllItems.BRASS_INGOT.get())==2
                    && !l.menu().canMakeHere() && l.sheets()==0 && l.angus.subCrafts()==0,row+" "+l.trace());
            l.put(table,AllItems.BRASS_SHEET.asStack(2)); // staged delivery; physical strokes covered above
        }).thenExecuteAfter(200,()->{
            h.assertTrue(table.countItem(l.ledger.getItem())==1 && l.sheets()==0 && l.angus.fetched()==0
                    && table.countItem(Items.CRAFTING_TABLE)==1 && table.countItem(AllItems.BRASS_INGOT.get())==2
                    && AllItems.BRASS_INGOT.isIn(l.depot.getHeldItem()) && l.angus.batches()==2,l.trace());
        }).thenSucceed();
    }

    @GameTest(template="test_room",batch="artisan_supply",timeoutTicks=400)
    public static void aMoldWaitsForAnIronSheetFromTheSamePressRoute(GameTestHelper h) {
        var l=new Line(h,false);
        l.pull.port(ITEM,NORTH).extractFilter.items[0]=AllItems.IRON_SHEET.asStack();
        l.pull.portsChanged();
        l.put(l.table,new ItemStack(Items.BRICK,4));
        l.put(l.table,new ItemStack(Items.SAND,4));
        l.put(l.table,new ItemStack(Items.IRON_INGOT));
        l.depot.setHeldItem(new ItemStack(Items.IRON_INGOT));
        l.personal(new ItemStack(FoundryContent.MOLD.get()));
        h.startSequence().thenExecuteAfter(70,()->{
            h.assertTrue(l.angus.status().contains("Iron Sheet") && l.angus.status().contains("Press stopped")
                    && l.depot.getHeldItem().is(Items.IRON_INGOT) && l.table.countItem(Items.IRON_INGOT)==1
                    && l.table.countItem(FoundryContent.MOLD.get())==0,l.trace());
            l.power();
        }).thenExecuteAfter(220,()->{
            h.assertTrue(l.table.countItem(FoundryContent.MOLD.get())==1 && l.angus.batches()==1
                    && l.table.countItem(Items.SAND)==0 && l.table.countItem(Items.BRICK)==0
                    && l.table.countItem(Items.IRON_INGOT)==1 && l.table.countItem(AllItems.IRON_SHEET.get())==0
                    && l.depot.getHeldItem().isEmpty() && l.angus.fetched()==0 && l.angus.subCrafts()==0,l.trace());
        }).thenSucceed();
    }
}
