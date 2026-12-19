package dev.mycraft.copperline;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * #300: concurrent Wilds searches. Admission, shared chunk tickets, disconnect and shutdown cleanup, repeated
 * candidates and the absent-village ledger, without generating Wilds terrain. Each test that starts searches
 * has its own batch: searches are server-wide, so two such tests must not run side by side.
 */
@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public final class WildsSearchGameTests {
    private static List<ServerPlayer> teams(GameTestHelper h, int count, String name) {
        var players = new ArrayList<ServerPlayer>();
        for (int i = 0; i < count; i++)
            players.add(CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), name + i)));
        return players;
    }

    @GameTest(template = "test_room")
    public static void sharedTicketsKeepOneNativeTicketUntilTheLastSearchLetsGo(GameTestHelper h) {
        var calls = new ArrayList<String>();
        var shared = new NearbyWildsHomes.SharedTickets((dimension, pos, add) ->
            calls.add((add ? "+" : "-") + dimension.location().getPath() + pos));
        var a = new ChunkPos(1, 2);
        var b = new ChunkPos(1, 3);
        var world = Level.OVERWORLD;
        shared.hold(world, a);
        shared.hold(world, a);
        shared.hold(world, b);
        h.assertTrue(calls.equals(List.of("+overworld" + a, "+overworld" + b)),
            "overlapping searches added more than one native ticket per chunk: " + calls);
        h.assertTrue(shared.holders(world, a) == 2 && shared.chunks() == 2, "wrong hold count: " + shared.holders(world, a));
        shared.drop(world, a);
        h.assertTrue(calls.size() == 2 && shared.holders(world, a) == 1,
            "the first search to finish dropped a chunk another search still holds: " + calls);
        shared.drop(world, a);
        shared.drop(world, a);
        shared.drop(world, b);
        h.assertTrue(calls.equals(List.of("+overworld" + a, "+overworld" + b, "-overworld" + a, "-overworld" + b))
            && shared.chunks() == 0, "the last holder did not release exactly once: " + calls);
        shared.hold(Level.NETHER, a);
        h.assertTrue(shared.holders(world, a) == 0 && shared.holders(Level.NETHER, a) == 1,
            "the same chunk position in another dimension shared a hold");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "wilds_search_admission", timeoutTicks = 100)
    public static void sixTeamsSearchAtOnceASeventhIsTurnedAwayAndDisconnectsFreeEveryChunk(GameTestHelper h) {
        var level = h.getLevel();
        var server = level.getServer();
        h.assertTrue(NearbyWildsHomes.jobs(server).isEmpty(), "another Wilds search was already running");
        var players = teams(h, 7, "WildsTeam");
        var admitted = new ArrayList<NearbyWildsHomes.Job>();
        for (int i = 0; i < 6; i++) {
            var job = NearbyWildsHomes.begin(players.get(i), level, players.get(i).getUUID());
            h.assertTrue(job != null, "team " + i + " was not admitted");
            admitted.add(job);
        }
        h.assertTrue(NearbyWildsHomes.begin(players.get(6), level, players.get(6).getUUID()) == null,
            "a seventh search was admitted alongside six");
        h.assertTrue(NearbyWildsHomes.admission(NearbyWildsHomes.jobs(server), players.get(6).getUUID(), 6)
            == NearbyWildsHomes.Admission.FULL, "the seventh team was not told every slot is busy");
        h.assertTrue(NearbyWildsHomes.admission(NearbyWildsHomes.jobs(server), players.get(0).getUUID(), 6)
            == NearbyWildsHomes.Admission.SEARCHING, "a team could start a second search");
        h.assertTrue(NearbyWildsHomes.FULL.contains("busy"), "the full-slot message does not say why");

        var shared = NearbyWildsHomes.tickets(server);
        var world = level.dimension();
        var common = new ChunkPos(h.absolutePos(BlockPos.ZERO));
        var own = new ChunkPos(common.x + 1, common.z);
        var first = admitted.get(0);
        var second = admitted.get(1);
        first.requestChunks(List.of(common, own));
        first.ticketBudget = 4;
        first.loaded();
        second.requestChunks(List.of(common));
        second.ticketBudget = 4;
        second.loaded();
        h.assertTrue(shared.holders(world, common) == 2 && shared.holders(world, own) == 1,
            "overlapping searches did not share the chunk: " + shared.holders(world, common));
        second.release();
        h.assertTrue(shared.holders(world, common) == 1 && first.tickets.contains(common),
            "one search finishing took a shared chunk from the other");
        // None of these players is connected, so the next server tick ends every search as a disconnect.
        h.runAfterDelay(3, () -> {
            h.assertTrue(NearbyWildsHomes.jobs(server).stream().noneMatch(admitted::contains),
                "a disconnected team's search kept running");
            h.assertTrue(shared.holders(world, common) == 0 && shared.holders(world, own) == 0 && first.tickets.isEmpty(),
                "a finished search kept its chunk tickets");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", batch = "wilds_search_shutdown")
    public static void shutdownEndsEverySearchAndFreesItsChunks(GameTestHelper h) {
        var level = h.getLevel();
        var server = level.getServer();
        var players = teams(h, 2, "WildsStop");
        var jobs = new ArrayList<NearbyWildsHomes.Job>();
        var chunk = new ChunkPos(h.absolutePos(BlockPos.ZERO));
        for (var player : players) {
            var job = NearbyWildsHomes.begin(player, level, player.getUUID());
            h.assertTrue(job != null, "a search was not admitted");
            job.requestChunks(List.of(chunk));
            job.ticketBudget = 2;
            job.loaded();
            jobs.add(job);
        }
        var shared = NearbyWildsHomes.tickets(server);
        h.assertTrue(shared.holders(level.dimension(), chunk) == 2, "both searches should hold the chunk");
        NearbyWildsHomes.releaseAll(server);
        h.assertTrue(NearbyWildsHomes.jobs(server).isEmpty() && shared.chunks() == 0
            && jobs.stream().allMatch(job -> job.tickets.isEmpty()), "shutdown left a search or a chunk ticket behind");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "wilds_search_dedupe")
    public static void aRepeatedVillageCandidateIsRejectedWithoutBeingRequestedAgain(GameTestHelper h) {
        var level = h.getLevel();
        var player = teams(h, 1, "WildsRepeat").get(0);
        var job = NearbyWildsHomes.begin(player, level, player.getUUID());
        h.assertTrue(job != null, "the search was not admitted");
        var here = new ChunkPos(h.absolutePos(BlockPos.ZERO));
        job.candidates = List.of(here, here);
        job.candidateIndex = 0;
        job.plots = 1;
        job.nextVillage();
        job.nextVillage();
        h.assertTrue(job.examined.size() == 1 && job.rejections.getOrDefault("Duplicate village candidate", 0) == 1,
            "the repeated candidate was examined twice: " + job.rejections);
        h.assertTrue(job.candidateOutcomes.containsKey(here.toLong()), "the candidate's outcome was not recorded");
        NearbyWildsHomes.releaseAll(level.getServer());
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void theAbsentVillageLedgerForgetsWhenWorldgenChangesAndSurvivesASave(GameTestHelper h) {
        var level = h.getLevel();
        var ledger = new NearbyWildsHomes.CandidateLedger();
        ledger.keyTo(1L);
        ledger.remember(5L);
        ledger.keyTo(1L);
        h.assertTrue(ledger.absent.contains(5L), "the same worldgen forgot an absent village");
        var saved = NearbyWildsHomes.CandidateLedger.load(ledger.save(new CompoundTag(), level.registryAccess()),
            level.registryAccess());
        h.assertTrue(saved.fingerprint == 1L && saved.absent.contains(5L), "the ledger did not survive a save");
        ledger.keyTo(2L);
        h.assertTrue(ledger.absent.isEmpty() && ledger.fingerprint == 2L, "changed worldgen kept stale absences");
        h.assertTrue(NearbyWildsHomes.fingerprint(level) == NearbyWildsHomes.fingerprint(level),
            "the worldgen fingerprint is not stable");
        h.succeed();
    }
}
