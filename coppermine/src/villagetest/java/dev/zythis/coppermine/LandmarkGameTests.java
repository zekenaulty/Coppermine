package dev.zythis.coppermine;

import com.simibubi.create.content.kinetics.waterwheel.WaterWheelBlockEntity;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class LandmarkGameTests {
    @GameTest(template="test_room", timeoutTicks=1500)
    public static void landmarksStageTrial(GameTestHelper h) {
        var level = h.getLevel();
        var start = new BlockPos(18000, 130, 18000);
        var owned = new java.util.ArrayList<net.minecraft.world.level.ChunkPos>();
        int index = 0;
        for (String family : new String[]{"mill","gate","inn","stars"}) {
            for (int step=1;step<=4;step++) {
                var at = start.offset(index%4*64,0,index/4*64);
                if (family.equals("mill")) {
                    for (int x=0;x<3;x++) for (int z=0;z<2;z++) {
                        var c = new net.minecraft.world.level.ChunkPos(at.offset(x*16,0,z*16));
                        if (level.setChunkForced(c.x,c.z,true)) owned.add(c);
                    }
                }
                // This isolated server reuses its save. Remove the previous sparse trial before placing a revision.
                for (var pos:BlockPos.betweenClosed(at,at.offset(44,43,38)))
                    if (!level.isEmptyBlock(pos)) level.setBlock(pos,Blocks.AIR.defaultBlockState(),2|16);
                var name = family+"_"+step;
                var t = level.getStructureManager().get(ResourceLocation.parse("coppermine:landmarks/"+name)).orElseThrow();
                var settings = new StructurePlaceSettings().addProcessor(JigsawReplacementProcessor.INSTANCE);
                h.assertTrue(t.placeInWorld(level,at,at,settings,RandomSource.create(index++),3),name);
                h.assertTrue(level.getBlockState(at.offset(22,0,0)).is(Blocks.STONE_BRICKS),name+" missing entrance");
                for (int z=0;z<18;z++) for (int y=1;y<=2;y++)
                    h.assertTrue(level.getBlockState(at.offset(22,y,z)).isAir(),name+" blocked at "+z);
            }
        }
        for (int i=0;i<4;i++) for (int x : new int[]{17,27}) {
            var mill = (com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity)
                level.getBlockEntity(start.offset(i*64+x,4,17));
            mill.inputInv.setStackInSlot(0,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE));
        }
        h.succeedWhen(() -> {
            for (int i=0;i<4;i++) {
                var at = start.offset(i*64,0,0);
                for (int x : new int[]{17,27}) {
                    var wheel=(WaterWheelBlockEntity)level.getBlockEntity(at.offset(x,3,12));
                    var mill=(KineticBlockEntity)level.getBlockEntity(at.offset(x,4,17));
                    h.assertTrue(wheel != null && HydraulicCommission.waterDriven(wheel), "dry wheel "+i+" "+x);
                    h.assertTrue(mill != null && HydraulicCommission.running(mill), "unpowered stone "+i+" "+x);
                    var barrel=(net.minecraft.world.level.block.entity.BarrelBlockEntity)level.getBlockEntity(at.offset(x,1,17));
                    h.assertTrue(barrel.countItem(net.minecraft.world.item.Items.SAND)>0,"no sand "+i+" "+x);
                }
                if (i>0) h.assertTrue(level.getBlockEntity(at.offset(6,3,14)) instanceof MillingColumnEntity,"missing column");
            }
            for (var c:owned) level.setChunkForced(c.x,c.z,false);
        });
    }
}
