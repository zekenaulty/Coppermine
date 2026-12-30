package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.saw.SawBlockEntity;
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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.ConduitDomain.ITEM;
import static net.minecraft.core.Direction.*;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ArtisanSupplyLineGameTests {
    private static final ResourceLocation CASING = ResourceLocation.parse("create:item_application/andesite_casing_from_log");

    /** Stage a real automatic sawmill, one conduit, a powered Artisan and exactly one alloy. */
    private static final class Mill {
        final GameTestHelper h;
        final ServerLevel level;
        final WorkshopStreetGameTests.Line line;
        final SawBlockEntity saw;
        final DepotBlockEntity depot;
        final CopperlineConduitEntity route;
        final ProjectTableEntity table;
        final ArtisanGolemEntity angus;
        final ServerPlayer player;
        final ItemStack stripped = new ItemStack(Items.STRIPPED_OAK_LOG);
        final ItemStack log = new ItemStack(Items.OAK_LOG);
        final ItemStack casing = AllBlocks.ANDESITE_CASING.asStack();

        Mill(GameTestHelper h) {
            this.h = h;
            level = h.getLevel();
            var lot = WorkshopLot.of(VillageBlueprint.SAWMILL, h.absolutePos(new BlockPos(11,1,7)), SOUTH);
            line = WorkshopStreetGameTests.install(h, lot, VillageBlueprint.SAWMILL,
                    VillageBlueprint.DEPOT.reward.get(), Items.STRIPPED_OAK_LOG);
            saw = (SawBlockEntity)level.getBlockEntity(lot.local(1,1,2));
            depot = (DepotBlockEntity)level.getBlockEntity(lot.local(1,1,3));
            var pipe = line.goods().getBlockPos().south();
            var target = pipe.south();
            for (var pos : new BlockPos[]{pipe, target, target.east(), target.east(2)})
                h.assertTrue(level.isEmptyBlock(pos), "fixture would replace a building part");
            level.setBlockAndUpdate(pipe, SolarThermalContent.CONDUIT.get().defaultBlockState());
            route = (CopperlineConduitEntity)level.getBlockEntity(pipe);
            route.port(ITEM,NORTH).extract = true;
            route.port(ITEM,SOUTH).insert = true;
            route.portsChanged();
            level.setBlockAndUpdate(target, ProjectTableContent.BLOCK.get().defaultBlockState());
            table = (ProjectTableEntity)level.getBlockEntity(target);
            angus = ArtisanGolemGameTests.artisan(h, table, WEST);
            angus.tool.setStackInSlot(0, new ItemStack(Items.IRON_AXE));
            put(table, AllItems.ANDESITE_ALLOY.asStack());
            player = VillageBoardGameTests.viewer(level, "Builder");
            player.setPos(Vec3.atCenterOf(angus.getBlockPos()));
            line.in().policy.redstone = ExtractionPolicy.Redstone.WITH_SIGNAL;
            line.supply().setItem(0, log.copy());
        }

        void put(ProjectTableEntity store, ItemStack item) {
            h.assertTrue(store.depositDrawer(-1, item.copy(), false).isEmpty(), "stage " + item);
        }
        void personal() {
            angus.commission(player);
            angus.select(casing, null);
            angus.configureProduction(ProductionSettings.NEW_ORDER);
        }
        ArtisanGolemMenu menu() {
            var menu = new ArtisanGolemMenu(7, player.getInventory(), angus);
            player.containerMenu = menu;
            return menu;
        }
        void feed() { line.in().policy.redstone = ExtractionPolicy.Redstone.ALWAYS; }
        int wear() { return angus.fittedTool().getDamageValue(); }
        long raw() { return table.countItem(Items.OAK_LOG); }
        long logs() { return table.countItem(Items.STRIPPED_OAK_LOG); }
        long casings() { return table.countItem(casing.getItem()); }
        long alloy() { return table.countItem(AllItems.ANDESITE_ALLOY.get()); }
        String trace() {
            return "tick=" + h.getTick() + " rpm=" + saw.getSpeed() + " feed=" + line.supply().countItem(Items.OAK_LOG)
                + " depot=" + depot.getHeldItem() + " barrel=" + line.goods().countItem(Items.STRIPPED_OAK_LOG)
                + " raw/stripped/alloy/casing=" + raw() + "/" + logs() + "/" + alloy() + "/" + casings()
                + " axe=" + wear() + " prepared=" + angus.subCrafts() + " fetched=" + angus.fetched()
                + " pending=" + angus.pendingUnits(casing) + " batches=" + angus.batches() + " " + angus.status();
        }
        void waiting(String why) {
            h.assertTrue(angus.status().contains(why) && raw()==1 && logs()==0 && alloy()==1 && casings()==0
                    && wear()==0 && angus.fetched()==0 && angus.subCrafts()==0 && angus.pendingUnits(casing)==0, trace());
            LogUtils.getLogger().info("Workshop supply {}", trace());
        }
        void settled(int raw, int late, int prepared) {
            h.assertTrue(casings()==1 && raw()==raw && logs()==late && alloy()==0 && angus.batches()==1
                    && angus.pendingUnits(casing)==0 && angus.fetched()==0 && angus.subCrafts()==prepared
                    && angus.fittedTool().is(Items.IRON_AXE) && wear()==prepared && angus.buffer().isEmpty()
                    && line.supply().isEmpty() && line.goods().isEmpty() && depot.getHeldItem().isEmpty()
                    && line.in().buffered()==0 && line.out().buffered()==0 && saw.inventory.isEmpty()
                    && level.getEntitiesOfClass(ItemEntity.class,new AABB(table.getBlockPos()).minmax(new AABB(line.supply().getBlockPos())).inflate(2)).isEmpty(),trace());
            LogUtils.getLogger().info("Workshop supply {}", trace());
        }
    }

    @GameTest(template="works_lot", batch="artisan_supply", timeoutTicks=720)
    public static void casingWaitsForTheSawAcrossBothBuffers(GameTestHelper h) {
        var m = new Mill(h);
        m.put(m.table,m.log);
        m.personal();
        h.startSequence().thenExecuteAfter(80,()->{
            m.waiting("Feed funnel paused");
            h.assertTrue(m.angus.status().contains("Stripped Oak Log") && Math.abs(m.saw.getSpeed())==8
                    && m.line.supply().countItem(Items.OAK_LOG)==1, m.trace());
            m.feed();
        }).thenWaitUntil(()->h.assertTrue(!m.saw.inventory.isEmpty() && m.angus.status().contains("Saw cutting"),m.trace()))
          .thenExecute(()->{
              m.waiting("Saw cutting");
              m.line.out().policy.redstone = ExtractionPolicy.Redstone.WITH_SIGNAL;
          }).thenWaitUntil(()->h.assertTrue(m.depot.getHeldItem().is(Items.STRIPPED_OAK_LOG),m.trace()))
          .thenExecuteAfter(30,()->{
              m.waiting("Output funnel paused");
              h.assertTrue(m.line.supply().isEmpty() && m.depot.getHeldItem().getCount()==1,m.trace());
              m.route.port(ITEM,NORTH).control = ConduitPort.Control.NEVER;
              m.route.portsChanged();
              m.line.out().policy.redstone = ExtractionPolicy.Redstone.ALWAYS;
          }).thenExecuteAfter(70,()->{
              m.waiting("extraction off");
              h.assertTrue(m.line.goods().countItem(Items.STRIPPED_OAK_LOG)==1, m.trace());
              m.route.port(ITEM,NORTH).control = ConduitPort.Control.ALWAYS;
              m.route.portsChanged();
          }).thenExecuteAfter(160,()->m.settled(1,0,0)).thenSucceed();
    }

    @GameTest(template="works_lot", batch="artisan_supply", timeoutTicks=560)
    public static void localOverrideNeedsSpareStockAndKeepsTheLateCut(GameTestHelper h) {
        var m = new Mill(h);
        m.put(m.table,m.log);
        m.put(m.angus.buffer(),m.log);
        m.personal();
        h.assertTrue(m.angus.buffer().setReserveStacks(m.log,1),"reserve spare");
        h.startSequence().thenExecuteAfter(50,()->{
            m.waiting("Feed funnel paused");
            var menu=m.menu();
            h.assertTrue(menu.canMakeHere() && !menu.clickMenuButton(m.player,ArtisanGolemMenu.MAKE_HERE),m.trace());
        }).thenExecuteAfter(40,()->{
            m.waiting("Feed funnel paused");
            h.assertTrue(m.angus.buffer().setReserveStacks(m.log,0),"release spare");
            m.angus.tool.setStackInSlot(0,ItemStack.EMPTY);
            m.put(m.table,new ItemStack(Items.IRON_AXE));
            h.assertTrue(!m.menu().clickMenuButton(m.player,ArtisanGolemMenu.MAKE_HERE),"borrowed a shared tool");
            m.angus.tool.setStackInSlot(0,new ItemStack(Items.IRON_AXE));
            h.assertTrue(m.menu().clickMenuButton(m.player,ArtisanGolemMenu.MAKE_HERE),m.trace());
        }).thenExecuteAfter(120,()->{
            h.assertTrue(m.casings()==1 && m.alloy()==0 && m.wear()==1 && m.raw()==1 && m.angus.buffer().isEmpty()
                    && m.line.supply().countItem(Items.OAK_LOG)==1 && m.table.countItem(Items.IRON_AXE)==1,m.trace());
            m.feed();
        }).thenExecuteAfter(240,()->m.settled(1,1,1)).thenSucceed();
    }

    @GameTest(template="works_lot", batch="artisan_supply", timeoutTicks=360)
    public static void anotherCutIsNotAStrippingSupplier(GameTestHelper h) {
        var m=new Mill(h);
        m.line.out().policy.ghosts[0]=new ItemStack(Items.OAK_PLANKS);
        m.put(m.table,m.log);
        m.personal();
        h.runAfterDelay(180,()->{
            h.assertTrue(m.casings()==1 && m.alloy()==0 && m.wear()==1 && m.raw()==0 && m.angus.subCrafts()==1
                    && m.line.supply().countItem(Items.OAK_LOG)==1 && m.angus.fetched()==0,m.trace());
            h.succeed();
        });
    }

    @GameTest(template="works_lot", batch="artisan_supply", timeoutTicks=400)
    public static void mismatchedOrSharedSawDoesNotGrantTakeover(GameTestHelper h) {
        var m=new Mill(h);
        m.put(m.table,m.log);
        m.put(m.angus.buffer(),m.log);
        m.personal();
        var to=m.route.port(ITEM,SOUTH);
        to.insertChannel=1;
        m.route.portsChanged();
        h.startSequence().thenExecuteAfter(50,()->{
            m.waiting("channels");
            to.insertChannel=0;
            to.insertFilter.items[0]=new ItemStack(Items.APPLE);
            m.route.portsChanged();
        }).thenExecuteAfter(40,()->{
            m.waiting("table filter");
            to.insertFilter.items[0]=ItemStack.EMPTY;
            m.level.setBlockAndUpdate(m.route.getBlockPos().west(),Blocks.BARREL.defaultBlockState());
            m.route.port(ITEM,WEST).insert=true;
            m.route.portsChanged();
        }).thenExecuteAfter(40,()->{
            m.waiting("shared");
            h.assertTrue(!m.menu().canMakeHere() && !m.menu().clickMenuButton(m.player,ArtisanGolemMenu.MAKE_HERE),m.trace());
            m.route.port(ITEM,WEST).insert=false;
            m.route.portsChanged();
            m.line.out().policy.ghosts[0]=new ItemStack(Items.OAK_PLANKS);
            m.line.out().policy.ghosts[1]=m.stripped.copy();
        }).thenExecuteAfter(40,()->{
            m.waiting("shared");
            h.assertTrue(!m.menu().canMakeHere() && m.angus.buffer().countItem(Items.OAK_LOG)==1,m.trace());
            m.line.out().policy.ghosts[0]=ItemStack.EMPTY;
            m.line.out().policy.ghosts[1]=ItemStack.EMPTY;
        }).thenExecuteAfter(40,()->{
            m.waiting("Set saw output filter");
            h.assertTrue(!m.menu().canMakeHere(),m.trace());
        }).thenSucceed();
    }

    @GameTest(template="works_lot", batch="artisan_supply", timeoutTicks=560)
    public static void coordinatorKeepsWorkingWhileTheSawmillIsPaused(GameTestHelper h) {
        var m = new Mill(h);
        m.put(m.table,m.log);
        m.put(m.table,new ItemStack(Items.OAK_PLANKS,4));
        var orders = m.table.coordinator();
        h.assertTrue(m.table.installModule(new ItemStack(CoordinatorContent.MODULE.get())),"Coordinator");
        h.assertTrue(orders.add(m.level,m.casing,CASING,true,1,0)>0,"casing order");
        h.assertTrue(orders.add(m.level,new ItemStack(Items.CRAFTING_TABLE),
                ResourceLocation.withDefaultNamespace("crafting_table"),true,1,0)>0,"unrelated order");
        h.startSequence().thenExecuteAfter(200,()->{
            var row=orders.orders(m.table).getFirst();
            h.assertTrue(row.status().contains("Feed funnel paused") && row.pending()==0
                    && m.table.countItem(Items.CRAFTING_TABLE)==1 && m.table.countItem(Items.OAK_PLANKS)==0
                    && m.casings()==0 && m.raw()==1 && m.wear()==0 && !m.menu().canMakeHere(),row+" "+m.trace());
            m.feed();
        }).thenExecuteAfter(260,()->{
            h.assertTrue(m.angus.batches()==2 && m.casings()==1 && m.raw()==1 && m.alloy()==0 && m.wear()==0
                    && m.table.countItem(Items.CRAFTING_TABLE)==1 && m.angus.subCrafts()==0 && m.angus.fetched()==0
                    && m.line.supply().isEmpty() && m.line.goods().isEmpty() && m.logs()==0,m.trace());
        }).thenSucceed();
    }

    @GameTest(template="works_lot", batch="artisan_supply", timeoutTicks=340)
    public static void equivalentDeliveredLogSavesBothToolAndBufferBeforePayment(GameTestHelper h) {
        var m = new Mill(h);
        m.put(m.angus.buffer(),m.log);
        m.personal();
        h.startSequence().thenExecuteAfter(45,()->{
            h.assertTrue(m.menu().clickMenuButton(m.player,ArtisanGolemMenu.MAKE_HERE),m.trace());
        }).thenWaitUntil(()->h.assertTrue(m.angus.preparing().is(Items.STRIPPED_OAK_LOG),m.trace()))
          .thenExecute(()->m.put(m.table,new ItemStack(Items.STRIPPED_BIRCH_LOG))) // staged equivalent during unpaid work
          .thenExecuteAfter(140,()->{
              h.assertTrue(m.casings()==1 && m.angus.batches()==1 && m.wear()==0 && m.angus.subCrafts()==0
                      && m.angus.buffer().countItem(Items.OAK_LOG)==1 && m.line.supply().countItem(Items.OAK_LOG)==1
                      && m.table.countItem(Items.STRIPPED_BIRCH_LOG)==0 && m.alloy()==0 && m.logs()==0,m.trace());
          }).thenSucceed();
    }

    @GameTest(template="works_lot", batch="artisan_supply", timeoutTicks=320)
    public static void explicitStrippingCannotBorrowTheSawsFeed(GameTestHelper h) {
        var m = new Mill(h);
        var pos=m.line.supply().getBlockPos().north().west();
        m.level.setBlockAndUpdate(pos,ProjectTableContent.BLOCK.get().defaultBlockState());
        var separate=(ProjectTableEntity)m.level.getBlockEntity(pos);
        var worker=ArtisanGolemGameTests.artisan(h,separate,WEST);
        worker.tool.setStackInSlot(0,new ItemStack(Items.IRON_AXE));
        worker.commission(m.player);
        worker.select(m.stripped,Copperline.id("strip/minecraft/stripped_oak_log"));
        worker.configureProduction(ProductionSettings.NEW_ORDER);
        h.startSequence().thenExecuteAfter(90,()->{
            h.assertTrue(worker.fetched()==0 && worker.batches()==0 && m.line.supply().countItem(Items.OAK_LOG)==1,
                    "took saw stock: "+worker.status());
            m.put(separate,m.log);
        }).thenExecuteAfter(120,()->{
            h.assertTrue(worker.batches()==1 && worker.fetched()==0 && worker.fittedTool().getDamageValue()==1
                    && separate.countItem(Items.STRIPPED_OAK_LOG)==1 && separate.countItem(Items.OAK_LOG)==0
                    && m.line.supply().countItem(Items.OAK_LOG)==1,worker.status());
        }).thenSucceed();
    }
}
