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

    /** Stage a real automatic sawmill, one conduit, a powered Artisan and the staged input for the chosen cut. */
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

        Mill(GameTestHelper h) { this(h, false); }

        Mill(GameTestHelper h, boolean planks) {
            this.h = h;
            level = h.getLevel();
            var lot = WorkshopLot.of(VillageBlueprint.SAWMILL, h.absolutePos(new BlockPos(11,1,7)), SOUTH);
            line = WorkshopStreetGameTests.install(h, lot, VillageBlueprint.SAWMILL,
                    VillageBlueprint.DEPOT.reward.get(), planks ? Items.OAK_PLANKS : Items.STRIPPED_OAK_LOG);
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
            if (!planks) put(table, AllItems.ANDESITE_ALLOY.asStack());
            player = VillageBoardGameTests.viewer(level, "Builder");
            player.setPos(Vec3.atCenterOf(angus.getBlockPos()));
            line.in().policy.redstone = ExtractionPolicy.Redstone.WITH_SIGNAL;
            line.supply().setItem(0, planks ? stripped.copy() : log.copy());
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

    private static final class Planks {
        final Mill m;
        final ItemStack board = new ItemStack(Items.OAK_PLANKS);
        final ItemStack chest = new ItemStack(Items.CHEST);
        final ItemStack slabs = new ItemStack(Items.OAK_SLAB);
        final ArtisanGolemEntity other;

        int reserved;

        Planks(GameTestHelper h, boolean twoChests) {
            m = new Mill(h, true);
            var pos = m.table.getBlockPos();
            h.assertTrue(m.level.isEmptyBlock(pos.west()) && m.level.isEmptyBlock(pos.west(2)), "second worker space");
            other = ArtisanGolemGameTests.artisan(h, m.table, EAST);
            order(m.angus, chest, "chest");
            if (twoChests) order(other, chest, "chest");
            else order(other, slabs, "oak_slab");
        }

        void protectStack() {
            reserved = board.getMaxStackSize();
            m.put(m.table, board.copyWithCount(reserved));
            m.h.assertTrue(m.table.setReserveStacks(board, 1), "protected stack");
        }

        void order(ArtisanGolemEntity worker, ItemStack item, String recipe) {
            worker.commission(m.player);
            worker.select(item, ResourceLocation.withDefaultNamespace(recipe));
            worker.configureProduction(ProductionSettings.NEW_ORDER);
        }

        void check(int free, int chests, int slabCount) {
            m.h.assertTrue(m.table.physicalSupply(board) == reserved + free && m.table.availableSupply(board) == free
                    && m.table.protectedUnits(board) == reserved && m.table.countItem(Items.CHEST) == chests
                    && m.table.countItem(Items.OAK_SLAB) == slabCount && m.angus.batches()+other.batches() == chests+slabCount/6
                    && m.angus.subCrafts() == 0 && other.subCrafts() == 0 && m.angus.fetched() == 0 && other.fetched() == 0
                    && m.angus.pendingUnits(chest) == 0 && other.pendingUnits(slabs) == 0 && other.pendingUnits(chest) == 0
                    && m.angus.buffer().isEmpty() && other.buffer().isEmpty() && m.wear() == 0, trace());
            LogUtils.getLogger().info("Plank {}", trace());
        }

        void settled(int free, int chests, int slabCount, int spareLogs) {
            check(free, chests, slabCount);
            m.h.assertTrue(m.angus.remainingCrafts() == 0 && other.remainingCrafts() == 0 && m.raw() == spareLogs
                    && m.logs() == 0 && m.line.supply().isEmpty() && m.line.goods().isEmpty()
                    && m.depot.getHeldItem().isEmpty() && m.saw.inventory.isEmpty()
                    && m.line.in().buffered() == 0 && m.line.out().buffered() == 0
                    && m.level.getEntitiesOfClass(ItemEntity.class,
                        new AABB(m.table.getBlockPos()).minmax(new AABB(m.line.supply().getBlockPos())).inflate(2)).isEmpty(), trace());
        }

        String trace() {
            return "tick="+m.h.getTick()+" feed="+m.line.supply().countItem(Items.STRIPPED_OAK_LOG)
                +" depot="+m.depot.getHeldItem()+" barrel="+m.line.goods().countItem(Items.OAK_PLANKS)
                +" drawer/free="+m.table.physicalSupply(board)+"/"+m.table.availableSupply(board)
                +" raw="+m.raw()+" chest/slabs="+m.table.countItem(Items.CHEST)+"/"+m.table.countItem(Items.OAK_SLAB)
                +" prepared="+m.angus.subCrafts()+"/"+other.subCrafts()+" fetched="+m.angus.fetched()+"/"+other.fetched()
                +" pending="+m.angus.pendingUnits(chest)+"/"+(other.pendingUnits(slabs)+other.pendingUnits(chest))
                +" "+m.angus.status()+" | "+other.status();
        }
    }

    @GameTest(template="works_lot", batch="plank_supply", timeoutTicks=520)
    public static void theSawmillFeedsBothOrdersWithoutIntervention(GameTestHelper h) {
        var p = new Planks(h, false);
        p.m.line.supply().setItem(0, p.m.stripped.copyWithCount(2));
        p.m.feed();
        h.startSequence().thenWaitUntil(() -> h.assertTrue(p.m.table.countItem(Items.CHEST)==1
                    && p.m.table.countItem(Items.OAK_SLAB)==6, p.trace()))
            .thenExecuteAfter(100, () -> p.settled(1, 1, 6, 0)).thenSucceed();
    }

    @GameTest(template="works_lot", batch="plank_supply", timeoutTicks=800)
    public static void aChestAndSlabsShareOnlyDeliveredPlanks(GameTestHelper h) {
        var p = new Planks(h, false);
        p.protectStack();
        var m = p.m;
        var from = m.route.port(ITEM, NORTH);
        h.startSequence().thenExecuteAfter(55, () -> {
            p.check(0, 0, 0);
            h.assertTrue(m.angus.status().contains("Need 8 Oak Planks") && p.other.status().contains("Need 3 Oak Planks")
                    && m.angus.status().contains("Feed funnel paused") && m.line.supply().countItem(Items.STRIPPED_OAK_LOG)==1, p.trace());
            m.line.out().policy.redstone = ExtractionPolicy.Redstone.WITH_SIGNAL;
            m.feed();
        }).thenWaitUntil(() -> h.assertTrue(m.depot.getHeldItem().is(Items.OAK_PLANKS)
                && m.depot.getHeldItem().getCount()==6, p.trace()))
          .thenExecuteAfter(25, () -> {
              p.check(0, 0, 0);
              h.assertTrue(m.angus.status().contains("Output funnel paused") && m.line.supply().isEmpty(), p.trace());
              // The barrel retains two. Only four can reach the table, three of which pay for six slabs.
              from.extractFilter.items[0] = p.board.copyWithCount(2);
              from.extractFilter.limit = true;
              m.route.portsChanged();
              m.line.out().policy.redstone = ExtractionPolicy.Redstone.ALWAYS;
          }).thenExecuteAfter(145, () -> {
              p.check(1, 0, 6);
              h.assertTrue(m.line.goods().countItem(Items.OAK_PLANKS)==2 && m.angus.status().contains("Need 7 Oak Planks")
                      && m.angus.status().contains("Barrel keeps 2"), p.trace());
              m.line.in().policy.redstone = ExtractionPolicy.Redstone.WITH_SIGNAL;
              from.extractFilter.limit = false;
              m.route.portsChanged();
          }).thenExecuteAfter(50, () -> {
              p.check(3, 0, 6);
              h.assertTrue(m.line.goods().isEmpty() && m.angus.status().contains("Need 5 Oak Planks"), p.trace());
              m.put(m.table, m.log.copyWithCount(2)); // enough to bypass the line on the previous implementation
              m.line.supply().setItem(0, m.stripped.copy());
          }).thenExecuteAfter(100, () -> {
              p.check(3, 0, 6);
              var menu = m.menu();
              h.assertTrue(m.raw()==2 && m.line.supply().countItem(Items.STRIPPED_OAK_LOG)==1
                      && m.angus.status().contains("Feed funnel paused") && !menu.canMakeHere()
                      && !menu.clickMenuButton(m.player, ArtisanGolemMenu.MAKE_HERE), p.trace());
              m.feed();
          }).thenWaitUntil(() -> h.assertTrue(m.table.countItem(Items.CHEST)==1, p.trace()))
          .thenExecuteAfter(115, () -> p.settled(1, 1, 6, 2)).thenSucceed();
    }

    @GameTest(template="works_lot", batch="plank_supply", timeoutTicks=800)
    public static void twoChestOrdersCannotSpendTheSameCut(GameTestHelper h) {
        var p = new Planks(h, true);
        p.protectStack();
        var m = p.m;
        m.put(m.table, m.log.copyWithCount(2));
        m.line.supply().setItem(0, m.stripped.copyWithCount(2));
        m.feed();
        h.startSequence().thenWaitUntil(() -> h.assertTrue(m.table.countItem(Items.CHEST)==1, p.trace()))
            .thenExecuteAfter(120, () -> {
                // No priority assumption. Only one order can pay from the twelve planks.
                p.check(4, 1, 0);
                var waiting = m.angus.remainingCrafts()==1 ? m.angus : p.other;
                h.assertTrue(m.line.supply().isEmpty() && m.line.goods().isEmpty() && m.raw()==2
                        && m.angus.remainingCrafts()+p.other.remainingCrafts()==1
                        && waiting.status().contains("Need 4 Oak Planks"), p.trace());
                m.line.supply().setItem(0, m.stripped.copy());
            }).thenWaitUntil(() -> h.assertTrue(m.table.countItem(Items.CHEST)==2, p.trace()))
            .thenExecuteAfter(90, () -> p.settled(2, 2, 0, 2)).thenSucceed();
    }

    @GameTest(template="works_lot", batch="plank_supply", timeoutTicks=640)
    public static void aStationCountsOneAdmittedPlankAndWaitsForTheRest(GameTestHelper h) {
        var m = new Mill(h, true);
        var orders = m.table.coordinator();
        h.assertTrue(m.table.installModule(new ItemStack(CoordinatorContent.MODULE.get())), "Coordinator");
        h.assertTrue(orders.add(m.level, new ItemStack(Items.CRAFTING_TABLE),
                ResourceLocation.withDefaultNamespace("crafting_table"), true, 1, 0)>0, "Crafting Table order");
        m.put(m.table, m.log);
        var filter = m.route.port(ITEM, SOUTH).insertFilter;
        filter.items[0] = new ItemStack(Items.OAK_PLANKS);
        filter.limit = true;
        m.route.portsChanged();
        h.startSequence().thenExecuteAfter(80, () -> {
            var row = orders.orders(m.table).getFirst();
            h.assertTrue(row.status().contains("Need 4 Oak Planks") && row.status().contains("Feed funnel paused")
                    && row.pending()==0 && m.raw()==1 && m.angus.batches()==0, row+" "+m.trace());
            m.feed();
        }).thenExecuteAfter(230, () -> {
            var row = orders.orders(m.table).getFirst();
            h.assertTrue(row.status().contains("Need 3 Oak Planks") && row.status().contains("table filter")
                    && row.pending()==0 && m.raw()==1 && m.angus.batches()==0
                    && m.table.countItem(Items.OAK_PLANKS)==1 && m.line.goods().countItem(Items.OAK_PLANKS)==5
                    && m.table.countItem(Items.CRAFTING_TABLE)==0 && !m.menu().canMakeHere(), row+" "+m.trace());
            filter.limit = false;
            m.route.portsChanged();
        }).thenExecuteAfter(165, () -> {
            h.assertTrue(m.table.countItem(Items.CRAFTING_TABLE)==1 && m.table.countItem(Items.OAK_PLANKS)==2
                    && m.raw()==1 && m.angus.batches()==1 && m.angus.subCrafts()==0 && m.angus.fetched()==0
                    && m.line.supply().isEmpty() && m.line.goods().isEmpty() && m.angus.buffer().isEmpty()
                    && orders.orders(m.table).getFirst().pending()==0, m.trace());
        }).thenSucceed();
    }

    @GameTest(template="works_lot", batch="plank_supply", timeoutTicks=620)
    public static void aPlankFilterNeitherPromisesACutNorAuthorizesAnOverride(GameTestHelper h) {
        var m = new Mill(h, true);
        m.put(m.table, m.log.copyWithCount(2));
        m.angus.commission(m.player);
        m.angus.select(new ItemStack(Items.CHEST), null);
        m.angus.configureProduction(ProductionSettings.NEW_ORDER);
        m.line.in().policy.ghosts[0] = m.log.copy(); // raw oak is a different cut
        h.startSequence().thenExecuteAfter(60, () -> {
            h.assertTrue(m.angus.status().contains("Check saw recipe or feed") && m.raw()==2
                    && !m.menu().canMakeHere() && m.angus.subCrafts()==0, m.trace());
            m.line.in().policy.ghosts[0] = m.stripped.copy();
            m.level.setBlockAndUpdate(m.route.getBlockPos().west(), Blocks.BARREL.defaultBlockState());
            m.route.port(ITEM, WEST).insert = true;
            m.route.portsChanged();
        }).thenExecuteAfter(55, () -> {
            h.assertTrue(m.angus.status().contains("shared route") && !m.menu().canMakeHere()
                    && m.raw()==2 && m.angus.subCrafts()==0 && m.angus.fetched()==0, m.trace());
            // The saw now serves a different product. Independent preparation is eligible again.
            m.route.port(ITEM, WEST).insert = false;
            m.route.portsChanged();
            m.line.out().policy.ghosts[0] = m.stripped.copy();
        }).thenExecuteAfter(155, () -> {
            h.assertTrue(m.angus.batches()==1 && m.angus.subCrafts()==2 && m.raw()==0
                    && m.table.countItem(Items.CHEST)==1 && m.angus.buffer().isEmpty(), m.trace());
            // An explicit plank recipe is still a job in its own right, even on a plank line.
            m.line.out().policy.ghosts[0] = new ItemStack(Items.OAK_PLANKS);
            m.put(m.table, m.log);
            m.angus.select(new ItemStack(Items.OAK_PLANKS), ResourceLocation.withDefaultNamespace("oak_planks"));
            m.angus.configureProduction(ProductionSettings.NEW_ORDER);
        }).thenExecuteAfter(125, () -> {
            h.assertTrue(m.raw()==0 && m.table.countItem(Items.OAK_PLANKS)==4 && m.table.countItem(Items.CHEST)==1
                    && m.angus.fetched()==0 && m.line.supply().countItem(Items.STRIPPED_OAK_LOG)==1, m.trace());
        }).thenSucceed();
    }
}
