package dev.mycraft.copperline;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.content.kinetics.waterwheel.WaterWheelBlockEntity;
import com.simibubi.create.content.kinetics.gauge.StressGaugeBlockEntity;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("mycraft") @PrefixGameTestTemplate(false)
public final class HubWorkshopGameTests {
    @GameTest(template="test_room",batch="world_starts",timeoutTicks=80)
    public static void freshHomesAcceptTheirSharedDirtPathsAndRejectObstructedArrivals(GameTestHelper h){
        int offset=900;
        for(var kind:WorldStarts.Kind.values()){
            var origin=WorldStartGameTests.high(h,offset);offset+=80;
            var spawn=WorldStarts.build(h.getLevel(),origin,kind);
            h.assertTrue(HubContent.safeHome(h.getLevel(),spawn),"fresh "+kind+" start was rejected as unsafe");
            h.assertTrue(HubContent.arrivalAt(Vec3.atBottomCenterOf(spawn).add(0,-1/16.0,0)).equals(spawn),"feet on a dirt path saved the path block as the arrival");
            h.getLevel().setBlockAndUpdate(spawn.above(),Blocks.STONE.defaultBlockState());
            h.assertTrue(!HubContent.safeHome(h.getLevel(),spawn),"obstructed headroom was accepted");
            h.getLevel().removeBlock(spawn.above(),false);h.getLevel().setBlockAndUpdate(spawn.below(),Blocks.STONE_SLAB.defaultBlockState());
            h.assertTrue(HubContent.safeHome(h.getLevel(),HubContent.arrivalAt(Vec3.atBottomCenterOf(spawn).add(0,-.5,0))),"a safe slab arrival was rejected");
        }
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=20)
    public static void eachTeamKeepsThreeIndependentHomesAndLegacyAddresses(GameTestHelper h){
        var regs=h.getLevel().registryAccess();var owner=UUID.randomUUID();var legacy=new CompoundTag();var entry=new CompoundTag();
        entry.putUUID("Owner",owner);entry.putString("Home","STONE");entry.putLong("Pos",HubContent.plot(7).asLong());
        var list=new ListTag();list.add(entry);legacy.put("Homes",list);legacy.putIntArray("Next",new int[]{2,8,3});
        var data=HubContent.Registry.load(legacy,regs);
        h.assertTrue(data.get(owner).pos().equals(HubContent.plot(7)),"legacy home moved");
        var sky=data.claim(owner,HubContent.Home.SKY);var ocean=data.claim(owner,HubContent.Home.OCEAN);
        h.assertTrue(sky.pos().equals(HubContent.plot(2))&&ocean.pos().equals(HubContent.plot(3)),"per-world plot allocation changed");
        h.assertTrue(data.claim(owner,HubContent.Home.SKY)==sky&&data.founded(HubContent.Home.SKY)==3,"repeat visit allocated another plot");
        data.move(owner,HubContent.Home.OCEAN,ocean.pos().east(40));data.visit(owner,HubContent.Home.STONE);
        var restored=HubContent.Registry.load(data.save(new CompoundTag(),regs),regs);
        h.assertTrue(restored.get(owner,HubContent.Home.STONE).pos().equals(HubContent.plot(7))&&restored.get(owner,HubContent.Home.SKY).equals(sky)
            &&restored.get(owner,HubContent.Home.OCEAN).pos().equals(ocean.pos().east(40))&&restored.get(owner).home()==HubContent.Home.STONE,"multi-home save or active return address lost");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=20)
    public static void anOmniToolMovesAllGatesAndReleasesTheOldWildPair(GameTestHelper h){
        var level=h.getLevel();var at=h.absolutePos(new BlockPos(3,2,3));
        var p=CopperlineGameTests.actor(level,new GameProfile(UUID.randomUUID(),"GateMover"));
        p.setPos(Vec3.atBottomCenterOf(at.south()));p.setShiftKeyDown(true);
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ToolmakingContent.OMNI_TOOL.get()));
        for(var block:new net.minecraft.world.level.block.Block[]{HubContent.SKY_GATE.get(),HubContent.STONE_GATE.get(),HubContent.OCEAN_GATE.get(),HubContent.HUB_GATE.get(),WildsContent.GATE.get()}){
            level.setBlockAndUpdate(at,block.defaultBlockState());
            if(level.getBlockEntity(at) instanceof WildsContent.GateEntity wild){
                var backPos=at.east(2);level.setBlockAndUpdate(backPos,block.defaultBlockState());
                var back=(WildsContent.GateEntity)level.getBlockEntity(backPos);back.link=at;back.linkDim=level.dimension();wild.link=backPos;wild.linkDim=level.dimension();
            }
            int before=p.getInventory().countItem(block.asItem());
            p.gameMode.useItemOn(p,level,p.getMainHandItem(),InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(at),Direction.SOUTH,at,false));
            h.assertTrue(level.getBlockState(at).isAir()&&p.getInventory().countItem(block.asItem())==before+1,"gate was lost or not picked up: "+block);
        }
        h.assertTrue(((WildsContent.GateEntity)level.getBlockEntity(at.east(2))).link()==null,"abandoned Wild Gate still points at the old location");
        h.assertTrue(p.getMainHandItem().is(ToolmakingContent.OMNI_TOOL.get()),"the tool was consumed");p.discard();h.succeed();
    }
    @GameTest(template="test_room",batch="hub_workshop",timeoutTicks=900)
    public static void theExhibitsHaveRealWaterPowerAndCanTeachTheWheelLessons(GameTestHelper h){
        var level=h.getLevel();var origin=h.absolutePos(new BlockPos(0,70,0)).east(1200);
        var chunk=new net.minecraft.world.level.ChunkPos(origin);
        for(int x=chunk.x-3;x<=chunk.x+3;x++)for(int z=chunk.z-3;z<=chunk.z+3;z++)level.setChunkForced(x,z,true);
        long oldTime=level.getDayTime();level.setDayTime(6000);
        var spawn=HubBuilder.build(level,origin);
        h.assertTrue(HubContent.safeHome(level,spawn),"unsafe arrival");
        h.assertTrue(level.getBlockState(origin.offset(-24,0,-16)).is(Blocks.PRISMARINE_BRICKS),"the demonstrator replaced the flume end wall");
        for(var pos:BlockPos.betweenClosed(origin.offset(-HubBuilder.RADIUS,-2,-HubBuilder.RADIUS),origin.offset(HubBuilder.RADIUS,24,HubBuilder.RADIUS))){
            var block=level.getBlockState(pos).getBlock();
            h.assertTrue(block!=AdvancedWorksContent.REFINERY.get(),"a refinery appeared in the hub");
        }
        h.startSequence().thenWaitUntil(()->{
            var wheel=(WaterWheelBlockEntity)level.getBlockEntity(origin.offset(HubBuilder.WHEEL));
            var gauge=(StressGaugeBlockEntity)level.getBlockEntity(origin.offset(HubBuilder.GAUGE));
            var mill=(MillstoneBlockEntity)level.getBlockEntity(origin.offset(HubBuilder.MILLSTONE));
            h.assertTrue(wheel!=null&&Math.abs(wheel.getGeneratedSpeed())==8&&gauge!=null&&Math.abs(gauge.getSpeed())==256,"reference drive is not real water-powered 8 -> 256 RPM: wheel="+(wheel==null?"missing":wheel.getGeneratedSpeed())+" gauge="+(gauge==null?"missing":gauge.getSpeed()));
            var crown=(com.simibubi.create.content.kinetics.base.KineticBlockEntity)level.getBlockEntity(origin.offset(1,29,-1));
            var mixer=(com.simibubi.create.content.kinetics.base.KineticBlockEntity)level.getBlockEntity(origin.offset(19,3,18));
            var receiver=(SolarHeatReceiverEntity)level.getBlockEntity(origin.offset(HubBuilder.SOLAR_RECEIVER));
            h.assertTrue(crown!=null&&crown.getSpeed()!=0,"the crown gear is disconnected from its real water mill");
            h.assertTrue(mixer!=null&&Math.abs(mixer.getSpeed())>=32&&!mixer.isOverStressed(),"solar gallery mixer is not shaft-powered");
            h.assertTrue(receiver!=null&&receiver.heatLevel().isAtLeast(com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel.KINDLED),"nine-panel solar circuit failed to reach Kindled at noon");
            h.assertTrue(mill!=null&&mill.outputInv.getStackInSlot(0).is(Items.SAND),"compact mill failed to process its real sample");
            var table=(ProjectTableEntity)level.getBlockEntity(origin.offset(HubBuilder.ASSAY_TABLE));
            var kiln=(IntegratedKilnEntity)level.getBlockEntity(origin.offset(HubBuilder.SHOWCASE_KILN));
            var crusher=origin.offset(HubBuilder.ASSAY_CRUSHER);
            var belt=(com.simibubi.create.content.kinetics.belt.BeltBlockEntity)level.getBlockEntity(crusher.below(3));
            var column=(MillingColumnEntity)level.getBlockEntity(crusher.above(3));
            var crucible=(CobbleCrucibleEntity)level.getBlockEntity(crusher.above(5));
            h.assertTrue(table!=null&&table.drawerSlots()>=200,"assay exhibit lacks expanded storage");
            h.assertTrue(table.countItem(AdvancedWorksGameTests.item("mycraft:iron_fines"))>0,
                "no native assay reached table. Source "+crucible.getSpeed()+"/"+crucible.totalCobble()
                +", column "+column.getSpeed()+", wheels "+level.getBlockState(crusher)+", belt "+(belt==null?"missing":belt.getMovementFacing()));
            h.assertTrue(kiln!=null&&kiln.countItem(Items.STONE)>0&&kiln.heatMode()==IntegratedKilnEntity.HeatMode.MECHANICAL_ONLY,"fuel-free fan kiln did not smelt native cobble");
        }).thenExecute(()->{
            var p=CopperlineGameTests.actor(level,new GameProfile(UUID.randomUUID(),"HubStudent"));p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.COPPER_INGOT));
            p.setPos(Vec3.atBottomCenterOf(origin.offset(HubBuilder.WHEEL).west(3).below()));Copperline.inspect(p,origin.offset(HubBuilder.WHEEL),InteractionHand.MAIN_HAND);
            p.setPos(Vec3.atBottomCenterOf(origin.offset(HubBuilder.GAUGE).south(2)));Copperline.inspect(p,origin.offset(HubBuilder.GAUGE),InteractionHand.MAIN_HAND);
            h.assertTrue(Copperline.has(p,"hydraulics/first_turn")&&Copperline.has(p,"hydraulics/geared_line"),"the working exhibits did not teach real wheel lessons");p.discard();
            level.setDayTime(oldTime);
            for(int x=chunk.x-3;x<=chunk.x+3;x++)for(int z=chunk.z-3;z<=chunk.z+3;z++)level.setChunkForced(x,z,false);
        }).thenSucceed();
    }
}
