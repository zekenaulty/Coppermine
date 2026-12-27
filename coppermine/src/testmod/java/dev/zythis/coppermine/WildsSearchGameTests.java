package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ChunkHolder;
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
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WildsSearchGameTests {
    private static List<ServerPlayer> teams(GameTestHelper h, int count, String name) {
        var players = new ArrayList<ServerPlayer>();
        for (int i = 0; i < count; i++)
            players.add(CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), name + i)));
        return players;
    }

    private static NearbyWildsHomes.Job.Candidate load(NearbyWildsHomes.Job job, ChunkPos first, ChunkPos... others) {
        var candidate = job.new Candidate(first);
        job.active.add(candidate);
        var chunks = new ArrayList<>(List.of(first));
        chunks.addAll(List.of(others));
        candidate.requestChunks(NearbyWildsHomes.Phase.START, chunks);
        job.ticketBudget = 1;
        candidate.loaded();
        return candidate;
    }

    @GameTest(template = "test_room", batch = "wilds_search_first_valid")
    public static void firstValidCandidateWinsPastAStalledStartAndReleasesEveryLoser(GameTestHelper h) {
        var level = h.getLevel();
        var server = level.getServer();
        var player = teams(h, 1, "WildsRace").getFirst();
        var job = NearbyWildsHomes.begin(player, level, player.getUUID());
        var shared = NearbyWildsHomes.tickets(server);
        var here = new ChunkPos(h.absolutePos(BlockPos.ZERO));
        try {
            // The first still needs a second ticket. All four share one loaded fixture chunk.
            var stalled = load(job, here, new ChunkPos(here.x + 1, here.z));
            var refused = load(job, here);
            var winner = load(job, here);
            var late = load(job, here);
            h.assertTrue(shared.holders(level.dimension(), here) == 4, "the four candidates did not share their chunk");
            h.assertTrue(job.progress().contains("4 active") && job.progress().contains("chunks ready"),
                "no progress for a search stuck on a chunk");
            var visited = new ArrayList<NearbyWildsHomes.Job.Candidate>();
            var result = job.poll(slot -> {
                visited.add(slot);
                return slot != refused || slot.failed("Village claimed");
            });
            h.assertTrue(result == winner && visited.equals(List.of(refused, winner)),
                "a stalled start blocked later work or a second destination was validated");
            h.assertTrue(job.active.equals(List.of(winner)) && stalled.tickets.isEmpty()
                    && refused.tickets.isEmpty() && late.tickets.isEmpty() && shared.holders(level.dimension(), here) == 1,
                "one of the losing search candidates kept a ticket or dropped the winner's");
            h.assertTrue(job.progress().contains("Village claimed"), "candidate rejection was silent");
        } finally {
            NearbyWildsHomes.releaseAll(server);
        }
        h.assertTrue(shared.chunks() == 0, "the winner leaked its final ticket");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "wilds_search_deadline")
    public static void phaseTimeoutReleasesOnlyItsOwnChunksAndLeavesAnotherCandidateLive(GameTestHelper h) {
        var level = h.getLevel();
        var player = teams(h, 1, "WildsStall").getFirst();
        var job = NearbyWildsHomes.begin(player, level, player.getUUID());
        var here = new ChunkPos(h.absolutePos(BlockPos.ZERO));
        try {
            var expired = load(job, here);
            var live = load(job, here);
            expired.deadline = level.getGameTime();
            job.poll(slot -> false);
            var deadline = job.deadlines.getFirst();
            h.assertTrue(!deadline.total() && deadline.phase() == NearbyWildsHomes.Phase.START
                && deadline.chunks().held() == 1 && deadline.chunks().wanted() == 1,
                "phase timeout lost its counts before releasing tickets");
            h.assertTrue(expired.tickets.isEmpty() && job.active.equals(List.of(live)) && live.tickets.contains(here)
                    && job.rejected == 1 && job.lastReason.contains("timeout"),
                "phase timeout did not retire just the stalled candidate");
        } finally {
            NearbyWildsHomes.releaseAll(level.getServer());
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "wilds_search_readiness")
    public static void deadlineDiagnosticsDoNotRequestOrReleaseTerrain(GameTestHelper h) {
        var held = java.util.stream.IntStream.range(0, 94).mapToObj(i -> new ChunkPos(i, 0)).toList();
        var counts = NearbyWildsHomes.Readiness.count(108, held, pos -> pos.x < 76, pos -> pos.x < 30);
        h.assertTrue(counts.equals(new NearbyWildsHomes.Readiness(108, 94, 76, 30, 30))
                && counts.waiting().equals("14 queued, 18 waiting for terrain, 46 waiting for entities"),
            "unheld chunks were counted as surveyed or terrain alone counted as ready");
        var disjoint = NearbyWildsHomes.Readiness.count(94, held, pos -> pos.x < 47, pos -> pos.x >= 47);
        h.assertTrue(disjoint.ready() == 0 && disjoint.entities() == 47, "readiness must require both conditions");

        var level = h.getLevel();
        var shared = NearbyWildsHomes.tickets(level.getServer());
        var job = NearbyWildsHomes.begin(teams(h, 1, "WildsWait").getFirst(), level, UUID.randomUUID());
        var here = new ChunkPos(h.absolutePos(BlockPos.ZERO));
        var far = new ChunkPos(here.x + 512, here.z);
        try {
            var slot = load(job, here, far, here);
            slot.requestChunks(NearbyWildsHomes.Phase.VILLAGE, List.of(here, far, here));
            slot.settled = job.expires + 5;
            var other = job.new Candidate(far);
            other.requestChunks(NearbyWildsHomes.Phase.VILLAGE, List.of(far, new ChunkPos(far.x + 1, far.z)));
            job.active.add(other);
            int permits = shared.remaining;
            long deadline = slot.deadline;
            h.assertFalse(job.expireIfDue(job.expires - 1), "search expired early");
            h.assertTrue(job.expireIfDue(job.expires), "search missed its deadline");
            var sample = job.deadlines.getFirst();
            h.assertTrue(job.deadlines.size() == 2 && job.deadlines.getLast().chunks().wanted() == 2
                    && job.deadlines.getLast().chunks().held() == 0 && job.searchDetails().contains("1 queued")
                    && job.searchDetails().contains("giving villagers time"),
                "timeout displayed a different candidate than progress or omitted its peer from the log");
            h.assertTrue(sample.total() && sample.settling() && sample.chunks().wanted() == 2
                    && sample.chunks().held() == 1 && sample.chunks().terrain() == 1
                    && "Total timeout".equals(job.candidateOutcomes.get(here.toLong())),
                "total timeout lost its last live candidate or counted duplicate chunks");
            h.assertTrue(shared.remaining == permits && slot.deadline == deadline && job.ticketBudget == 0
                    && shared.holders(level.dimension(), here) == 1 && shared.holders(level.dimension(), far) == 0,
                "observing timeout changed a budget, deadline or ticket");
            job.release();
            h.assertTrue(shared.holders(level.dimension(), here) == 0 && job.searchDetails().contains("1 queued"),
                "cleanup leaked tickets or discarded evidence");
        } finally {
            NearbyWildsHomes.releaseAll(level.getServer());
        }
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void moreThanSixJobsCannotMultiplyTheServerTicketOrInflightLimits(GameTestHelper h) {
        var level = h.getLevel();
        var calls = new ArrayList<ChunkPos>();
        var shared = new NearbyWildsHomes.SharedTickets((dimension, pos, add) -> { if (add) calls.add(pos); });
        for (int i = 0; i < 32; i++)
            shared.tryHold(level, new ChunkPos(90000, 90000 + i));
        h.assertTrue(calls.size() == 6 && shared.outstanding == 6, "more than six fresh tickets in one tick");
        shared.count(level.getServer());
        shared.outstanding = 63;
        h.assertTrue(shared.tryHold(level, new ChunkPos(90100, 90100))
                && !shared.tryHold(level, new ChunkPos(90100, 90101)) && shared.outstanding == 64,
            "a search exceeded the global outstanding load budget");
        h.assertTrue(shared.tryHold(level, calls.getFirst()) && calls.size() == 7 && shared.outstanding == 64,
            "an overlapping hold consumed a second native load");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void foundingAndCloneSearchesOpenAtMostFourDistinctCandidates(GameTestHelper h) {
        var player = teams(h, 1, "WildsFill").getFirst();
        for (int mode = 0; mode < 3; mode++) {
            var job = new NearbyWildsHomes.Job(player, h.getLevel(), player.getUUID());
            if (mode != 0) job.cloneOrigin = BlockPos.ZERO;
            job.move = mode == 2;
            job.possible = pos -> true;
            job.candidates = java.util.stream.IntStream.range(0, 8).mapToObj(i -> new ChunkPos(81000, 82000 + i)).toList();
            h.assertTrue(!job.fill() && !job.fill() && job.active.size() == 4 && job.examined.size() == 4
                    && job.candidateIndex == 4 && job.plots == 0,
                "did not stop at four concurrent native starts for mode " + mode);
            job.release();
        }
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void aChunkWhereNoVillageCanStartIsRejectedWithoutLoadingIt(GameTestHelper h) {
        var player = teams(h, 1, "WildsRuledOut").getFirst();
        var job = new NearbyWildsHomes.Job(player, h.getLevel(), player.getUUID());
        var open = new ChunkPos(81000, 83001);
        job.possible = open::equals;
        job.candidates = List.of(new ChunkPos(81000, 83000), open, new ChunkPos(81000, 83002));
        h.assertTrue(!job.fill() && job.active.size() == 1 && job.active.getFirst().candidate.equals(open),
            "a chunk that can't start a village was requested, or one that can was not: " + job.rejections);
        h.assertTrue(job.rejected == 2 && job.rejections.getOrDefault("No village can start here", 0) == 2
                && job.examined.size() == 3 && job.active.getFirst().wanted.equals(List.of(open)),
            "a ruled-out candidate was not counted: " + job.rejections);
        job.release();
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void theVillageCheckReadsPlacementWithoutLoadingTheChunk(GameTestHelper h) {
        var level = h.getLevel();
        var far = new ChunkPos(81000, 84000);
        var starts = NearbyVanillaVillages.candidates(level, far.getMiddleBlockPosition(64));
        // Villages are spaced out, so a chunk beside a possible start is never one itself.
        for (var pos : starts) {
            NearbyVanillaVillages.possible(level, pos);
            h.assertTrue(!NearbyVanillaVillages.possible(level, new ChunkPos(pos.x + 1, pos.z)),
                "a chunk outside the village placement was called possible: " + pos);
            h.assertTrue(level.getChunkSource().getChunkNow(pos.x, pos.z) == null, "the check loaded " + pos);
        }
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void freshCopiesAreKeptOnlyForClearingsStillToBeTried(GameTestHelper h) {
        var player = teams(h, 1, "WildsCopies").getFirst();
        for (int mode = 0; mode < 3; mode++) {
            var job = new NearbyWildsHomes.Job(player, h.getLevel(), player.getUUID());
            if (mode != 0) {
                job.cloneOrigin = new BlockPos(8, 70, 8);
                job.cloneMin = job.cloneOrigin.offset(-24, -24, -24);
                job.cloneMax = job.cloneOrigin.offset(23, 24, 23);
            }
            job.move = mode == 2;
            var slot = job.new Candidate(new ChunkPos(0, 0));
            var first = new BlockPos(8, 70, 200);
            var last = new BlockPos(200, 70, 8);
            slot.homes = List.of(first, last);
            h.assertTrue(slot.captures(new ChunkPos(21, 0)), "chunks around a village were refused before its bell was known");
            var chunk = h.getLevel().getChunkAt(h.absolutePos(BlockPos.ZERO));
            for (int x = -21; x <= 21; x++) for (int z = -21; z <= 21; z++) {
                slot.fresh.put(ChunkPos.asLong(x, z), NearbyWildsHomes.Snapshot.capture(chunk));
                job.snapshots++;
            }
            slot.keepUsefulCopies(0);
            for (var home : List.of(first, last)) slot.boundsFor(slot.aligned(home)).intersectingChunks().forEach(pos ->
                h.assertTrue(slot.fresh.containsKey(pos.toLong()) && slot.captures(pos), "lost a copy a clearing needs: " + pos));
            h.assertTrue(job.snapshots == slot.fresh.size() && job.snapshots <= 32 && !slot.captures(new ChunkPos(0, 0)),
                "copies no clearing can use were kept: " + job.snapshots);
            slot.keepUsefulCopies(1);
            h.assertTrue(job.snapshots == slot.fresh.size()
                    && slot.boundsFor(slot.aligned(last)).intersectingChunks().allMatch(pos -> slot.fresh.containsKey(pos.toLong()))
                    && slot.boundsFor(slot.aligned(first)).intersectingChunks().noneMatch(pos -> slot.fresh.containsKey(pos.toLong())),
                "a tried clearing kept its copies, or the next one lost them, in mode " + mode);
            slot.release();
            h.assertTrue(job.snapshots == 0, "released copies were still counted: " + job.snapshots);
        }
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void eachPhaseCountsItsLoadsOnceAndSeparatesOnesGivenUpOn(GameTestHelper h) {
        var player = teams(h, 1, "WildsTimed").getFirst();
        var job = new NearbyWildsHomes.Job(player, h.getLevel(), player.getUUID());
        var done = job.new Candidate(new ChunkPos(81000, 85000));
        var dropped = job.new Candidate(new ChunkPos(81000, 85001));
        done.requestChunks(NearbyWildsHomes.Phase.START, List.of(done.candidate));
        dropped.requestChunks(NearbyWildsHomes.Phase.START, List.of(dropped.candidate));
        job.timed(done, slot -> false);
        job.timed(done, slot -> true);
        done.release();
        dropped.release();
        var start = job.timing(NearbyWildsHomes.Phase.START);
        h.assertTrue(start.loaded == 1 && start.unfinished == 1, "wrong load counts: " + job.timings);
        h.assertTrue(job.kind().equals("founding"), "wrong kind: " + job.kind());
        h.succeed();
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
        var firstSlot = load(first, common);
        load(first, own);
        load(second, common);
        h.assertTrue(shared.holders(world, common) == 2 && shared.holders(world, own) == 1,
            "overlapping searches did not share the chunk: " + shared.holders(world, common));
        second.release();
        h.assertTrue(shared.holders(world, common) == 1 && firstSlot.tickets.contains(common),
            "one search finishing took a shared chunk from the other");
        // None of these players is connected, so the next server tick ends every search as a disconnect.
        h.runAfterDelay(3, () -> {
            h.assertTrue(NearbyWildsHomes.jobs(server).stream().noneMatch(admitted::contains),
                "a disconnected team's search kept running");
            h.assertTrue(shared.holders(world, common) == 0 && shared.holders(world, own) == 0 && first.active.isEmpty() && firstSlot.tickets.isEmpty(),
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
            load(job, chunk);
            jobs.add(job);
        }
        var shared = NearbyWildsHomes.tickets(server);
        h.assertTrue(shared.holders(level.dimension(), chunk) == 2, "both searches should hold the chunk");
        NearbyWildsHomes.releaseAll(server);
        h.assertTrue(NearbyWildsHomes.jobs(server).isEmpty() && shared.chunks() == 0
            && jobs.stream().allMatch(job -> job.active.isEmpty()), "shutdown left a search or a chunk ticket behind");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "wilds_search_dedupe")
    public static void aRepeatedVillageCandidateIsRejectedWithoutBeingRequestedAgain(GameTestHelper h) {
        var level = h.getLevel();
        var player = teams(h, 1, "WildsRepeat").get(0);
        var job = NearbyWildsHomes.begin(player, level, player.getUUID());
        h.assertTrue(job != null, "the search was not admitted");
        var here = new ChunkPos(h.absolutePos(BlockPos.ZERO));
        job.possible = pos -> true;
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

    /** #560: a chunk taken back into use while its unload was queued must not keep that unload going until it is generated. */
    @GameTest(template = "test_room", batch = "wilds_search_stale_unload")
    @SuppressWarnings("unchecked")
    public static void unloadOfAChunkTakenBackIntoUseIsDroppedAndARealOneIsKept(GameTestHelper h) throws ReflectiveOperationException {
        var map = h.getLevel().getChunkSource().chunkMap;
        var pending = (it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap<ChunkHolder>) field(map, "pendingUnloads");
        var chunks = (it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap<ChunkHolder>) field(map, "updatingChunkMap");
        var queue = (java.util.Queue<Runnable>) field(map, "unloadQueue");
        long pos = new ChunkPos(h.absolutePos(BlockPos.ZERO)).toLong();
        var holder = chunks.get(pos);
        var schedule = net.minecraft.server.level.ChunkMap.class.getDeclaredMethod("scheduleUnload", long.class, ChunkHolder.class);
        schedule.setAccessible(true);
        int before = queue.size();
        pending.put(pos, holder);
        try {
            schedule.invoke(map, pos, holder);
        } finally {
            pending.remove(pos);
        }
        h.assertTrue(queue.size() == before + 1, "a chunk waiting to unload got no unload task");
        // Back in use and generating, as when a search asks for it again.
        holder.increaseGenerationRefCount();
        try {
            for (int i = 0; i < before + 50 && !queue.isEmpty(); i++) queue.poll().run();
            h.assertTrue(queue.isEmpty(), "the old unload kept queuing itself while the chunk was generating");
        } finally {
            holder.decreaseGenerationRefCount();
        }
        h.assertTrue(chunks.get(pos) == holder, "the chunk in use was unloaded");
        h.succeed();
    }

    private static Object field(Object owner, String name) throws ReflectiveOperationException {
        var field = net.minecraft.server.level.ChunkMap.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(owner);
    }
}
