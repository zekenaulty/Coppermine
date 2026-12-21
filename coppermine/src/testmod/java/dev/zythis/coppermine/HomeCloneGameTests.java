package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class HomeCloneGameTests {
    @GameTest(template="test_room",timeoutTicks=40)
    public static void clonePreservesSourceAndContents(GameTestHelper h){
        var level=h.getLevel();
        var source=h.absolutePos(new BlockPos(2,2,2));
        var target=h.absolutePos(new BlockPos(5,2,2));
        level.setBlockAndUpdate(source,Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(source.above(),Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(target.above(),Blocks.STONE.defaultBlockState());
        ((BarrelBlockEntity)level.getBlockEntity(source)).setItem(0,new ItemStack(Items.COPPER_INGOT,17));
        HomeClone.cloneBlocks(level,source,source.above(),source,target);
        h.assertTrue(level.getBlockState(source).equals(level.getBlockState(target)),"clone block state differs");
        h.assertTrue(level.getBlockEntity(target) instanceof BarrelBlockEntity,"clone container missing");
        var original=(BarrelBlockEntity)level.getBlockEntity(source);
        var copy=(BarrelBlockEntity)level.getBlockEntity(target);
        h.assertTrue(original.getItem(0).is(Items.COPPER_INGOT)&&original.getItem(0).getCount()==17,"original inventory changed");
        h.assertTrue(copy.getItem(0).is(Items.COPPER_INGOT)&&copy.getItem(0).getCount()==17,"clone inventory differs");
        h.assertTrue(level.getBlockState(target.above()).isAir(),"clone failed to preserve air");
        h.succeed();
    }
}
