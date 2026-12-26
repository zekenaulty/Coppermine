package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class DungeonPeacefulArenaGameTests {
    private static final int SETUP_TICKS = 600;
    private static final int WITNESS_WAIT = 110;

    // Difficulty is server-wide. Give each trial its own batch and restore the setting even on failure.
    private static void peaceful(GameTestHelper h) {
        var server = h.getLevel().getServer();
        var before = h.getLevel().getDifficulty();
        h.testInfo.addListener(new GameTestListener() {
            @Override public void testStructureLoaded(GameTestInfo info) {}
            @Override public void testPassed(GameTestInfo info, GameTestRunner runner) { server.setDifficulty(before, true); }
            @Override public void testFailed(GameTestInfo info, GameTestRunner runner) { server.setDifficulty(before, true); }
            @Override public void testAddedForRerun(GameTestInfo previous, GameTestInfo next, GameTestRunner runner) { server.setDifficulty(before, true); }
        });
        server.setDifficulty(Difficulty.PEACEFUL, true);
    }

    @GameTest(template="test_room", batch="peaceful_ruins", timeoutTicks=SETUP_TICKS + 400)
    public static void compassOpensOnlySolvedRuinGatesFromOutsideAfterReload(GameTestHelper h) {
        peaceful(h);
        var scope = new SurveyTrialGameTests.Scope(h, 622592);
        var pump = new SurveyTrialGameTests.Room(scope, "tide_pump", scope.origin, Rotation.NONE);
        var archive = new SurveyTrialGameTests.Room(scope, "relay_archive", scope.origin, Rotation.CLOCKWISE_90);
        var foundry = new SurveyTrialGameTests.Room(scope, "lost_foundry", scope.origin, Rotation.COUNTERCLOCKWISE_90);
        for (var room : scope.rooms) room.cover();
        TestChunkHolds.prepareEntityTerrain(scope.level, scope.covered);
        var player = scope.actor("GateSurveyor", true);
        var sequence = h.startSequence().thenWaitUntil(scope::ready);
        for (var room : scope.rooms) {
            sequence.thenExecute(() -> {
                room.place();
                room.enter(player);
            }).thenWaitUntil(room::assertStarted).thenExecute(() -> {
                var hit = aimFromOutside(room, player);
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COMPASS));
                click(player, InteractionHand.MAIN_HAND, hit);
                h.assertTrue(!room.flag("Won"), "compass bypassed the puzzle");
                room.assertGateClosed();
            });
            if (room == archive) {
                for (String id : new String[]{"read", "index", "seal"})
                    sequence.thenExecute(() -> room.useInput(player, id)).thenIdle(25);
            } else if (room == pump) {
                sequence.thenExecute(() -> {
                    room.useInput(player, "intake");
                    room.useInput(player, "return");
                });
            } else sequence.thenExecute(() -> room.useInput(player, "draft"));
            sequence.thenWaitUntil(() -> h.assertTrue(room.flag("Solved"), "waiting for " + room.name))
                .thenExecute(() -> {
                    room.roundTrip();
                    checkGate(room, player, room == archive ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
                    room.erase();
                });
        }
        sequence.thenSucceed();
    }

    private static BlockHitResult aimFromOutside(SurveyTrialGameTests.Room room, ServerPlayer player) {
        var feet = Vec3.atBottomCenterOf(room.at(new BlockPos(-4, 0, 0)));
        player.setPos(feet.x, feet.y, feet.z);
        var hit = aimAtSeal(room, player);
        room.scope.h.assertTrue(room.scope.level.noCollision(player) && hit.getType() == HitResult.Type.BLOCK
            && hit.getBlockPos().equals(room.at(new BlockPos(-2, 1, 0))), "expected closed bars in front of " + room.name);
        return hit;
    }

    private static BlockHitResult aimAtSeal(SurveyTrialGameTests.Room room, ServerPlayer player) {
        return room.scope.level.clip(new ClipContext(player.getEyePosition(), Vec3.atCenterOf(room.seal),
            ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
    }

    private static void click(ServerPlayer player, InteractionHand hand, BlockHitResult hit) {
        player.gameMode.useItemOn(player, player.serverLevel(), player.getItemInHand(hand), hand, hit);
    }

    private static void checkGate(SurveyTrialGameTests.Room room, ServerPlayer player, InteractionHand hand) {
        var level = room.scope.level;
        var h = room.scope.h;
        var hit = aimFromOutside(room, player);
        player.setItemInHand(hand, ItemStack.EMPTY);
        click(player, hand, hit);
        h.assertTrue(!room.flag("Won"), "empty hand witnessed a silent gate");
        var compass = new ItemStack(hand == InteractionHand.OFF_HAND ? ExpeditionContent.COMPASS.get() : Items.COMPASS);
        player.setItemInHand(hand, compass);
        var denied = new PlayerInteractEvent.RightClickBlock(player, hand, hit.getBlockPos(), hit);
        denied.setUseBlock(TriState.FALSE);
        NeoForge.EVENT_BUS.post(denied);
        h.assertTrue(!room.flag("Won"), "denied interaction opened a gate");
        var unrelated = room.at(new BlockPos(-3, 1, 0));
        level.setBlockAndUpdate(unrelated, Blocks.IRON_BARS.defaultBlockState());
        var nearer = aimAtSeal(room, player);
        h.assertTrue(nearer.getBlockPos().equals(unrelated), "fixture did not obstruct the gate");
        click(player, hand, nearer);
        click(player, hand, hit);
        h.assertTrue(!room.flag("Won") && level.getBlockState(unrelated).is(Blocks.IRON_BARS),
            "an ordinary bar or an obscured click opened the gate");
        level.setBlockAndUpdate(unrelated, Blocks.AIR.defaultBlockState());
        room.scope.retreat(player);
        click(player, hand, hit);
        h.assertTrue(!room.flag("Won"), "distant compass opened a gate");
        aimFromOutside(room, player);
        level.getServer().setDifficulty(Difficulty.NORMAL, true);
        click(player, hand, hit);
        h.assertTrue(!room.flag("Won"), "compass bypassed combat");
        level.getServer().setDifficulty(Difficulty.PEACEFUL, true);
        room.assertGateClosed();

        player.setGameMode(GameType.ADVENTURE);
        click(player, hand, hit);
        h.assertTrue(room.flag("Won") && !room.record().claimed && room.record().issued == 0
                && level.getBlockState(room.seal).is(ExpeditionContent.VAULT.get()) && compass.getCount() == 1,
            "accessible compass use should win without claiming " + room.name);
        var seal = aimAtSeal(room, player);
        h.assertTrue(seal.getBlockPos().equals(room.seal) && seal.getType() == HitResult.Type.BLOCK
                && player.canInteractWithBlock(room.seal, 0), "opened gate did not expose the seal to the same player");
        click(player, InteractionHand.MAIN_HAND, seal);
        var barrel = level.getBlockEntity(room.seal);
        h.assertTrue(room.record().claimed && barrel instanceof BarrelBlockEntity, "seal failed to release the cache");
        level.setBlockAndUpdate(hit.getBlockPos(), Blocks.IRON_BARS.defaultBlockState());
        click(player, hand, hit);
        h.assertTrue(level.getBlockState(hit.getBlockPos()).is(Blocks.IRON_BARS) && level.getBlockEntity(room.seal) == barrel,
            "replaced bars or a paid barrel were rewritten");
        player.setItemInHand(hand, ItemStack.EMPTY);
        player.setGameMode(GameType.SURVIVAL);
    }

    @GameTest(template="test_room",batch="peaceful_arena",timeoutTicks=SETUP_TICKS + WITNESS_WAIT)
    public static void silentContestRequiresLeverAndWitnessBeforeItPaysTheCrew(GameTestHelper h) {
        peaceful(h);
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
