package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import com.simibubi.create.content.logistics.funnel.AbstractHorizontalFunnelBlock;
import com.simibubi.create.content.logistics.funnel.BeltFunnelBlock;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.filtering.FilteringBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class MillingFunnelRoutingGameTests {
    private static int count(IItemHandler port,Item item){
        int n=0;for(int i=0;i<port.getSlots();i++){var stack=port.getStackInSlot(i);if(stack.is(item))n+=stack.getCount();}return n;
    }
    @GameTest(template="test_room",timeoutTicks=480)
    public static void mountedBrassFunnelObeysBothFiltersAfterClearingAndReopeningRear(GameTestHelper h){
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(3,4,3));var rear=at.south();
        l.setBlockAndUpdate(at,RefinerContent.MILLING_COLUMN.get().defaultBlockState().setValue(DryRefinerBlock.FACING,Direction.NORTH));
        var mill=(MillingColumnEntity)l.getBlockEntity(at);
        l.setBlockAndUpdate(at.west(),AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING,Direction.EAST));
        ((CreativeMotorBlockEntity)l.getBlockEntity(at.west())).generatedSpeed.setValue(128);
        // Mouth points away from the rear of the column. Pushing drops onto the depot under the funnel.
        l.setBlockAndUpdate(rear.below(),AllBlocks.DEPOT.getDefaultState());
        l.setBlockAndUpdate(rear,AllBlocks.BRASS_BELT_FUNNEL.getDefaultState()
                .setValue(AbstractHorizontalFunnelBlock.HORIZONTAL_FACING,Direction.SOUTH).setValue(BeltFunnelBlock.SHAPE,BeltFunnelBlock.Shape.PUSHING));
        var depot=(DepotBlockEntity)l.getBlockEntity(rear.below());
        var filter=BlockEntityBehaviour.get(l,rear,FilteringBehaviour.TYPE);
        var iron=BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("coppermine:iron_fines")).orElseThrow();
        var top=l.getCapability(Capabilities.ItemHandler.BLOCK,at,Direction.UP);
        var bottom=l.getCapability(Capabilities.ItemHandler.BLOCK,at,Direction.DOWN);
        h.assertTrue(l.getCapability(Capabilities.ItemHandler.BLOCK,at,Direction.SOUTH)==null,"plain column advertised a rear outlet");
        mill.setOrder(3);
        h.assertTrue(mill.setBottomSample(new ItemStack(iron))&&filter.setFilter(new ItemStack(iron)),"could not set up conflicting filters");
        var cachedRear=l.getCapability(Capabilities.ItemHandler.BLOCK,at,Direction.SOUTH);
        h.assertTrue(cachedRear!=null&&top.insertItem(0,new ItemStack(Items.GRAVEL),false).isEmpty(),"missing route or gravel feed");
        h.startSequence().thenWaitUntil(()->h.assertTrue(count(bottom,iron)==1&&count(cachedRear,Items.FLINT)==1,"one native gravel payout did not finish"))
        .thenIdle(40).thenExecute(()->{
            h.assertTrue(depot.getHeldItem().isEmpty()&&count(cachedRear,iron)==0&&count(bottom,Items.FLINT)==0,"brass funnel reached through machine filter");
            h.assertTrue(filter.setFilter(new ItemStack(Items.FLINT)),"could not set the funnel to flint");
        }).thenWaitUntil(()->h.assertTrue(depot.getHeldItem().is(Items.FLINT)&&depot.getHeldItem().getCount()==1,"real brass funnel failed to extract the complementary flint"))
        .thenExecute(()->{
            h.assertTrue(count(bottom,iron)==1&&count(cachedRear,Items.FLINT)==0,"wrong stock remaining after flint transfer");
            depot.setHeldItem(ItemStack.EMPTY);
            h.assertTrue(filter.setFilter(new ItemStack(iron))&&mill.setBottomSample(ItemStack.EMPTY),"could not clear routing");
            h.assertTrue(cachedRear.getSlots()==0&&l.getCapability(Capabilities.ItemHandler.BLOCK,at,Direction.SOUTH)==null,"cached rear remained open on clear");
        }).thenIdle(45).thenExecute(()->{
            h.assertTrue(depot.getHeldItem().isEmpty()&&count(bottom,iron)==1,"attached funnel extracted from disabled rear");
            h.assertTrue(mill.setBottomSample(new ItemStack(Items.FLINT)),"could not reverse split");
        }).thenWaitUntil(()->h.assertTrue(depot.getHeldItem().is(iron)&&depot.getHeldItem().getCount()==1,"same mounted funnel did not resume after reopening rear"))
        .thenIdle(30).thenExecute(()->h.assertTrue(count(bottom,iron)==0&&count(cachedRear,iron)==0&&depot.getHeldItem().getCount()==1,"duplicate iron after physical extraction"))
        .thenSucceed();
    }
}
