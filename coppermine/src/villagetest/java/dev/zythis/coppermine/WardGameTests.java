package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WardGameTests {
    @GameTest(template="test_room", timeoutTicks=1500)
    public static void wards(GameTestHelper h) {
        var level = h.getLevel();
        var pools = level.registryAccess().registryOrThrow(Registries.TEMPLATE_POOL);
        var at = new BlockPos(18000,130,18000);
        int index = 0;
        for (String style : new String[]{"highland","river","crown"}) {
            for (String family : new String[]{"keep","townhall","barracks","mayor","stables","farm","tower"}) {
                for (int step=1; step<=5; step++) {
                    String key = style+"/"+family+"_"+step;
                    place(h,key,at,index++);
                    for (int z=0;z<18;z++) for (int y=1;y<=2;y++)
                        h.assertTrue(level.isEmptyBlock(at.offset(22,y,z)),key+" blocked at "+z);
                }
            }
            for (String part : new String[]{"plain","corner","junction","cross","end","gate","arcade",
                    "buttress","gallery","guard","bastion","fork","citadel","beacon",
                    "timber_plain","timber_corner","timber_junction","timber_cross","timber_end","timber_gate","timber_arcade"}) {
                var tile = at.offset(64,0,0);
                place(h,style+"/wall/"+part,tile,index++);
                h.assertTrue(!level.isEmptyBlock(tile.offset(6,6,6)),part+" missing deck");
                for (int y=7;y<=8;y++)
                    h.assertTrue(level.isEmptyBlock(tile.offset(6,y,6)),part+" blocked deck");
            }
            var ring = at.offset(128,0,0);
            place(h,style+"/circuit",ring,index++);
            for (int z=0;z<38;z++) for (int y=1;y<=2;y++)
                h.assertTrue(level.isEmptyBlock(ring.offset(45,y,z)),style+" gate blocked at "+z);
            var pool = pools.getHolderOrThrow(ResourceKey.create(Registries.TEMPLATE_POOL,
                    ResourceLocation.parse("coppermine:citadel/"+style)));
            h.assertTrue(pool.value().size()==20,style+" missing weighted wall pieces");
            h.assertTrue(JigsawPlacement.generateJigsaw(level,pool,ResourceLocation.parse("coppermine:curtain"),
                    3,at.offset(320,0,0),false),style+" failed to grow wall");
            at = at.offset(0,0,128);
        }
        h.succeed();
    }

    private static void place(GameTestHelper h,String key,BlockPos at,int index) {
        var level = h.getLevel();
        var template = level.getStructureManager().get(ResourceLocation.parse("coppermine:wards/"+key)).orElseThrow();
        var size = template.getSize();
        // Sparse templates share a disposable plot. Clear it between stages and server runs.
        for (var pos:BlockPos.betweenClosed(at,at.offset(size.getX()-1,47,size.getZ()-1)))
            if (!level.isEmptyBlock(pos)) level.setBlock(pos,Blocks.AIR.defaultBlockState(),2|16);
        var settings = new StructurePlaceSettings().addProcessor(JigsawReplacementProcessor.INSTANCE);
        h.assertTrue(template.placeInWorld(level,at,at,settings,RandomSource.create(index),3),key);
        if (!key.contains("/wall/"))
            h.assertTrue(level.getBlockState(at.offset(size.getX()/2,0,0)).is(Blocks.STONE_BRICKS),key+" entrance");
    }
}
