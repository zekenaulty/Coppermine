package dev.zythis.coppermine;

import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.gametest.*;

/** Ordinary furnace recipes a golem plans through its refinery's kiln: one stage, two stages, Refine on or off. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class GolemKilnGameTests {
    private static AdvancedRefineryEntity refinery(GameTestHelper h){var e=AdvancedWorksGameTests.plant(h,new BlockPos(4,3,4),128);e.cobbleEnabled=e.deepslateEnabled=false;return e;}
    private static void put(ProjectTableEntity t,net.minecraft.world.item.Item item,int count){
        if(!t.depositDrawer(-1,new ItemStack(item,count),false).isEmpty())throw new IllegalStateException("fixture stock refused");
    }

    @GameTest(template="test_room",timeoutTicks=900)
    public static void anArtisanFiresCobblestoneToStoneForStoneBricks(GameTestHelper h){
        var e=refinery(h);var t=e.table();put(t,Items.COBBLESTONE,8);
        var g=ArtisanGolemGameTests.artisan(h,t,Direction.NORTH);g.select(new ItemStack(Items.STONE_BRICKS),null);
        h.succeedWhen(()->h.assertTrue(t.countItem(Items.STONE_BRICKS)>=4,"waiting for stone bricks · "+g.status()+" · stone "+t.countItem(Items.STONE)+" cobble "+t.countItem(Items.COBBLESTONE)));
    }

    @GameTest(template="test_room",timeoutTicks=900)
    public static void golemsStillUseTheKilnWhenRefiningIsSwitchedOff(GameTestHelper h){
        var e=refinery(h);e.refiningEnabled=false;var t=e.table();put(t,Items.COBBLESTONE,4);
        var g=ArtisanGolemGameTests.artisan(h,t,Direction.NORTH);g.select(new ItemStack(Items.STONE_BRICKS),null);
        h.succeedWhen(()->h.assertTrue(t.countItem(Items.STONE_BRICKS)>=4,"kiln refused a golem with Refine off · "+g.status()));
    }

    @GameTest(template="test_room",timeoutTicks=1400)
    public static void aTwoStageSmeltPlansCobblestoneThroughStoneToSmoothStone(GameTestHelper h){
        var e=refinery(h);var t=e.table();put(t,Items.COBBLESTONE,3);
        var g=ArtisanGolemGameTests.artisan(h,t,Direction.NORTH);g.select(new ItemStack(Items.SMOOTH_STONE_SLAB),null);
        h.succeedWhen(()->h.assertTrue(t.countItem(Items.SMOOTH_STONE_SLAB)>=6,"waiting for slabs · "+g.status()+" · stone "+t.countItem(Items.STONE)+" smooth "+t.countItem(Items.SMOOTH_STONE)));
    }
}
