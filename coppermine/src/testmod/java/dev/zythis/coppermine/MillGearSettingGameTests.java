package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.gametest.*;
import java.util.UUID;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class MillGearSettingGameTests {
    @GameTest(template="test_room",timeoutTicks=340)
    public static void commonShaftKeepsIndependentGearsAndAddsOnlyFourWheelsPerUnit(GameTestHelper h){
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(2,6,3));
        HydraulicRigGameTests.flume(l,at.below().west(2),Direction.EAST,1,6);
        l.setBlockAndUpdate(at,WaterMillContent.STANDARD.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_AXIS,Direction.Axis.X));
        l.setBlockAndUpdate(at.east(),WaterMillContent.HEAVY.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_AXIS,Direction.Axis.X));
        HydraulicRigGameTests.gauge(l,at.east(2));
        var meter=HydraulicRigGameTests.meter(l,at.east(2));var a=(CompactWaterMillEntity)l.getBlockEntity(at);
        var b=(CompactWaterMillEntity)l.getBlockEntity(at.east());
        int top=a.maximumRpm();float su=a.availableBudget()+b.availableBudget();
        h.startSequence().thenWaitUntil(()->h.assertTrue(meter.getSpeed()==top&&meter.getNetworkCapacity()==su,"top gear bank has not settled"))
        .thenExecute(()->h.assertTrue(a.setSelectedRpm(32),"standard refused 32 RPM"))
        .thenWaitUntil(()->h.assertTrue(a.selectedRpm()==32&&b.selectedRpm()==top&&meter.getSpeed()==top&&meter.getNetworkCapacity()==su,"faster generator should lead both shafts at full combined native capacity"))
        .thenExecute(()->h.assertTrue(b.setSelectedRpm(32),"heavy refused 32 RPM"))
        .thenWaitUntil(()->h.assertTrue(meter.getSpeed()==32 && meter.getNetworkCapacity()==su,"both gears set but shaft reads "+meter.getSpeed()+" RPM / "+meter.getNetworkCapacity()+" SU"))
        .thenExecute(()->h.assertTrue(a.setSelectedRpm(64)&&!a.setSelectedRpm(4)&&!a.setSelectedRpm(37)&&!a.setSelectedRpm(512),"accepted an impossible ratio"))
        .thenWaitUntil(()->h.assertTrue(meter.getSpeed()==64&&b.selectedRpm()==32&&meter.getNetworkCapacity()==su,"upshift failed on common shaft"))
        .thenExecute(()->b.setSelectedRpm(4))
        .thenWaitUntil(()->h.assertTrue(b.selectedRpm()==4&&meter.getSpeed()==64&&meter.getNetworkCapacity()==su,"heavy minimum or common capacity was lost"))
        .thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=80)
    public static void selectedGearFollowsTheOpenMenuAndTheOriginalMill(GameTestHelper h){
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(3,4,3));
        var state=WaterMillContent.STANDARD.get().defaultBlockState();
        l.setBlockAndUpdate(at,state);
        var original=(CompactWaterMillEntity)l.getBlockEntity(at);
        var p=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"GearKeeper"));
        var other=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"OtherKeeper"));
        p.setPos(at.getX()+.5,at.getY(),at.getZ()+1.5);
        var menu=new CompactWaterMillMenu(9,p.getInventory(),original);
        int key=CompactWaterMillMenu.buttonFor(64);
        h.assertTrue(!menu.clickMenuButton(p,key),"unopened menu changed a physical gear");
        p.containerMenu=menu;
        h.assertTrue(menu.mayEdit()&&menu.clickMenuButton(p,key)&&original.selectedRpm()==64,"present authorized menu could not shift");
        h.assertTrue(!menu.clickMenuButton(p,2)&&!menu.clickMenuButton(p,255)&&!menu.clickMenuButton(other,key),"bad gear or unrelated player admitted");
        p.setPos(at.getX()+16,at.getY(),at.getZ());
        h.assertTrue(!menu.stillValid(p)&&!menu.clickMenuButton(p,5)&&original.selectedRpm()==64,"distant viewer shifted the machine");
        p.setPos(at.getX()+.5,at.getY(),at.getZ()+1.5);
        p.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
        h.assertTrue(!menu.clickMenuButton(p,5)&&original.selectedRpm()==64,"spectator changed settings");
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);p.containerMenu=menu;
        l.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());l.setBlockAndUpdate(at,state);
        var replacement=(CompactWaterMillEntity)l.getBlockEntity(at);
        h.assertTrue(!menu.stillValid(p)&&!menu.clickMenuButton(p,5)&&replacement.selectedRpm()==replacement.maximumRpm(),"stale panel affected the replacement mill");
        p.containerMenu=p.inventoryMenu;h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=180)
    public static void aMinedMillCarriesJustTheGearAndLegacySavesStayInTopGear(GameTestHelper h){
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(2,5,3));var to=at.south(4);
        var state=WaterMillContent.STANDARD.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_AXIS,Direction.Axis.X);
        HydraulicRigGameTests.flume(l,at.below().west(2),Direction.EAST,1,6);
        l.setBlockAndUpdate(at,state);l.setBlockAndUpdate(to.below(),Blocks.STONE.defaultBlockState());
        var mill=(CompactWaterMillEntity)l.getBlockEntity(at);var rpm=32;
        var p=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"GearMover"));var item=state.getBlock().asItem();
        h.startSequence().thenWaitUntil(()->h.assertTrue(mill.getGeneratedSpeed()==mill.maximumRpm(),"wait for old-style top speed"))
        .thenExecute(()->{
            var old=mill.saveCustomOnly(l.registryAccess());
            h.assertTrue(!old.contains("MillOutputRpm"),"default mill must retain old save shape");
            h.assertTrue(mill.setSelectedRpm(rpm)&&mill.getGeneratedSpeed()==rpm,"applied gear did not reach loaded drive");
            var restored=new CompactWaterMillEntity(at,state);restored.loadWithComponents(mill.saveWithoutMetadata(l.registryAccess()),l.registryAccess());
            h.assertTrue(restored.selectedRpm()==rpm,"gear lost on world-data round trip");
            restored.loadWithComponents(old,l.registryAccess());h.assertTrue(restored.selectedRpm()==mill.maximumRpm(),"legacy save migrated to a lower gear");
            old.putInt("MillOutputRpm",99);restored.loadWithComponents(old,l.registryAccess());h.assertTrue(restored.selectedRpm()==mill.maximumRpm(),"invalid save admitted arbitrary RPM");
            p.setPos(at.getX()+.5,at.getY(),at.getZ()+1.5);p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_PICKAXE));
            h.assertTrue(p.gameMode.destroyBlock(at),"mining failed");
            var drops=l.getEntitiesOfClass(ItemEntity.class,new AABB(at).inflate(1.5),e->e.getItem().is(item));
            h.assertTrue(drops.size()==1,"one mill should drop on mining");
            var drop=drops.getFirst();var stack=drop.getItem();
            h.assertTrue(CompactWaterMillEntity.carriedRpm(stack)==rpm&&stack.getMaxStackSize()==1&&!stack.has(DataComponents.BLOCK_ENTITY_DATA),"item lost gear or carried a live network");
            p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);drop.setNoPickUpDelay();drop.playerTouch(p);
            for(int i=0;i<p.getInventory().getContainerSize();i++)if(p.getInventory().getItem(i).is(item)){
                p.setItemInHand(InteractionHand.MAIN_HAND,p.getInventory().removeItemNoUpdate(i));break;
            }
            p.setPos(to.getX()+.5,to.getY(),to.getZ()+1.5);
            var hit=new BlockHitResult(Vec3.atCenterOf(to.below()).relative(Direction.UP,.5),Direction.UP,to.below(),false);
            p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,hit);
            h.assertTrue(p.getMainHandItem().isEmpty()&&l.getBlockEntity(to) instanceof CompactWaterMillEntity,"same dropped mill not placed");
            var moved=(CompactWaterMillEntity)l.getBlockEntity(to);
            h.assertTrue(moved.selectedRpm()==rpm && moved.getGeneratedSpeed()==0&&!moved.hasNetwork(),"dry relocated mill lost gear or imported old shaft or water");
            moved.setSelectedRpm(moved.maximumRpm());h.assertTrue(p.gameMode.destroyBlock(to),"remining failed");
            var reset=l.getEntitiesOfClass(ItemEntity.class,new AABB(to).inflate(1.5),e->e.getItem().is(item));
            h.assertTrue(reset.size()==1&&ItemStack.isSameItemSameComponents(reset.getFirst().getItem(),new ItemStack(item))&&reset.getFirst().getItem().getMaxStackSize()==64,"top gear must stack with new mills");
        }).thenSucceed();
    }
}
