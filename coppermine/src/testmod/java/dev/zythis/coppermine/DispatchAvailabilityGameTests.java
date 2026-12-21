package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public class DispatchAvailabilityGameTests {
    @GameTest(template="test_room",timeoutTicks=350)
    public static void stationNamesPowerAndFluidShortagesAndSelectsTheSuppliedPress(GameTestHelper h) {
        var station=CoordinatorGameTests.station(h);
        var table=station.table(); var queue=table.coordinator();
        var level=h.getLevel(); var pos=table.getBlockPos();
        AdvancedWorksGameTests.put(table,"minecraft:cobblestone",4);
        AdvancedWorksGameTests.put(table,"minecraft:redstone",1);
        long order=queue.add(level,new ItemStack(Items.NETHERRACK),Copperline.id("compacting/netherrack_from_lava"),true,4,0);
        h.assertTrue(order>0 && queue.orders(station).getFirst().status().contains("Attach"),"missing crew was not explained");
        BlockPos dryPos=pos.south();
        level.setBlockAndUpdate(dryPos,ProcessGolemContent.PRESS.get().defaultBlockState()
            .setValue(AbstractMechanicalGolemBlock.FACING,Direction.NORTH));
        var dry=(ProcessGolemEntity)level.getBlockEntity(dryPos);
        h.startSequence().thenIdle(15).thenExecute(()->{
            h.assertTrue(queue.orders(station).getFirst().status().contains("shaft"),"a powerless press was shown as ready");
            RollCrusherGameTests.motor(level,dryPos.south(),Direction.NORTH,128);
        }).thenIdle(30).thenExecute(()->{
            h.assertTrue(queue.orders(station).getFirst().status().contains("250 mB"),"missing lava not shown");
            var wet=AdvancedWorksGameTests.golem(h,table,false,Direction.SOUTH);
            wet.tank.fill(new FluidStack(Fluids.LAVA,250),IFluidHandler.FluidAction.EXECUTE);
        }).thenWaitUntil(()->h.assertTrue(table.countItem(Items.NETHERRACK)==4,"waiting for charged press"))
          .thenExecute(()->{
              h.assertTrue(dry.batches()==0 && table.countItem(Items.REDSTONE)==0,"wrong worker or cost");
              level.setBlockAndUpdate(dryPos,Blocks.AIR.defaultBlockState());
              level.setBlockAndUpdate(pos.north(),Blocks.AIR.defaultBlockState());
              table.tryWithdrawMatching(s->s.is(Items.NETHERRACK),4);
              h.assertTrue(queue.orders(station).getFirst().status().contains("Attach"),"stale worker after detachment");
          }).thenSucceed();
    }
}
