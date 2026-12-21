package dev.zythis.coppermine;

import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import com.simibubi.create.content.kinetics.waterwheel.WaterWheelBlockEntity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class TownGameTests {
    @GameTest(template="test_room", timeoutTicks=1300)
    public static void townProduction(GameTestHelper h) {
        var level=h.getLevel();
        var owned=new ArrayList<ChunkPos>();
        var lines=new ArrayList<BlockPos>();
        int i=0;
        for (String style:List.of("highland","river","crown")) {
            var at=new BlockPos(16000+512*i,66,16000);
            var settings=new StructurePlaceSettings().addProcessor(JigsawReplacementProcessor.INSTANCE);
            for (int age=1;age<=4;age++) {
                var key=ResourceLocation.parse("coppermine:towns/"+style+"/"+age);
                var site=FortTownReview.terrain(at,i*4+age-1);
                var center=site.site().center();
                var bounds=site.getBoundingBox();
                h.assertTrue(NearbyVillages.within(center.offset(-191,0,0),center)
                        && !NearbyVillages.overlapsHome(bounds,center.offset(-191,0,0)),style+" home");
                if (age==4) h.assertTrue(NearbyVillages.overlapsHome(bounds,center.offset(-135,0,-135)),
                        "diagonal approach would overlap the home reserve");
                for (int x:new int[]{bounds.minX(),bounds.maxX()}) for (int z:new int[]{bounds.minZ(),bounds.maxZ()})
                    h.assertTrue(Math.abs((x>>4)-(center.getX()>>4))<=8 && Math.abs((z>>4)-(center.getZ()>>4))<=8,"reach");
                var town=level.getStructureManager().get(key).orElseThrow();
                h.assertTrue(town.getSize().getX()==195,key.toString());
                var revision=age==1 ? town : level.getStructureManager().get(
                        ResourceLocation.parse("coppermine:towns/"+style+"/upgrade_"+age)).orElseThrow();
                h.assertTrue(revision.placeInWorld(level,at,at,settings,RandomSource.create(i),3),style+" "+age);
                if (age!=4) continue;
                for (var pos:List.of(at.offset(19,4,72),at.offset(45,4,72),at.offset(33,4,36),at.offset(43,4,36))) {
                    lines.add(pos);
                    var chunk=new ChunkPos(pos);
                    if (level.setChunkForced(chunk.x,chunk.z,true)) owned.add(chunk);
                }

            }
            i++;
        }
        for (var pos:lines) {
            var mill=(MillstoneBlockEntity)level.getBlockEntity(pos);
            h.assertTrue(mill!=null,"Missing mill "+pos);
            mill.inputInv.setStackInSlot(0,new ItemStack(Items.COBBLESTONE));
        }
        h.succeedWhen(()->{
            for (var pos:lines) {
                var wheel=(WaterWheelBlockEntity)level.getBlockEntity(pos.offset(0,-1,-5));
                h.assertTrue(wheel!=null && HydraulicCommission.waterDriven(wheel),"Wheel "+pos);
                var barrel=(BarrelBlockEntity)level.getBlockEntity(pos.below(3));
                h.assertTrue(barrel!=null && barrel.countItem(Items.SAND)>0,"Delivery "+pos);
            }
            for (var c:owned) level.setChunkForced(c.x,c.z,false);
        });
    }
}
