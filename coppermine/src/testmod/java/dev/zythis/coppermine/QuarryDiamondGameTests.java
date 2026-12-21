package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.press.MechanicalPressBlockEntity;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.basin.BasinRecipe;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.*;
import static dev.zythis.coppermine.RenewableQuarryGameTests.put;
import static dev.zythis.coppermine.MillingGradeGameTests.count;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class QuarryDiamondGameTests {
    private static Item part(String name){return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("coppermine:"+name)).orElseThrow();}
    @GameTest(template="test_room",timeoutTicks=3100)
    public static void fireEightRealPelletsAndHeatTheFinalPressChargeOnce(GameTestHelper h) {
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(3,13,3));var fire=at.below();var head=at.above(2);var kiln=at.south(3);
        l.setBlockAndUpdate(at,AllBlocks.BASIN.getDefaultState());
        l.setBlockAndUpdate(head,AllBlocks.MECHANICAL_PRESS.getDefaultState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.EAST));RollCrusherGameTests.motor(l,head.west(),Direction.EAST,128);
        l.setBlockAndUpdate(kiln,Blocks.FURNACE.defaultBlockState());var oven=(FurnaceBlockEntity)l.getBlockEntity(kiln);
        var press=(MechanicalPressBlockEntity)l.getBlockEntity(head);var basin=(BasinBlockEntity)l.getBlockEntity(at);
        net.neoforged.neoforge.items.IItemHandler in=basin.getInputInventory(),out=basin.getOutputInventory();var dust=part("coal_dust");var pellet=part("carbon_pellet");var fired=part("fired_carbon_pellet");
        var witness=IntegratedKilnGameTests.actor(h,kiln);
        witness.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        witness.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(Items.PAPER));
        var departed=IntegratedKilnGameTests.actor(h,at);
        departed.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        departed.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(Items.PAPER));
        var finalDraw=l.getRecipeManager().byKey(Copperline.id("compacting/diamond_from_carbon")).orElseThrow().value();
        h.startSequence().thenWaitUntil(()->h.assertTrue(Math.abs(press.getSpeed())==128,"waiting for mechanical press"))
        .thenExecute(()->{put(h,in,new ItemStack(dust,64),64);put(h,in,new ItemStack(Items.FLINT,8),8);})
        .thenWaitUntil(()->h.assertTrue(count(out).getOrDefault(pellet,0)==8,"unheated press made "+count(out)+" from coal dust and flint, remaining="+count(in)))
        .thenExecute(()->{
            h.assertTrue(count(in).isEmpty()&&count(out).size()==1,"wrong or extra carbon products");
            FanWorksGameTests.click(witness,kiln,Direction.SOUTH,true);
            h.assertTrue(!MiningProof.carbon(witness),"a cold furnace gave credit");
            ItemStack charge=ItemStack.EMPTY;
            for(int i=0;i<out.getSlots();i++)if(out.getStackInSlot(i).is(pellet)){charge=out.extractItem(i,8,false);break;}
            h.assertTrue(charge.getCount()==8,"could not remove eight real carbon pellets");oven.setItem(0,charge);oven.setItem(1,new ItemStack(Items.COAL));
        }).thenWaitUntil(()->h.assertTrue(oven.getItem(2).is(fired)&&oven.getItem(2).getCount()==8,"waiting for furnace to fire all eight pellets"))
        .thenExecute(()->{
            h.assertTrue(MiningProof.carbon(witness),"a fired pellet missed its witness");
            FanWorksGameTests.click(witness,at,Direction.SOUTH,true);
            FanWorksGameTests.click(departed,at,Direction.SOUTH,true);
            departed.setPos(at.getX()+12,at.getY(),at.getZ());
            put(h,in,oven.removeItem(2,8),8);put(h,in,new ItemStack(Items.QUARTZ),1);h.assertTrue(!BasinRecipe.match(basin,finalDraw),"unheated basin accepted the high-heat charge");})
        .thenIdle(100).thenExecute(()->{
            h.assertTrue(!MiningProof.diamond(witness),"a simulated or cold press gave credit");
            h.assertTrue(count(in).getOrDefault(fired,0)==8&&count(in).getOrDefault(Items.QUARTZ,0)==1&&count(out).isEmpty(),"cold power spent material or produced diamond");
            l.setBlockAndUpdate(fire,AllBlocks.BLAZE_BURNER.getDefaultState().setValue(BlazeBurnerBlock.HEAT_LEVEL,BlazeBurnerBlock.HeatLevel.SMOULDERING));
            h.assertTrue(!BasinRecipe.match(basin,finalDraw),"unfed captured burner qualified as heated");
            var fuel=new ItemStack(Items.COAL);var lit=BlazeBurnerBlock.tryInsert(l.getBlockState(fire),l,fire,fuel,false,true,false);
            h.assertTrue(lit.getResult().consumesAction()&&fuel.isEmpty(),"real burner refused coal: "+lit+" "+fuel);
        }).thenWaitUntil(()->h.assertTrue(count(out).getOrDefault(Items.DIAMOND,0)==1,"heated press did not deliver diamond; heat="+l.getBlockState(fire)+" matches="+BasinRecipe.match(basin,finalDraw)+" input="+count(in)+" output="+count(out)))
        .thenIdle(120).thenExecute(()->{
            h.assertTrue(count(in).isEmpty()&&count(out).equals(java.util.Map.of(Items.DIAMOND,1)),"finished charge repeated or left material");
            h.assertTrue(MiningProof.diamond(witness)&&!MiningProof.diamond(departed)&&witness.getMainHandItem().is(Items.PAPER),
                    "heated diamond missed its witness, credited an absent player or spent paper");
            LogUtils.getLogger().info("QUARRY_DIAMOND unheated press 64 coal dust + 8 flint -> 8 pellets; vanilla furnace one coal -> 8 fired; cold and unfed final basin refused; fueled burner and 1 quartz -> exactly 1 diamond");
        }).thenSucceed();
    }
}
