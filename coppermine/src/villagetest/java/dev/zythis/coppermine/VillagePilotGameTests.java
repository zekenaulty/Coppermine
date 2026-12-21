package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class VillagePilotGameTests {
    @GameTest(template = "village_lot")
    public static void dispatchRetainsTableAndDeliveryBarrels(GameTestHelper h) {
        var level = h.getLevel();
        var origin = h.absolutePos(new BlockPos(0, 1, 0));
        var template = level.getStructureManager().get(ResourceLocation.parse("coppermine:village_pilot/dispatch_post")).orElseThrow();
        var settings = new StructurePlaceSettings().addProcessor(JigsawReplacementProcessor.INSTANCE);
        h.assertTrue(template.placeInWorld(level, origin, origin, settings, RandomSource.create(17), 3), "placement failed");
        h.assertTrue(level.getBlockEntity(origin.offset(4,1,4)) instanceof ProjectTableEntity, "missing Project Table");
        for (var pos : new BlockPos[]{origin.offset(5,1,2), origin.offset(6,1,6)}) {
            var barrel = (BarrelBlockEntity) level.getBlockEntity(pos);
            barrel.setItem(0, new ItemStack(Items.PAPER, 8));
            h.assertTrue(barrel.removeItem(0, 8).getCount() == 8, "delivery storage failed");
        }
        for (int z = 0; z <= 3; z++)
            for (int y = 1; y <= 2; y++)
                h.assertTrue(level.getBlockState(origin.offset(4,y,z)).isAir(), "blocked front delivery");
        h.succeed();
    }
}
