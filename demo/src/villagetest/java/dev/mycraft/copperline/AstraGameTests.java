package dev.mycraft.copperline;

import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import java.util.ArrayList;
import java.util.HashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public final class AstraGameTests {
    @GameTest(template="test_room",timeoutTicks=1400)
    public static void atlas(GameTestHelper h) {
        var level=h.getLevel();
        var catalog=AstraVillage.book();
        h.assertTrue(catalog.plots().size()==37 && catalog.regions().size()==3,"Missing Astra content");
        var owned=new HashSet<ChunkPos>();
        var mills=new ArrayList<BlockPos>();
        int index=0;
        for (var entry:catalog.plots().entrySet()) {
            var at=new BlockPos(6400+(index%7)*64,110,6400+(index/7)*64);
            var key=entry.getKey();
            var box=new AABB(at).expandTowards(46,49,47);
            for (var resident:level.getEntitiesOfClass(Villager.class,box)) resident.discard();
            AstraVillage.place(level,at.below(entry.getValue().grade()),key);
            var residents=level.getEntitiesOfClass(Villager.class,box);
            h.assertTrue(residents.size()==1 && residents.getFirst().getName().getString().equals(entry.getValue().resident()),key+" cast");
            for (int z=1;z<10;z++)
                h.assertTrue(level.isEmptyBlock(at.offset(22,1,z)) && level.isEmptyBlock(at.offset(22,2,z)),key+" approach");
            index++;
        }
        for (var entry:catalog.regions().entrySet()) {
            var region=entry.getValue();
            h.assertTrue(region.plots().keySet().equals(catalog.plots().keySet()),"Missing district");
            var sites=new HashSet<Integer>();
            for (var xy:region.plots().values()) {
                int radius=Math.max(Math.abs(xy[0]),Math.abs(xy[1]));
                h.assertTrue(radius>=3 && radius<=4 && sites.add(xy[0]*10+xy[1]),"Overlapping district");
            }
            var at=new BlockPos(8192+256*(index++-37),110,8192);
            for (int[] pair:new int[][]{{19,72},{45,72},{33,36},{43,36}}) {
                var mill=at.offset(pair[0],4,pair[1]);
                var c=new ChunkPos(mill);
                if (level.setChunkForced(c.x,c.z,true)) owned.add(c);
                mills.add(mill);
            }
            var court=new AABB(at).expandTowards(194,49,194);
            for (var villager:level.getEntitiesOfClass(Villager.class,court)) villager.discard();
            AstraVillage.place(level,at,entry.getKey());
            var crew=level.getEntitiesOfClass(Villager.class,court);
            h.assertTrue(crew.size()==4 && crew.stream().allMatch(v -> region.crew().stream()
                .anyMatch(bio -> bio.startsWith(v.getName().getString()+" "))),"Missing crew "+entry.getKey());
        }
        for (var pos:mills) {
            var mill=(MillstoneBlockEntity)level.getBlockEntity(pos);
            h.assertTrue(mill!=null,"Missing mill "+pos);
            mill.inputInv.setStackInSlot(0,new ItemStack(Items.COBBLESTONE));
        }
        h.succeedWhen(()->{
            for (var pos:mills) {
                var barrel=(BarrelBlockEntity)level.getBlockEntity(pos.below(3));
                h.assertTrue(barrel!=null && barrel.countItem(Items.SAND)>0,"Delivery "+pos);
            }
            for (var c:owned) level.setChunkForced(c.x,c.z,false);
        });
    }
}
