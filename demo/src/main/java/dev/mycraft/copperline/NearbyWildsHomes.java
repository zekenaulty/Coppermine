package dev.mycraft.copperline;

import com.mojang.logging.LogUtils;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Finds a new Wilds home beside an ordinary native village; never moves an established home. */
@EventBusSubscriber(modid = "mycraft")
public final class NearbyWildsHomes {
    private static final int PLOTS = 4;
    private static final int MARGIN = 12;
    private static final int CAPTURE_REACH = 21;
    private static final int PHASE_TICKS = 1200;
    private static final int TOTAL_TICKS = 6000;
    private static final TicketType<ChunkPos> TICKET = TicketType.create("mycraft_wilds_home",
        Comparator.comparingLong(ChunkPos::toLong), 1400);
    private static final int MAX_OUTSTANDING = 64;
    private static final int TICK_TICKET_BUDGET = 6;
    static final String FULL = "Every Wilds search slot is busy. Try this gate again shortly.";
    private static final Map<MinecraftServer, List<Job>> JOBS = new WeakHashMap<>();
    private static final Map<MinecraftServer, SharedTickets> TICKETS = new WeakHashMap<>();
    private static final Map<ServerLevel, Long> FINGERPRINTS = new WeakHashMap<>();

    static List<Job> jobs(MinecraftServer server) {
        return JOBS.getOrDefault(server, List.of());
    }

    static SharedTickets tickets(MinecraftServer server) {
        return TICKETS.computeIfAbsent(server, owner -> new SharedTickets((dimension, pos, add) -> {
            var level = owner.getLevel(dimension);
            if (level == null) return;
            if (add) level.getChunkSource().addRegionTicket(TICKET, pos, 2, pos);
            else level.getChunkSource().removeRegionTicket(TICKET, pos, 2, pos);
        }));
    }

    static boolean ready(ServerLevel level, ChunkPos pos) {
        return level.getChunkSource().getChunkNow(pos.x, pos.z) != null && level.areEntitiesLoaded(pos.toLong());
    }

    /**
     * One native region ticket per chunk however many searches hold it, so the first search to finish never
     * drops a chunk another still needs. The outstanding count is the shared loading budget for every search.
     */
    static final class SharedTickets {
        interface Native { void apply(ResourceKey<Level> dimension, ChunkPos pos, boolean add); }

        private final Map<ResourceKey<Level>, Map<ChunkPos, Integer>> holds = new HashMap<>();
        private final Native nativeTickets;
        /** Held chunks still loading: counted at the start of each tick, raised as fresh tickets are added. */
        int outstanding;

        SharedTickets(Native nativeTickets) { this.nativeTickets = nativeTickets; }

        void hold(ResourceKey<Level> dimension, ChunkPos pos) {
            if (holds.computeIfAbsent(dimension, ignored -> new HashMap<>()).merge(pos, 1, Integer::sum) == 1)
                nativeTickets.apply(dimension, pos, true);
        }

        void drop(ResourceKey<Level> dimension, ChunkPos pos) {
            var chunks = holds.get(dimension);
            if (chunks == null || !chunks.containsKey(pos) || chunks.merge(pos, -1, Integer::sum) > 0) return;
            chunks.remove(pos);
            if (chunks.isEmpty()) holds.remove(dimension);
            nativeTickets.apply(dimension, pos, false);
        }

        int holders(ResourceKey<Level> dimension, ChunkPos pos) {
            var chunks = holds.get(dimension);
            return chunks == null ? 0 : chunks.getOrDefault(pos, 0);
        }

        int chunks() {
            int count = 0;
            for (var chunks : holds.values()) count += chunks.size();
            return count;
        }

        /** Adding an existing ticket again only renews its timeout. */
        void renew() {
            holds.forEach((dimension, chunks) -> chunks.keySet().forEach(pos -> nativeTickets.apply(dimension, pos, true)));
        }

        void count(MinecraftServer server) {
            outstanding = 0;
            holds.forEach((dimension, chunks) -> {
                var level = server.getLevel(dimension);
                for (var pos : chunks.keySet()) if (level == null || !ready(level, pos)) outstanding++;
            });
        }
    }

    enum Admission { ADMITTED, SEARCHING, FULL }

    /** One search per team; at most {@code max} team searches at once. The background reserve search takes no slot. */
    static Admission admission(List<Job> active, UUID owner, int max) {
        if (active.stream().anyMatch(job -> job.owner.equals(owner))) return Admission.SEARCHING;
        return active.stream().filter(job -> !job.reserve).count() >= max ? Admission.FULL : Admission.ADMITTED;
    }

    private static final UUID RESERVE_OWNER = UUID.nameUUIDFromBytes("copperline:wilds-reserve".getBytes(java.nio.charset.StandardCharsets.UTF_8));
    private static final int RESERVE_REST_TICKS = 6000;
    private static final Map<MinecraftServer, Integer> RESERVE_RESTS = new WeakHashMap<>();

    /** A clearing found ahead of time beside an inhabited village: its village chunks, and a hash of its blocks when found. */
    record Prepared(long start, long bell, long home, long hash, long[] village) {}

    /** Prepared clearings for new teams, taken oldest first and checked again before use. */
    static final class Reserve extends net.minecraft.world.level.saveddata.SavedData {
        final List<Prepared> entries = new ArrayList<>();
        long fingerprint;
        static Reserve load(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider lookup) {
            var reserve = new Reserve();
            reserve.fingerprint = tag.getLong("Fingerprint");
            for (var entry : tag.getList("Prepared", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
                var compound = (net.minecraft.nbt.CompoundTag) entry;
                reserve.entries.add(new Prepared(compound.getLong("Start"), compound.getLong("Bell"),
                    compound.getLong("Home"), compound.getLong("Hash"), compound.getLongArray("Village")));
            }
            return reserve;
        }
        @Override public net.minecraft.nbt.CompoundTag save(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider lookup) {
            tag.putLong("Fingerprint", fingerprint);
            var list = new net.minecraft.nbt.ListTag();
            for (var entry : entries) {
                var compound = new net.minecraft.nbt.CompoundTag();
                compound.putLong("Start", entry.start());
                compound.putLong("Bell", entry.bell());
                compound.putLong("Home", entry.home());
                compound.putLong("Hash", entry.hash());
                compound.putLongArray("Village", entry.village());
                list.add(compound);
            }
            tag.put("Prepared", list);
            return tag;
        }
        void add(Prepared entry) { entries.add(entry); setDirty(); }
        Prepared take() {
            if (entries.isEmpty()) return null;
            setDirty();
            return entries.remove(0);
        }
        /** A clearing is only known to sit beside a village under the worldgen it was found with. */
        void keyTo(long fingerprint) {
            if (this.fingerprint == fingerprint) return;
            entries.clear();
            this.fingerprint = fingerprint;
            setDirty();
        }
    }

    static Reserve reserve(ServerLevel level) {
        var data = level.getDataStorage().computeIfAbsent(
            new net.minecraft.world.level.saveddata.SavedData.Factory<>(Reserve::new, Reserve::load, null),
            "mycraft_wilds_reserve_v1");
        data.keyTo(fingerprint(level));
        return data;
    }

    /** The clearing's blocks by name, so a prepared clearing proves it still matches the fresh terrain it was checked against. */
    static long boundsHash(ServerLevel level, BoundingBox bounds) {
        var names = new java.util.IdentityHashMap<BlockState, Integer>();
        long hash = 1125899906842597L;
        for (var pos : BlockPos.betweenClosed(bounds.minX(), bounds.minY(), bounds.minZ(), bounds.maxX(), bounds.maxY(), bounds.maxZ()))
            hash = 31 * hash + names.computeIfAbsent(level.getBlockState(pos), state -> state.toString().hashCode());
        return hash;
    }

    /** Why a prepared clearing can no longer be used, or empty. Its chunks must be loaded. */
    static String clearingChanged(ServerLevel level, BlockPos home, long hash) {
        var bounds = writeBounds(home);
        var chunks = bounds.intersectingChunks().toList();
        var api = FTBChunksAPI.api();
        if (!api.isManagerLoaded()) return "claims are still loading";
        if (chunks.stream().anyMatch(pos -> api.getManager().getChunk(new ChunkDimPos(level.dimension(), pos)) != null))
            return "the clearing is claimed";
        for (var pos : chunks) {
            var chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
            if (chunk == null) return "the clearing is not loaded";
            if (chunk.getBlockEntitiesPos().stream().anyMatch(bounds::isInside)) return "the clearing contains stored blocks";
        }
        if (!level.getEntities((net.minecraft.world.entity.Entity)null, AABB.of(bounds), entity -> !entity.isRemoved()).isEmpty())
            return "the clearing is occupied";
        return boundsHash(level, bounds) == hash ? "" : "the clearing has changed";
    }

    /** The background search that fills the reserve; it holds no team's search slot. Package-private for tests. */
    static Job reserveJob(ServerLevel level) {
        var job = new Job(level);
        JOBS.computeIfAbsent(level.getServer(), ignored -> new ArrayList<>()).add(job);
        return job;
    }

    /** While players are online and nobody is searching, prepare one clearing at a time up to the reserve size. */
    private static void topUpReserve(MinecraftServer server) {
        int wanted = CopperlineConfig.wildsReserveSize();
        if (wanted <= 0 || !jobs(server).isEmpty() || server.getPlayerCount() == 0) return;
        int now = server.getTickCount();
        if (now < RESERVE_RESTS.getOrDefault(server, 1200)) return;
        RESERVE_RESTS.put(server, now + RESERVE_REST_TICKS);
        var level = server.getLevel(WildsContent.WILDS);
        if (level == null || !FTBChunksAPI.api().isManagerLoaded()
                || !(level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator)
                || !level.structureManager().shouldGenerateStructures() || reserve(level).entries.size() >= wanted) return;
        reserveJob(level);
    }

    /** Starts a search for this team, or returns null when the team already has one or every slot is busy. */
    static Job begin(ServerPlayer player, ServerLevel level, UUID owner) {
        if (admission(jobs(player.server), owner, CopperlineConfig.wildsMaxSearches()) != Admission.ADMITTED) return null;
        var job = new Job(player, level, owner);
        JOBS.computeIfAbsent(player.server, ignored -> new ArrayList<>()).add(job);
        return job;
    }

    /** Ends every search and frees its chunks: server shutdown. */
    static void releaseAll(MinecraftServer server) {
        var active = JOBS.remove(server);
        if (active != null) for (var job : List.copyOf(active)) {
            job.returnPrepared();
            job.release();
        }
        TICKETS.remove(server);
    }

    private NearbyWildsHomes() {}

    /** True means the request was accepted. Travel occurs only after the home and village are verified. */
    static boolean request(ServerPlayer player) {
        var owner = owner(player);
        var level = player.server.getLevel(WildsContent.WILDS);
        if (owner.isEmpty() || !FTBChunksAPI.api().isManagerLoaded()) {
            Copperline.say(player, "Your team and claims are still loading. Try the Wilds gate again shortly.");
            return false;
        }
        if (level == null || !(level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator)
                || !level.structureManager().shouldGenerateStructures()) {
            Copperline.say(player, "A Wilds home needs normal terrain with native village generation enabled.");
            return false;
        }
        var existing = jobs(player.server).stream().filter(j -> j.owner.equals(owner.get())).findFirst();
        if (existing.isPresent()) {
            Copperline.say(player, existing.get().message);
            return true;
        }
        if (player.isSpectator() || !player.isAlive() || player.isRemoved()) return false;
        var job = begin(player, level, owner.get());
        if (job == null) {
            Copperline.say(player, FULL);
            return false;
        }
        var prepared = reserve(level).take();
        if (prepared != null) job.openPrepared(prepared);
        Copperline.say(player, job.message + ". Stay near this gate; travel follows when the home is ready.");
        return true;
    }

    /** A test clone, or with {@code move} the whole base, to a searched Wilds destination. */
    static boolean requestClone(ServerPlayer player,BlockPos origin,BlockPos min,BlockPos max,boolean move) {
        var owner=owner(player);
        var level=player.serverLevel();
        if(owner.isEmpty() || !FTBChunksAPI.api().isManagerLoaded()
            || !(level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator)
            || !level.structureManager().shouldGenerateStructures()) return false;
        var job=begin(player,level,owner.get());
        if(job==null){
            Copperline.say(player,jobs(player.server).stream().anyMatch(j->j.owner.equals(owner.get()))
                ?"A Wilds search for your team is already running.":FULL);
            return false;
        }
        job.cloneOrigin=origin;job.cloneMin=min;job.cloneMax=max;job.move=move;
        job.tell(move?"Searching for a Wilds village to move your base beside. Stay near your home."
            :"Searching for a Wilds village for your test clone.");
        return true;
    }

    static Optional<String> status(ServerPlayer player) {
        return jobs(player.server).stream().filter(job -> owner(player).filter(job.owner::equals).isPresent())
            .map(job -> job.message).findFirst();
    }

    private static Optional<UUID> owner(ServerPlayer player) {
        if (!ModList.get().isLoaded("ftbteams")) return Optional.of(player.getUUID());
        try {
            return FTBTeamsAPI.api().getManager().getTeamForPlayer(player).map(team -> team.getId());
        } catch (RuntimeException | LinkageError notReady) {
            return Optional.empty();
        }
    }

    /** Includes grading, every shared station, the configured oak, and its surrounding update margin. */
    static BoundingBox writeBounds(BlockPos origin) {
        return new BoundingBox(origin.getX() - MARGIN, origin.getY() - 5, origin.getZ() - MARGIN,
            origin.getX() + MARGIN, origin.getY() + 12, origin.getZ() + MARGIN);
    }

    @SubscribeEvent
    static void freshChunk(ChunkEvent.Load event) {
        if (!event.isNewChunk() || !(event.getChunk() instanceof LevelChunk chunk)
                || !(chunk.getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread()) return;
        for (var job : List.copyOf(jobs(level.getServer()))) if (job.level == level) job.capture(chunk);
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        var server = event.getServer();
        topUpReserve(server);
        var active = JOBS.get(server);
        if (active == null || active.isEmpty()) {
            if (active != null) JOBS.remove(server);
            return;
        }
        var shared = tickets(server);
        shared.count(server);
        if (server.overworld().getGameTime() % 100 == 0) shared.renew();
        // Rotate first service each tick; each job receives at most one ticket when contended.
        java.util.Collections.rotate(active, -1);
        int perJobBudget = Math.max(1, TICK_TICKET_BUDGET / active.size());
        for (var job : List.copyOf(active)) {
        boolean done;
        try {
            job.ticketBudget = perJobBudget;
            done = job.step();
        } catch (RuntimeException failure) {
            LogUtils.getLogger().error("Could not finish a bounded Wilds home search", failure);
            job.tell("The Wilds home could not finish safely. Existing terrain was retained; try the gate again.");
            done = true;
        }
        if (done) {
            job.returnPrepared();
            job.release();
            LogUtils.getLogger().info("Wilds search summary: candidates={}, phase={}, elapsedMs={}, rejections={}",
                job.examined.size(), job.phase, (System.nanoTime() - job.started) / 1_000_000, job.rejections);
            LogUtils.getLogger().debug("Wilds candidate outcomes: dimension={}, owner={}, coordinates={}",
                job.level.dimension().location(), job.owner, job.candidateOutcomes);
            active.remove(job);
        }
        }
        if (active.isEmpty()) {
            JOBS.remove(server);
            if (shared.chunks() == 0) TICKETS.remove(server);
        }
    }

    @SubscribeEvent
    static void stopping(ServerStoppingEvent event) {
        releaseAll(event.getServer());
    }

    // Per-dimension saved data. Only definitive absence of a native start is reusable.
    // Dynamic claims, residents, terrain and timeout failures must be evaluated again.
    static final class CandidateLedger extends net.minecraft.world.level.saveddata.SavedData {
        private static final int LIMIT = 16384;
        final LinkedHashSet<Long> absent = new LinkedHashSet<>();
        long fingerprint;
        static CandidateLedger load(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider lookup) {
            var ledger = new CandidateLedger();
            ledger.fingerprint = tag.getLong("Fingerprint");
            for (long pos : tag.getLongArray("Absent")) {
                if (ledger.absent.size() >= LIMIT) break;
                ledger.absent.add(pos);
            }
            return ledger;
        }
        @Override public net.minecraft.nbt.CompoundTag save(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider lookup) {
            tag.putLong("Fingerprint", fingerprint);
            tag.putLongArray("Absent", absent.stream().mapToLong(Long::longValue).toArray());
            return tag;
        }
        void remember(long pos) {
            if (absent.add(pos)) {
                if (absent.size() > LIMIT) absent.remove(absent.iterator().next());
                setDirty();
            }
        }
        /** Absence is only true for the worldgen it was observed under: forget it when that changes. */
        void keyTo(long fingerprint) {
            if (this.fingerprint == fingerprint) return;
            absent.clear();
            this.fingerprint = fingerprint;
            setDirty();
        }
    }
    private static CandidateLedger ledger(ServerLevel level) {
        var data = level.getDataStorage().computeIfAbsent(
            new net.minecraft.world.level.saveddata.SavedData.Factory<>(CandidateLedger::new, CandidateLedger::load, null),
            "mycraft_wilds_candidates_v2");
        data.keyTo(fingerprint(level));
        return data;
    }

    /** Whether a chunk starts a village depends on the seed, the village structure set and the loaded mods. */
    static long fingerprint(ServerLevel level) {
        return FINGERPRINTS.computeIfAbsent(level, ignored -> {
            var text = new StringBuilder().append(level.getSeed()).append('|');
            level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE_SET)
                .getOptional(net.minecraft.world.level.levelgen.structure.BuiltinStructureSets.VILLAGES)
                .flatMap(set -> net.minecraft.world.level.levelgen.structure.StructureSet.DIRECT_CODEC.encodeStart(
                    net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE,
                        level.registryAccess()), set).result())
                .ifPresent(text::append);
            for (var mod : ModList.get().getMods()) text.append('|').append(mod.getModId()).append(mod.getVersion());
            return UUID.nameUUIDFromBytes(text.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8))
                .getMostSignificantBits();
        });
    }

    private enum Phase { NEXT, START, VILLAGE, HOME, RESERVE }

    private record Snapshot(int minY, List<PalettedContainer<BlockState>> sections) {
        static Snapshot capture(LevelChunk chunk) {
            var sections = new ArrayList<PalettedContainer<BlockState>>();
            for (var section : chunk.getSections()) sections.add(section.getStates().copy());
            return new Snapshot(chunk.getMinBuildHeight(), List.copyOf(sections));
        }

        BlockState at(BlockPos pos) {
            int section = (pos.getY() - minY) >> 4;
            return section < 0 || section >= sections.size() ? null
                : sections.get(section).get(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
        }
    }

    static final class Job {
        final ServerLevel level;
        final UUID owner;
        /** The background search that prepares clearings: no player, no team, no founding. */
        final boolean reserve;
        /** A prepared clearing this search is opening, until it is used or found changed. */
        Prepared prepared;
        final UUID playerId;
        final ResourceKey<Level> fromDimension;
        final BlockPos from;
        final long expires;
        final LinkedHashSet<ChunkPos> tickets = new LinkedHashSet<>();
        final Map<Long, Snapshot> fresh = new HashMap<>();
        // Speculative metadata probes only; do not generate block chunks outside the active provenance envelope.
        final Map<Long, Boolean> knownStarts = new HashMap<>();
        final LinkedHashSet<ChunkPos> deferred = new LinkedHashSet<>();
        final Map<Long, String> candidateOutcomes = new java.util.LinkedHashMap<>();
        List<ChunkPos> candidates = List.of();
        List<ChunkPos> villageChunks = List.of();
        List<ChunkPos> wanted = List.of();
        List<BlockPos> homes = List.of();
        Phase phase = Phase.NEXT;
        BlockPos cloneOrigin,cloneMin,cloneMax;
        /** Move the whole base rather than paste a test clone. */
        boolean move;
        int plots;
        final LinkedHashSet<Long> examined = new LinkedHashSet<>();
        final Map<String, Integer> rejections = new java.util.TreeMap<>();
        final long started = System.nanoTime();
        int ticketBudget;
        int candidateIndex;
        int homeIndex;
        ChunkPos candidate;
        StructureStart village;
        BlockPos bell;
        BlockPos home;
        long deadline;
        long settled;
        long notice;
        String message = "Preparing a Wilds home beside a native village";
        String lastReason = "No suitable clearing was found";

        Job(ServerLevel level) {
            this.level = level;
            owner = RESERVE_OWNER;
            reserve = true;
            playerId = null;
            fromDimension = level.dimension();
            from = BlockPos.ZERO;
            expires = level.getGameTime() + TOTAL_TICKS;
            deadline = level.getGameTime() + PHASE_TICKS;
            notice = Long.MAX_VALUE;
            message = "Preparing a Wilds clearing for a new team";
        }

        Job(ServerPlayer player, ServerLevel level, UUID owner) {
            this.level = level;
            this.owner = owner;
            reserve = false;
            playerId = player.getUUID();
            fromDimension = player.level().dimension();
            from = player.blockPosition().immutable();
            expires = level.getGameTime() + TOTAL_TICKS;
            deadline = level.getGameTime() + PHASE_TICKS;
            notice = level.getGameTime() + 200;
        }

        ServerPlayer player() { return playerId == null ? null : level.getServer().getPlayerList().getPlayer(playerId); }

        /** Load a prepared clearing and its village; both are checked again once loaded. */
        void openPrepared(Prepared entry) {
            prepared = entry;
            candidate = new ChunkPos(entry.start());
            bell = BlockPos.of(entry.bell());
            home = BlockPos.of(entry.home());
            villageChunks = java.util.Arrays.stream(entry.village()).mapToObj(ChunkPos::new).toList();
            var load = new ArrayList<>(villageChunks);
            load.addAll(writeBounds(home).intersectingChunks().toList());
            requestChunks(load);
            phase = Phase.RESERVE;
            message = "Opening a prepared Wilds clearing beside a native village";
        }

        /** A prepared clearing that was never checked goes back for the next team. */
        void returnPrepared() {
            if (prepared != null && phase == Phase.RESERVE) reserve(level).add(prepared);
            prepared = null;
        }

        /** Falls back to an ordinary search. */
        boolean preparedFailed(String reason) {
            reject("Prepared clearing: " + reason);
            prepared = null;
            candidate = null;
            village = null;
            bell = null;
            home = null;
            phase = Phase.NEXT;
            message = "Preparing a Wilds home beside a native village";
            return false;
        }

        void reject(String reason) {
            lastReason = reason;
            if (candidate != null) candidateOutcomes.put(candidate.toLong(), reason);
            rejections.merge(reason, 1, Integer::sum);
        }

        void tell(String text) {
            var player = player();
            if (player != null) Copperline.say(player, text);
        }

        void capture(LevelChunk chunk) {
            var pos = chunk.getPos();
            // One active candidate, a hard 43×43 chunk envelope, and no persisted/global chunk history.
            if (candidate != null && Math.abs((long)pos.x - candidate.x) <= CAPTURE_REACH
                    && Math.abs((long)pos.z - candidate.z) <= CAPTURE_REACH)
                fresh.computeIfAbsent(pos.toLong(), ignored -> Snapshot.capture(chunk));
        }

        void requestChunks(List<ChunkPos> chunks) {
            var next = new LinkedHashSet<>(chunks);
            var iterator = tickets.iterator();
            while (iterator.hasNext()) {
                var pos = iterator.next();
                if (!next.contains(pos)) {
                    tickets(level.getServer()).drop(level.dimension(), pos);
                    iterator.remove();
                }
            }
            wanted = List.copyOf(next);
            deadline = level.getGameTime() + PHASE_TICKS;
            settled = 0;
        }

        boolean loaded() {
            // Outstanding loads are counted across every search, not per team.
            var shared = tickets(level.getServer());
            int budget = ticketBudget;
            for (var pos : wanted) if (!tickets.contains(pos) && budget > 0) {
                boolean loading = shared.holders(level.dimension(), pos) == 0 && !ready(level, pos);
                if (loading && shared.outstanding >= MAX_OUTSTANDING) continue;
                shared.hold(level.dimension(), pos);
                tickets.add(pos);
                budget--;
                if (loading) shared.outstanding++;
            }
            return tickets.containsAll(wanted) && wanted.stream().allMatch(pos -> ready(level, pos));
        }

        boolean step() {
            var player = player();
            // Players come first: the background search gives way as soon as any team searches.
            if (reserve && jobs(level.getServer()).stream().anyMatch(job -> !job.reserve)) return true;
            if (!reserve && (player == null || !player.isAlive() || player.isRemoved() || player.isSpectator()
                    || !owner(player).filter(owner::equals).isPresent()
                    || player.level().dimension() != fromDimension || player.blockPosition().distSqr(from) > 32 * 32)) {
                tell("Wilds home preparation stopped because you left the gate or your team changed. No home was founded.");
                return true;
            }
            if (!reserve && cloneOrigin==null && HubContent.homeOf(player, HubContent.Home.WILDS) != null) {
                tell("Your team's Wilds home is already registered. Use the gate to visit it.");
                return true;
            }
            if (level.getGameTime() > expires) {
                reject("Total search timeout");
                tell("Wilds home preparation timed out safely. Try the gate again; no established home was changed.");
                return true;
            }
            if (phase != Phase.NEXT && level.getGameTime() > deadline) {
                reject("Phase timeout: " + phase);
                if (phase == Phase.HOME) return nextHome();
                if (phase == Phase.RESERVE) returnPrepared(); // Never checked, so still good for the next team.
                phase = Phase.NEXT;
                deadline = level.getGameTime() + PHASE_TICKS;
                return false;
            }
            if (!FTBChunksAPI.api().isManagerLoaded()) return false;
            if (level.getGameTime() >= notice) {
                tell(message + ". Stay near this gate while the nearby terrain finishes loading.");
                notice = level.getGameTime() + 200;
            }
            if (phase == Phase.NEXT) return nextVillage();
            if (!loaded()) return false;
            if (phase == Phase.RESERVE) {
                // Villagers need a moment after their chunks load, as in an ordinary search.
                if (settled == 0) { settled = level.getGameTime() + 20; return false; }
                if (level.getGameTime() < settled) return false;
                village = NearbyVanillaVillages.startAt(level, candidate);
                if (village == null) return preparedFailed("the village start is gone");
                if (claimed(villageChunks) || claimed(NearbyVanillaVillages.chunks(village))) return preparedFailed("the village is claimed");
                if (NearbyVanillaVillages.inhabited(level, village, candidate.getMiddleBlockPosition(64), -1)
                        .filter(bell::equals).isEmpty()) return preparedFailed("the village has no residents at its bell");
                var changed = clearingChanged(level, home, prepared.hash());
                if (!changed.isEmpty()) return preparedFailed(changed);
                prepared = null;
                return found(player);
            }
            if (phase == Phase.START) {
                village = NearbyVanillaVillages.startAt(level, candidate);
                if (village == null) { ledger(level).remember(candidate.toLong()); reject("No valid native village start"); phase = Phase.NEXT; return false; }
                var footprint = NearbyVanillaVillages.chunks(village);
                if (footprint.isEmpty() || claimed(footprint)) { reject("Invalid or claimed village footprint"); phase = Phase.NEXT; return false; }
                var nativeChunks = new LinkedHashSet<>(footprint);
                nativeChunks.add(candidate); // Keep metadata available even if a data-pack piece starts off its origin chunk.
                villageChunks = List.copyOf(nativeChunks);
                requestChunks(villageChunks);
                phase = Phase.VILLAGE;
                message = "Checking the village's residents, beds and meeting bell";
                return false;
            }
            if (phase == Phase.VILLAGE) {
                if (settled == 0) { settled = level.getGameTime() + 20; return false; }
                if (level.getGameTime() < settled) return false;
                var inhabited = NearbyVanillaVillages.inhabited(level, village, candidate.getMiddleBlockPosition(64), -1);
                if (inhabited.isEmpty() || claimed(villageChunks)) { reject("Village not inhabited or claimed"); phase = Phase.NEXT; return false; }
                bell = inhabited.get();
                homes = homeCandidates(bell, owner.getLeastSignificantBits() ^ level.getSeed());
                homeIndex = 0;
                return nextHome();
            }
            int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, home.getX(), home.getZ());
            home = home.atY(surface);
            var reason = obstruction(home);
            if (!reason.isEmpty()) { reject(reason); return nextHome(); }
            // Native residents may have changed while the clearing loaded. Never found beside an empty village.
            if (NearbyVanillaVillages.inhabited(level, village, candidate.getMiddleBlockPosition(64), -1)
                    .filter(bell::equals).isEmpty() || claimed(villageChunks)) {
                phase = Phase.NEXT;
                return false;
            }
            if (reserve) {
                // Same tick as the checks above, so the hash is of the fresh terrain that was verified.
                reserve(level).add(new Prepared(candidate.toLong(), bell.asLong(), home.asLong(),
                    boundsHash(level, writeBounds(home)), villageChunks.stream().mapToLong(ChunkPos::toLong).toArray()));
                LogUtils.getLogger().info("Prepared a Wilds clearing at {} beside the village bell at {}", home, bell);
                return true;
            }
            if(cloneOrigin!=null && move){
                // Same tick as the checks above: the destination is still exactly the terrain that was verified.
                var failure=HomeRelocation.move(level,owner,cloneOrigin,cloneMin,cloneMax,home,bell);
                if(failure.isPresent()){
                    tell("Your base was not moved: "+failure.get()+". Nothing was changed.");
                    return true;
                }
                tell("Your base moved to "+home.toShortString()+", beside the native village at "+bell.toShortString()
                    +". Its claims, home and respawn moved with it. /copperline rtp home revert moves it back.");
                HubContent.goHome(player,HubContent.Home.WILDS,false);
                return true;
            }
            if(cloneOrigin!=null){
                HomeClone.cloneBlocks(level,cloneMin,cloneMax,cloneOrigin,home);
                if(HubContent.safeHome(level,home)){
                    player.teleportTo(level,home.getX()+.5,home.getY(),home.getZ()+.5,player.getYRot(),player.getXRot());
                    tell("Wilds test clone created. Original home unchanged.");
                }else tell("Clone pasted, but arrival is obstructed. Original home unchanged.");
                return true;
            }
            return found(player);
        }

        /** Founds the team's home at the verified clearing beside the verified bell, on this tick. */
        boolean found(ServerPlayer player) {
            var receipt = NearbyVillages.registry(level).get(owner);
            if (receipt != null && !NearbyVillages.within(receipt.anchor, bell)) {
                tell("Your team's first Wilds arrival already has a different village record. Existing addresses were retained.");
                return true;
            }
            // All reads and the complete build run on this same server tick; no stale off-thread placement.
            var spawn = HubContent.found(level, home, HubContent.Home.WILDS);
            HubContent.Registry.of(level.getServer()).register(owner, HubContent.Home.WILDS, spawn);
            var nearby = NearbyVillages.registry(level);
            nearby.request(owner, spawn);
            nearby.complete(owner, bell, false);
            tell("Your Wilds home is ready, with a native village "
                + Math.round(Math.sqrt(horizontalDistance(home, bell))) + " blocks away at " + bell.toShortString() + ".");
            HubContent.goHome(player, HubContent.Home.WILDS, false);
            return true;
        }

        boolean nextVillage() {
            candidate = null;
            release();
            fresh.clear();
            villageChunks = List.of();
            village = null;
            bell = null;
            while (candidateIndex >= candidates.size()) {
                var available = deferred.stream().filter(pos -> jobs(level.getServer()).stream().noneMatch(other ->
                    other != this && other.level == level && pos.equals(other.candidate))).toList();
                if (!available.isEmpty()) {
                    deferred.removeAll(available);
                    candidates = available;
                    candidateIndex = 0;
                    break;
                }
                if (plots >= PLOTS && !deferred.isEmpty()) return false;
                if (plots++ >= PLOTS) {
                    tell("No safe Wilds home beside an inhabited village was found in this bounded search. "
                        + lastReason + ". Existing terrain was kept; try the gate again for a new plot.");
                    return true;
                }
                if(cloneOrigin!=null){
                    double angle=level.random.nextDouble()*Math.PI*2;
                    double radius=Math.sqrt(3000.0*3000+level.random.nextDouble()*(10000.0*10000-3000.0*3000));
                    var seed=cloneOrigin.offset((int)Math.round(Math.cos(angle)*radius),0,(int)Math.round(Math.sin(angle)*radius));
                    candidates=NearbyVanillaVillages.candidates(level,seed);
                    candidateIndex=0;
                    continue;
                }
                int index = HubContent.Registry.of(level.getServer()).reservePlot(HubContent.Home.WILDS);
                if (index < 0 || index >= HubContent.ROW * 3600) {
                    tell("No further Wilds home plots are available inside the supported world range.");
                    return true;
                }
                var plot = HubContent.plot(index);
                var seed = new BlockPos(plot.getX() * 2 + 8, WorldStarts.START_Y, plot.getZ() * 2 + 8);
                candidates = NearbyVanillaVillages.candidates(level, seed);
                candidateIndex = 0;
            }
            // Cheap, already-loaded metadata screening is bounded and never requests terrain.
            int end = Math.min(candidates.size(), candidateIndex + 6);
            for (int i = candidateIndex; i < end; i++) {
                var pos = candidates.get(i);
                if (!knownStarts.containsKey(pos.toLong()) && level.getChunkSource().getChunkNow(pos.x, pos.z) != null)
                    knownStarts.put(pos.toLong(), NearbyVanillaVillages.startAt(level, pos) != null);
            }
            candidate = candidates.get(candidateIndex++);
            // Avoid concurrent evaluation of the same native start. A busy candidate
            // is transient, not a persistent rejection.
            final ChunkPos selected = candidate;
            if (jobs(level.getServer()).stream().anyMatch(other ->
                    other != this && other.level == level && selected.equals(other.candidate))) {
                deferred.add(candidate);
                reject("Village candidate already being evaluated by another job");
                candidate = null;
                return false;
            }
            if (!examined.add(candidate.toLong())) {
                reject("Duplicate village candidate");
                candidate = null;
                return false;
            }
            if (ledger(level).absent.contains(candidate.toLong())) {
                reject("Previously verified absent village start");
                candidate = null;
                return false;
            }
            if (Boolean.FALSE.equals(knownStarts.get(candidate.toLong()))) {
                reject("Loaded candidate has no valid native village start");
                candidate = null;
                return false;
            }
            candidateOutcomes.put(candidate.toLong(), "Requested");
            requestChunks(List.of(candidate));
            phase = Phase.START;
            message = "Finding a native village for Wilds plot " + plots + " · candidate " + candidateIndex;
            return false;
        }

        boolean nextHome() {
            var avoid = village.getBoundingBox().inflatedBy(MARGIN);
            while (homeIndex < homes.size()) {
                home = homes.get(homeIndex++);
                // A moved base keeps whole chunks under it, so its claims move one for one.
                if (move) home = cloneOrigin.offset(Math.floorDiv(home.getX() - cloneOrigin.getX(), 16) * 16, 0,
                    Math.floorDiv(home.getZ() - cloneOrigin.getZ(), 16) * 16).atY(home.getY());
                var bounds = boundsFor(home);
                if (cloneOrigin!=null && !HomeClone.inRange(cloneOrigin,home)) { reject("Clearing outside clone range"); continue; }
                if (avoid.intersects(bounds.minX(), bounds.minZ(), bounds.maxX(), bounds.maxZ())
                        || !insideBorder(bounds)) { reject("Clearing overlaps village or world border"); continue; }
                var chunks = bounds.intersectingChunks().toList();
                if (claimed(chunks)) { reject("Clearing claimed before loading"); continue; }
                // A previously loaded chunk without our own fresh-generation snapshot cannot be proven unchanged.
                if (chunks.stream().anyMatch(pos -> level.getChunkSource().getChunkNow(pos.x, pos.z) != null
                        && !fresh.containsKey(pos.toLong()))) { reject("Clearing lacks fresh terrain provenance"); continue; }
                int predicted = level.getChunkSource().getGenerator().getBaseHeight(home.getX(), home.getZ(),
                    Heightmap.Types.OCEAN_FLOOR_WG, level, level.getChunkSource().randomState());
                if (predicted <= level.getSeaLevel()) { reject("Predicted clearing below sea level"); continue; }
                var load = new ArrayList<>(villageChunks);
                load.addAll(chunks);
                if(cloneOrigin!=null)load.addAll(boundsFor(cloneOrigin).intersectingChunks().toList());
                requestChunks(load);
                phase = Phase.HOME;
                message = "Checking a fresh starter clearing within 12 chunks of the village";
                return false;
            }
            phase = Phase.NEXT;
            return false;
        }

        String obstruction(BlockPos origin) {
            var bounds = boundsFor(origin);
            if (origin.getY() <= level.getSeaLevel() || bounds.minY() < level.getMinBuildHeight()
                    || bounds.maxY() >= level.getMaxBuildHeight() || !insideBorder(bounds)
                    || !NearbyVillages.within(origin, bell)) return "The clearing is outside safe terrain limits";
            var chunks = bounds.intersectingChunks().toList();
            if (cloneOrigin!=null && !HomeClone.isolated(level,origin,player())) return "Another home or player is nearby";
            if (claimed(chunks)) return "The clearing is claimed";
            for (var pos : chunks) {
                var chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
                if (chunk == null || !fresh.containsKey(pos.toLong())) return "The clearing includes previously generated terrain";
                if (chunk.getAllStarts().values().stream().anyMatch(StructureStart::isValid)
                        || chunk.getAllReferences().values().stream().anyMatch(refs -> !refs.isEmpty()))
                    return "The clearing overlaps another native structure";
                if (chunk.getBlockEntitiesPos().stream().anyMatch(bounds::isInside)) return "The clearing contains stored blocks";
            }
            if (!level.getEntities((net.minecraft.world.entity.Entity)null, AABB.of(bounds), entity -> !entity.isRemoved()).isEmpty())
                return "The clearing is occupied";
            for (var pos : BlockPos.betweenClosed(bounds.minX(), bounds.minY(), bounds.minZ(),
                    bounds.maxX(), bounds.maxY(), bounds.maxZ())) {
                var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
                if (chunk.getBlockState(pos) != fresh.get(ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4)).at(pos))
                    return "The clearing changed after generation";
            }
            return WildsHomestead.suitable(level, origin) ? "" : "The clearing is too steep, wooded or wet";
        }

        BoundingBox boundsFor(BlockPos at){
            if(cloneOrigin==null)return writeBounds(at);
            var delta=at.subtract(cloneOrigin);
            var a=cloneMin.offset(delta);var b=cloneMax.offset(delta);
            return new BoundingBox(a.getX(),a.getY(),a.getZ(),b.getX(),b.getY(),b.getZ());
        }

        boolean claimed(List<ChunkPos> chunks) {
            var api = FTBChunksAPI.api();
            if (!api.isManagerLoaded()) return true;
            return chunks.stream().anyMatch(pos -> api.getManager().getChunk(new ChunkDimPos(level.dimension(), pos)) != null);
        }

        boolean insideBorder(BoundingBox bounds) {
            return level.getWorldBorder().isWithinBounds(new BlockPos(bounds.minX(), 64, bounds.minZ()))
                && level.getWorldBorder().isWithinBounds(new BlockPos(bounds.maxX(), 64, bounds.maxZ()));
        }

        void release() {
            var shared = tickets(level.getServer());
            for (var pos : tickets) shared.drop(level.dimension(), pos);
            tickets.clear();
            wanted = List.of();
        }
    }

    private static List<BlockPos> homeCandidates(BlockPos bell, long seed) {
        var result = new ArrayList<BlockPos>();
        int rotation = Math.floorMod(seed, 16);
        for (int radius : new int[] {128, 160, 176}) for (int i = 0; i < 16; i++) {
            double angle = (i + rotation) * Math.PI / 8;
            var home = bell.offset((int)Math.round(Math.cos(angle) * radius), 0,
                (int)Math.round(Math.sin(angle) * radius));
            if (NearbyVillages.within(home, bell)) result.add(home);
        }
        return List.copyOf(result);
    }

    private static double horizontalDistance(BlockPos a, BlockPos b) {
        return (double)(a.getX() - b.getX()) * (a.getX() - b.getX())
            + (double)(a.getZ() - b.getZ()) * (a.getZ() - b.getZ());
    }
}
