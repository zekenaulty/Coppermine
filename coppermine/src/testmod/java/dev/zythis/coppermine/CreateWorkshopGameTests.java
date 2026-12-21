package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.contraptions.bearing.MechanicalBearingBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import com.simibubi.create.content.logistics.funnel.AbstractHorizontalFunnelBlock;
import com.simibubi.create.content.logistics.funnel.BeltFunnelBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class CreateWorkshopGameTests {
    @GameTest(template="test_room",timeoutTicks=100)
    public static void createBearingReturnsLoadedTableWithPinAndFittings(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var l=h.getLevel();var t=b.table;
        var pinned=ProjectTableGameTests.marked(Items.OAK_LOG,"Drawing sample",1);
        var cargo=ProjectTableGameTests.marked(Items.IRON_INGOT,"Rail depot stock",31);
        t.setItem(4,pinned.copy());b.pin(b.open(b.p));t.installDrawer(true);t.installDrawer(true);t.setItem(251,cargo.copy());
        var mount=b.at.below();l.setBlockAndUpdate(mount,AllBlocks.MECHANICAL_BEARING.getDefaultState().setValue(BlockStateProperties.FACING,Direction.UP));
        var bearing=(MechanicalBearingBlockEntity)l.getBlockEntity(mount);
        h.runAtTickTime(5,()->{
            bearing.assemble();
            h.assertTrue(l.getBlockEntity(b.at)==null,"bearing did not lift the table: "+bearing.getLastAssemblyException());
            bearing.disassemble();
        });
        h.runAtTickTime(12,()->{
            var restored=l.getBlockEntity(b.at);
            h.assertTrue(restored instanceof ProjectTableEntity,"bearing did not place the table back");
            var table=(ProjectTableEntity)restored;
            h.assertTrue(table.drawerSlots()==243&&table.packedBarrelDrawers()==2&&table.isPinned()
                    &&ItemStack.matches(table.getItem(251),cargo)&&ItemStack.matches(table.getItem(4),pinned)&&ItemStack.matches(table.pattern(4),pinned),
                    "bearing round trip changed stock, upgrades or pinned recipe");
            h.assertTrue(l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new net.minecraft.world.phys.AABB(b.at).inflate(2)).isEmpty(),
                    "bearing removal spilled or duplicated stock or fittings");h.succeed();
        });
    }
    /** The block state Create uses for an andesite funnel mounted over a depot. Both run their real tickers. */
    private static DepotBlockEntity funnel(ServerLevel level, BlockPos machine, Direction side, boolean fromMachine) {
        var at=machine.relative(side);
        level.setBlockAndUpdate(at.below(),AllBlocks.DEPOT.getDefaultState());
        level.setBlockAndUpdate(at,AllBlocks.ANDESITE_BELT_FUNNEL.getDefaultState()
                .setValue(AbstractHorizontalFunnelBlock.HORIZONTAL_FACING,side)
                .setValue(BeltFunnelBlock.SHAPE,fromMachine?BeltFunnelBlock.Shape.PUSHING:BeltFunnelBlock.Shape.PULLING));
        return (DepotBlockEntity)level.getBlockEntity(at.below());
    }

    @GameTest(template="test_room",timeoutTicks=150)
    public static void createFunnelsUseAllNineDrawerPagesAndLeaveTheProjectAlone(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var l=h.getLevel();var t=b.table;var m=b.open(b.p);
        t.installDrawer(true);t.installDrawer(true);
        var grid=ProjectTableGameTests.marked(Items.OAK_LOG,"A project for tomorrow",1);
        var sample=ProjectTableGameTests.marked(Items.OAK_LOG,"Sawyer's sample",1);
        t.setItem(4,grid.copy());b.pin(m);t.setItem(251,sample.copy());
        var out=funnel(l,b.at,Direction.EAST,true);
        h.runAtTickTime(55,()->{
            h.assertTrue(ItemStack.matches(out.getHeldItem(),sample)&&t.getItem(251).isEmpty(),"Create did not extract the labelled page-nine log to its depot: "+out.getHeldItem());
            h.assertTrue(t.isPinned()&&ItemStack.matches(t.pattern(4),grid)&&ItemStack.matches(t.getItem(4),grid),"funnel consumed the grid or its pinned sample");
            l.removeBlock(b.at.east(),false);
            for(int i=9;i<251;i++) t.setItem(i,ProjectTableGameTests.marked(Items.COBBLESTONE,"Sample "+i,64));
            var in=funnel(l,b.at,Direction.WEST,false);
            in.setHeldItem(new ItemStack(Items.COPPER_INGOT,3));
        });
        h.runAtTickTime(120,()->{
            var in=(DepotBlockEntity)l.getBlockEntity(b.at.west().below());
            h.assertTrue(in.getHeldItem().isEmpty()&&t.getItem(251).is(Items.COPPER_INGOT)&&t.getItem(251).getCount()==3,
                    "Create did not deliver the depot stock into the only free drawer slot: "+in.getHeldItem()+", "+t.getItem(251));
            h.assertTrue(t.isPinned()&&ItemStack.matches(t.getItem(4),grid)&&!m.getSlot(0).getItem().isEmpty(),"funnel insertion moved/crafted the project");
            h.succeed();
        });
    }

    @GameTest(template="test_room",timeoutTicks=560)
    public static void chuteKilnAndSideFunnelDeliverRealSmeltsToTheWorkbench(GameTestHelper h){
        var l=h.getLevel();var k=h.absolutePos(new BlockPos(3,5,3));var tablePos=k.east().below(3);
        l.setBlockAndUpdate(tablePos,ProjectTableContent.BLOCK.get().defaultBlockState());
        var table=(ProjectTableEntity)l.getBlockEntity(tablePos);
        table.installDrawer(false);
        for(int i=9;i<36;i++)table.setItem(i,ProjectTableGameTests.marked(Items.COBBLESTONE,"Sample "+i,64));
        l.setBlockAndUpdate(tablePos.above(),Blocks.HOPPER.defaultBlockState());
        l.setBlockAndUpdate(k,IntegrationContent.KILN.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.NORTH));
        var kiln=(IntegratedKilnEntity)l.getBlockEntity(k);
        var p=IntegratedKilnGameTests.actor(h,k);var menu=new IntegratedKilnMenu(7,p.getInventory(),kiln);p.containerMenu=menu;
        h.assertTrue(menu.clickMenuButton(p,IntegratedKilnMenu.SIDES),"could not open kiln side controls");
        h.assertTrue(menu.clickMenuButton(p,IntegratedKilnMenu.sideButton(MachineItemSides.Face.RIGHT,MachineItemSides.Mode.DISABLED)),
                "could not close right-hand outlet");
        funnel(l,k,Direction.EAST,true);
        l.setBlockAndUpdate(k.above(),AllBlocks.CHUTE.getDefaultState());
        l.setBlockAndUpdate(k.above(2),Blocks.BARREL.defaultBlockState());
        var feed=(Container)l.getBlockEntity(k.above(2));feed.setItem(0,new ItemStack(Items.RAW_COPPER,2));
        var fuelAt=k.west();l.setBlockAndUpdate(fuelAt,Blocks.HOPPER.defaultBlockState().setValue(BlockStateProperties.FACING_HOPPER,Direction.EAST));
        ((Container)l.getBlockEntity(fuelAt)).setItem(0,new ItemStack(Items.COAL,1));
        h.runAtTickTime(455,()->{
            h.assertTrue(feed.isEmpty()&&kiln.countItem(Items.COPPER_INGOT)==2&&table.countItem(Items.COPPER_INGOT)==0,
                    "expected two smelts held behind disabled side, feed="+feed.countItem(Items.RAW_COPPER)+" kiln="+kiln.countItem(Items.COPPER_INGOT)+" table="+table.countItem(Items.COPPER_INGOT));
            h.assertTrue(menu.clickMenuButton(p,IntegratedKilnMenu.sideButton(MachineItemSides.Face.RIGHT,MachineItemSides.Mode.OUTPUT)),
                    "right side did not accept Output while the funnel stayed attached");
        });
        h.runAtTickTime(535,()->{
            h.assertTrue(table.getItem(36).is(Items.COPPER_INGOT)&&table.getItem(36).getCount()==2
                    &&kiln.countItem(Items.COPPER_INGOT)==0,"mounted funnel did not resume after configuring side; expected both ingots on drawer page two");
            h.succeed();
        });
    }
}
