package dev.zythis.coppermine;

import java.util.*;
import com.simibubi.create.AllBlocks;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.*;
import net.neoforged.neoforge.items.*;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class PrecisionExtractionGameTests {
    private static Item dust(){return net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("coppermine:coal_dust"));}
    private static ExtractionPolicy ratio(){
        var p=new ExtractionPolicy();p.mode=ExtractionPolicy.Mode.RECIPE_RATIO;
        p.ghosts[0]=new ItemStack(dust(),8);p.ghosts[1]=new ItemStack(Items.FLINT,1);return p;
    }
    private static int count(List<ItemStack> s,Item item){return s.stream().filter(t->t.is(item)).mapToInt(ItemStack::getCount).sum();}
    private static PrecisionExtractorEntity place(GameTestHelper h,BlockPos at,Direction output){
        h.getLevel().setBlockAndUpdate(at,(output==Direction.DOWN?PrecisionContent.CHUTE:PrecisionContent.FUNNEL).get().defaultBlockState().setValue(PrecisionExtractorBlock.FACING,output));
        return (PrecisionExtractorEntity)h.getLevel().getBlockEntity(at);
    }
    private static net.minecraft.world.Container chest(GameTestHelper h,BlockPos p){
        h.getLevel().setBlockAndUpdate(p,Blocks.BARREL.defaultBlockState());return (net.minecraft.world.Container)h.getLevel().getBlockEntity(p);
    }
    @GameTest(template="test_room")
    public static void policyFairnessBatchWaitingAndCursorReload(GameTestHelper h){
        var inv=new ItemStackHandler(14);
        for(int i=0;i<12;i++)inv.setStackInSlot(i,new ItemStack(Items.FLINT,64));
        inv.setStackInSlot(12,new ItemStack(dust(),64));var p=new ExtractionPolicy();
        p.mode=ExtractionPolicy.Mode.ITEM_ROUND_ROBIN;
        var a=p.reserve(inv);h.assertTrue(count(a,Items.FLINT)==1,"first distinct type");
        var copy=new ExtractionPolicy();copy.load(p.save(h.getLevel().registryAccess()),h.getLevel().registryAccess());
        h.assertTrue(count(copy.reserve(inv),dust())==1,"type cursor lost after reload");
        p=new ExtractionPolicy();p.mode=ExtractionPolicy.Mode.SLOT_ROUND_ROBIN;
        h.assertTrue(count(p.reserve(inv),Items.FLINT)==1&&p.cursor==1,"slot cursor did not advance");
        p=new ExtractionPolicy();h.assertTrue(count(p.reserve(inv),Items.FLINT)==1&&count(p.reserve(inv),Items.FLINT)==1,"first match changed");
        var r=ratio();inv.setStackInSlot(12,new ItemStack(dust(),7));int before=inv.getStackInSlot(0).getCount();
        h.assertTrue(r.reserve(inv).isEmpty()&&inv.getStackInSlot(0).getCount()==before,"short batch spent flint");
        inv.setStackInSlot(12,new ItemStack(dust(),64));
        for(int i=0;i<8;i++){var paid=r.reserve(inv);h.assertTrue(count(paid,dust())==8&&count(paid,Items.FLINT)==1,"ratio drift");}
        h.assertTrue(r.reserve(inv).isEmpty(),"flint flooded after coal ran out");h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=180)
    public static void chuteFeedsRealBasinInExactRatioAndStopsOnEmptyFeed(GameTestHelper h){
        var at=h.absolutePos(new BlockPos(3,15,3));var l=h.getLevel();var e=place(h,at,Direction.DOWN);
        var src=chest(h,at.above());src.setItem(0,new ItemStack(Items.FLINT,64));src.setItem(1,new ItemStack(dust(),16));
        l.setBlockAndUpdate(at.below(),AllBlocks.BASIN.getDefaultState());e.policy.load(ratio().save(l.registryAccess()),l.registryAccess());e.policy.stockLimit=16;e.changed();
        var target=l.getCapability(Capabilities.ItemHandler.BLOCK,at.below(),Direction.UP);
        h.assertTrue(target!=null,"Basin input capability missing");
        h.startSequence().thenIdle(95).thenExecute(()->{
            int coal=0,flint=0;for(int i=0;i<target.getSlots();i++){var s=target.getStackInSlot(i);if(s.is(dust()))coal+=s.getCount();if(s.is(Items.FLINT))flint+=s.getCount();}
            h.assertTrue(coal==16&&flint==2&&src.countItem(Items.FLINT)==62&&e.buffered()==0,"Basin ratio or starvation changed "+coal+"/"+flint);
        }).thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=170)
    public static void horizontalOutletFeedsCreateDepotWithoutLooseOverflow(GameTestHelper h){
        var at=h.absolutePos(new BlockPos(3,15,3));var l=h.getLevel();var e=place(h,at,Direction.EAST);
        var src=chest(h,at.west());src.setItem(0,new ItemStack(Items.FLINT,32));
        l.setBlockAndUpdate(at.east().below(),AllBlocks.DEPOT.getDefaultState());e.policy.amount=8;e.policy.stockLimit=16;e.changed();
        h.startSequence().thenIdle(72).thenExecute(()->{
            var depot=(com.simibubi.create.content.logistics.depot.DepotBlockEntity)l.getBlockEntity(at.east().below());
            h.assertTrue(depot.getHeldItem().is(Items.FLINT)&&depot.getHeldItem().getCount()==8,"depot must hold one eight-item parcel");
            h.assertTrue(src.countItem(Items.FLINT)+e.buffered()==24,"source and buffer lost items");
            var port=l.getCapability(Capabilities.ItemHandler.BLOCK,at.east().below(),Direction.UP);
            var grabbed=port.extractItem(0,8,false);h.assertTrue(grabbed.getCount()==8,"Create depot cannot be collected");
        }).thenIdle(48).thenExecute(()->{
            var depot=(com.simibubi.create.content.logistics.depot.DepotBlockEntity)l.getBlockEntity(at.east().below());
            h.assertTrue(depot.getHeldItem().getCount()==8,"outlet did not resume after collection");
        }).thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=200)
    public static void conduitKeepsRecipeTogetherAndClosedFaceStopsIt(GameTestHelper h){
        var at=h.absolutePos(new BlockPos(1,15,3));var l=h.getLevel();var e=place(h,at,Direction.EAST);
        var src=chest(h,at.west());src.setItem(0,new ItemStack(Items.FLINT,20));src.setItem(1,new ItemStack(dust(),32));
        for(int i=1;i<=3;i++)l.setBlockAndUpdate(at.east(i),SolarThermalContent.CONDUIT.get().defaultBlockState());
        var a=chest(h,at.east(2).north());var b=chest(h,at.east(3).south());
        ((CopperlineConduitEntity)l.getBlockEntity(at.east(2))).setItemMode(Direction.NORTH,CopperlineConduitEntity.ItemMode.INSERT);
        var end=(CopperlineConduitEntity)l.getBlockEntity(at.east(3));end.setItemMode(Direction.SOUTH,CopperlineConduitEntity.ItemMode.INSERT);
        e.policy.load(ratio().save(l.registryAccess()),l.registryAccess());e.changed();
        h.startSequence().thenIdle(95).thenExecute(()->{
            h.assertTrue(a.countItem(dust())==16&&a.countItem(Items.FLINT)==2&&b.countItem(dust())==16&&b.countItem(Items.FLINT)==2,"round robin split a batch across targets");
            end.setSideClosed(Direction.SOUTH,true);src.setItem(1,new ItemStack(dust(),8));
        }).thenIdle(48).thenExecute(()->{
            h.assertTrue(a.countItem(dust())==24&&a.countItem(Items.FLINT)==3&&b.countItem(dust())==16,"closed conduit outlet received stock");
        }).thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=160)
    public static void pulseReservesOneBatchAndReloadKeepsPaidGoods(GameTestHelper h){
        var at=h.absolutePos(new BlockPos(3,15,3));var l=h.getLevel();var e=place(h,at,Direction.DOWN);
        var src=chest(h,at.above());src.setItem(0,new ItemStack(Items.FLINT,64));src.setItem(1,new ItemStack(dust(),64));
        var dest=chest(h,at.below());for(int i=0;i<dest.getContainerSize();i++)dest.setItem(i,new ItemStack(Items.STONE,64));
        e.policy.load(ratio().save(l.registryAccess()),l.registryAccess());e.policy.redstone=ExtractionPolicy.Redstone.ONE_BATCH_PER_PULSE;e.changed();
        h.startSequence().thenIdle(20).thenExecute(()->{
            h.assertTrue(src.countItem(dust())==64,"pulse mode ran without signal");
            l.setBlockAndUpdate(at.north(),Blocks.REDSTONE_BLOCK.defaultBlockState());
        }).thenIdle(20).thenExecute(()->{
            h.assertTrue(e.buffered()==9&&src.countItem(dust())==56&&src.countItem(Items.FLINT)==63,"pulse batch not reserved exactly once");
            var tag=e.saveWithFullMetadata(l.registryAccess());e.loadWithComponents(tag,l.registryAccess());
            h.assertTrue(e.buffered()==9,"paid stock lost on load");
            dest.clearContent();
        }).thenIdle(60).thenExecute(()->{
            h.assertTrue(dest.countItem(dust())==8&&dest.countItem(Items.FLINT)==1&&src.countItem(dust())==56&&e.buffered()==0,"sustained signal repeated or lost the batch");
            var dropped=Block.getDrops(e.getBlockState(),l,at,e);
            h.assertTrue(dropped.size()==1&&dropped.getFirst().has(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA),"configured extraction policy not packed on break");
        }).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=1600)
    public static void extractorRunsRealCarbonPressWithoutFloodingFlint(GameTestHelper h){
        var l=h.getLevel();var basinPos=h.absolutePos(new BlockPos(5,13,3));var head=basinPos.above(2);
        l.setBlockAndUpdate(basinPos,AllBlocks.BASIN.getDefaultState());
        l.setBlockAndUpdate(head,AllBlocks.MECHANICAL_PRESS.getDefaultState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.EAST));
        RollCrusherGameTests.motor(l,head.east(),Direction.WEST,128);
        var e=place(h,basinPos.west(),Direction.EAST);
        var src=chest(h,basinPos.west(2));src.setItem(0,new ItemStack(Items.FLINT,64));src.setItem(1,new ItemStack(dust(),64));
        e.policy.load(ratio().save(l.registryAccess()),l.registryAccess());e.policy.stockLimit=16;e.changed();
        var basin=(com.simibubi.create.content.processing.basin.BasinBlockEntity)l.getBlockEntity(basinPos);
        var pellet=net.minecraft.core.registries.BuiltInRegistries.ITEM.get(Copperline.id("carbon_pellet"));
        h.startSequence().thenWaitUntil(()->h.assertTrue(MillingGradeGameTests.count((IItemHandler)basin.getOutputInventory()).getOrDefault(pellet,0)==8,"waiting for 8 real pressed carbon pellets"))
          .thenIdle(80).thenExecute(()->{
            h.assertTrue(src.countItem(Items.FLINT)==56&&src.countItem(dust())==0&&e.buffered()==0,"precision press source or reserved batch drifted");
            h.assertTrue(MillingGradeGameTests.count((IItemHandler)basin.getInputInventory()).isEmpty(),"surplus ingredients left in the Basin");
          }).thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=300)
    public static void actualCreateBeltAcceptsPrecisionOutletAndDeliversToChest(GameTestHelper h){
        var l=h.getLevel();var start=h.absolutePos(new BlockPos(2,12,3));var end=start.east(3);
        var shaft=AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.Z);
        l.setBlockAndUpdate(start,shaft);l.setBlockAndUpdate(end,shaft);
        com.simibubi.create.content.kinetics.belt.item.BeltConnectorItem.createBelts(l,start,end);
        RollCrusherGameTests.motor(l,start.north(),Direction.SOUTH,64);
        var e=place(h,start.above().west(),Direction.EAST);var src=chest(h,start.above().west(2));
        var dest=chest(h,end.east().above());e.policy.amount=4;
        l.setBlockAndUpdate(end.above(),AllBlocks.BRASS_BELT_FUNNEL.getDefaultState()
            .setValue(com.simibubi.create.content.logistics.funnel.AbstractHorizontalFunnelBlock.HORIZONTAL_FACING,Direction.WEST)
            .setValue(com.simibubi.create.content.logistics.funnel.BeltFunnelBlock.SHAPE,com.simibubi.create.content.logistics.funnel.BeltFunnelBlock.Shape.PULLING));
        var belt=(com.simibubi.create.content.kinetics.belt.BeltBlockEntity)l.getBlockEntity(start);
        h.startSequence().thenWaitUntil(()->h.assertTrue(Math.abs(belt.getSpeed())==64,"belt not powered"))
          .thenExecute(()->{
            if(belt.getMovementFacing()!=Direction.EAST)((com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity)l.getBlockEntity(start.north())).generatedSpeed.setValue(-64);
          }).thenIdle(12).thenExecute(()->src.setItem(0,new ItemStack(Items.FLINT,16)))
          .thenWaitUntil(()->h.assertTrue(dest.countItem(Items.FLINT)==16,"belt destination has "+dest.countItem(Items.FLINT)+" at movement "+belt.getMovementFacing()+" source "+src.countItem(Items.FLINT)+" reserved "+e.buffered()))
          .thenExecute(()->h.assertTrue(src.countItem(Items.FLINT)==0&&e.buffered()==0,"belt transfer lost or duplicated stock")).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=500)
    public static void cappedCoalCannotBlockFlintInTheSameReservedBatch(GameTestHelper h){
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(5,13,3));var head=at.above(2);
        l.setBlockAndUpdate(at,AllBlocks.BASIN.getDefaultState());
        l.setBlockAndUpdate(head,AllBlocks.MECHANICAL_PRESS.getDefaultState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.EAST));
        RollCrusherGameTests.motor(l,head.east(),Direction.WEST,128);
        var e=place(h,at.west(),Direction.EAST);var src=chest(h,at.west(2));
        src.setItem(0,new ItemStack(dust(),8));src.setItem(1,new ItemStack(Items.FLINT));
        e.policy.load(ratio().save(l.registryAccess()),l.registryAccess());e.policy.stockLimit=16;e.changed();
        var basin=(com.simibubi.create.content.processing.basin.BasinBlockEntity)l.getBlockEntity(at);
        RenewableQuarryGameTests.put(h,basin.getInputInventory(),new ItemStack(dust(),15),15);
        var pellet=net.minecraft.core.registries.BuiltInRegistries.ITEM.get(Copperline.id("carbon_pellet"));
        h.startSequence().thenWaitUntil(()->h.assertTrue(MillingGradeGameTests.count((IItemHandler)basin.getOutputInventory()).getOrDefault(pellet,0)==1&&e.buffered()==0,"capped coal blocked the owed flint"))
          .thenExecute(()->{
            var stock=MillingGradeGameTests.count((IItemHandler)basin.getInputInventory());
            h.assertTrue(stock.getOrDefault(dust(),0)==15&&stock.getOrDefault(Items.FLINT,0)==0,"wrong residue after capped recovery "+stock);
          }).thenSucceed();
    }
}
