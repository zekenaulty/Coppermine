package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.*;
import java.util.UUID;

/** Fan heat blasts full stacks, the whole bay at once, as a Create fan does to dropped stacks. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class KilnBatchGameTests {
    static void put(IntegratedKilnEntity k,int index,ItemStack s){k.setItem(IntegratedKilnEntity.baySlot(IntegratedKilnEntity.INTAKE,index),s);}

    @GameTest(template="test_room",timeoutTicks=600)
    public static void oneFanCycleCooksEveryFullStackAndLateStockWaits(GameTestHelper h){
        var r=new ThermalExchangeGameTests.Rig(h);var k=r.kiln;
        k.setHeatMode(IntegratedKilnEntity.HeatMode.MECHANICAL_ONLY);
        for(int i=0;i<3;i++)put(k,i,new ItemStack(Items.SAND,64));
        put(k,5,new ItemStack(Items.KELP,64));
        long[] start={-1};
        h.startSequence()
        .thenExecute(()->{r.charge(1000);start[0]=h.getTick();})
        .thenWaitUntil(()->h.assertTrue(k.fanProgress()>10,"batch did not start"))
        .thenExecute(()->{
            h.assertTrue(k.batchStacks()==4&&k.batchItems()==256,"batch should hold all four stacks: "+k.batchStacks()+" / "+k.batchItems());
            put(k,9,new ItemStack(Items.COBBLESTONE,10)); // arrives mid-cycle
        })
        .thenWaitUntil(()->h.assertTrue(k.countItem(Items.GLASS)==192&&k.countItem(Items.DRIED_KELP)==64,"waiting for the whole bay"))
        .thenExecute(()->{
            long took=h.getTick()-start[0];
            h.assertTrue(took<=KilnFanHeat.ticks()+30,"256 items took "+took+" ticks; one cycle is "+KilnFanHeat.ticks());
            h.assertTrue(k.countItem(Items.SAND)==0&&k.countItem(Items.KELP)==0,"input left behind");
            h.assertTrue(k.countItem(Items.COBBLESTONE)==10&&k.countItem(Items.STONE)==0,"stock added mid-cycle joined the running batch");
        })
        .thenWaitUntil(()->h.assertTrue(k.countItem(Items.STONE)==10,"late stock did not cook in the next cycle"))
        .thenExecute(()->h.assertTrue(r.exchanger.tank().getFluidAmount()==1000&&k.saveWithoutMetadata(r.l.registryAccess()).getCompound("RecipesUsed").isEmpty(),
            "fan batch consumed lava or minted furnace XP"))
        .thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=700)
    public static void aNearlyFullOutputCooksOnlyWhatFitsAndKeepsTheRest(GameTestHelper h){
        var r=new ThermalExchangeGameTests.Rig(h);var k=r.kiln;
        k.setHeatMode(IntegratedKilnEntity.HeatMode.MECHANICAL_ONLY);
        for(int i=0;i<k.capacity();i++)k.setItem(IntegratedKilnEntity.baySlot(IntegratedKilnEntity.OUTPUT,i),new ItemStack(Items.BRICKS,64));
        k.setItem(IntegratedKilnEntity.baySlot(IntegratedKilnEntity.OUTPUT,3),new ItemStack(Items.GLASS,40)); // room for 24 glass
        put(k,0,new ItemStack(Items.SAND,64));put(k,1,new ItemStack(Items.SAND,64));
        r.charge(1000);
        h.startSequence()
        .thenWaitUntil(()->h.assertTrue(k.countItem(Items.GLASS)==64,"waiting for the 24 glass that fit"))
        .thenIdle(KilnFanHeat.ticks()+10)
        .thenExecute(()->{
            h.assertTrue(k.countItem(Items.SAND)==104&&k.countItem(Items.GLASS)==64&&!r.active(),"full output lost or overcooked stock");
            k.setItem(IntegratedKilnEntity.baySlot(IntegratedKilnEntity.OUTPUT,7),ItemStack.EMPTY);
            k.setItem(IntegratedKilnEntity.baySlot(IntegratedKilnEntity.OUTPUT,8),ItemStack.EMPTY);
        })
        .thenWaitUntil(()->h.assertTrue(k.countItem(Items.GLASS)==64+104&&k.countItem(Items.SAND)==0,"freed output did not take the rest in one cycle"))
        .thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=300)
    public static void theIntakeTabShowsTheCookingBatchAndItSurvivesSaving(GameTestHelper h){
        var r=new ThermalExchangeGameTests.Rig(h);var k=r.kiln;
        k.setHeatMode(IntegratedKilnEntity.HeatMode.MECHANICAL_ONLY);
        put(k,0,new ItemStack(Items.SAND,64));put(k,30,new ItemStack(Items.KELP,12));put(k,2,new ItemStack(Items.DIAMOND,3));
        var p=CopperlineGameTests.actor(r.l,new GameProfile(UUID.randomUUID(),"BatchWatcher"));
        p.setPos(k.getBlockPos().getX()+.5,k.getBlockPos().getY(),k.getBlockPos().getZ()+1.5);
        var menu=new IntegratedKilnMenu(7,p.getInventory(),k);p.containerMenu=menu;
        r.charge(1000);
        h.startSequence().thenWaitUntil(()->h.assertTrue(k.fanProgress()>20,"batch did not start"))
        .thenExecute(()->{
            h.assertTrue(menu.batchStacks()==2&&menu.batchItems()==76,"menu batch summary "+menu.batchStacks()+" / "+menu.batchItems());
            h.assertTrue(menu.cooking(0)&&!menu.cooking(1)&&!menu.cooking(2),"page one marks the wrong slots");
            h.assertTrue(menu.clickMenuButton(p,3)&&menu.cooking(3)&&!menu.cooking(4),"page two (intake index 30) is not marked");
            var copy=(IntegratedKilnEntity)net.minecraft.world.level.block.entity.BlockEntity.loadStatic(k.getBlockPos(),k.getBlockState(),
                k.saveWithFullMetadata(r.l.registryAccess()),r.l.registryAccess());
            h.assertTrue(copy!=null&&copy.batchStacks()==2&&copy.batchItems()==76&&copy.fanProgress()==k.fanProgress(),"batch or its progress lost on save");
            p.containerMenu=p.inventoryMenu;
        }).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=400)
    public static void refineryKilnBayCooksFullStacksTogether(GameTestHelper h){
        var e=AdvancedWorksGameTests.plant(h,new BlockPos(3,2,3),256);
        e.cobbleEnabled=false;e.deepslateEnabled=false;
        var pile=AdvancedWorksGameTests.item("coppermine:washed_iron_grain_pile");
        for(int i=0;i<3;i++)AdvancedWorksGameTests.put(e.table(),"coppermine:washed_iron_grain_pile",64);
        int[] most={0};long[] start={-1};
        h.onEachTick(()->{most[0]=Math.max(most[0],e.kilnStacks());if(start[0]<0&&e.kilnStacks()>0)start[0]=h.getTick();});
        h.succeedWhen(()->{
            h.assertTrue(e.table().countItem(Items.IRON_INGOT)==192,"waiting for 192 ingots, have "+e.table().countItem(Items.IRON_INGOT)+" · "+e.status());
            h.assertTrue(most[0]==3&&e.kilnStacks()==0&&e.table().countItem(pile)==0,"bay did not take all three full stacks at once: "+most[0]);
            h.assertTrue(h.getTick()-start[0]<=e.heatTicks()+10,"three stacks took more than one heat cycle");
        });
    }

    @GameTest(template="test_room",timeoutTicks=200)
    public static void refineryKilnBaySurvivesPackingMidBatch(GameTestHelper h){
        var e=AdvancedWorksGameTests.plant(h,new BlockPos(3,2,3),32);
        e.cobbleEnabled=false;e.deepslateEnabled=false;
        AdvancedWorksGameTests.put(e.table(),"coppermine:washed_iron_grain_pile",64);AdvancedWorksGameTests.put(e.table(),"coppermine:washed_gold_grain_pile",20);
        h.startSequence().thenWaitUntil(()->h.assertTrue(e.kilnStacks()==2&&e.kilnProgress()>100,"bay did not load"))
        .thenExecute(()->{
            h.assertTrue(!e.canResetMachine(),"a loaded kiln bay must block reset");
            var l=h.getLevel();
            var copy=(AdvancedRefineryEntity)net.minecraft.world.level.block.entity.BlockEntity.loadStatic(e.getBlockPos(),e.getBlockState(),
                e.saveWithFullMetadata(l.registryAccess()),l.registryAccess());
            h.assertTrue(copy!=null&&copy.kilnStacks()==2&&copy.kilnItems()==84&&Math.abs(copy.kilnProgress()-e.kilnProgress())<=5,"bay or progress lost on save");
        }).thenSucceed();
    }
}
