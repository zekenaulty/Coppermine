package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class RemotePairGameTests {
    private static void pair(GameTestHelper h, BlockPos a, BlockPos b) {
        var player = OmniToolGameTests.smith(h);
        var tool = OmniToolGameTests.fresh();
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        player.setShiftKeyDown(true);
        for (var pos : new BlockPos[]{a,b}) {
            var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
            tool.onItemUseFirst(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        }
        player.setShiftKeyDown(false);
    }

    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void pairedPortsCarryAllDomainsAndUnlink(GameTestHelper h) {
        var l = h.getLevel();
        var a = h.absolutePos(new BlockPos(2, 2, 2));
        var b = a.east(3);
        for (var pos : new BlockPos[]{a,b}) {
            l.setBlockAndUpdate(pos, SolarThermalContent.REMOTE.get().defaultBlockState());
            l.setBlockAndUpdate(pos.south(), AllBlocks.FLUID_TANK.getDefaultState());
            l.setBlockAndUpdate(pos.above(), Blocks.BARREL.defaultBlockState());
        }
        l.setBlockAndUpdate(a.west(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        l.setBlockAndUpdate(b.east(), PowerContent.BATTERIES.get(0).get().defaultBlockState());
        var source = (CopperlineConduitEntity) l.getBlockEntity(a);
        var dest = (CopperlineConduitEntity) l.getBlockEntity(b);
        var tank = l.getCapability(Capabilities.FluidHandler.BLOCK,a.south(),Direction.NORTH);
        var receiver = l.getCapability(Capabilities.FluidHandler.BLOCK,b.south(),Direction.NORTH);
        tank.fill(new FluidStack(Fluids.WATER, 1000), IFluidHandler.FluidAction.EXECUTE);
        var input = (BarrelBlockEntity)l.getBlockEntity(a.above());
        var output = (BarrelBlockEntity)l.getBlockEntity(b.above());
        input.setItem(0, new ItemStack(Items.APPLE, 4));
        source.port(ConduitDomain.REDSTONE,Direction.WEST).extract = true;
        dest.port(ConduitDomain.REDSTONE,Direction.NORTH).insert = true;
        for (var domain : new ConduitDomain[]{ConduitDomain.FLUID, ConduitDomain.ITEM}) {
            var face = domain == ConduitDomain.ITEM ? Direction.UP : Direction.SOUTH;
            var port = source.port(domain,face);
            port.extract = true;
            port.control = ConduitPort.Control.ALWAYS;
            dest.port(domain,face).insert = true;
        }
        source.portsChanged();
        dest.portsChanged();
        h.assertTrue(FeNetwork.push(l,a,200,false)==0, "unpaired ends delivered FE");
        pair(h,a,b);
        h.assertTrue(b.equals(RemotePair.peer(source)), "Omni Tool did not pair the ends");
        h.assertTrue(SolarThermalNetwork.inspect(l,a).conduits()==2, "heat graph missed pair");
        h.assertTrue(FeNetwork.push(l,a,200,false)==200 && dest.energyLight()>0, "no FE over pair");
        h.startSequence().thenIdle(30).thenExecute(()->{
            h.assertTrue(output.getItem(0).getCount()==4 && input.isEmpty(),"lost or duplicated items");
            h.assertTrue(receiver.getFluidInTank(0).getAmount()==1000 && tank.getFluidInTank(0).isEmpty(),"lost fluid");
            h.assertTrue(dest.emit(Direction.NORTH)==15,"no wireless signal");
            pair(h,b,a);
            h.assertTrue(RemotePair.peer(source)==null && FeNetwork.push(l,a,200,false)==0, "stale pair");
        }).thenIdle(4).thenExecute(()->h.assertTrue(dest.emit(Direction.NORTH)==0,"stale signal")).thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void pairedCogsTransmitAndReleaseShaft(GameTestHelper h) {
        var l = h.getLevel();
        var a = h.absolutePos(new BlockPos(2,2,2));
        var b = a.south(3);
        var cog = SolarThermalContent.COG.get().defaultBlockState().setValue(RemoteCogBlock.FACING,Direction.EAST);
        l.setBlockAndUpdate(a,SolarThermalContent.DRIVE.get().withPropertiesOf(cog));
        l.setBlockAndUpdate(b,cog);
        l.setBlockAndUpdate(b.east(),AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.X));
        RollCrusherGameTests.motor(l,a.west(),Direction.EAST,32);
        var out = (KineticBlockEntity)l.getBlockEntity(b.east());
        h.startSequence().thenIdle(6).thenExecute(()->pair(h,a,b)).thenIdle(8).thenExecute(()->{
            h.assertTrue(out.getSpeed()==32,"remote shaft speed "+out.getSpeed());
            pair(h,a,b);
        }).thenIdle(8).thenExecute(()->h.assertTrue(out.getSpeed()==0,"shaft kept spinning after unlink"))
        .thenExecute(()->pair(h,b,a)).thenIdle(8).thenExecute(()->{
            h.assertTrue(out.getSpeed()==32,"reconnecting did not restart the shaft");
            l.removeBlock(a, false);
        }).thenIdle(8).thenExecute(()->h.assertTrue(out.getSpeed()==0,"breaking drive left a powered shaft")).thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void wireCarriesSignalAndExternalEnergyTogether(GameTestHelper h) {
        var l = h.getLevel();
        var a = h.absolutePos(new BlockPos(2,1,3));
        l.setBlockAndUpdate(a.west(),Blocks.REDSTONE_BLOCK.defaultBlockState());
        l.setBlockAndUpdate(a.east(2),PowerContent.BATTERIES.get(0).get().defaultBlockState());
        for (var p : new BlockPos[]{a, a.east()}) l.setBlockAndUpdate(p,LightingContent.WIRE.get().defaultBlockState());
        var cell = (PowerBatteryEntity)l.getBlockEntity(a.east(2));
        var wire = l.getCapability(Capabilities.EnergyStorage.BLOCK,a,Direction.WEST);
        h.startSequence().thenIdle(5).thenExecute(()->{
            h.assertTrue(l.getSignal(a.east(),Direction.WEST)==14,"missing wire signal");
            h.assertTrue(wire.receiveEnergy(200,true)==200 && cell.energy()==0,"simulation changed stored FE");
            h.assertTrue(wire.receiveEnergy(200,false)==200 && cell.energy()==200,"wire failed FE delivery");
            l.removeBlock(a.west(),false);
        }).thenIdle(20).thenExecute(()->h.assertTrue(l.getSignal(a.east(),Direction.WEST)==0,"wire latched")).thenSucceed();
    }
}
