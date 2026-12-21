package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.*;
import java.util.List;
import java.util.UUID;

/** Advanced and Industrial mills: four of the tier below, sealed water, linkable like the originals. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class SealedWaterMillGameTests {
    static BlockPos place(GameTestHelper h,BlockPos relative,WaterMillTier tier){
        var at=h.absolutePos(relative);
        var block=WaterMillContent.ALL.stream().filter(m->m.get().tier==tier).findFirst().orElseThrow().get();
        h.getLevel().setBlockAndUpdate(at,block.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_AXIS,Direction.Axis.X));
        return at;
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void eachCompressedTierPacksFourOfTheTierBelow(GameTestHelper h){
        float compact=CompactWaterMillEntity.ratedCapacity(WaterMillTier.COMPACT),heavy=CompactWaterMillEntity.ratedCapacity(WaterMillTier.HEAVY);
        h.assertTrue(compact==1024&&heavy==2048,"Create's wheel capacities moved: compact "+compact+", heavy "+heavy);
        h.assertTrue(CompactWaterMillEntity.ratedCapacity(WaterMillTier.ADVANCED_COMPACT)==4*compact
            &&CompactWaterMillEntity.ratedCapacity(WaterMillTier.INDUSTRIAL_COMPACT)==16*compact,"compact line is not four per tier");
        h.assertTrue(CompactWaterMillEntity.ratedCapacity(WaterMillTier.ADVANCED_HEAVY)==4*heavy
            &&CompactWaterMillEntity.ratedCapacity(WaterMillTier.INDUSTRIAL_HEAVY)==16*heavy,"heavy line is not four per tier");
        // Each plan costs exactly four mills of the tier below plus buckets for the sealed reservoir.
        var plans=h.getLevel().getRecipeManager().getAllRecipesFor(IntegrationContent.PLANS.get());
        record Plan(String out,String below,int buckets){}
        for(var p:List.of(new Plan("advanced_compact_water_mill","compact_water_mill",1),new Plan("advanced_heavy_water_mill","heavy_water_mill",3),
                new Plan("industrial_compact_water_mill","advanced_compact_water_mill",1),new Plan("industrial_heavy_water_mill","advanced_heavy_water_mill",3))){
            var holder=plans.stream().filter(r->r.id().equals(ResourceLocation.parse("coppermine:integration/"+p.out()))).findFirst();
            h.assertTrue(holder.isPresent(),"missing plan "+p.out());
            var ings=holder.get().value().getIngredients();
            var below=AdvancedWorksGameTests.item("coppermine:"+p.below());
            long mills=ings.stream().filter(i->i.test(new ItemStack(below))).count();
            long buckets=ings.stream().filter(i->i.test(new ItemStack(Items.WATER_BUCKET))).count();
            h.assertTrue(mills==4&&buckets==p.buckets(),p.out()+" takes "+mills+" mills and "+buckets+" buckets");
        }
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=200)
    public static void sealedMillRunsDryAtFullCapacityAndReverses(GameTestHelper h){
        var l=h.getLevel();var at=place(h,new BlockPos(3,6,3),WaterMillTier.ADVANCED_HEAVY);
        HydraulicRigGameTests.gauge(l,at.east());
        var meter=HydraulicRigGameTests.meter(l,at.east());var mill=(CompactWaterMillEntity)l.getBlockEntity(at);
        h.assertTrue(l.getBlockState(at.below()).isAir(),"fixture should leave nothing under the mill");
        h.startSequence()
        .thenWaitUntil(()->h.assertTrue(meter.getSpeed()==256&&meter.getNetworkCapacity()==8192,"dry sealed mill reads "+meter.getSpeed()+" RPM / "+meter.getNetworkCapacity()+" SU"))
        .thenExecute(()->h.assertTrue(mill.setReversed(true),"sealed mill refused reverse"))
        .thenWaitUntil(()->h.assertTrue(meter.getSpeed()==-256&&meter.getNetworkCapacity()==8192,"reverse did not flip the shaft: "+meter.getSpeed()))
        .thenExecute(()->h.assertTrue(mill.setSelectedRpm(64),"sealed mill refused a lower gear"))
        .thenWaitUntil(()->h.assertTrue(meter.getSpeed()==-64&&meter.getNetworkCapacity()==8192,"sealed mill lost capacity in a lower gear"))
        .thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=200)
    public static void flowMillsCannotReverseAndSealedMillsShareAShaftWithThem(GameTestHelper h){
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(2,6,3));
        HydraulicRigGameTests.flume(l,at.below().west(2),Direction.EAST,1,6);
        l.setBlockAndUpdate(at,WaterMillContent.STANDARD.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_AXIS,Direction.Axis.X));
        place(h,new BlockPos(3,6,3),WaterMillTier.INDUSTRIAL_COMPACT);
        HydraulicRigGameTests.gauge(l,at.east(2));
        var meter=HydraulicRigGameTests.meter(l,at.east(2));
        var flow=(CompactWaterMillEntity)l.getBlockEntity(at);var sealed=(CompactWaterMillEntity)l.getBlockEntity(at.east());
        h.assertTrue(!flow.setReversed(true)&&!flow.reversed(),"a flume mill takes its direction from the current");
        h.succeedWhen(()->h.assertTrue(Math.abs(meter.getSpeed())==256&&meter.getNetworkCapacity()==1024+16384
            &&!sealed.isOverStressed(),"linked line reads "+meter.getSpeed()+" RPM / "+meter.getNetworkCapacity()+" SU"));
    }

    @GameTest(template="test_room",timeoutTicks=180)
    public static void reverseButtonNeedsASealedMillAndTheMinedMillKeepsIt(GameTestHelper h){
        var l=h.getLevel();var at=place(h,new BlockPos(3,4,3),WaterMillTier.ADVANCED_COMPACT);
        var mill=(CompactWaterMillEntity)l.getBlockEntity(at);var item=l.getBlockState(at).getBlock().asItem();
        var p=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"ValveKeeper"));
        p.setPos(at.getX()+.5,at.getY(),at.getZ()+1.5);
        var menu=new CompactWaterMillMenu(9,p.getInventory(),mill);p.containerMenu=menu;
        h.assertTrue(menu.clickMenuButton(p,CompactWaterMillMenu.REVERSE_BUTTON)&&mill.reversed(),"reverse button failed");
        h.assertTrue(menu.clickMenuButton(p,CompactWaterMillMenu.REVERSE_BUTTON)&&!mill.reversed(),"reverse button does not toggle back");
        menu.clickMenuButton(p,CompactWaterMillMenu.REVERSE_BUTTON);
        p.containerMenu=p.inventoryMenu;
        var restored=new CompactWaterMillEntity(at,l.getBlockState(at));
        restored.loadWithComponents(mill.saveWithoutMetadata(l.registryAccess()),l.registryAccess());
        h.assertTrue(restored.reversed(),"direction lost on world-data round trip");
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_PICKAXE));
        h.assertTrue(p.gameMode.destroyBlock(at),"mining failed");
        var drops=l.getEntitiesOfClass(ItemEntity.class,new AABB(at).inflate(1.5),e->e.getItem().is(item));
        h.assertTrue(drops.size()==1,"one mill should drop");
        var stack=drops.getFirst().getItem();
        h.assertTrue(CompactWaterMillEntity.carriedReverse(stack)&&stack.getMaxStackSize()==1&&!stack.has(DataComponents.BLOCK_ENTITY_DATA),"item lost its direction or carried a live network");
        h.succeed();
    }

    /** Line: mills to the west, refinery at the east end, all on one X shaft. */
    static AdvancedRefineryEntity refineryLine(GameTestHelper h,BlockPos refinery,WaterMillTier... mills){
        var e=AdvancedWorksGameTests.plant(h,refinery,0);
        var l=h.getLevel();var at=h.absolutePos(refinery);
        l.setBlockAndUpdate(at.west(),Blocks.AIR.defaultBlockState());
        for(int i=0;i<mills.length;i++)place(h,refinery.west(i+1),mills[i]);
        return e;
    }

    @GameTest(template="test_room",timeoutTicks=200)
    public static void oneAdvancedHeavyStallsTheRefineryAtFullSpeedButTwoCarryIt(GameTestHelper h){
        var one=refineryLine(h,new BlockPos(4,2,2),WaterMillTier.ADVANCED_HEAVY);
        var two=refineryLine(h,new BlockPos(4,2,6),WaterMillTier.ADVANCED_HEAVY,WaterMillTier.ADVANCED_HEAVY);
        // 58 SU/RPM x 256 RPM = 14,848 SU: over one Advanced Heavy (8,192), under two (16,384).
        h.succeedWhen(()->{
            h.assertTrue(one.isOverStressed(),"one Advanced Heavy should stall a 256 RPM refinery");
            h.assertTrue(!two.isOverStressed()&&Math.abs(two.getSpeed())==256,"two Advanced Heavy should carry it: "+two.getSpeed()+" RPM");
        });
    }

    @GameTest(template="test_room",timeoutTicks=2400)
    public static void industrialHeavyRunsTheRefineryAtFullSpeed(GameTestHelper h){
        var e=refineryLine(h,new BlockPos(4,2,4),WaterMillTier.INDUSTRIAL_HEAVY);
        e.cobbleEnabled=false;e.deepslateEnabled=false;
        // 40 piles of iron fines: each pile washes into two piles and fires into two ingots.
        for(int left=9*40;left>0;left-=64)AdvancedWorksGameTests.put(e.table(),"coppermine:iron_fines",Math.min(64,left));
        long[] first={-1};
        h.onEachTick(()->{if(first[0]<0&&e.table().countItem(Items.IRON_INGOT)>0)first[0]=h.getTick();});
        h.succeedWhen(()->{
            h.assertTrue(!e.isOverStressed()&&Math.abs(e.getSpeed())==256,"refinery not at full speed: "+e.getSpeed()+" · "+e.status());
            int ingots=e.table().countItem(Items.IRON_INGOT);
            h.assertTrue(ingots==80,"waiting for 80 ingots, have "+ingots+" · "+e.status());
            long span=h.getTick()-first[0];
            LogUtils.getLogger().info("[sealed-mills] Industrial Heavy refinery at 256 RPM: 80 iron ingots, first at tick {}, last {} ticks later ({} ingots/s steady state)",
                first[0],span,String.format("%.2f",79*20.0/Math.max(1,span)));
        });
    }
}
