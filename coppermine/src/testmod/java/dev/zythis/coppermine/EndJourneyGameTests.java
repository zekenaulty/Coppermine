package dev.zythis.coppermine;

import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.portal.DimensionTransition;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.*;

/** GameTestServer bakes the flat test world plus the pack's datapack dimensions. World presets and Hub homes still need the exported-server trial. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class EndJourneyGameTests {
    private static BlockPos previousSpawn;private static float previousAngle;
    @BeforeBatch(batch="end_journey") public static void rememberSpawn(ServerLevel level){previousSpawn=level.getSharedSpawnPos();previousAngle=level.getSharedSpawnAngle();}
    @AfterBatch(batch="end_journey") public static void restoreSpawn(ServerLevel level){level.setDefaultSpawnPos(previousSpawn,previousAngle);}
    private static BlockPos home(GameTestHelper h,ServerPlayer player,int offset){
        var level=h.getLevel();var at=h.absolutePos(new BlockPos(2,3,2)).offset(offset,50,0);
        for(var p:BlockPos.betweenClosed(at.offset(-4,-1,-4),at.offset(4,3,4)))level.setBlockAndUpdate(p,(p.getY()==at.getY()-1?Blocks.STONE:Blocks.AIR).defaultBlockState());
        level.setDefaultSpawnPos(at,0);EndJourney.rememberHome(player);
        // A pack player with an unavailable home additionally exercises a removed dimension.
        HubContent.Registry.of(player.server).claim(HubContent.owner(player),HubContent.Home.SKY);
        return at;
    }
    private static DimensionTransition respawn(ServerPlayer p,boolean fromEnd){
        var original=p.findRespawnPositionAndUseSpawnBlock(fromEnd,DimensionTransition.DO_NOTHING);
        return net.neoforged.neoforge.event.EventHooks.firePlayerRespawnPositionEvent(p,original,fromEnd).getDimensionTransition();
    }
    @GameTest(batch="end_journey",template="test_room")
    public static void aBlockedForcedHomeSearchesAtItsFloorAndPreservesTheObstruction(GameTestHelper h){
        var player=IntegratedKilnGameTests.actor(h,h.absolutePos(new BlockPos(1,3,1)));var at=home(h,player,0);var level=h.getLevel();
        player.setRespawnPosition(level.dimension(),at,0,true,false);level.setBlockAndUpdate(at,Blocks.STONE.defaultBlockState());level.setBlockAndUpdate(at.above(),Blocks.STONE.defaultBlockState());
        var result=respawn(player,true);
        h.assertTrue(result.newLevel()==level&&result.pos().distanceTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(at))<14&&result.pos().y<at.getY()+5,"unsafe surface or unrelated home fallback");
        h.assertTrue(HubContent.safeHome(level,BlockPos.containing(result.pos()))&&!result.missingRespawnBlock(),"fallback is obstructed or unsupported");
        h.assertTrue(level.getBlockState(at).is(Blocks.STONE)&&level.getBlockState(at.above()).is(Blocks.STONE),"fallback rewrote the blocked home");h.succeed();
    }
    @GameTest(batch="end_journey",template="test_room")
    public static void aChosenBedSurvivesGateVisitsAndKeepsVanillaPriority(GameTestHelper h){
        var player=IntegratedKilnGameTests.actor(h,h.absolutePos(new BlockPos(1,3,1)));var at=home(h,player,0);var level=h.getLevel();
        var bed=Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING,Direction.EAST);
        level.setBlockAndUpdate(at,bed.setValue(BedBlock.PART,BedPart.FOOT));level.setBlockAndUpdate(at.east(),bed.setValue(BedBlock.PART,BedPart.HEAD));player.setRespawnPosition(level.dimension(),at,37,false,false);
        EndJourney.setHomeRespawn(player,HubContent.Home.STONE.dimension,at.east(20));
        h.assertTrue(player.getRespawnDimension()==level.dimension()&&at.equals(player.getRespawnPosition())&&!player.isRespawnForced(),"visiting a home replaced the bed");
        var result=respawn(player,true);h.assertTrue(result.newLevel()==level&&!result.missingRespawnBlock()&&result.pos().distanceTo(net.minecraft.world.phys.Vec3.atCenterOf(at))<4,"valid native bed lost priority");h.succeed();
    }
    @GameTest(batch="end_journey",template="test_room")
    public static void savedEntryAddressesKeepTwoOwnersIndependentAndSurviveDeathCloning(GameTestHelper h){
        var a=IntegratedKilnGameTests.actor(h,h.absolutePos(new BlockPos(1,3,1)));var b=IntegratedKilnGameTests.actor(h,h.absolutePos(new BlockPos(2,3,1)));var aPos=home(h,a,0);var bPos=home(h,b,30);
        HubContent.Registry.of(a.server).claim(HubContent.owner(a),HubContent.Home.STONE);HubContent.Registry.of(b.server).claim(HubContent.owner(b),HubContent.Home.OCEAN);
        var aReturn=respawn(a,true);var bReturn=respawn(b,true);
        h.assertTrue(BlockPos.containing(aReturn.pos()).equals(aPos),"first owner followed a changed selection");h.assertTrue(BlockPos.containing(bReturn.pos()).equals(bPos),"second owner followed another address");
        var clone=new ServerPlayer(a.server,a.serverLevel(),a.getGameProfile(),ClientInformation.createDefault());NeoForge.EVENT_BUS.post(new PlayerEvent.Clone(clone,a,true));
        h.assertTrue(BlockPos.containing(respawn(clone,false).pos()).equals(aPos),"death clone lost its saved return address");h.succeed();
    }
    @GameTest(batch="end_journey",template="test_room")
    public static void repeatPortalExitUsesTheSameFallbackWithoutTheRespawnEvent(GameTestHelper h){
        var end=h.getLevel().getServer().getLevel(Level.END);var player=CopperlineGameTests.actor(end,new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"ReturningSurveyor"));player.seenCredits=true;
        var at=home(h,player,0);var level=h.getLevel();player.setRespawnPosition(level.dimension(),at,0,true,false);level.setBlockAndUpdate(at,Blocks.STONE.defaultBlockState());level.setBlockAndUpdate(at.above(),Blocks.STONE.defaultBlockState());
        var result=player.findRespawnPositionAndUseSpawnBlock(true,DimensionTransition.DO_NOTHING);
        h.assertTrue(result.newLevel()==level&&HubContent.safeHome(level,BlockPos.containing(result.pos()))&&result.pos().y<at.getY()+5,"repeat native End exit skipped the home contract");h.succeed();
    }
}
