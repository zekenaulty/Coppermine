package dev.zythis.coppermine;

import java.util.*;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class DungeonGameTests {
    @GameTest(template="test_room")
    public static void dungeonDoorSeamsJoinEveryRoomAndStairsConnectBothDecks(GameTestHelper h) {
        for (long seed : new long[]{0, -198665923, 716492}) {
            var maze = new DungeonLayout(seed);
            Set<Long> visited = new HashSet<>();
            record Cell(int x,int z) {}
            var frontier=new ArrayDeque<Cell>();
            frontier.add(new Cell(0,0));
            while(!frontier.isEmpty()){
                var cell=frontier.removeFirst();
                if(!visited.add(net.minecraft.world.level.ChunkPos.asLong(cell.x,cell.z)))continue;
                for (Direction dir : Direction.Plane.HORIZONTAL){
                    int x=cell.x+dir.getStepX(),z=cell.z+dir.getStepZ();
                    boolean open=maze.open(cell.x,64,cell.z,dir);
                    h.assertTrue(open==maze.open(x,64,z,dir.getOpposite()),"non-reciprocal door at "+cell);
                    if(open&&x>=-8&&x<8&&z>=-8&&z<8)frontier.add(new Cell(x,z));
                }
            }
            h.assertTrue(visited.size()==256,"rooms disconnected from whole-region entrance");
            for(int deck=DungeonLayout.LOWEST;deck<DungeonLayout.HIGHEST;deck+=DungeonLayout.DECK){
                int flights=0;
                for(int x=-4;x<0;x++)for(int z=0;z<4;z++)if(maze.stairsUp(x,deck,z)){
                    flights++;
                    h.assertTrue(!maze.stairsUp(x,deck+DungeonLayout.DECK,z),"flights overlap");
                    h.assertTrue(!maze.vault(x,deck,z)&&!maze.vault(x,deck+DungeonLayout.DECK,z),"vault occludes stairs");
                }
                h.assertTrue(flights==1,"missing region stair at "+deck);
            }
        }
        h.succeed();
    }

    @GameTest(template="test_room",batch="world_starts")
    public static void dungeonHoldsFitOneChunkAndAreReservedFromVaults(GameTestHelper h) {
        var first=DungeonContent.plot(0);var second=DungeonContent.plot(1);
        h.assertTrue(second.getX()-first.getX()==4096,"adjacent claims too close");
        var test=h.absolutePos(new net.minecraft.core.BlockPos(6,90,6));
        DungeonContent.buildBase(h.getLevel(),test);
        h.assertTrue(HubContent.safeHome(h.getLevel(),test),"hold has no clear arrival");
        h.assertTrue(h.getLevel().getBlockState(test.offset(0,0,4)).is(DungeonContent.GATE.get()),"hold has no exit");
        h.assertTrue(h.getLevel().getBlockState(test.offset(0,0,-4)).is(Blocks.AIR),"hold has no exploration doorway");
        h.assertTrue(DungeonLayout.reservedHome(first.getX()/64,first.getZ()/64,first.getY()-1),"hold overlaps a potential vault");
        h.succeed();
    }
}
