package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** A bounded first-entry guarantee. Ordinary survey placement and density remain unchanged. */
@EventBusSubscriber(modid = "coppermine")
public final class NearbyVillages {
    static final int RADIUS = 192;
    private static final int HOME_CLEARANCE = 48;
    private static final int CANDIDATES = 16;
    private static final TicketType<ChunkPos> TICKET = TicketType.create("coppermine_nearby_village",
        Comparator.comparingLong(ChunkPos::toLong), 1400);
    private static final Map<MinecraftServer, Job> JOBS = new WeakHashMap<>();

    enum Status { PENDING, READY, BLOCKED }

    static final class Entry {
        final UUID owner;
        final BlockPos anchor;
        BlockPos village;
        BlockPos placement;
        boolean generated;
        boolean probed;
        Status status = Status.PENDING;
        int candidate;
        String reason = "Waiting to check nearby terrain";

        Entry(UUID owner, BlockPos anchor) {
            this.owner = owner;
            this.anchor = anchor.immutable();
        }
    }

    /** One file per dimension; a return address may move without moving this first-entry record. */
    static final class Registry extends SavedData {
        final Map<UUID, Entry> entries = new LinkedHashMap<>();

        Entry get(UUID owner) { return entries.get(owner); }

        Entry request(UUID owner, BlockPos anchor) {
            var existing = entries.get(owner);
            if (existing != null) return existing;
            var entry = new Entry(owner, anchor);
            entries.put(owner, entry);
            setDirty();
            return entry;
        }

        void complete(UUID owner, BlockPos village, boolean generated) {
            var entry = entries.get(owner);
            if (entry == null || !within(entry.anchor, village))
                throw new IllegalArgumentException("A nearby village must be within 192 horizontal blocks of its entry");
            if (entry.status == Status.READY) return;
            entry.village = village.immutable();
            entry.generated = generated;
            entry.status = Status.READY;
            entry.reason = "Village available";
            setDirty();
        }

        void block(UUID owner, String reason) {
            var entry = entries.get(owner);
            if (entry == null || entry.status == Status.READY) return;
            entry.status = Status.BLOCKED;
            entry.reason = reason;
            setDirty();
        }

        void retry(UUID owner) {
            var entry = entries.get(owner);
            if (entry == null || entry.status == Status.READY) return;
            entry.status = Status.PENDING;
            if (entry.placement == null) entry.candidate = 0;
            entry.probed = false;
            entry.reason = "Checking the original entry again";
            // An interrupted placement is inspected, never blindly rebuilt.
            setDirty();
        }

        Optional<BlockPos> nearest(BlockPos from) {
            return entries.values().stream().filter(entry -> entry.status == Status.READY && entry.village != null)
                .map(entry -> entry.village).min(Comparator.comparingDouble(from::distSqr));
        }

        @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
            tag.putInt("Version", 1);
            var rows = new ListTag();
            for (var entry : entries.values()) {
                var row = new CompoundTag();
                row.putUUID("Owner", entry.owner);
                row.putLong("Anchor", entry.anchor.asLong());
                row.putString("Status", entry.status.name());
                row.putBoolean("Generated", entry.generated);
                row.putBoolean("Probed", entry.probed);
                row.putInt("Candidate", entry.candidate);
                row.putString("Reason", entry.reason);
                if (entry.village != null) row.putLong("Village", entry.village.asLong());
                if (entry.placement != null) row.putLong("Placement", entry.placement.asLong());
                rows.add(row);
            }
            tag.put("Entries", rows);
            return tag;
        }

        static Registry load(CompoundTag tag, HolderLookup.Provider lookup) {
            var registry = new Registry();
            for (var raw : tag.getList("Entries", 10)) {
                var row = (CompoundTag)raw;
                try {
                    var entry = new Entry(row.getUUID("Owner"), BlockPos.of(row.getLong("Anchor")));
                    entry.status = Status.valueOf(row.getString("Status"));
                    entry.generated = row.getBoolean("Generated");
                    entry.probed = row.getBoolean("Probed");
                    entry.candidate = Math.clamp(row.getInt("Candidate"), 0, 25);
                    entry.reason = row.getString("Reason");
                    if (row.contains("Village")) entry.village = BlockPos.of(row.getLong("Village"));
                    if (row.contains("Placement")) entry.placement = BlockPos.of(row.getLong("Placement"));
                    if (entry.status == Status.READY && (entry.village == null || !within(entry.anchor, entry.village))) {
                        entry.status = Status.BLOCKED;
                        entry.reason = "The saved village address is invalid; existing terrain was retained";
                    }
                    if (row.contains("Placement") && (!row.contains("Placement", 4)
                            || !within(entry.anchor, entry.placement))) {
                        entry.placement = null;
                        entry.village = null;
                        entry.status = Status.BLOCKED;
                        entry.reason = "The saved placement address is invalid; existing terrain was retained";
                    }
                    registry.entries.putIfAbsent(entry.owner, entry);
                } catch (IllegalArgumentException ignored) { /* An invalid owner cannot allocate terrain. */ }
            }
            return registry;
        }
    }

    private NearbyVillages() {}

    static Registry registry(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(Registry::new, Registry::load, null),
            "coppermine_nearby_villages");
    }

    static boolean within(BlockPos anchor, BlockPos center) {
        return NearbyVillageLookup.within(anchor, center);
    }

    static WorldStarts.Kind environment(ServerLevel level) {
        if (level.dimension() == WildsContent.WILDS
                && level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator) return WorldStarts.Kind.WILDS;
        var kind = ExplorationSites.terrainEnvironment(level.getChunkSource().getGenerator(), level.getSeed());
        if (!ExplorationSites.permittedDimension(level.dimension(), kind)) return null;
        return level.getChunkSource().getGeneratorState().possibleStructureSets().stream()
            .anyMatch(holder -> holder.is(ExplorationSites.SET)) ? kind : null;
    }

    static Optional<BlockPos> nearest(ServerLevel level, BlockPos from) {
        return registry(level).nearest(from);
    }

    static Optional<UUID> owner(ServerPlayer player) {
        if (!ModList.get().isLoaded("ftbteams")) return Optional.of(player.getUUID());
        try {
            // Never permanently allocate under a temporary personal fallback during FTB login.
            return FTBTeamsAPI.api().getManager().getTeamForPlayer(player).map(team -> team.getId());
        } catch (RuntimeException | LinkageError notReady) {
            return Optional.empty();
        }
    }

    record Arrival(UUID owner, BlockPos anchor, boolean personalFallback) {}

    // A personal fallback is still the player's home. Recording its anchor for the current
    // party would consume that party's first arrival before it has founded anything.
    static Arrival homeArrival(HubContent.Registry homes, HubContent.Home kind, UUID player, Optional<UUID> team) {
        if (team.isEmpty()) return null;
        var route = HubContent.lookup(homes, kind, player, team);
        if (route.address() == null) return null;
        boolean fallback = route.binding() == HubContent.Binding.FALLBACK;
        return new Arrival(fallback ? player : team.get(), route.address().origin(), fallback);
    }

    private static Arrival arrival(ServerPlayer player) {
        var team = owner(player);
        if (team.isEmpty()) return null;
        var home = HubContent.Home.of(player.level().dimension());
        if (home != null) return homeArrival(HubContent.Registry.of(player.server), home, player.getUUID(), team);
        return player.level().dimension() == Level.OVERWORLD
            ? new Arrival(team.get(), player.serverLevel().getSharedSpawnPos(), false) : null;
    }

    private static String describe(Entry entry, boolean personalFallback) {
        String origin = personalFallback ? "your personal home's original landing" : "your team's first arrival";
        if (entry.status == Status.READY) {
            long dx = (long)entry.village.getX() - entry.anchor.getX(), dz = (long)entry.village.getZ() - entry.anchor.getZ();
            return "Nearby village: " + entry.village.toShortString() + " · " + Math.round(Math.sqrt(dx * dx + dz * dz))
                + " blocks from " + origin + ". Village compass bearings include this settlement.";
        }
        if (entry.status == Status.BLOCKED)
            return "Nearby village needs attention: " + entry.reason
                + ". Existing builds were kept. Use /coppermine village nearby retry after clearing the obstruction.";
        return "Checking a village within 12 chunks of " + origin + " · " + entry.reason
            + ". Use /coppermine village nearby for its address and status.";
    }

    @SubscribeEvent
    static void arrived(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isSpectator() || !player.isAlive()
                || player.tickCount % 20 != 0 || environment(player.serverLevel()) == null
                || !player.serverLevel().structureManager().shouldGenerateStructures()) return;
        var arrival = arrival(player);
        if (arrival == null) return;
        var entry = registry(player.serverLevel()).request(arrival.owner, arrival.anchor);
        var notices = Copperline.child(Copperline.data(player), "NearbyVillageNotices");
        String key = player.level().dimension().location() + "/" + arrival.owner;
        String state = entry.status + "/" + (entry.village == null ? "" : entry.village.asLong());
        if (!notices.getString(key).equals(state)) {
            notices.putString(key, state);
            Copperline.say(player, describe(entry, arrival.personalFallback));
        }
    }

    @SubscribeEvent
    static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal(Copperline.COMMAND).then(Commands.literal("village")
            .then(Commands.literal("nearby").executes(context -> status(context.getSource().getPlayerOrException(), false))
                .then(Commands.literal("retry").executes(context -> status(context.getSource().getPlayerOrException(), true))))));
    }

    private static int status(ServerPlayer player, boolean retry) {
        var level = player.serverLevel();
        if (environment(level) == null) {
            Copperline.say(player, "Nearby village guarantees apply to Sky, Ocean and Stone starts and the four team home worlds.");
            return 0;
        }
        if (!level.structureManager().shouldGenerateStructures()) {
            Copperline.say(player, "Structure generation is disabled in this world.");
            return 0;
        }
        var arrival = arrival(player);
        if (arrival == null) {
            Copperline.say(player, "Waiting for your team and founded home to become available.");
            return 0;
        }
        var registry = registry(level);
        var entry = registry.request(arrival.owner, arrival.anchor);
        if (retry && JOBS.get(player.server) == null) registry.retry(arrival.owner);
        Copperline.say(player, describe(entry, arrival.personalFallback));
        return 1;
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        var server = event.getServer();
        var job = JOBS.get(server);
        if (job == null) {
            for (var player : server.getPlayerList().getPlayers()) {
                var level = player.serverLevel();
                if (environment(level) == null || !level.structureManager().shouldGenerateStructures()) continue;
                var arrival = arrival(player);
                if (arrival == null) continue;
                var registry = registry(level);
                var entry = registry.get(arrival.owner);
                if (entry == null || entry.status != Status.PENDING) continue;
                job = new Job(level, registry, entry);
                JOBS.put(server, job);
                break;
            }
        }
        if (job == null) return;
        try {
            if (job.step()) {
                job.release();
                JOBS.remove(server);
            }
        } catch (RuntimeException failure) {
            LogUtils.getLogger().error("Nearby village check failed for {} in {}", job.entry.owner,
                job.level.dimension().location(), failure);
            job.registry.block(job.entry.owner, "The placement could not finish safely; inspect its saved site before retrying");
            job.release();
            JOBS.remove(server);
        }
    }

    @SubscribeEvent
    static void stopping(ServerStoppingEvent event) {
        var job = JOBS.remove(event.getServer());
        if (job != null) job.release();
    }

    private enum Mode { SELECT, PROBE, PLACE, FLUSH, VERIFY }

    private static final class Job {
        final ServerLevel level;
        final Registry registry;
        final Entry entry;
        final LinkedHashSet<ChunkPos> tickets = new LinkedHashSet<>();
        Mode mode = Mode.SELECT;
        List<ChunkPos> wanted = List.of();
        NearbyVillagePlacement.Plan plan;
        BlockPos probe;
        int requested;
        long deadline;
        long nextCheck;
        boolean expandedProbe;
        CompletableFuture<Void> flushed;
        List<ChunkPos> wildsCandidates;

        Job(ServerLevel level, Registry registry, Entry entry) {
            this.level = level;
            this.registry = registry;
            this.entry = entry;
            deadline = level.getGameTime() + 1200;
        }

        private void request(List<ChunkPos> chunks) {
            release();
            wanted = List.copyOf(chunks);
            requested = 0;
            nextCheck = level.getGameTime() + 5;
            deadline = level.getGameTime() + 1200;
        }

        private boolean loaded() {
            int budget = 4;
            while (requested < wanted.size() && budget-- > 0) {
                var pos = wanted.get(requested++);
                level.getChunkSource().addRegionTicket(TICKET, pos, 2, pos);
                tickets.add(pos);
            }
            if (requested != wanted.size()) return false;
            return wanted.stream().allMatch(pos -> level.getChunkSource().getChunkNow(pos.x, pos.z) != null
                && level.areEntitiesLoaded(pos.toLong()));
        }

        private boolean adopt() {
            var existing = environment(level) == WorldStarts.Kind.WILDS
                ? NearbyVanillaVillages.existing(level, entry.anchor) : NearbyVillageLookup.existing(level, entry.anchor);
            if (existing.isEmpty()) return false;
            registry.complete(entry.owner, existing.get(), entry.placement != null && existing.get().equals(entry.placement));
            return true;
        }

        boolean step() {
            if (entry.status != Status.PENDING) return true;
            if (level.getGameTime() > deadline) {
                registry.block(entry.owner, "Nearby chunks did not become ready in time");
                return true;
            }
            var claims = FTBChunksAPI.api();
            if (!claims.isManagerLoaded()) return false;
            if (mode == Mode.SELECT) {
                if (adopt()) return true;
                if (environment(level) == WorldStarts.Kind.WILDS) return chooseWilds();
                if (entry.placement != null) {
                    probe = entry.placement;
                    mode = Mode.PROBE;
                    request(List.of(new ChunkPos(probe)));
                    return false;
                }
                if (!entry.probed) {
                    // A newly founded village sits directly under the spawn. Load its full
                    // footprint before testing residents, even with a short view distance.
                    var local = NearbyVillageLookup.startAt(level,entry.anchor.below());
                    probe = local != null ? entry.anchor.below() : ExplorationSites.nearest(level, entry.anchor, ExplorationSites.Type.VILLAGE)
                        .filter(pos -> within(entry.anchor, pos)).orElse(null);
                    if (probe != null) {
                        mode = Mode.PROBE;
                        request(List.of(new ChunkPos(probe)));
                        return false;
                    }
                    entry.probed = true;
                    registry.setDirty();
                }
                return choose();
            }
            if (!loaded() || level.getGameTime() < nextCheck) return false;
            nextCheck = level.getGameTime() + 10;
            if (mode == Mode.PROBE && environment(level) == WorldStarts.Kind.WILDS) {
                var start = NearbyVanillaVillages.startAt(level, new ChunkPos(probe));
                if (start != null && !expandedProbe) {
                    expandedProbe = true;
                    var footprint = new LinkedHashSet<>(NearbyVanillaVillages.chunks(start));
                    footprint.add(start.getChunkPos());
                    request(List.copyOf(footprint));
                    return false;
                }
                if (adopt()) return true;
                entry.candidate++;
                registry.setDirty();
                return chooseWilds();
            }
            if (mode == Mode.PROBE) {
                var start = NearbyVillageLookup.startAt(level, probe);
                if (start != null && !expandedProbe) {
                    expandedProbe = true;
                    request(chunks(start.getBoundingBox()));
                    return false;
                }
                if (adopt()) return true;
                if (entry.placement != null) {
                    if (start == null) {
                        // A stop after recording intent may precede all block writes. Recheck that exact
                        // footprint; any partial build or resident makes this a blocked inspection instead.
                        plan = NearbyVillagePlacement.plan(level, entry.placement, environment(level), seed(entry.candidate));
                        if (overlapsHome(plan.bounds(), entry.anchor)) {
                            registry.block(entry.owner, "The saved placement overlaps the starting homestead");
                            return true;
                        }
                        mode = Mode.PLACE;
                        request(plan.chunks());
                        return false;
                    }
                    registry.block(entry.owner, "A previous placement needs inspection at " + entry.placement.toShortString());
                    return true;
                }
                entry.probed = true;
                registry.setDirty();
                mode = Mode.SELECT;
                return choose();
            }
            if (mode == Mode.VERIFY) {
                if (adopt()) return true;
                return false;
            }
            if (mode == Mode.FLUSH && !flushed.isDone()) return false;
            if (mode == Mode.FLUSH) flushed.join();
            // Loading this envelope may have realized a normal nearby survey village. Prefer it.
            if (adopt()) return true;
            var obstruction = NearbyVillagePlacement.obstruction(level, plan,
                chunk -> claims.getManager().getChunk(new ChunkDimPos(level,
                    new BlockPos(chunk.getMinBlockX(), entry.anchor.getY(), chunk.getMinBlockZ()))) == null);
            if (!obstruction.isEmpty()) {
                if (entry.placement != null) {
                    registry.block(entry.owner, "The reserved village site needs inspection: " + obstruction);
                    return true;
                }
                entry.reason = obstruction;
                entry.candidate++;
                registry.setDirty();
                return choose();
            }
            if (mode != Mode.FLUSH) {
                entry.placement = plan.site().center();
                entry.reason = "Saving the checked village location";
                registry.setDirty();
                flushed = NearbyVillageJournal.flush(level, registry);
                mode = Mode.FLUSH;
                return false;
            }
            entry.reason = "Placing the checked village";
            registry.setDirty();
            NearbyVillagePlacement.place(level, plan);
            mode = Mode.VERIFY;
            nextCheck = level.getGameTime() + 20;
            return false;
        }

        private boolean choose() {
            while (entry.candidate < CANDIDATES) {
                int attempt = entry.candidate;
                long baseSeed = seed(0);
                long seed = seed(attempt);
                int direction = Math.floorMod(attempt + (int)(baseSeed >>> 32), 8);
                double angle = direction * Math.PI / 4;
                int radius = attempt < 8 ? 160 : 191;
                var kind = environment(level);
                if (kind == null) {
                    registry.block(entry.owner, "This world's generation settings changed");
                    return true;
                }
                int floor = kind == WorldStarts.Kind.OCEAN ? 66 : entry.anchor.getY() - 1;
                var center = new BlockPos(entry.anchor.getX() + (int)Math.round(Math.cos(angle) * radius), floor,
                    entry.anchor.getZ() + (int)Math.round(Math.sin(angle) * radius));
                plan = NearbyVillagePlacement.plan(level, center, kind, seed);
                var bounds = plan.bounds();
                if (!within(entry.anchor, center) || overlapsHome(bounds, entry.anchor)) {
                    entry.reason = "Keeping the starting homestead clear";
                    entry.candidate++;
                    registry.setDirty();
                    continue;
                }
                registry.setDirty();
                mode = Mode.PLACE;
                request(plan.chunks());
                return false;
            }
            registry.block(entry.owner, "No unchanged, unclaimed village footprint was available within 12 chunks. " + entry.reason);
            return true;
        }

        private long seed(int attempt) {
            return level.getSeed() ^ entry.owner.getMostSignificantBits() ^ entry.owner.getLeastSignificantBits()
                ^ entry.anchor.asLong() ^ ((long)attempt * 0x9E3779B97F4A7C15L);
        }

        private boolean chooseWilds() {
            if (wildsCandidates == null) wildsCandidates = NearbyVanillaVillages.candidates(level, entry.anchor).stream()
                .filter(chunk -> {
                    long dx = (long)chunk.getMiddleBlockX() - entry.anchor.getX();
                    long dz = (long)chunk.getMiddleBlockZ() - entry.anchor.getZ();
                    return dx * dx + dz * dz <= 336L * 336L;
                }).toList();
            if (entry.candidate >= wildsCandidates.size()) {
                registry.block(entry.owner, "No living native village is within 12 chunks of this established Wilds home. Its address and terrain were retained");
                return true;
            }
            var chunk = wildsCandidates.get(entry.candidate);
            probe = chunk.getMiddleBlockPosition(entry.anchor.getY());
            expandedProbe = false;
            mode = Mode.PROBE;
            request(List.of(chunk));
            return false;
        }

        void release() {
            for (var pos : tickets) level.getChunkSource().removeRegionTicket(TICKET, pos, 2, pos);
            tickets.clear();
        }
    }

    static boolean overlapsHome(BoundingBox box, BlockPos anchor) {
        return box.minX() <= anchor.getX() + HOME_CLEARANCE && box.maxX() >= anchor.getX() - HOME_CLEARANCE
            && box.minZ() <= anchor.getZ() + HOME_CLEARANCE && box.maxZ() >= anchor.getZ() - HOME_CLEARANCE;
    }

    private static List<ChunkPos> chunks(BoundingBox box) {
        var chunks = new ArrayList<ChunkPos>();
        for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++)
            for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++) chunks.add(new ChunkPos(x, z));
        return chunks;
    }
}
