package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public final class RandomTeleportGameTests {
    @GameTest(template="test_room", timeoutTicks=40)
    public static void randomTeleportRejectsUnsafeLandings(GameTestHelper h) {
        var level=h.getLevel();
        var feet=h.absolutePos(new BlockPos(3,2,3));
        level.setBlockAndUpdate(feet.below(),Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(feet,Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(feet.above(),Blocks.AIR.defaultBlockState());
        h.assertTrue(RandomTeleport.safe(level,feet),"dry stone landing rejected");
        for(var hazard:new net.minecraft.world.level.block.Block[]{Blocks.AIR,Blocks.LAVA,Blocks.WATER,Blocks.MAGMA_BLOCK,Blocks.CACTUS,Blocks.CAMPFIRE,Blocks.POWDER_SNOW}) {
            level.setBlockAndUpdate(feet.below(),hazard.defaultBlockState());
            h.assertTrue(!RandomTeleport.safe(level,feet),"unsafe floor accepted: "+hazard);
        }
        level.setBlockAndUpdate(feet.below(),Blocks.STONE.defaultBlockState());
        for(var hazard:new net.minecraft.world.level.block.Block[]{Blocks.WATER,Blocks.LAVA,Blocks.FIRE,Blocks.STONE}) {
            level.setBlockAndUpdate(feet,hazard.defaultBlockState());
            h.assertTrue(!RandomTeleport.safe(level,feet),"unsafe feet accepted: "+hazard);
        }
        level.setBlockAndUpdate(feet,Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(feet.above(),Blocks.STONE.defaultBlockState());
        h.assertTrue(!RandomTeleport.safe(level,feet),"blocked headroom accepted");
        level.setBlockAndUpdate(feet.above(),Blocks.AIR.defaultBlockState());
        h.assertTrue(feet.equals(RandomTeleport.findColumn(level,feet.getX(),feet.getZ(),feet.getY(),true)),"existing cavity not found");
        h.succeed();
    }
    @GameTest(template="test_room", timeoutTicks=40)
    public static void randomTeleportRejectsRoofAndFindsNearbyCavity(GameTestHelper h) {
        var level=h.getLevel();
        var feet=h.absolutePos(new BlockPos(3,2,3));
        level.setBlockAndUpdate(feet.below(),Blocks.BEDROCK.defaultBlockState());
        level.setBlockAndUpdate(feet,Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(feet.above(),Blocks.AIR.defaultBlockState());
        h.assertTrue(!RandomTeleport.safe(level,feet),"bedrock roof accepted");
        level.setBlockAndUpdate(feet.below(),Blocks.STONE.defaultBlockState());
        h.assertTrue(feet.equals(RandomTeleport.findColumn(level,feet.getX(),feet.getZ(),feet.getY()+1,true)),"nearby cavity not found");
        h.succeed();
    }
}
