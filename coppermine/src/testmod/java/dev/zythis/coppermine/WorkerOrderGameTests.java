package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class WorkerOrderGameTests {
    @GameTest(template="test_room")
    public static void productionModeButtonReachesEveryModeFromEitherDefault(GameTestHelper h) {
        for (var start : List.of(ProductionSettings.NEW_ORDER.policy(), ProductionSettings.ALWAYS_WORK.policy())) {
            var visited = java.util.EnumSet.noneOf(ProductionPolicy.class);
            var current = start;
            do { visited.add(current); current = current.next(); } while (!visited.contains(current));
            h.assertTrue(visited.size() == ProductionPolicy.values().length && current == start,
                    "Incomplete policy cycle from " + start);
        }
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=240)
    public static void dockedWorkersDefaultToOneAndPersistTheCompletedCount(GameTestHelper h){
        var table=WorkshopPlanningGameTests.table(h,new BlockPos(3,3,3));var press=AdvancedWorksGameTests.golem(h,table,false,Direction.NORTH);
        var sheet=new ItemStack(AdvancedWorksGameTests.item("create:iron_sheet"));
        table.depositDrawer(-1,new ItemStack(Items.IRON_INGOT,8),false);press.select(sheet,null);
        h.assertTrue(press.personalProduction().equals(ProductionSettings.NEW_ORDER),"new dock did not default to Craft 1");
        h.runAfterDelay(160,()->{
            h.assertTrue(table.countItem(sheet.getItem())==1&&table.countItem(Items.IRON_INGOT)==7&&press.remainingCrafts()==0,"default order ran continuously: "+press.status());
            var snapshot=press.saveCustomOnly(h.getLevel().registryAccess());
            var copy=new ProcessGolemEntity(press.getBlockPos(),press.getBlockState());copy.setLevel(h.getLevel());copy.loadCustomOnly(snapshot,h.getLevel().registryAccess());
            h.assertTrue(copy.personalProduction().equals(ProductionSettings.NEW_ORDER)&&copy.remainingCrafts()==0,"save changed counted policy or restarted it");h.succeed();
        });
    }

    @GameTest(template="test_room",timeoutTicks=220)
    public static void gardenerCountsHarvestsMaintainsASelectedCropAndClearsDepletedOrders(GameTestHelper h){
        var table=WorkshopPlanningGameTests.table(h,new BlockPos(3,3,3));var gardener=GolemReachGameTests.gardener(h,table);
        h.assertTrue(gardener.personalProduction().policy()==ProductionPolicy.CONTINUOUS,"Gardener must default to always working");
        gardener.configureProduction(ProductionSettings.NEW_ORDER);
        var pot=GolemReachGameTests.cropPot(h,gardener.getBlockPos().east());
        pot.inventory().setStackInSlot(GardenPotEntity.OUT,new ItemStack(Items.WHEAT,5));
        h.runAfterDelay(40,()->{
            h.assertTrue(table.countItem(Items.WHEAT)==5&&gardener.remainingCrafts()==0,"Craft 1 did not count one harvest action");
            pot.inventory().setStackInSlot(GardenPotEntity.OUT,new ItemStack(Items.WHEAT,5));
        });
        h.runAfterDelay(70,()->{
            h.assertTrue(pot.hasOutputs()&&table.countItem(Items.WHEAT)==5,"completed gardener kept harvesting");
            gardener.selectHarvest(new ItemStack(Items.WHEAT));gardener.configureProduction(new ProductionSettings(ProductionPolicy.KEEP_STOCK,7));
        });
        h.runAfterDelay(110,()->{
            h.assertTrue(table.countItem(Items.WHEAT)==10,"gardener failed to replenish selected crop stock");
            gardener.configureProduction(new ProductionSettings(ProductionPolicy.UNTIL_DEPLETED,1));
        });
        h.runAfterDelay(165,()->{
            h.assertTrue(gardener.productionTarget().isEmpty()&&gardener.status().contains("cleared"),"gardener did not clear its depleted order");h.succeed();
        });
    }

    @GameTest(template="test_room",timeoutTicks=400)
    public static void completedPersonalOrderYieldsToTheWorkshopQueue(GameTestHelper h){
        var station=CoordinatorGameTests.station(h);
        var table=station.table();
        var press=AdvancedWorksGameTests.golem(h,table,false,Direction.NORTH);
        var iron=new ItemStack(AdvancedWorksGameTests.item("create:iron_sheet"));
        var copper=new ItemStack(AdvancedWorksGameTests.item("create:copper_sheet"));
        table.depositDrawer(-1,new ItemStack(Items.COPPER_INGOT,4),false);
        table.depositDrawer(-1,new ItemStack(Items.IRON_INGOT,4),false);
        press.select(copper,null);
        var recipe=WorkshopCoordinator.variants(h.getLevel(),iron).stream()
                .filter(id->id.getPath().startsWith("pressing/")).findFirst().orElseThrow();
        h.assertTrue(table.coordinator().add(h.getLevel(),iron,recipe,true,2,0)>0,"station order rejected");
        h.succeedWhen(()->{
            h.assertTrue(table.countItem(copper.getItem())==1&&table.countItem(iron.getItem())==2,
                    "personal order blocked the queue: "+press.status());
            h.assertTrue(press.remainingCrafts()==0&&press.productionTarget().is(copper.getItem())
                    &&table.countItem(Items.IRON_INGOT)==2&&table.countItem(Items.COPPER_INGOT)==3,
                    "shared work displaced or repeated the personal order");
        });
    }

    @GameTest(template="test_room",timeoutTicks=360)
    public static void alreadyPaidSheetsDoNotSatisfyAnEditedCount(GameTestHelper h){
        var table=WorkshopPlanningGameTests.table(h,new BlockPos(3,3,3));
        var press=AdvancedWorksGameTests.golem(h,table,false,Direction.NORTH);
        var sheet=new ItemStack(AdvancedWorksGameTests.item("create:iron_sheet"));
        table.depositDrawer(-1,new ItemStack(Items.IRON_INGOT,6),false);
        press.select(sheet,null);
        h.startSequence().thenWaitUntil(()->h.assertTrue(press.pendingUnits(sheet)==1,"waiting for the first paid sheet"))
            .thenExecute(()->press.configureProduction(new ProductionSettings(ProductionPolicy.CRAFT_COUNT,2)))
            .thenWaitUntil(()->h.assertTrue(press.remainingCrafts()==0,"waiting for two additional sheets"))
            .thenIdle(40).thenExecute(()->h.assertTrue(press.batches()==3&&table.countItem(sheet.getItem())==3
                    &&table.countItem(Items.IRON_INGOT)==3&&press.pendingUnits(sheet)==0,"counted a prior batch or overproduced"))
            .thenSucceed();
    }

    @GameTest(template="test_room")
    public static void companionPacksBeforeUnpackingAndHonorsPinnedRecipes(GameTestHelper h){
        var level=h.getLevel();
        var owner=IntegratedKilnGameTests.actor(h,h.absolutePos(new BlockPos(3,2,3)));
        var golem=CompanionContent.TYPE.get().create(level);
        golem.deploy(owner,new ItemStack(CompanionContent.COMPANION.get()));
        var kit=golem.workshop();
        var cell=new ItemStack(EquipmentContent.CELL_MATRIX.get());
        DriveBattery.set(cell,DriveBattery.capacity(cell));
        kit.fit(cell,false);
        var raw=new ItemStack(Items.DIRT);
        var target=ResourceCompression.compress(raw);
        var larger=ResourceCompression.compress(target);
        kit.stow(raw.copyWithCount(18),false);
        kit.stow(larger.copyWithCount(2),false);
        var pack=Copperline.id("compression/pack/compressed_dirt_1_manual_only");
        var unpack=Copperline.id("compression/unpack/compressed_dirt_2");
        var order=kit.production;
        order.configure(ProductionSettings.NEW_ORDER);
        order.select(owner,target,null);
        h.assertTrue(order.protectedForWork(raw)&&order.recipes(level).getFirst().equals(pack)
                &&WorkshopCoordinator.variants(level,target).getFirst().equals(pack),"automatic order did not reserve dirt");
        runOrder(h,kit,100);
        var stock=kit.stock().view();
        h.assertTrue(pack.equals(order.selectedRecipe())&&stock.countItem(Items.DIRT)==9
                &&stock.countItem(larger.getItem())==2&&order.physical()==1,"unpacked instead of packing: "+order.status());

        order.select(owner,target,unpack);
        h.assertTrue(order.recipePinned()&&order.protectedForWork(larger),"pin ignored the larger block");
        runOrder(h,kit,100);
        stock=kit.stock().view();
        h.assertTrue(unpack.equals(order.selectedRecipe())&&stock.countItem(Items.DIRT)==9
                &&stock.countItem(larger.getItem())==1&&order.physical()==10,"pinned unpack lost its recipe or yield");

        order.configure(new ProductionSettings(ProductionPolicy.UNTIL_DEPLETED,1));
        order.select(owner,target,null);
        runOrder(h,kit,250);
        stock=kit.stock().view();
        h.assertTrue(order.target().isEmpty()&&stock.countItem(Items.DIRT)==0&&stock.countItem(larger.getItem())==0
                &&stock.countItem(target.getItem())==20,"did not fall back to unpacking and clear: "+order.status());
        h.succeed();
    }

    private static void runOrder(GameTestHelper h,CompanionWorkshop kit,int ticks){
        for(int i=0;i<ticks;i++){
            kit.tick(h.getLevel());
            kit.golem().tickCount++;
        }
    }

    @GameTest(template="test_room")
    public static void oldWorkersAndStockOrdersKeepTheirPolicy(GameTestHelper h){
        var table=WorkshopPlanningGameTests.table(h,new BlockPos(3,3,3));
        var press=AdvancedWorksGameTests.golem(h,table,false,Direction.NORTH);
        press.select(new ItemStack(AdvancedWorksGameTests.item("create:iron_sheet")),null);
        var saved=press.saveCustomOnly(h.getLevel().registryAccess());
        for(String key:List.of("StockQuantity","KeepStock","ProductionPolicy","CraftRemaining"))saved.remove(key);
        var copy=new ProcessGolemEntity(press.getBlockPos(),press.getBlockState());
        copy.setLevel(h.getLevel());
        copy.loadCustomOnly(saved,h.getLevel().registryAccess());
        h.assertTrue(copy.personalProduction().policy()==ProductionPolicy.CONTINUOUS,"old target stopped after one craft");
        saved.putInt("StockQuantity",27);saved.putBoolean("KeepStock",true);
        copy.loadCustomOnly(saved,h.getLevel().registryAccess());
        h.assertTrue(copy.personalProduction().equals(new ProductionSettings(ProductionPolicy.KEEP_STOCK,27)),
                "old stock policy lost its quantity");
        h.succeed();
    }
}
