package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.AllBlocks;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class CobbleSourceGameTests {
    @GameTest(template="test_room",timeoutTicks=1200)
    public static void handMinedSpringCanBeRetrofittedWithADrill(GameTestHelper h){
        var level=h.getLevel();var rock=h.absolutePos(new BlockPos(4,36,4));
        // Four cells in a straight trench: source water, one-deeper drain, product, source lava.
        for(int x=-3;x<=2;x++)for(int z=-1;z<=1;z++){
            var p=rock.offset(x,0,z);level.setBlockAndUpdate(p.below(2),Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(p.below(),Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(p,x==-3||x==2||z!=0?Blocks.STONE.defaultBlockState():Blocks.AIR.defaultBlockState());
        }
        level.setBlockAndUpdate(rock.west().below(),Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(rock.below(2),Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(rock.below(),Blocks.HOPPER.defaultBlockState());
        level.setBlockAndUpdate(rock.west(2),Blocks.WATER.defaultBlockState());
        var bin=(Container)level.getBlockEntity(rock.below(2));
        var player=CopperlineGameTests.actor(level,new GameProfile(UUID.randomUUID(),"WaterTender"));
        player.setPos(rock.getX()+.5,rock.getY()+1,rock.getZ()+1.5);
        player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.STONE_PICKAXE));
        h.startSequence().thenWaitUntil(()->h.assertTrue(level.getFluidState(rock.west().below()).is(Fluids.FLOWING_WATER),"wait for water in drain"))
        .thenExecute(()->level.setBlockAndUpdate(rock.east(),Blocks.LAVA.defaultBlockState()))
        .thenWaitUntil(()->h.assertTrue(level.getBlockState(rock).is(Blocks.COBBLESTONE),"first rock: "+level.getBlockState(rock)+" between "+level.getFluidState(rock.west())+" and "+level.getFluidState(rock.east())))
        .thenExecute(()->h.assertTrue(player.gameMode.destroyBlock(rock),"starter pick couldn't mine the first stone"))
        .thenWaitUntil(()->h.assertTrue(level.getBlockState(rock).is(Blocks.COBBLESTONE),"pick regeneration: "+level.getBlockState(rock)+" between "+level.getFluidState(rock.west())+" and "+level.getFluidState(rock.east())))
        .thenExecute(()->{
            var drill=rock.south();level.setBlockAndUpdate(drill,AllBlocks.MECHANICAL_DRILL.getDefaultState().setValue(BlockStateProperties.FACING,Direction.NORTH));
            OreAssayMachineGameTests.motor(level,drill.south(),Direction.NORTH);
        }).thenWaitUntil(()->h.assertTrue(bin.countItem(Items.COBBLESTONE)>=8,"waiting for 8 cobble from regenerated stone in the hopper barrel"))
        .thenExecute(()->{
            h.assertTrue(level.getFluidState(rock.east()).is(Fluids.LAVA)&&level.getFluidState(rock.west(2)).is(Fluids.WATER),"spring lost a source block");
            com.mojang.logging.LogUtils.getLogger().info("COBBLE SOURCE: stone pick mined first block, both sources remained, powered native drill and hopper supplied {} cobble in barrel",bin.countItem(Items.COBBLESTONE));
        })
        .thenSucceed();
    }
}
