package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class WorkerProductionGameTests {
    private static ProductionSettings keep(int count){return new ProductionSettings(ProductionPolicy.KEEP_STOCK,count);}

    @GameTest(template="test_room",timeoutTicks=370)
    public static void stockOrderRespectsWholeRecipeYieldAndResumesAfterWithdrawal(GameTestHelper h){
        var table=WorkshopPlanningGameTests.table(h,new BlockPos(4,3,4));
        var worker=ArtisanGolemGameTests.artisan(h,table,Direction.NORTH);
        while(worker.mode()!=ArtisanGolemEntity.Mode.CRAFTING)worker.nextMode();
        var planks=new ItemStack(Items.OAK_PLANKS);
        table.setItem(0,new ItemStack(Items.OAK_PLANKS,31));
        table.depositDrawer(-1,new ItemStack(Items.OAK_LOG,16),false);
        worker.select(planks,ResourceLocation.withDefaultNamespace("oak_planks"));
        worker.configureProduction(keep(7));
        h.runAfterDelay(105,()->{
            h.assertTrue(table.physicalSupplyType(Items.OAK_PLANKS)==8&&table.countItem(Items.OAK_LOG)==14,
                    "7 planks should use exactly two logs despite 31 planks in the crafting grid: "+worker.status());
            h.assertTrue(worker.status().contains("8/7")&&worker.lastBatch()==2,"missing satisfied status or yield cap");
            long xp=worker.skillExperience(GolemSkills.Discipline.CRAFTING);
            h.runAfterDelay(25,()->{
                h.assertTrue(worker.skillExperience(GolemSkills.Discipline.CRAFTING)==xp,"idle stock awarded experience");
                var withdrawn=table.tryWithdrawMatching(s->s.is(Items.OAK_PLANKS),5);
                h.assertTrue(withdrawn.getCount()==5,"stock withdrawal failed");
            });
        });
        h.runAfterDelay(205,()->{
            h.assertTrue(table.physicalSupplyType(Items.OAK_PLANKS)==7&&table.countItem(Items.OAK_LOG)==13,"replenishment failed");
            h.assertTrue(table.getItem(0).getCount()==31,"worker changed crafting grid");
            worker.configureProduction(ProductionSettings.CONTINUOUS);
        });
        h.runAfterDelay(315,()->{
            h.assertTrue(table.physicalSupplyType(Items.OAK_PLANKS)>7,"continuous setting failed to resume production");h.succeed();
        });
    }

    @GameTest(template="test_room",timeoutTicks=300)
    public static void twoPressesShareOneDeficitIncludingPaidOutput(GameTestHelper h){
        var plant=AdvancedWorksGameTests.plant(h,new BlockPos(4,3,4),64);
        plant.cobbleEnabled=plant.deepslateEnabled=plant.refiningEnabled=false;
        var table=plant.table();var sheet=new ItemStack(AdvancedWorksGameTests.item("create:iron_sheet"));
        table.depositDrawer(-1,new ItemStack(Items.IRON_INGOT,24),false);
        var left=AdvancedWorksGameTests.golem(h,table,false,Direction.NORTH);
        var right=AdvancedWorksGameTests.golem(h,table,false,Direction.WEST);
        for(var press:java.util.List.of(left,right)){press.select(sheet,null);press.configureProduction(keep(1));}
        h.runAfterDelay(100,()->{
            h.assertTrue(table.countItem(sheet.getItem())==1&&table.countItem(Items.IRON_INGOT)==23&&left.batches()+right.batches()==1,
                    "two workers spent the same deficit: "+left.status()+" / "+right.status());
            h.assertTrue(ProductionSettings.pending(plant,h.getLevel(),sheet)==0,"delivered goods counted in flight");
            table.tryWithdrawMatching(s->s.is(sheet.getItem()),1);
        });
        h.runAfterDelay(200,()->{
            h.assertTrue(table.countItem(sheet.getItem())==1&&table.countItem(Items.IRON_INGOT)==22&&left.batches()+right.batches()==2,
                    "withdrawal did not admit exactly one replacement");h.succeed();
        });
    }

    @GameTest(template="test_room",timeoutTicks=480)
    public static void nativeMixerAndAssemblyWaitForWithdrawalsAndFinishOneWholeRecipe(GameTestHelper h){
        var plant=AdvancedWorksGameTests.plant(h,new BlockPos(4,3,4),64);
        plant.cobbleEnabled=plant.deepslateEnabled=plant.refiningEnabled=false;
        var table=plant.table();var level=h.getLevel();
        var brass=new ItemStack(AdvancedWorksGameTests.item("create:brass_ingot"));
        var track=new ItemStack(AdvancedWorksGameTests.item("create:track"));
        var burner=table.getBlockPos().below();
        level.setBlockAndUpdate(burner,AllBlocks.BLAZE_BURNER.getDefaultState().setValue(BlazeBurnerBlock.HEAT_LEVEL,BlazeBurnerBlock.HeatLevel.SMOULDERING));
        BlazeBurnerBlock.tryInsert(level.getBlockState(burner),level,burner,
                new ItemStack(Items.LAVA_BUCKET),false,false,false);
        var mixer=AdvancedWorksGameTests.golem(h,table,true,Direction.NORTH);
        var dock=table.getBlockPos().east();
        level.setBlockAndUpdate(dock,GolemContent.ASSEMBLY_GOLEM.get().defaultBlockState().setValue(AbstractMechanicalGolemBlock.FACING,Direction.WEST));
        RollCrusherGameTests.motor(level,dock.east(),Direction.WEST,128);
        var assembly=(AssemblyGolemEntity)level.getBlockEntity(dock);
        for(var input:java.util.List.of(brass,track,new ItemStack(Items.COPPER_INGOT,3),
                new ItemStack(AdvancedWorksGameTests.item("create:zinc_ingot"),3),
                new ItemStack(Items.SMOOTH_STONE_SLAB,5),new ItemStack(Items.IRON_NUGGET,10)))table.depositDrawer(-1,input,false);
        mixer.select(brass,null);mixer.configureProduction(keep(1));
        assembly.applyPlayerTargetSelection(null,track,null);assembly.configureProduction(keep(1));
        h.startSequence().thenWaitUntil(()->h.assertTrue(assembly.status()==AssemblyGolemEntity.Status.STOCK_WAIT
                &&mixer.status().contains("Stock satisfied"),"waiting for both workers to recognize initial stock"))
            .thenExecute(()->{
                h.assertTrue(table.countItem(Items.SMOOTH_STONE_SLAB)==5&&table.countItem(Items.COPPER_INGOT)==3,"inputs spent before withdrawal");
                table.tryWithdrawMatching(s->s.is(brass.getItem()),1);table.tryWithdrawMatching(s->s.is(track.getItem()),1);
            }).thenWaitUntil(()->h.assertTrue(!assembly.activeWorkpiece().isEmpty()&&assembly.pendingUnits(track)>0,"paid workpiece was not reserved"))
            .thenWaitUntil(()->h.assertTrue(assembly.status()==AssemblyGolemEntity.Status.STOCK_WAIT&&mixer.status().contains("Stock satisfied")
                &&table.countItem(brass.getItem())==2&&table.countItem(track.getItem())>=1,
                "waiting for delivered stock: "+assembly.status()+" / "+mixer.status()))
            .thenIdle(35).thenExecute(()->{
                h.assertTrue(table.countItem(Items.SMOOTH_STONE_SLAB)==4&&table.countItem(Items.COPPER_INGOT)==2,
                        "an extra whole recipe started");
                h.assertTrue(ProductionSettings.pending(plant,level,track)==0&&ProductionSettings.pending(plant,level,brass)==0,"stale reservations after delivery");
            }).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=350)
    public static void blockedStockDeliverySurvivesPackingAndPolicyChange(GameTestHelper h){
        var table=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));
        var press=AdvancedWorksGameTests.golem(h,table,false,Direction.NORTH);
        var sheet=new ItemStack(AdvancedWorksGameTests.item("create:iron_sheet"));
        table.depositDrawer(-1,new ItemStack(Items.IRON_INGOT,4),false);
        for(int i=1;i<table.drawerSlots();i++){
            var book=new ItemStack(Items.BOOK);book.set(DataComponents.CUSTOM_NAME,Component.literal("Drawer "+i));
            table.depositDrawer(-1,book,false);
        }
        h.getLevel().setBlockAndUpdate(press.getBlockPos().east(),Blocks.BARREL.defaultBlockState());
        press.select(sheet,null);press.configureProduction(keep(1));
        h.runAfterDelay(110,()->{
            h.assertTrue(press.status().contains("Output full")&&press.pendingUnits(sheet)==1&&table.countItem(Items.IRON_INGOT)==3,
                    "stock order spilled its output or paid twice: "+press.status());
            var snapshot=table.saveCustomOnly(h.getLevel().registryAccess()).getList("GolemLeases",10);
            h.assertTrue(snapshot.getCompound(0).getCompound("PaidOutput").getLong("create:iron_sheet")==1,"missing offline claim");
            press.configureProduction(keep(3));
            var packed=new ItemStack(ProcessGolemContent.PRESS.get());packed.applyComponents(press.collectComponents());
            var at=press.getBlockPos();var state=press.getBlockState();
            h.getLevel().removeBlock(at,false);h.getLevel().setBlockAndUpdate(at,state);
            var placed=(ProcessGolemEntity)h.getLevel().getBlockEntity(at);placed.applyComponentsFromItemStack(packed);
            h.assertTrue(placed.personalProduction().equals(keep(3))&&placed.pendingUnits(sheet)==1,"packing lost policy or paid product");
            int slot=ProjectTableEntity.GRID+1;
            table.withdrawDrawer(slot,1,false);
            h.succeedWhen(()->h.assertTrue(table.countItem(sheet.getItem())==3&&table.countItem(Items.IRON_INGOT)==1
                    && placed.batches()==3,"relocation duplicated or lost paid work: "+placed.status()));
        });
    }
}
