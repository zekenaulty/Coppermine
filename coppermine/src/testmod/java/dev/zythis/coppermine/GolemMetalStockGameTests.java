package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static dev.zythis.coppermine.AdvancedWorksGameTests.*;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class GolemMetalStockGameTests {
    @GameTest(template="test_room",timeoutTicks=1800)
    public static void aDiamondOrderUsesCarbonThroughTheRefineryDespiteAvailableBlocks(GameTestHelper h){
        var refinery=plant(h,new BlockPos(4,3,4),128);
        refinery.cobbleEnabled=refinery.deepslateEnabled=refinery.refiningEnabled=false;
        var table=refinery.table();
        var artisan=ArtisanGolemGameTests.artisan(h,table,Direction.NORTH);
        h.getLevel().setBlockAndUpdate(artisan.getBlockPos().below(),com.simibubi.create.AllBlocks.BLAZE_BURNER.getDefaultState()
                .setValue(com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HEAT_LEVEL,
                        com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel.KINDLED));
        com.simibubi.create.content.processing.burner.BlazeBurnerBlock.tryInsert(
                h.getLevel().getBlockState(artisan.getBlockPos().below()),h.getLevel(),artisan.getBlockPos().below(),
                new ItemStack(Items.LAVA_BUCKET),false,false,false);
        put(table,"minecraft:diamond_block",1);put(table,"coppermine:coal_dust",64);
        put(table,"minecraft:flint",8);put(table,"minecraft:quartz",1);
        artisan.select(new ItemStack(Items.DIAMOND),null);
        artisan.configureProduction(new ProductionSettings(ProductionPolicy.KEEP_STOCK,1));
        h.succeedWhen(()->h.assertTrue(table.countItem(Items.DIAMOND)==1 && table.countItem(Items.DIAMOND_BLOCK)==1
                && table.countItem(item("coppermine:coal_dust"))==0 && table.countItem(Items.FLINT)==0,
                "diamond carbon route incomplete: "+artisan.status()));
    }
    @GameTest(template="test_room",timeoutTicks=250)
    public static void anExplicitUnpackingOrderCanUseStock(GameTestHelper h){
        var table=WorkshopPlanningGameTests.table(h,new BlockPos(4,3,4));
        var mixer=golem(h,table,true,Direction.NORTH);
        var recipe=ResourceLocation.parse("minecraft:iron_ingot_from_iron_block");
        put(table,"minecraft:iron_block",1);
        mixer.select(new ItemStack(Items.IRON_INGOT),recipe);
        mixer.configureProduction(new ProductionSettings(ProductionPolicy.KEEP_STOCK,9));
        h.runAfterDelay(160,()->{
            h.assertTrue(table.countItem(Items.IRON_BLOCK)==0 && table.countItem(Items.IRON_INGOT)==9,
                    "explicit conversion should remain available: "+mixer.status());
            h.succeed();
        });
    }
    @GameTest(template="test_room")
    public static void diamondDefaultsToCarbonAndCanStillBeManuallyUnpacked(GameTestHelper h){
        var table=WorkshopPlanningGameTests.table(h,new BlockPos(4,3,4));
        var artisan=ArtisanGolemGameTests.artisan(h,table,Direction.NORTH);
        var diamonds=new ItemStack(Items.DIAMOND);
        artisan.select(diamonds,null);
        h.assertTrue(artisan.mode()==ArtisanGolemEntity.Mode.PROCESS
                && artisan.selected().equals(Copperline.id("compacting/diamond_from_carbon")),"diamond ignored the carbon stream");
        var unpack=ResourceLocation.parse("minecraft:diamond");
        artisan.nextMode();
        artisan.select(diamonds,unpack);
        h.assertTrue(unpack.equals(artisan.selected()),"manual recipe choice was overridden");
        h.succeed();
    }
}
