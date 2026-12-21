package dev.zythis.coppermine;

import java.util.Collections;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class DrawerReserveGameTests {
    @GameTest(template="test_room")
    public static void reserveSearchKeepsExactTargetsAcrossPagesAndSorts(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);
        for(int i=0;i<10;i++){
            var item=new ItemStack(Items.APPLE);
            item.set(DataComponents.CUSTOM_NAME,Component.literal("Apple "+i));
            b.p.getInventory().setItem(i,item);
        }
        var menu=new DrawerReserveMenu(12,b.p.getInventory(),b.table);
        b.p.containerMenu=menu;
        var nine=b.p.getInventory().getItem(9);
        var zero=b.p.getInventory().getItem(0);
        menu.filter(b.p,"ApPlE",DrawerReserveMenu.Order.NAME_UP);
        h.assertTrue(menu.hasNext()&&ItemStack.matches(menu.item(0),zero),"name order or paging");
        int first=menu.index(0);
        menu.filter(b.p,"apple 9",DrawerReserveMenu.Order.NAME_DOWN);
        h.assertTrue(!menu.hasNext()&&ItemStack.matches(menu.item(0),nine)&&menu.item(1).isEmpty(),"cross-page search");
        int last=menu.index(0);
        h.assertTrue(!menu.update(b.p,first,1)&&menu.update(b.p,last,2),"stale or filtered edit");
        menu.filter(b.p,"",DrawerReserveMenu.Order.KEEP_DOWN);
        h.assertTrue(menu.index(0)==last&&menu.floor(0)==2&&menu.hasNext(),"clear and sort");
        menu.filter(b.p,"Apple",DrawerReserveMenu.Order.KEEP_UP);
        h.assertTrue(menu.index(0)==first&&b.table.reserveStacks(zero)==0&&b.table.reserveStacks(nine)==2,"sort changed policy");
        menu.filter(b.p,"missing",DrawerReserveMenu.Order.DEFAULT);
        h.assertTrue(menu.item(0).isEmpty()&&!menu.update(b.p,last,0),"hidden edit accepted");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void reservesFollowTheExactItemThroughEmptySlotsPackingAndConversion(GameTestHelper h){
        var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));
        var iron=new ItemStack(Items.IRON_INGOT);var pearl=new ItemStack(Items.ENDER_PEARL);
        var tool=new ItemStack(Items.IRON_AXE);var r=h.getLevel().registryAccess();
        h.assertTrue(t.reserveStacks(iron)==0,"legacy default must be zero");
        h.assertTrue(!t.setReserveStacks(pearl,5)&&t.setReserveStacks(pearl,2)&&t.setReserveStacks(tool,2),"failed actual capacity validation");
        t.depositDrawer(-1,pearl.copyWithCount(16),false);t.depositDrawer(-1,pearl.copyWithCount(16),false);
        t.depositDrawer(-1,pearl.copyWithCount(5),false);
        h.assertTrue(t.physicalSupply(pearl)==37&&t.availableSupply(pearl)==5,"pearl stack must be sixteen");
        var named=pearl.copy();named.set(DataComponents.CUSTOM_NAME,Component.literal("Transit pearl"));
        t.depositDrawer(-1,named,false);h.assertTrue(t.availableSupply(named)==1,"component variants must stay separate");
        h.assertTrue(t.withdrawAutomated(ProjectTableEntity.GRID,16,true).getCount()==5
            &&t.physicalSupply(pearl)==37,"simulation changed protected stock");
        for(int i=0;i<3;i++)t.withdrawDrawer(ProjectTableEntity.GRID,16,false);
        t.depositDrawer(-1,new ItemStack(Items.APPLE),false); // take the old address
        t.depositDrawer(-1,pearl.copyWithCount(12),false);
        h.assertTrue(t.availableSupply(pearl)==0&&t.reserveStacks(pearl)==2,"lost policy when manual withdrawal emptied the slot");
        t.feedMatrices(new ItemStack(ProjectTableContent.STORAGE_MATRIX.get()));
        h.assertTrue(t.maxReserveStacks(tool)==8&&t.setReserveStacks(tool,8),"matrix did not raise policy bound");
        var packed=t.saveCustomOnly(r);
        var converted=RefineryUpgrade.combine(r,packed,List.of()).orElseThrow();
        var plant=AdvancedWorksGameTests.plant(h,new BlockPos(6,2,3),32);
        plant.table().loadWithComponents(converted,r);
        h.assertTrue(plant.table().reserveStacks(pearl)==2&&plant.table().reserveStacks(tool)==8,"conversion lost settings");
        var item=new ItemStack(AdvancedWorksContent.REFINERY.get().asItem());item.applyComponents(plant.collectComponents());
        var moved=AdvancedWorksGameTests.plant(h,new BlockPos(3,2,6),32);
        moved.applyComponentsFromItemStack(item);
        h.assertTrue(moved.table().physicalSupply(pearl)==12&&moved.table().availableSupply(pearl)==0
            &&moved.table().reserveStacks(tool)==8,"packed station lost stock or policy");
        h.assertTrue(moved.table().setReserveStacks(pearl,0)&&moved.table().availableSupply(pearl)==12,"clear reserve failed");
        h.succeed();
    }
    @GameTest(template="test_room")
    public static void simultaneousBatchedPaymentsCannotSpendTheSameExcessOrBypassAChangedFloor(GameTestHelper h){
        var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));
        var key=new ItemStack(Items.IRON_INGOT);
        t.setReserveStacks(key,2);
        var iron=Ingredient.of(Items.IRON_INGOT);
        h.assertTrue(t.matchingSupplyCount(List.of(iron),ItemStack.EMPTY,List.of(key.copyWithCount(9)))==0,
            "hypothetical outputs must replenish the floor before they can pay another order");
        for(int n:new int[]{64,64,42})t.depositDrawer(-1,key.copyWithCount(n),false);
        var fortyTwo=Collections.nCopies(42,iron);
        var other=new ProjectTableEntity(t.getBlockPos(),t.getBlockState()); // worker-local buffer
        other.depositDrawer(-1,key.copyWithCount(2),false);
        h.assertTrue(ProjectTableEntity.mergedView(other,t).countAvailableIngredient(iron)==44,"planner counted the protected iron");
        h.assertTrue(!t.transformSupply(Collections.nCopies(43,iron),List.of(),true),"unpayable simulation passed");
        h.assertTrue(t.transformSupply(fortyTwo,List.of(),true)&&t.physicalSupply(key)==170,"affordable simulation withdrew stock");
        var crew=List.of(t);
        var first=GolemSupplies.reserve(crew,fortyTwo);var second=GolemSupplies.reserve(crew,List.of(iron));
        h.assertTrue(first!=null&&second!=null&&first.commit()&&!second.commit(),"stale payment overwrote the competing withdrawal");
        h.assertTrue(t.physicalSupply(key)==128&&t.countAvailableIngredient(iron)==0
            &&GolemSupplies.reserve(crew,List.of(iron))==null,"reserve breached");
        t.setReserveStacks(key,1);
        var pending=GolemSupplies.reserve(crew,List.of(iron));t.setReserveStacks(key,2);
        h.assertTrue(pending!=null&&!pending.commit()&&t.physicalSupply(key)==128,"late reserve change was bypassed");
        t.depositDrawer(-1,key.copyWithCount(1),false);
        h.assertTrue(t.tryConsumeSupplyIngredient(iron,1,false).getCount()==1&&t.availableSupply(key)==0,"replenishment failed to resume");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=600)
    public static void refineryWashPackAndKilnSpendOnlyTheirSurplus(GameTestHelper h){
        var plant=AdvancedWorksGameTests.plant(h,new BlockPos(3,2,3),128);
        plant.cobbleEnabled=false;plant.deepslateEnabled=false;
        var table=plant.table();
        var fines=new ItemStack(AdvancedWorksGameTests.item("coppermine:iron_fines"));
        var piles=new ItemStack(AdvancedWorksGameTests.item("coppermine:iron_fines_pile"));
        var washed=new ItemStack(AdvancedWorksGameTests.item("coppermine:washed_iron_grain_pile"));
        for(var s:List.of(fines,piles,washed)){
            table.depositDrawer(-1,s.copyWithCount(64),false);
            table.setReserveStacks(s,1);
        }
        table.depositDrawer(-1,fines.copyWithCount(9),false);
        h.succeedWhen(()->h.assertTrue(table.countItem(Items.IRON_INGOT)==2&&table.physicalSupply(fines)==64&&
            table.physicalSupply(piles)==64&&table.physicalSupply(washed)==64,"finishing line crossed a reserved stage"));
    }
    @GameTest(template="test_room",timeoutTicks=650)
    public static void aPressExplainsItsProtectedIronAndResumesAfterOneMoreIngot(GameTestHelper h){
        var table=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));
        var worker=AdvancedWorksGameTests.golem(h,table,false,Direction.NORTH);
        var key=new ItemStack(Items.IRON_INGOT);var sheet=AdvancedWorksGameTests.item("create:iron_sheet");
        table.depositDrawer(-1,key.copyWithCount(64),false);table.setReserveStacks(key,1);
        worker.select(new ItemStack(sheet),null);
        h.runAfterDelay(100,()->{
            h.assertTrue(worker.status().contains("Protected Iron Ingot (1 stack)")&&table.physicalSupply(key)==64,
                "worker did not identify the protected ingredient: "+worker.status());
            table.depositDrawer(-1,key,false);
            h.succeedWhen(()->h.assertTrue(table.countItem(sheet)==1&&table.physicalSupply(key)==64,
                "failed to press surplus iron: "+worker.status()));
        });
    }
    @GameTest(template="test_room",timeoutTicks=650)
    public static void aPoweredArtisanWaitsForUnreservedCoreMetalToRepairItsOmniTool(GameTestHelper h){
        var table=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));var worker=ArtisanGolemGameTests.artisan(h,table,Direction.NORTH);
        var tool=OmniToolGameTests.fresh();var id=OmniTool.id(tool);tool.setDamageValue(tool.getMaxDamage()-1);
        worker.tool.setStackInSlot(0,tool);var copper=new ItemStack(Items.COPPER_INGOT);
        table.depositDrawer(-1,copper.copyWithCount(64),false);table.setReserveStacks(copper,1);
        table.depositDrawer(-1,new ItemStack(Items.OAK_LOG,3),false);
        worker.select(new ItemStack(Items.STRIPPED_OAK_LOG),Copperline.id("strip/minecraft/stripped_oak_log"));
        worker.configureProduction(ProductionSettings.CONTINUOUS);
        h.runAfterDelay(100,()->{
            h.assertTrue(worker.repairs()==0&&table.physicalSupply(copper)==64,"used protected repair material");
            table.depositDrawer(-1,copper.copyWithCount(4),false);
            h.succeedWhen(()->h.assertTrue(worker.repairs()>0&&table.physicalSupply(copper)==64
                &&table.countItem(Items.STRIPPED_OAK_LOG)==3&&id.equals(OmniTool.id(worker.fittedTool())),"failed to recover "+worker.status()));
        });
    }
}
