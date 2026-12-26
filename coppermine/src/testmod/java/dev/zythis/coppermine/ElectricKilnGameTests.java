package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ElectricKilnGameTests {
    private static final int INPUT=IntegratedKilnEntity.baySlot(0,0), FUEL=IntegratedKilnEntity.baySlot(1,0);

    private static final class Rig {
        final ServerLevel level;
        final BlockPos pos;
        final IntegratedKilnEntity kiln;
        final ElectricKilnHeaterEntity heater;
        Rig(GameTestHelper h){
            level=h.getLevel();
            pos=h.absolutePos(new BlockPos(3,2,3));
            level.setBlockAndUpdate(pos,PowerContent.HEATER.get().defaultBlockState()
                    .setValue(ElectricKilnHeaterBlock.FACING,Direction.NORTH));
            level.setBlockAndUpdate(pos.above(),IntegrationContent.KILN.get().defaultBlockState());
            kiln=(IntegratedKilnEntity)level.getBlockEntity(pos.above());
            heater=(ElectricKilnHeaterEntity)level.getBlockEntity(pos);
            kiln.setHeatMode(IntegratedKilnEntity.HeatMode.MECHANICAL_ONLY);
        }
        IEnergyStorage port(Direction side){return level.getCapability(Capabilities.EnergyStorage.BLOCK,pos,side);}
        void stock(){kiln.setItem(INPUT,new ItemStack(Items.SAND,4));}
    }

    @GameTest(template="test_room",timeoutTicks=60)
    public static void simulatedAndConcurrentPortsShareOneWindowAndCannotHeatABasin(GameTestHelper h){
        var r=new Rig(h);
        var east=r.port(Direction.EAST);
        var rear=r.port(Direction.SOUTH);
        h.assertTrue(east!=null&&rear!=null&&r.port(Direction.WEST)!=null&&r.port(Direction.NORTH)==null&&
                r.port(Direction.UP)==null&&r.port(Direction.DOWN)==null&&r.port(null)==null,"expected two sides and rear only");
        h.assertTrue(east.receiveEnergy(900,true)==640&&rear.receiveEnergy(900,true)==640&&r.heater.energy()==0,"simulation spent capacity");
        h.assertTrue(east.receiveEnergy(500,false)==500&&rear.receiveEnergy(500,false)==140&&
                r.port(Direction.WEST).receiveEnergy(500,false)==0&&!east.canExtract()&&east.extractEnergy(640,false)==0,"shared limit or extraction");
        h.assertTrue(!WorkshopHeat.kilnBelow(r.level,r.pos.above()).isAtLeast(com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel.KINDLED)
                &&!WorkshopHeat.at(r.level,r.pos).isAtLeast(com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel.KINDLED),"free refinery or basin heat");
        r.level.setBlockAndUpdate(r.pos,r.heater.getBlockState().setValue(ElectricKilnHeaterBlock.FACING,Direction.EAST));
        h.startSequence().thenIdle(7).thenExecute(()->{
            h.assertTrue(r.heater.energy()==640&&r.port(Direction.EAST)==null&&east.receiveEnergy(10,false)==0,"rotated port or idle draw");
            h.assertTrue(r.port(Direction.NORTH).receiveEnergy(10,false)==10,"new face closed");
            var stack=new ItemStack(PowerContent.HEATER.get());
            stack.applyComponents(r.heater.collectComponents());
            h.assertTrue(stack.getMaxStackSize()==1,"charged heater stackable");
            r.level.removeBlock(r.pos,false);
            r.level.setBlockAndUpdate(r.pos,PowerContent.HEATER.get().defaultBlockState());
            var fresh=(ElectricKilnHeaterEntity)r.level.getBlockEntity(r.pos);
            fresh.applyComponentsFromItemStack(stack);
            h.assertTrue(rear.receiveEnergy(200,false)==0&&fresh.energy()==650,"old port accepted or replacement lost FE");
        }).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=80)
    public static void partialPowerChargesOnceEvenWithTwoViewersAndRepeatedProbes(GameTestHelper h){
        var r=new Rig(h);r.stock();
        var k=r.kiln;
        var menus=new IntegratedKilnMenu[2];
        for(int i=0;i<2;i++){
            var p=CopperlineGameTests.actor(r.level,new GameProfile(UUID.randomUUID(),"HeatWatch"+i));
            p.setPos(r.pos.getX()+.5,r.pos.getY()+1,r.pos.getZ()+1.5);
            menus[i]=new IntegratedKilnMenu(9,p.getInventory(),k);
            p.containerMenu=menus[i];
        }
        var input=r.port(Direction.WEST);
        h.startSequence().thenIdle(2).thenExecute(()->{
            h.assertTrue(k.fanProgress()==0&&input.receiveEnergy(63,false)==63,"empty start");
        }).thenIdle(2).thenExecute(()->{
            h.assertTrue(k.fanProgress()==0&&r.heater.energy()==63,"spent a fraction of a step");
            input.receiveEnergy(1,false);
        }).thenWaitUntil(()->h.assertTrue(k.fanProgress()==1,"64 FE should buy one step"))
          .thenExecute(()->{
            for(var menu:menus)for(int i=0;i<10;i++)
                h.assertTrue(menu.electric()&&menu.cycleCost()==64L*KilnFanHeat.ticks()&&menu.batchItems()==4&&menu.charge()==0,"viewer saw wrong quote");
            h.assertTrue(r.heater.energy()==0,"inspection changed FE");
            input.receiveEnergy(127,false);
        }).thenWaitUntil(()->h.assertTrue(k.fanProgress()==2,"127 FE should buy only one step"))
          .thenExecute(()->{
            h.assertTrue(r.heater.energy()==63,"lost spare FE");
            r.level.setBlockAndUpdate(r.pos.north(),Blocks.REDSTONE_BLOCK.defaultBlockState());
            h.assertTrue(input.receiveEnergy(65,false)==65,"inhibit stopped charging");
        }).thenIdle(4).thenExecute(()->{
            h.assertTrue(k.fanProgress()==2&&r.heater.energy()==128,"redstone paid for work");
            r.level.removeBlock(r.pos.north(),false);
        }).thenWaitUntil(()->h.assertTrue(k.fanProgress()==4&&r.heater.energy()==0,"128 FE should buy two steps")).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=100)
    public static void onlyLiveWorkCanSpendAndAutoWaitsForRealFuel(GameTestHelper h){
        var r=new Rig(h);var k=r.kiln;
        r.stock();k.setHeatMode(IntegratedKilnEntity.HeatMode.AUTO);
        r.port(Direction.WEST).receiveEnergy(128,false);
        h.startSequence().thenWaitUntil(()->h.assertTrue(k.fanProgress()==2,"first payment"))
         .thenIdle(5).thenExecute(()->{
            h.assertTrue(k.getItem(INPUT).getCount()==4&&k.getItem(0).isEmpty()&&k.fanProgress()==2,"failed Auto handoff moved stock");
            k.setHeatMode(IntegratedKilnEntity.HeatMode.MECHANICAL_ONLY);
            for(int i=0;i<k.capacity();i++)k.setItem(IntegratedKilnEntity.baySlot(2,i),new ItemStack(Items.BRICKS,64));
            r.port(Direction.WEST).receiveEnergy(256,false);
         }).thenIdle(3).thenExecute(()->{
            h.assertTrue(k.fanProgress()==2&&r.heater.energy()==256,"paid against full output");
            var copy=(IntegratedKilnEntity)BlockEntity.loadStatic(k.getBlockPos(),k.getBlockState(),k.saveWithFullMetadata(r.level.registryAccess()),r.level.registryAccess());
            var heat=(ElectricKilnHeaterEntity)BlockEntity.loadStatic(r.pos,r.heater.getBlockState(),r.heater.saveWithFullMetadata(r.level.registryAccess()),r.level.registryAccess());
            h.assertTrue(copy.fanProgress()==2&&copy.batchItems()==4&&heat.energy()==256,"save lost a paused payment");
            k.setItem(INPUT,new ItemStack(Items.COBBLESTONE,3));
         }).thenIdle(3).thenExecute(()->{
            h.assertTrue(k.fanProgress()==0&&r.heater.energy()==256,"replacement inherited old work");
            k.setItem(IntegratedKilnEntity.baySlot(2,2),ItemStack.EMPTY);
         }).thenWaitUntil(()->h.assertTrue(k.fanProgress()==4&&r.heater.energy()==0,"replacement payment"))
         .thenExecute(()->{
            k.setItem(FUEL,new ItemStack(Items.COAL));
            k.setHeatMode(IntegratedKilnEntity.HeatMode.AUTO);
         }).thenWaitUntil(()->h.assertTrue(k.furnaceData(2)>0&&k.fanProgress()==0&&k.batchItems()==0,"real fuel takeover did not retire batch"))
         .thenExecute(()->{
            k.setHeatMode(IntegratedKilnEntity.HeatMode.FUEL_ONLY);
            r.port(Direction.WEST).receiveEnergy(128,false);
         }).thenIdle(3).thenExecute(()->h.assertTrue(r.heater.energy()==128&&k.fanProgress()==0,"fuel-only spent energy")).thenSucceed();
    }
}
