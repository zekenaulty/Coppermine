package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.*;
import static dev.zythis.coppermine.AdvancedWorksGameTests.item;
import static dev.zythis.coppermine.AdvancedWorksGameTests.put;

/** The refinery's andesite lane and the Artisan Golem. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class ArtisanGolemGameTests {
    static ArtisanGolemEntity artisan(GameTestHelper h,ProjectTableEntity table,Direction face){
        var at=table.getBlockPos().relative(face.getOpposite());var l=h.getLevel();
        l.setBlockAndUpdate(at,ArtisanGolemContent.BLOCK.get().defaultBlockState().setValue(AbstractMechanicalGolemBlock.FACING,face));
        RollCrusherGameTests.motor(l,at.relative(face.getOpposite()),face,256);return (ArtisanGolemEntity)l.getBlockEntity(at);
    }

    // ---------------- refinery andesite ----------------

    @GameTest(template="test_room",timeoutTicks=1200)
    public static void refineryCompactsItsOwnGravelAndFlintIntoAndesiteWithSurplusLava(GameTestHelper h){
        var e=AdvancedWorksGameTests.plant(h,new BlockPos(3,2,3),256);
        e.cobbleEnabled=false;e.deepslateEnabled=false;e.refiningEnabled=false;e.andesiteEnabled=true;
        e.lava.fill(new FluidStack(Fluids.LAVA,1000),IFluidHandler.FluidAction.EXECUTE); // 2,000 mB: 1,000 to spend
        h.succeedWhen(()->{
            long made=e.andesiteMade();
            h.assertTrue(made>=3,"waiting for andesite · "+e.status()+" · made "+made);
            int andesite=e.table().countItem(Items.ANDESITE);
            h.assertTrue(andesite==made&&e.lava.getFluidAmount()==2000-100*made,"andesite "+andesite+" / lava "+e.lava.getFluidAmount()+" for "+made+" charges");
            h.assertTrue(e.table().countItem(item("coppermine:iron_fines"))==2*made,"gravel milling byproducts missing");
        });
    }

    @GameTest(template="test_room",timeoutTicks=600)
    public static void andesiteNeverSpendsTheOperatingChargeAndDrawsLavaBuckets(GameTestHelper h){
        var e=AdvancedWorksGameTests.plant(h,new BlockPos(3,2,3),256);
        e.cobbleEnabled=false;e.deepslateEnabled=false;e.refiningEnabled=false;e.andesiteEnabled=true;
        h.startSequence().thenIdle(300)
        .thenExecute(()->{
            h.assertTrue(e.andesiteMade()==0&&e.lava.getFluidAmount()==1000,"andesite spent the operating charge");
            put(e.table(),"minecraft:lava_bucket",1);
        })
        .thenWaitUntil(()->h.assertTrue(e.table().countItem(Items.BUCKET)==1&&e.table().countItem(Items.LAVA_BUCKET)==0,"lava bucket not drawn"))
        .thenWaitUntil(()->h.assertTrue(e.andesiteMade()>0,"no andesite from drawn lava"))
        .thenSucceed();
    }

    // ---------------- the Artisan ----------------

    @GameTest(template="test_room",timeoutTicks=60)
    public static void aFreshlyPlacedArtisanIdlesWithoutATarget(GameTestHelper h){
        var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));var g=artisan(h,t,Direction.NORTH);
        // Also with no workstation at all: a lone golem must tick safely.
        var lone=h.absolutePos(new BlockPos(7,2,7));
        h.getLevel().setBlockAndUpdate(lone,ArtisanGolemContent.BLOCK.get().defaultBlockState());
        h.runAfterDelay(40,()->{
            h.assertTrue(g.status().startsWith("Choose an output")&&g.selected()==null,"idle golem status: "+g.status());
            h.assertTrue(h.getLevel().getBlockEntity(lone) instanceof ArtisanGolemEntity,"lone golem vanished");
            h.succeed();
        });
    }

    @GameTest(template="test_room",timeoutTicks=600)
    public static void artisanMakesAnAndesiteCasingFromALogOnceItHasAnAxe(GameTestHelper h){
        var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));var g=artisan(h,t,Direction.NORTH);
        put(t,"minecraft:oak_log",1);put(t,"minecraft:andesite",2);put(t,"minecraft:iron_nugget",2);
        g.select(new ItemStack(item("create:andesite_casing")),null);
        h.startSequence().thenIdle(80)
        .thenExecute(()->{
            h.assertTrue(t.countItem(item("create:andesite_casing"))==0&&t.countItem(Items.OAK_LOG)==1,"stripped a log without a tool · "+g.status());
            h.assertTrue(g.status().contains("axe")&&g.status().contains("Stripped Oak Log"),"waiting subcraft did not name the tool and intermediate · "+g.status());
            g.tool.setStackInSlot(0,new ItemStack(Items.IRON_AXE));
        })
        .thenWaitUntil(()->h.assertTrue(t.countItem(item("create:andesite_casing"))==1,"waiting for a casing · "+g.status()))
        .thenExecute(()->{
            // Alloy may come from Create's mixing recipe (one andesite, one nugget) or the crafting one (two of each).
            int andesite=t.countItem(Items.ANDESITE),nuggets=t.countItem(Items.IRON_NUGGET);
            h.assertTrue(t.countItem(Items.OAK_LOG)==0&&andesite==nuggets&&andesite<=1,"wrong material balance: "+andesite+" andesite, "+nuggets+" nuggets");
            h.assertTrue(g.fittedTool().getDamageValue()==1,"the axe did not wear: "+g.fittedTool().getDamageValue());
            h.assertTrue(g.buffer().countItem(Items.STRIPPED_OAK_LOG)==0&&g.buffer().countItem(item("create:andesite_alloy"))==0,"intermediates left behind");
            h.assertTrue(g.mode()==ArtisanGolemEntity.Mode.PROCESS,"casing should select Process mode");
        }).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=400)
    public static void artisanKeepsItsSpareShaftsInItsOwnBuffer(GameTestHelper h){
        var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));var g=artisan(h,t,Direction.NORTH);
        put(t,"create:andesite_alloy",2);put(t,"minecraft:oak_planks",4);
        g.select(new ItemStack(item("create:large_cogwheel")),null);
        h.succeedWhen(()->{
            h.assertTrue(t.countItem(item("create:large_cogwheel"))>=1,"waiting for a large cogwheel · "+g.status());
            h.assertTrue(t.countItem(item("create:shaft"))==0,"intermediate shafts went to the shared drawer");
            int shafts=g.buffer().countItem(item("create:shaft")),cogs=t.countItem(item("create:large_cogwheel"));
            h.assertTrue(shafts+cogs==8,"eight shafts were made: "+shafts+" spare, "+cogs+" used");
        });
    }

    @GameTest(template="test_room",timeoutTicks=800)
    public static void artisanFiresLavaAndCompactsAndesiteWithIt(GameTestHelper h){
        var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));var g=artisan(h,t,Direction.NORTH);
        put(t,"minecraft:cobblestone",8);put(t,"minecraft:oak_log",4);put(t,"minecraft:bucket",1);
        put(t,"minecraft:flint",2);put(t,"minecraft:gravel",1);
        g.select(new ItemStack(Items.ANDESITE),null);
        h.succeedWhen(()->{
            h.assertTrue(t.countItem(Items.ANDESITE)==1,"waiting for andesite · "+g.status()+" · basin "+g.tank.getFluidAmount());
            h.assertTrue(g.tank.getFluidAmount()==900,"basin should keep 900 mB of the crucible's lava: "+g.tank.getFluidAmount());
            h.assertTrue(t.countItem(Items.BUCKET)+g.buffer().countItem(Items.BUCKET)==1,"the bucket was lost");
            h.assertTrue(t.countItem(Items.COBBLESTONE)==0&&t.countItem(Items.OAK_LOG)==0,"crucible charge not paid");
        });
    }

    @GameTest(template="test_room",timeoutTicks=1200)
    public static void artisanRunsAWholeSequencedAssemblyAsOneBatch(GameTestHelper h){
        var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));var g=artisan(h,t,Direction.NORTH);
        put(t,"create:golden_sheet",1);put(t,"create:cogwheel",5);put(t,"create:large_cogwheel",5);put(t,"minecraft:iron_nugget",5);
        g.select(new ItemStack(item("create:precision_mechanism")),null);
        h.succeedWhen(()->{
            h.assertTrue(g.mode()==ArtisanGolemEntity.Mode.ASSEMBLY,"precision mechanism should select Assembly mode");
            h.assertTrue(g.batches()==1,"waiting for one assembly batch · "+g.status());
            // The batch can roll scrap instead of a mechanism (a golden sheet or cogwheel among others): allow one such item.
            int sheets=t.countItem(item("create:golden_sheet")),cogs=t.countItem(item("create:cogwheel"));
            h.assertTrue(sheets+cogs<=1&&t.countItem(Items.IRON_NUGGET)==0&&t.countItem(item("create:large_cogwheel"))==0,"inputs not paid: sheets "+sheets+", cogs "+cogs);
        });
    }
}
