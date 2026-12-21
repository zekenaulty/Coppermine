package dev.zythis.coppermine;

import net.minecraft.gametest.framework.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class DungeonPeacefulArenaGameTests {
    private static final int SETUP_TICKS = 600;
    private static final int WITNESS_WAIT = 110;

    // The difficulty is server-wide. This batch must run apart from the hostile trials.
    @GameTest(template="test_room",batch="peaceful_arena",timeoutTicks=SETUP_TICKS + WITNESS_WAIT)
    public static void silentContestRequiresLeverAndWitnessBeforeItPaysTheCrew(GameTestHelper h) {
        var server = h.getLevel().getServer();
        var before = h.getLevel().getDifficulty();
        h.testInfo.addListener(new GameTestListener() {
            @Override public void testStructureLoaded(GameTestInfo info) {}
            @Override public void testPassed(GameTestInfo info, GameTestRunner runner) { server.setDifficulty(before, true); }
            @Override public void testFailed(GameTestInfo info, GameTestRunner runner) { server.setDifficulty(before, true); }
            @Override public void testAddedForRerun(GameTestInfo previous, GameTestInfo next, GameTestRunner runner) { server.setDifficulty(before, true); }
        });
        server.setDifficulty(Difficulty.PEACEFUL, true);
        var scope = new SurveyTrialGameTests.Scope(h, 589824);
        var room = new SurveyTrialGameTests.Room(scope, "cinder_exchange", scope.origin, Rotation.NONE);
        room.cover();
        TestChunkHolds.prepareEntityTerrain(scope.level, scope.covered);
        var caller = scope.actor("SilentCaller", true);
        var second = scope.actor("SilentSecond", true);
        var hostId = DungeonArena.hostId(scope.level, room.seal);
        h.startSequence().thenWaitUntil(scope::ready).thenExecute(() -> {
            room.place();
            // The center of this hall's trigger is Jack/Tallow's lectern; keep the witness's actual spawn clear.
            var arrival = DungeonRehearsal.entrance(scope.level, room.vault());
            var witness = room.at(DungeonArena.LECTERN);
            h.assertTrue(arrival != null && arrival.distSqr(witness) >= 4, "no clear approach to the silent witness");
            caller.setPos(arrival.getX()+.5, arrival.getY(), arrival.getZ()+.5);
            var partner = arrival.north();
            var area = room.definition().trigger().at(room.seal, room.rotation);
            second.setPos(partner.getX()+.5, partner.getY(), partner.getZ()+.5);
            h.assertTrue(SurveyVaultEntity.fullyInside(area, second.getBoundingBox())
                && scope.level.noCollision(second), "the second witness does not have a clear approach");
        }).thenWaitUntil(() -> h.assertTrue(scope.level.getEntity(hostId) instanceof Villager, "silent court has no witness"))
          .thenExecute(() -> {
              var host = (Villager)scope.level.getEntity(hostId);
              DungeonArenaGameTests.talk(h, caller, host, false);
              room.useSeal(second);
              h.assertTrue(!room.flag("Started"), "ordinary host or seal use signed a silent contract");
              DungeonArenaGameTests.talk(h, caller, host, true);
              h.assertTrue(room.flag("Started"), "sneaking did not sign the silent contract");
              second.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.COMPASS));
              DungeonArenaGameTests.talk(h, second, host, false);
              h.assertTrue(!room.flag("Won"), "compass bypassed the lever");
              room.useInput(caller, "call");
          }).thenWaitUntil(() -> h.assertTrue(room.flag("Solved"), "silent lever failed to latch"))
          .thenExecute(() -> h.assertTrue(h.getTick() <= SETUP_TICKS,
              "silent lever latched too late for the full witness wait at tick " + h.getTick()))
          .thenIdle(WITNESS_WAIT).thenExecute(() -> {
              h.assertTrue(room.record().issued == 0 && !room.flag("Won"), "silent ring fought or paid before the witness");
              for (int i=0; i<room.definition().guards(); i++) h.assertTrue(room.guard(i) == null, "Peaceful issued a guard");
              var host = (Villager)scope.level.getEntity(hostId);
              room.useSeal(second);
              DungeonArenaGameTests.talk(h, caller, host, false);
              h.assertTrue(!room.flag("Won"), "using the seal with a compass or speaking empty-handed bypassed the witness");
              DungeonArenaGameTests.talk(h, second, host, false);
              h.assertTrue(room.flag("Won") && !room.record().claimed, "a crew member showing the compass failed to release the purse");
              room.roundTrip();
              room.useSeal(caller);
              var barrel = scope.level.getBlockEntity(room.seal);
              h.assertTrue(barrel instanceof BarrelBlockEntity, "silent winner missed the hoard barrel");
              UnderworksCourtGameTests.assertHoard(h, (BarrelBlockEntity)barrel, "cinder_hoard");
              DungeonArenaGameTests.talk(h, second, host, true);
              h.assertTrue(room.record().claimed && room.record().issued == 0 && barrel == scope.level.getBlockEntity(room.seal),
                  "silent rematch issued guards or replaced the paid purse");
          }).thenSucceed();
    }
    private DungeonPeacefulArenaGameTests() {}
}
