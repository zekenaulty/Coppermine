package dev.zythis.coppermine;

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
import java.util.function.Predicate;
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

/** Server-thread village searches for founding, previewing and relocating Wilds homes. */
@EventBusSubscriber(modid = "coppermine")
public final class NearbyWildsHomes {
    private static final int PLOTS = 4;
    private static final int CANDIDATES_PER_TEAM = 4;
    private static final int MARGIN = 12;
    private static final int CAPTURE_REACH = 21;
    // Four candidates share the previous single 43-by-43 chunk snapshot allowance.
    private static final int FRESH_LIMIT = (2 * CAPTURE_REACH + 1) * (2 * CAPTURE_REACH + 1);
    private static final int PHASE_TICKS = 1200;
    private static final int TOTAL_TICKS = 6000;
    private static final TicketType<ChunkPos> TICKET = TicketType.create("coppermine_wilds_home",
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
        int remaining = TICK_TICKET_BUDGET;

        /** The last word on issuance, including when there are more jobs than permits. */
        boolean tryHold(ServerLevel level, ChunkPos pos) {
            if (remaining == 0) return false;
            boolean loading = holders(level.dimension(), pos) == 0 && !ready(level, pos);
            if (loading && outstanding >= MAX_OUTSTANDING) return false;
            hold(level.dimension(), pos);
            remaining--;
            if (loading) outstanding++;
            return true;
        }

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
            remaining = TICK_TICKET_BUDGET;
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
            "coppermine_wilds_reserve_v1");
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
        if (active != null) for (var job : List.copyOf(active)) job.release();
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
            Copperline.say(player, existing.get().progress());
            return true;
        }
        if (player.isSpectator() || !player.isAlive() || player.isRemoved()) {
            Copperline.say(player, "Wilds travel is unavailable in your current state.");
            return false;
        }
        var job = begin(player, level, owner.get());
        if (job == null) {
            Copperline.say(player, FULL);
            return false;
        }
        var prepared = reserve(level).take();
        if (prepared != null) job.openPrepared(prepared);
        Copperline.say(player, (prepared == null ? "Preparing a Wilds home" : "Opening a prepared Wilds clearing")
            + ". Stay near this gate until your home is ready.");
        return true;
    }

    /** A test clone, or with {@code move} the whole base, to a searched Wilds destination. */
    static boolean requestClone(ServerPlayer player,HubContent.Homestead address,BlockPos min,BlockPos max,boolean move) {
        var owner=owner(player);
        var level=player.serverLevel();
        if(owner.isEmpty() || !FTBChunksAPI.api().isManagerLoaded()
            || !(level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator)
            || !level.structureManager().shouldGenerateStructures()) {
            Copperline.say(player, "Wilds search needs loaded teams, claims and normal terrain with native villages.");
            return false;
        }
        var job=begin(player,level,owner.get());
        if(job==null){
            Copperline.say(player,jobs(player.server).stream().anyMatch(j->j.owner.equals(owner.get()))
                ?"A Wilds search for your team is already running.":FULL);
            return false;
        }
        job.cloneAddress=address;job.cloneOrigin=address.origin();job.cloneMin=min;job.cloneMax=max;job.move=move;
        job.tell(move?"Searching for a Wilds village to move your base beside. Stay near your home."
            :"Searching for a Wilds village for your test clone.");
        return true;
    }

    static Optional<String> status(ServerPlayer player) {
        return jobs(player.server).stream().filter(job -> owner(player).filter(job.owner::equals).isPresent())
            .map(Job::progress).findFirst();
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
        // One immutable copy even when two live envelopes overlap. Old chunks never count as fresh.
        var pos = chunk.getPos();
        Snapshot snapshot = null;
        for (var job : jobs(level.getServer())) if (job.level == level) {
            for (var candidate : job.active) {
                // If the budget is exhausted, reject unproven terrain at the normal safety check.
                if (!candidate.captures(pos)) continue;
                if (job.snapshots >= FRESH_LIMIT) { job.uncaptured++; continue; }
                if (snapshot == null) snapshot = Snapshot.capture(chunk);
                if (candidate.fresh.putIfAbsent(pos.toLong(), snapshot) == null) {
                    job.snapshots++;
                    job.captured++;
                }
            }
        }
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
        // A waiting team goes first on the next tick. The shared counter also covers limits above six.
        java.util.Collections.rotate(active, -1);
        int perJobBudget = Math.max(1, TICK_TICKET_BUDGET / active.size());
        for (var job : List.copyOf(active)) {
            try {
                job.ticketBudget = perJobBudget;
                if (!job.step()) continue;
            } catch (RuntimeException failure) {
                LogUtils.getLogger().error("Could not finish a bounded Wilds home search", failure);
                job.outcome = "Error";
            }
            job.release();
            active.remove(job);
            if (job.outcome.equals("Error")) job.tell("Wilds search failed. Ask an operator to check the server log.");
            LogUtils.getLogger().info("Wilds search finished: kind={}, outcome={}, candidates={}, elapsedMs={}, rejections={}, captured={}, uncaptured={}, phases={}, deadlines={}, occupiedSites={}, changedSites={}",
                job.kind(), job.outcome, job.examined.size(), (System.nanoTime() - job.started) / 1_000_000, job.rejections,
                job.captured, job.uncaptured, job.timings, job.deadlines, job.occupiedSites.size(), job.changedSites.size());
            LogUtils.getLogger().debug("Wilds candidate outcomes: dimension={}, owner={}, coordinates={}",
                job.level.dimension().location(), job.owner, job.candidateOutcomes);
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
            "coppermine_wilds_candidates_v2");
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

    enum Phase {
        START("village start"), VILLAGE("residents and beds"), HOME("fresh clearing"), RESERVE("prepared clearing");
        final String label;
        Phase(String label) { this.label = label; }
    }

    /** Snapshot only held chunks before a deadline releases them. Terrain and entity status can differ. */
    record Readiness(int wanted, int held, int terrain, int entities, int ready) {
        static Readiness count(int wanted, Iterable<ChunkPos> tickets, Predicate<ChunkPos> terrain,
                               Predicate<ChunkPos> entities) {
            int held = 0, blocks = 0, mobs = 0, both = 0;
            for (var pos : tickets) {
                held++;
                boolean hasTerrain = terrain.test(pos);
                boolean hasEntities = entities.test(pos);
                if (hasTerrain) blocks++;
                if (hasEntities) mobs++;
                if (hasTerrain && hasEntities) both++;
            }
            return new Readiness(wanted, held, blocks, mobs, both);
        }

        String waiting() {
            var waits = new ArrayList<String>();
            if (wanted > held) waits.add((wanted - held) + " queued");
            if (held > terrain) waits.add((held - terrain) + " waiting for terrain");
            if (terrain > ready) waits.add((terrain - ready) + " waiting for entities");
            return waits.isEmpty() ? "all chunks ready" : String.join(", ", waits);
        }
    }

    record Deadline(Phase phase, boolean total, boolean settling, Readiness chunks) {}

    /** Where one phase's time went, over every candidate that entered it. Candidates overlap, so sums can pass the elapsed time. */
    static final class Timing {
        /** Chunk loads that finished, and those given up on. */
        int loaded, unfinished;
        long loadNanos, checkNanos;

        @Override public String toString() {
            return "{loaded=" + loaded + ", unfinished=" + unfinished + ", loadMs=" + loadNanos / 1_000_000
                + ", checkMs=" + checkNanos / 1_000_000 + "}";
        }
    }

    record Snapshot(int minY, List<PalettedContainer<BlockState>> sections) {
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
        final List<Candidate> active = new ArrayList<>();
        final LinkedHashSet<ChunkPos> deferred = new LinkedHashSet<>();
        final Map<Long, String> candidateOutcomes = new java.util.LinkedHashMap<>();
        List<ChunkPos> candidates = List.of();
        /** Rules a candidate out before its chunk is generated. Replaced only by tests on made-up candidates. */
        Predicate<ChunkPos> possible;
        HubContent.Homestead cloneAddress;
        BlockPos cloneOrigin, cloneMin, cloneMax;
        boolean move;
        int plots;
        final LinkedHashSet<Long> examined = new LinkedHashSet<>();
        final Map<String, Integer> rejections = new java.util.TreeMap<>();
        final Map<Phase, Timing> timings = new java.util.EnumMap<>(Phase.class);
        final List<Deadline> deadlines = new ArrayList<>();
        final java.util.Set<BlockPos> occupiedSites = new LinkedHashSet<>();
        final java.util.Set<BlockPos> changedSites = new LinkedHashSet<>();
        final long started = System.nanoTime();
        /** Fresh chunk copies taken, and those refused because the copy allowance was used up. */
        int captured, uncaptured;
        int ticketBudget;
        int candidateIndex;
        int rejected;
        int snapshots;
        long notice;
        long lastNotice = started;
        String lastReason = "No suitable clearing was found";
        String outcome = "Cancelled";

        Job(ServerLevel level) {
            this.level = level;
            possible = pos -> NearbyVanillaVillages.possible(level, pos);
            owner = RESERVE_OWNER;
            reserve = true;
            playerId = null;
            fromDimension = level.dimension();
            from = BlockPos.ZERO;
            expires = level.getGameTime() + TOTAL_TICKS;
            notice = Long.MAX_VALUE;
        }

        Job(ServerPlayer player, ServerLevel level, UUID owner) {
            this.level = level;
            possible = pos -> NearbyVanillaVillages.possible(level, pos);
            this.owner = owner;
            reserve = false;
            playerId = player.getUUID();
            fromDimension = player.level().dimension();
            from = player.blockPosition().immutable();
            expires = level.getGameTime() + TOTAL_TICKS;
            notice = level.getGameTime() + 200;
        }

        ServerPlayer player() { return playerId == null ? null : level.getServer().getPlayerList().getPlayer(playerId); }

        String kind() { return reserve ? "reserve" : cloneOrigin == null ? "founding" : move ? "move" : "preview"; }

        Timing timing(Phase phase) { return timings.computeIfAbsent(phase, ignored -> new Timing()); }

        /** Runs the check, and counts its time and the wait for its chunks against the phase the candidate was in. */
        boolean timed(Candidate slot, Predicate<Candidate> valid) {
            var timing = timing(slot.phase);
            slot.endLoad(true);
            long start = System.nanoTime();
            try {
                return valid.test(slot);
            } finally {
                timing.checkNanos += System.nanoTime() - start;
            }
        }

        /** Give a warm destination exclusive first refusal before starting any new generation. */
        void openPrepared(Prepared entry) {
            prepared = entry;
            examined.add(entry.start());
            candidateOutcomes.put(entry.start(), "Checking reserve");
            var slot = new Candidate(new ChunkPos(entry.start()));
            active.add(slot);
            slot.bell = BlockPos.of(entry.bell());
            slot.home = BlockPos.of(entry.home());
            slot.villageChunks = java.util.Arrays.stream(entry.village()).mapToObj(ChunkPos::new).toList();
            var load = new ArrayList<>(slot.villageChunks);
            load.addAll(writeBounds(slot.home).intersectingChunks().toList());
            slot.requestChunks(Phase.RESERVE, load);
        }

        /** A prepared clearing that was never checked goes back for the next team. */
        void returnPrepared() {
            if (prepared != null) reserve(level).add(prepared);
            prepared = null;
        }

        void release() {
            returnPrepared();
            for (var slot : active) slot.release();
            active.clear();
        }

        void reject(ChunkPos pos, String reason) {
            lastReason = reason;
            candidateOutcomes.put(pos.toLong(), reason);
            rejections.merge(reason, 1, Integer::sum);
            rejected++;
        }

        void tell(String text) {
            var player = player();
            if (player != null) Copperline.say(player, text);
        }

        String searchDetails() {
            String details = "";
            if (!deadlines.isEmpty()) {
                // Total deadlines are recorded in active order. Match progress()'s leading phase,
                // including the first candidate when multiple searches are in that phase.
                var shown = deadlines.stream().filter(Deadline::total).max(Comparator.comparing(Deadline::phase))
                    .orElse(deadlines.getLast());
                details = (shown.total ? " Timed out checking " : " Last deadline checking ") + shown.phase.label
                    + " (" + shown.chunks.waiting() + (shown.settling ? ", giving villagers time to settle" : "") + ").";
            }
            if (!occupiedSites.isEmpty() || !changedSites.isEmpty())
                details += " Skipped " + occupiedSites.size() + " occupied and " + changedSites.size() + " changed sites.";
            return details;
        }

        boolean expireIfDue(long now) {
            if (now < expires) return false;
            outcome = "Total timeout";
            for (var slot : active) {
                slot.recordDeadline(true, now);
                candidateOutcomes.put(slot.candidate.toLong(), outcome);
            }
            return true;
        }

        String progress() {
            var lead = active.stream().max(Comparator.comparing(slot -> slot.phase)).orElse(null);
            long now = System.nanoTime();
            String phase = lead == null ? "finding villages" : lead.phase.label + " for "
                + (now - lead.phaseStart) / 1_000_000_000 + "s, " + lead.readyCount() + "/" + lead.wanted.size() + " chunks ready";
            if (!FTBChunksAPI.api().isManagerLoaded()) phase = "waiting for claims";
            return "Wilds " + (now - started) / 1_000_000_000 + "s · " + active.size() + " active · " + phase
                + (rejected == 0 ? "" : " · " + rejected + " rejected, last reason " + lastReason);
        }

        boolean step() {
            var player = player();
            if (reserve && jobs(level.getServer()).stream().anyMatch(job -> !job.reserve)) return true;
            if (!reserve && (player == null || !player.isAlive() || player.isRemoved() || player.isSpectator()
                    || !owner(player).filter(owner::equals).isPresent()
                    || player.level().dimension() != fromDimension || player.blockPosition().distSqr(from) > 32 * 32)) {
                tell("Wilds search stopped because you left the starting area or your team changed.");
                return true;
            }
            if (!reserve && cloneOrigin == null && HubContent.homeOf(player, HubContent.Home.WILDS) != null) {
                tell("Your team's Wilds home is already registered. Use the gate to visit it.");
                return true;
            }
            long now = level.getGameTime();
            if (expireIfDue(now)) {
                tell("Wilds search timed out safely. " + progress() + "." + searchDetails()
                    + (move ? " Your base stayed in place. Retry the move when the server is quieter." : " Try again."));
                return true;
            }

            int before = rejected;
            if (FTBChunksAPI.api().isManagerLoaded()) {
                if (fill()) return true;
                // Validation and publication run together on this server tick. No second candidate can commit.
                var winner = poll(Candidate::validate);
                if (winner != null) {
                    outcome = winner.finish(player);
                    candidateOutcomes.put(winner.candidate.toLong(), outcome);
                    return true;
                }
            }
            // Keep tick deadlines stable during pauses. A slow server still reports wall time on its next tick.
            if (!reserve && (now >= notice || System.nanoTime() - lastNotice >= 10_000_000_000L)) {
                tell(progress() + (cloneOrigin == null ? ". Stay near the gate." : ". Stay near your home."));
                notice = now + 200;
                lastNotice = System.nanoTime();
            } else if (!reserve && rejected != before) {
                // Replace the action bar instead of flooding chat with rejected clearings.
                player.displayClientMessage(net.minecraft.network.chat.Component.literal(
                    "Wilds · " + rejected + " rejected · " + lastReason), true);
            }
            return false;
        }

        /** One bounded refill per tick. Never spend another plot while the current plot has a live chance. */
        boolean fill() {
            if (prepared != null) return false;
            int slots = (reserve ? 1 : CANDIDATES_PER_TEAM) - active.size();
            for (int attempt = 0; attempt < slots; attempt++) {
                if (candidateIndex == candidates.size() && !active.isEmpty()) break;
                if (nextVillage()) return true;
            }
            return false;
        }

        /** Poll independent chunk loads without waiting for the first entry in the list to finish. */
        Candidate poll(Predicate<Candidate> valid) {
            for (var it = active.iterator(); it.hasNext();) {
                var slot = it.next();
                if (level.getGameTime() >= slot.deadline) {
                    slot.recordDeadline(false, level.getGameTime());
                    slot.reject("Phase timeout checking " + slot.phase.label);
                    if (slot.phase == Phase.HOME) slot.nextHome();
                    else {
                        if (slot.phase == Phase.RESERVE) returnPrepared();
                        slot.done = true;
                    }
                } else if (slot.loaded() && timed(slot, valid)) {
                    for (var other : active) if (other != slot) {
                        candidateOutcomes.put(other.candidate.toLong(), "Another candidate won");
                        other.release();
                    }
                    active.clear();
                    active.add(slot);
                    return slot;
                }
                if (slot.done) {
                    slot.release();
                    it.remove();
                }
            }
            // Every candidate gets turns at the front even with one permit per team.
            java.util.Collections.rotate(active, -1);
            return null;
        }

        boolean busy(ChunkPos pos) {
            return jobs(level.getServer()).stream().anyMatch(other -> other != this && other.level == level
                && other.active.stream().anyMatch(slot -> pos.equals(slot.candidate)));
        }

        boolean nextVillage() {
            while (candidateIndex >= candidates.size()) {
                var available = deferred.stream().filter(pos -> !busy(pos)).toList();
                if (!available.isEmpty()) {
                    deferred.removeAll(available);
                    candidates = available;
                    candidateIndex = 0;
                    break;
                }
                if (plots >= PLOTS && !deferred.isEmpty()) return false;
                if (plots++ >= PLOTS) {
                    outcome = "No suitable village";
                    tell("No safe Wilds clearing near an inhabited village. " + lastReason + "." + searchDetails()
                        + " Try again for a new plot.");
                    return true;
                }
                BlockPos seed;
                if (cloneOrigin != null) {
                    double angle = level.random.nextDouble() * Math.PI * 2;
                    double radius = Math.sqrt(3000.0 * 3000 + level.random.nextDouble() * (10000.0 * 10000 - 3000.0 * 3000));
                    seed = cloneOrigin.offset((int)Math.round(Math.cos(angle) * radius), 0, (int)Math.round(Math.sin(angle) * radius));
                } else {
                    int index = HubContent.Registry.of(level.getServer()).reservePlot(HubContent.Home.WILDS);
                    if (index < 0 || index >= HubContent.ROW * 3600) {
                        outcome = "Out of plots";
                        tell("No further Wilds home plots are available inside the supported world range.");
                        return true;
                    }
                    var plot = HubContent.plot(index);
                    seed = new BlockPos(plot.getX() * 2 + 8, WorldStarts.START_Y, plot.getZ() * 2 + 8);
                }
                candidates = NearbyVanillaVillages.candidates(level, seed);
                candidateIndex = 0;
            }
            var pos = candidates.get(candidateIndex++);
            if (busy(pos)) {
                deferred.add(pos);
                reject(pos, "Village candidate already being evaluated by another team");
            } else if (!examined.add(pos.toLong())) {
                reject(pos, "Duplicate village candidate");
            } else if (ledger(level).absent.contains(pos.toLong())) {
                reject(pos, "Previously verified absent village start");
            } else if (level.getChunkSource().getChunkNow(pos.x, pos.z) != null
                    && NearbyVanillaVillages.startAt(level, pos) == null) {
                reject(pos, "Loaded candidate has no valid native village start");
            } else if (!possible.test(pos)) {
                // Most candidates. Without this each one costs seconds of terrain generation to learn the same.
                reject(pos, "No village can start here");
            } else {
                candidateOutcomes.put(pos.toLong(), "Requested");
                var slot = new Candidate(pos);
                active.add(slot);
                slot.requestChunks(Phase.START, List.of(pos));
            }
            return false;
        }

        /** Everything that may differ between two live native starts belongs to its own candidate. */
        final class Candidate {
            final ChunkPos candidate;
            final LinkedHashSet<ChunkPos> tickets = new LinkedHashSet<>();
            final Map<Long, Snapshot> fresh = new HashMap<>();
            /** Chunks a clearing still to be tried would cover, or null while the village's bell is unknown. */
            java.util.Set<Long> useful;
            List<ChunkPos> villageChunks = List.of();
            List<ChunkPos> wanted = List.of();
            List<BlockPos> homes = List.of();
            Phase phase = Phase.START;
            int homeIndex;
            StructureStart village;
            BlockPos bell;
            BlockPos home;
            long deadline;
            long phaseStart;
            long settled;
            /** Waiting for this phase's chunks. */
            boolean loading;
            boolean done;

            Candidate(ChunkPos candidate) { this.candidate = candidate; }

            boolean captures(ChunkPos pos) {
                if (useful != null) return useful.contains(pos.toLong());
                return phase != Phase.RESERVE && Math.abs((long)pos.x - candidate.x) <= CAPTURE_REACH
                    && Math.abs((long)pos.z - candidate.z) <= CAPTURE_REACH;
            }

            /** Keep fresh copies only for clearings still to be tried, so the shared allowance isn't spent on the rest. */
            void keepUsefulCopies(int from) {
                useful = new java.util.HashSet<>();
                for (var next : homes.subList(from, homes.size()))
                    boundsFor(aligned(next)).intersectingChunks().forEach(pos -> useful.add(pos.toLong()));
                int before = fresh.size();
                fresh.keySet().retainAll(useful);
                snapshots -= before - fresh.size();
            }

            /** A moved base keeps whole chunks under it, so its claims move one for one. */
            BlockPos aligned(BlockPos at) {
                return !move ? at : cloneOrigin.offset(Math.floorDiv(at.getX() - cloneOrigin.getX(), 16) * 16, 0,
                    Math.floorDiv(at.getZ() - cloneOrigin.getZ(), 16) * 16).atY(at.getY());
            }

            boolean overlapsStructure(LevelChunk chunk) {
                return chunk.getAllStarts().values().stream().anyMatch(StructureStart::isValid)
                    || chunk.getAllReferences().values().stream().anyMatch(refs -> !refs.isEmpty());
            }

            void reject(String reason) {
                Job.this.reject(candidate, reason);
                if (LogUtils.getLogger().isDebugEnabled()) {
                    LogUtils.getLogger().debug("Wilds start {} rejected in {} after {} ms with {}/{} chunks ready: {}",
                        candidate, phase, (System.nanoTime() - phaseStart) / 1_000_000, readyCount(), wanted.size(), reason);
                }
            }

            void endLoad(boolean finished) {
                if (!loading) return;
                loading = false;
                var timing = timing(phase);
                timing.loadNanos += System.nanoTime() - phaseStart;
                if (finished) timing.loaded++;
                else timing.unfinished++;
            }

            void requestChunks(Phase nextPhase, List<ChunkPos> chunks) {
                endLoad(false);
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
                phase = nextPhase;
                deadline = level.getGameTime() + PHASE_TICKS;
                phaseStart = System.nanoTime();
                loading = true;
                settled = 0;
            }

            int readyCount() {
                int count = 0;
                for (var pos : tickets) if (ready(level, pos)) count++;
                return count;
            }

            void recordDeadline(boolean total, long now) {
                var counts = Readiness.count(wanted.size(), tickets,
                    pos -> level.getChunkSource().getChunkNow(pos.x, pos.z) != null,
                    pos -> level.areEntitiesLoaded(pos.toLong()));
                deadlines.add(new Deadline(phase, total, settled > now, counts));
            }

            boolean loaded() {
                var shared = tickets(level.getServer());
                for (var pos : wanted) {
                    if (ticketBudget == 0 || shared.remaining == 0) break;
                    if (!tickets.contains(pos) && shared.tryHold(level, pos)) {
                        tickets.add(pos);
                        ticketBudget--;
                    }
                }
                return tickets.size() == wanted.size() && wanted.stream().allMatch(pos -> ready(level, pos));
            }

            boolean failed(String reason) {
                reject(reason);
                if (phase == Phase.RESERVE) prepared = null;
                done = true;
                return false;
            }

            /** Only reads already loaded terrain. Success is consumed immediately on this server tick. */
            boolean validate() {
                if (phase == Phase.RESERVE) {
                    // Villagers need a moment after their chunks load, as in an ordinary search.
                    if (settled == 0) { settled = level.getGameTime() + 20; return false; }
                    if (level.getGameTime() < settled) return false;
                    village = NearbyVanillaVillages.startAt(level, candidate);
                    if (village == null) return failed("the village start is gone");
                    if (claimed(villageChunks) || claimed(NearbyVanillaVillages.chunks(village))) return failed("the village is claimed");
                    if (NearbyVanillaVillages.inhabited(level, village, candidate.getMiddleBlockPosition(64), -1)
                            .filter(bell::equals).isEmpty()) return failed("the village has no residents at its bell");
                    var changed = clearingChanged(level, home, prepared.hash());
                    if (!changed.isEmpty()) return failed(changed);
                    prepared = null;
                    return true;
                }
                if (phase == Phase.START) {
                    village = NearbyVanillaVillages.startAt(level, candidate);
                    if (village == null) {
                        ledger(level).remember(candidate.toLong());
                        return failed("No valid native village start");
                    }
                    var footprint = NearbyVanillaVillages.chunks(village);
                    if (footprint.isEmpty() || claimed(footprint)) return failed("Invalid or claimed village footprint");
                    var nativeChunks = new LinkedHashSet<>(footprint);
                    nativeChunks.add(candidate); // Keep metadata available even if a data-pack piece starts off its origin chunk.
                    villageChunks = List.copyOf(nativeChunks);
                    requestChunks(Phase.VILLAGE, villageChunks);
                    return false;
                }
                if (phase == Phase.VILLAGE) {
                    if (settled == 0) { settled = level.getGameTime() + 20; return false; }
                    if (level.getGameTime() < settled) return false;
                    var inhabited = NearbyVanillaVillages.inhabited(level, village, candidate.getMiddleBlockPosition(64), -1);
                    if (inhabited.isEmpty() || claimed(villageChunks)) return failed("Village not inhabited or claimed");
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
                    return failed("Village changed while the clearing loaded");
                }
                return true;
            }

            String finish(ServerPlayer player) {
                if (reserve) {
                    // Same tick as the checks above, so the hash is of the fresh terrain that was verified.
                    reserve(level).add(new Prepared(candidate.toLong(), bell.asLong(), home.asLong(),
                        boundsHash(level, writeBounds(home)), villageChunks.stream().mapToLong(ChunkPos::toLong).toArray()));
                    LogUtils.getLogger().info("Prepared a Wilds clearing at {} beside the village bell at {}", home, bell);
                    return "Reserve filled";
                }
                if (cloneOrigin != null) {
                    var address = HubContent.Registry.of(player.server).get(owner, HubContent.Home.WILDS);
                    if (!player.hasPermissions(2) || owner(player).filter(owner::equals).isEmpty()
                            || address == null || !address.equals(cloneAddress)) {
                        tell("Wilds placement cancelled. Permission, team or home address changed.");
                        return "Authorisation changed";
                    }
                }
                if (cloneOrigin != null && move) {
                    // Same tick as the checks above: the destination is still exactly the terrain that was verified.
                    // A normal home trip would replace a carried player's offset and forced respawn.
                    boolean carried = HomeRelocation.travelsWithBase(player, level, HomeRelocation.box(cloneMin, cloneMax));
                    var failure = HomeRelocation.move(level, owner, cloneOrigin, cloneMin, cloneMax, home, bell);
                    if (failure.isPresent()) {
                        tell("Wilds base move stopped. " + failure.get());
                        return "Move failed";
                    }
                    tell("Your base moved to " + home.toShortString() + ", beside the native village at " + bell.toShortString()
                        + ". /coppermine rtp home revert moves it back.");
                    if (!carried) HubContent.goHome(player, HubContent.Home.WILDS, false);
                    return "Moved";
                }
                if (cloneOrigin != null) {
                    var failure = HomeClone.cloneBlocks(level, cloneMin, cloneMax, cloneOrigin, home);
                    if (failure.isPresent()) {
                        tell("Wilds preview stopped. " + failure.get());
                        return "Preview refused";
                    }
                    var arrival = cloneAddress.arrivalAt(home);
                    if (HubContent.safeHome(level, arrival)) {
                        player.teleportTo(level, arrival.getX() + .5, arrival.getY(), arrival.getZ() + .5, player.getYRot(), player.getXRot());
                        tell("Wilds test clone created. Original home unchanged.");
                    } else tell("Clone pasted, but arrival is obstructed. Original home unchanged.");
                    return "Preview pasted";
                }
                var receipt = NearbyVillages.registry(level).get(owner);
                if (receipt != null && !NearbyVillages.within(receipt.anchor, bell)) {
                    tell("Your team's first Wilds arrival already has a different village record. Existing addresses were retained.");
                    return "Conflicting village record";
                }
                var party = HubContent.Founders.current(player).filter(founders -> owner.equals(founders.owner()));
                if (party.isEmpty()) {
                    tell("Wilds search stopped because your team changed.");
                    return "Team changed";
                }
                // All reads and the complete build run on this same server tick; no stale off-thread placement.
                var spawn = HubContent.found(level, home, HubContent.Home.WILDS);
                if (!HubContent.Registry.of(level.getServer()).settle(level, party.get(), HubContent.Home.WILDS, spawn)) {
                    tell("The Wilds starter barrel could not be verified. Travel cancelled.");
                    return "Barrel unavailable";
                }
                var nearby = NearbyVillages.registry(level);
                nearby.request(owner, spawn);
                nearby.complete(owner, bell, false);
                tell("Your Wilds home is ready, with a native village "
                    + Math.round(Math.sqrt(horizontalDistance(home, bell))) + " blocks away at " + bell.toShortString() + ".");
                HubContent.goHome(player, HubContent.Home.WILDS, false);
                return "Founded";
            }

            boolean nextHome() {
                var avoid = village.getBoundingBox().inflatedBy(MARGIN);
                while (homeIndex < homes.size()) {
                    keepUsefulCopies(homeIndex);
                    home = aligned(homes.get(homeIndex++));
                    var bounds = boundsFor(home);
                    if (cloneOrigin!=null && !HomeClone.inRange(cloneOrigin,home)) { reject("Clearing outside clone range"); continue; }
                    if (avoid.intersects(bounds.minX(), bounds.minZ(), bounds.maxX(), bounds.maxZ())
                            || !insideBorder(bounds)) { reject("Clearing overlaps village or world border"); continue; }
                    var chunks = bounds.intersectingChunks().toList();
                    if (claimed(chunks)) { reject("Clearing claimed before loading"); continue; }
                    // A previously loaded chunk without our own fresh-generation snapshot cannot be proven unchanged.
                    if (chunks.stream().anyMatch(pos -> level.getChunkSource().getChunkNow(pos.x, pos.z) != null
                            && !fresh.containsKey(pos.toLong()))) { reject("Clearing lacks fresh terrain provenance"); continue; }
                    // The full check runs once everything is loaded. A part that already fails it saves loading the rest.
                    if (chunks.stream().map(pos -> level.getChunkSource().getChunkNow(pos.x, pos.z))
                            .anyMatch(chunk -> chunk != null && overlapsStructure(chunk))) {
                        reject("Loaded part of the clearing overlaps another native structure"); continue;
                    }
                    int predicted = level.getChunkSource().getGenerator().getBaseHeight(home.getX(), home.getZ(),
                        Heightmap.Types.OCEAN_FLOOR_WG, level, level.getChunkSource().randomState());
                    if (predicted <= level.getSeaLevel()) { reject("Predicted clearing below sea level"); continue; }
                    var load = new ArrayList<>(villageChunks);
                    load.addAll(chunks);
                    if(cloneOrigin!=null)load.addAll(boundsFor(cloneOrigin).intersectingChunks().toList());
                    requestChunks(Phase.HOME, load);
                    return false;
                }
                done = true;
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
                    if (overlapsStructure(chunk))
                        return "The clearing overlaps another native structure";
                    if (chunk.getBlockEntitiesPos().stream().anyMatch(bounds::isInside)) return "The clearing contains stored blocks";
                }
                if (!level.getEntities((net.minecraft.world.entity.Entity)null, AABB.of(bounds), entity -> !entity.isRemoved()).isEmpty()) {
                    occupiedSites.add(origin.immutable());
                    return "The clearing is occupied";
                }
                for (var pos : BlockPos.betweenClosed(bounds.minX(), bounds.minY(), bounds.minZ(),
                        bounds.maxX(), bounds.maxY(), bounds.maxZ())) {
                    var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
                    if (chunk.getBlockState(pos) != fresh.get(ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4)).at(pos)) {
                        changedSites.add(origin.immutable());
                        return "The clearing changed after generation";
                    }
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
                endLoad(false);
                var shared = tickets(level.getServer());
                for (var pos : tickets) shared.drop(level.dimension(), pos);
                tickets.clear();
                snapshots -= fresh.size();
                fresh.clear();
                wanted = List.of();
            }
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
