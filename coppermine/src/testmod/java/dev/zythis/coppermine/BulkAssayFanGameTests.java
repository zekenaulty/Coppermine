package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.fan.EncasedFanBlockEntity;
import com.simibubi.create.content.kinetics.fan.processing.AllFanProcessingTypes;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class BulkAssayFanGameTests {
    private static Item item(String id) {return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElseThrow();}
    private static Item dry(String metal){return item("coppermine:"+metal+"_fines_pile");}
    private static Item washed(String metal){return item("coppermine:washed_"+metal+"_grain_pile");}
    private static Item ingot(String metal){return item((metal.equals("zinc")?"create:":"minecraft:")+metal+"_ingot");}
    private static boolean stack(ItemStack s,Item item,int n){return s.is(item)&&s.getCount()==n;}
    static final class Lane {
        final ServerLevel level;final BlockPos fan,source;final EncasedFanBlockEntity be;final boolean hot;
        Lane(GameTestHelper h,int z,boolean hot){
            level=h.getLevel();this.hot=hot;fan=h.absolutePos(new BlockPos(1,3,z));source=fan.east();
            // Contain the liquid source. Iron bars downstream let the fan's airflow through.
            for(int dx=0;dx<=6;dx++)level.setBlockAndUpdate(fan.east(dx).below(),Blocks.STONE.defaultBlockState());
            for(var p:new BlockPos[]{source.north(),source.south(),source.above(),fan.east(6)})
                level.setBlockAndUpdate(p,Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(fan.east(2),Blocks.IRON_BARS.defaultBlockState());
            level.setBlockAndUpdate(fan,AllBlocks.ENCASED_FAN.getDefaultState().setValue(BlockStateProperties.FACING,Direction.EAST));
            level.setBlockAndUpdate(source,(hot?Blocks.LAVA:Blocks.WATER).defaultBlockState());
            var motor=fan.west();level.setBlockAndUpdate(motor,AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING,Direction.EAST));
            ((CreativeMotorBlockEntity)level.getBlockEntity(motor)).generatedSpeed.setValue(128);
            be=(EncasedFanBlockEntity)level.getBlockEntity(fan);
        }
        boolean ready(){return be.getAirFlowDirection()==Direction.EAST&&be.getAirCurrent().getTypeAt(4)==(hot?AllFanProcessingTypes.BLASTING:AllFanProcessingTypes.SPLASHING)
                &&level.getFluidState(source).isSourceOfType(hot?Fluids.LAVA:Fluids.WATER)&&level.getFluidState(fan.east(4)).isEmpty();}
        DepotBlockEntity depot(int x){var p=fan.east(x).below();level.setBlockAndUpdate(p,AllBlocks.DEPOT.getDefaultState());return (DepotBlockEntity)level.getBlockEntity(p);}
        ItemEntity drop(ItemStack s){var p=fan.east(5);var e=new ItemEntity(level,p.getX()+.5,p.getY()+.05,p.getZ()+.5,s);
            e.setDeltaMovement(Vec3.ZERO);level.addFreshEntity(e);return e;}
    }
    static void compare(GameTestHelper h,String metal){
        var hot=new Lane(h,2,true);var wet=new Lane(h,5,false);
        var dryHeat=hot.depot(3);var wetHeat=hot.depot(4);var wash=wet.depot(3);
        long[] start={-1},washTime={-1},hotTime={-1},secondStart={-1};
        h.startSequence().thenWaitUntil(()->h.assertTrue(hot.ready()&&wet.ready(),"waiting for both actual source-fluid air currents"))
          .thenExecute(()->{start[0]=h.getTick();dryHeat.setHeldItem(new ItemStack(dry(metal)));wash.setHeldItem(new ItemStack(dry(metal)));})
          .thenWaitUntil(()->{
              if(washTime[0]<0&&stack(wash.getHeldItem(),washed(metal),2))washTime[0]=h.getTick()-start[0];
              if(hotTime[0]<0&&stack(dryHeat.getHeldItem(),ingot(metal),1))hotTime[0]=h.getTick()-start[0];
              h.assertTrue(washTime[0]>=0&&hotTime[0]>=0,"expected two washed piles and one matching ingot under powered fans");
          }).thenExecute(()->{
              // Re-offer the actual two products as a FRESH depot stack, with no prior processing state.
              var real=wash.getHeldItem().copy();wash.setHeldItem(ItemStack.EMPTY);wash.setHeldItem(real);
          }).thenIdle(335).thenExecute(()->{
              h.assertTrue(stack(wash.getHeldItem(),washed(metal),2),"freshly re-fed washed piles multiplied or disappeared");
              h.assertTrue(stack(dryHeat.getHeldItem(),ingot(metal),1),"already-processed depot output did not remain on its original depot");
              var real=wash.getHeldItem().copy();wash.setHeldItem(ItemStack.EMPTY);wetHeat.setHeldItem(real);secondStart[0]=h.getTick();
          }).thenWaitUntil(()->h.assertTrue(stack(wetHeat.getHeldItem(),ingot(metal),2),"two washed piles did not yield two matching ingots"))
            .thenExecute(()->{
                h.assertTrue(wash.getHeldItem().isEmpty()&&stack(dryHeat.getHeldItem(),ingot(metal),1),"sample duplication or dry baseline changed");
                LogUtils.getLogger().info("BULK_ASSAY_DEPOT metal={} dryHeatTicks={} washTicks={} washedHeatTicks={} freshRewashTicks=335 dryIngots=1 washedIngots=2",metal,hotTime[0],washTime[0],h.getTick()-secondStart[0]);
            }).thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=1200) public static void lavaAndWaterProcessIronPiles(GameTestHelper h){compare(h,"iron");}
    @GameTest(template="test_room",timeoutTicks=1200) public static void lavaAndWaterProcessCopperPiles(GameTestHelper h){compare(h,"copper");}
    @GameTest(template="test_room",timeoutTicks=1200) public static void lavaAndWaterProcessZincPiles(GameTestHelper h){compare(h,"zinc");}
    @GameTest(template="test_room",timeoutTicks=1200) public static void lavaAndWaterProcessGoldPiles(GameTestHelper h){compare(h,"gold");}
    @GameTest(template="test_room",timeoutTicks=880) public static void droppedUnpackedFinesKeepTheirOrdinaryNuggetAndGrainRoutes(GameTestHelper h){
        var hot=new Lane(h,2,true);var wet=new Lane(h,5,false);var hotDepot=hot.depot(3);var freshIngot=hot.depot(4);
        Item fine=item("coppermine:iron_fines"),grain=item("coppermine:washed_iron_grain");var entities=new ItemEntity[2];
        long[] start={-1},dry={-1},wash={-1},onDepot={-1};
        h.startSequence().thenWaitUntil(()->h.assertTrue(hot.ready()&&wet.ready(),"waiting for lava and washing airflow"))
          .thenExecute(()->{
              start[0]=h.getTick();entities[0]=hot.drop(new ItemStack(fine,9));entities[1]=wet.drop(new ItemStack(fine,9));
              hotDepot.setHeldItem(new ItemStack(fine,9));freshIngot.setHeldItem(new ItemStack(Items.IRON_INGOT));
          }).thenWaitUntil(()->{
              h.assertTrue(entities[0].isAlive()&&entities[1].isAlive(),"loose input destroyed before processing, or loose entity escaped");
              if(dry[0]<0&&stack(entities[0].getItem(),Items.IRON_NUGGET,9))dry[0]=h.getTick()-start[0];
              if(wash[0]<0&&stack(entities[1].getItem(),grain,18))wash[0]=h.getTick()-start[0];
              if(onDepot[0]<0&&stack(hotDepot.getHeldItem(),Items.IRON_NUGGET,9))onDepot[0]=h.getTick()-start[0];
              h.assertTrue(dry[0]>=0&&wash[0]>=0&&onDepot[0]>=0&&freshIngot.getHeldItem().isEmpty(),"waiting for loose input conversion and fresh ingot burnoff");
          }).thenIdle(170).thenExecute(()->{
              h.assertTrue(stack(entities[0].getItem(),Items.IRON_NUGGET,9)&&stack(entities[1].getItem(),grain,18)&&stack(hotDepot.getHeldItem(),Items.IRON_NUGGET,9),"original result reprocessed unexpectedly");
              h.assertTrue(hot.level.getFluidState(entities[0].blockPosition()).isEmpty()&&wet.level.getFluidState(entities[1].blockPosition()).isEmpty(),"item touched the liquid instead of only the air current");
              LogUtils.getLogger().info("BULK_ASSAY_LOOSE droppedHeatTicks={} droppedWashTicks={} depotHeatTicks={} looseFines=9 nuggets=9 washedGrains=18 freshIngotBurned=true",dry[0],wash[0],onDepot[0]);
          }).thenSucceed();
    }
}
