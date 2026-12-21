package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class DungeonArenaGameTests {
    @GameTest(template="test_room", batch="world_starts", timeoutTicks=1600)
    public static void bellfoundryContractPaysOnceAfterAllThreeRounds(GameTestHelper h) {
        play(h, "bellfoundry_ring", Rotation.CLOCKWISE_90, 360448, "bellfoundry_hoard");
    }

    @GameTest(template="test_room", batch="world_starts", timeoutTicks=1600)
    public static void cinderContractPaysOnceAfterItsBlazeBalconiesAndBailiff(GameTestHelper h) {
        play(h, "cinder_exchange", Rotation.COUNTERCLOCKWISE_90, 393216, "cinder_hoard");
    }

    private static void play(GameTestHelper h, String name, Rotation rotation, int offset, String loot) {
        var scope = new SurveyTrialGameTests.Scope(h, offset);
        var room = new SurveyTrialGameTests.Room(scope, name, scope.origin, rotation);
        room.cover();
        var player = scope.actor("RingCaller", true);
        var partner = scope.actor("RingSecond", true);
        var hostId = DungeonArena.hostId(scope.level, room.seal);
        var sequence = h.startSequence().thenWaitUntil(scope::ready).thenExecute(() -> {
            room.place();
            BlockPos entrance = room.at(DungeonArena.LECTERN.offset(2,0,0));
            player.setPos(entrance.getX()+.5, entrance.getY(), entrance.getZ()+.5);
        }).thenWaitUntil(() -> h.assertTrue(scope.level.getEntity(hostId) instanceof Villager, "entrance has no steward"))
        .thenExecute(() -> {
            h.assertTrue(room.record() == null, "walking inside started a paid bout");
            room.useSeal(player);
            h.assertTrue(!room.flag("Started"), "using the seal could bypass the host");
            talk(h, player, (Villager)scope.level.getEntity(hostId), false);
            h.assertTrue(!room.flag("Started"), "hearing the invitation accepted it");
            room.enter(partner);
            talk(h, player, (Villager)scope.level.getEntity(hostId), true);
            h.assertTrue(room.flag("Started") && room.record().issued == 0, "consent failed to start a warned first wave");
            h.assertTrue(room.record().trial.getCompound("Participants").getBoolean(partner.getStringUUID()), "party member missed the contract");
            scope.retreat(player);
            scope.retreat(partner);
        });
        int[] paused = new int[1];
        sequence.thenExecute(() -> paused[0] = room.record().trial.getInt("Warning")).thenIdle(30).thenExecute(() -> {
            h.assertTrue(paused[0] == room.record().trial.getInt("Warning"), "an empty arena ran down the warning");
            room.roundTrip();
            room.enter(player);
            room.enter(partner);
            talk(h, partner, (Villager)scope.level.getEntity(hostId), true);
            h.assertTrue(paused[0] == room.record().trial.getInt("Warning"), "a second acceptance restarted the wave clock");
        });
        for (int index=0; index<3; index++) {
            int wave = index;
            sequence.thenWaitUntil(() -> {
                int mask = room.definition().waveMask(wave);
                h.assertTrue((room.record().issued & mask) == mask, "wave " + wave + " could not spawn its full roster");
            }).thenExecute(() -> {
                h.assertTrue(room.record().trial.getInt("Wave") == wave, "trial skipped a round");
                var definition = room.definition();
                for (int i=0; i<definition.waves().get(wave).guards().size(); i++) {
                    var guard = room.guard(definition.firstSlot(wave) + i);
                    h.assertTrue(guard != null, "issued guard has no live entity");
                    String expected = definition.waves().get(wave).guards().get(i).name();
                    h.assertTrue(guard.getName().getString().equals(expected), "wrong named opponent for " + expected);
                    guard.kill();
                }
            });
            if (wave == 0) sequence.thenIdle(30).thenExecute(() -> {
                h.assertTrue(room.record().trial.getInt("Wave") == 0 && !room.flag("Solved"), "later round bypassed the call lever");
                room.useInput(partner, "call");
            });
        }
        sequence.thenWaitUntil(() -> h.assertTrue(room.flag("Won"), "boss defeat never released the strongroom"))
        .thenExecute(() -> {
            room.roundTrip();
            h.assertTrue(!room.record().claimed, "winning paid the purse without a claim");
            room.useSeal(partner);
            h.assertTrue(scope.level.getBlockEntity(room.seal) instanceof BarrelBlockEntity, "cache was not delivered");
            var barrel = (BarrelBlockEntity)scope.level.getBlockEntity(room.seal);
            UnderworksCourtGameTests.assertHoard(h, barrel, loot);
            var host = (Villager)scope.level.getEntity(hostId);
            talk(h, player, host, true);
            h.assertTrue(room.record().claimed && scope.level.getBlockEntity(room.seal) == barrel, "rematch minted a second strongroom");
        }).thenSucceed();
    }

    static void talk(GameTestHelper h, ServerPlayer player, Villager host, boolean accept) {
        h.assertTrue(host != null && host.isAlive(), "steward missing on return");
        player.setPos(host.getX()+1, host.getY(), host.getZ()+1);
        player.setShiftKeyDown(accept);
        var use = new PlayerInteractEvent.EntityInteract(player, InteractionHand.MAIN_HAND, host);
        NeoForge.EVENT_BUS.post(use);
        h.assertTrue(use.isCanceled() && use.getCancellationResult().consumesAction(), "villager traded or offered another commission");
        player.setShiftKeyDown(false);
    }
}
