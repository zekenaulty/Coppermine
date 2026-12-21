package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Move offline respawns on login, using the live player and the normal cancellable spawn hook. */
@EventBusSubscriber(modid = "coppermine")
final class OfflineHomeRespawns extends SavedData {
    static final int LIMIT = 64;
    private record Trail(UUID owner, List<Shift> steps) {}
    private final Map<UUID, Trail> pending = new HashMap<>();
    private final Set<UUID> waitingForTeam = new HashSet<>();

    record Shift(ResourceKey<Level> dimension, BlockPos min, BlockPos max, BlockPos offset) {
        Shift inverse() {
            return new Shift(dimension, min.offset(offset), max.offset(offset), BlockPos.ZERO.subtract(offset));
        }

        BlockPos apply(ResourceKey<Level> world, BlockPos at) {
            return dimension.equals(world) && at.getX() >= min.getX() && at.getX() <= max.getX()
                && at.getY() >= min.getY() && at.getY() <= max.getY()
                && at.getZ() >= min.getZ() && at.getZ() <= max.getZ() ? at.offset(offset) : at;
        }
    }

    static OfflineHomeRespawns of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
            new Factory<>(OfflineHomeRespawns::new, OfflineHomeRespawns::load, null), "coppermine_offline_home_respawns");
    }

    /** No team lookups, external callbacks or saved data loads after either site changes. */
    static Optional<Batch> prepare(MinecraftServer server, HomeRelocation.Record record, boolean reverse) {
        try {
            var api = FTBTeamsAPI.api();
            if (!api.isManagerLoaded() || api.getManager().getServer() != server) return Optional.empty();
            var manager = api.getManager();
            var data = of(server);
            var members = new HashSet<UUID>();
            manager.getTeamByID(record.owner).ifPresent(team -> {
                for (var id : team.getMembers()) {
                    // A deferred or vetoed login change can still have a move to undo.
                    if (server.getPlayerList().getPlayer(id) != null && !data.pending.containsKey(id)) continue;
                    if (manager.getTeamForPlayerID(id).filter(t -> t.getId().equals(record.owner)).isPresent())
                        members.add(id);
                }
            });
            var shift = new Shift(record.dimension, record.min, record.max, record.shift);
            return Optional.of(data.stage(members, record.owner, reverse ? shift.inverse() : shift));
        } catch (RuntimeException failure) {
            LogUtils.getLogger().error("Could not prepare offline home respawns for {}", record.owner, failure);
            return Optional.empty();
        }
    }

    record Batch(OfflineHomeRespawns data, Map<UUID, Optional<Trail>> changes) {
        void commit() {
            changes.forEach((id, result) -> {
                if (result.isPresent()) data.pending.put(id, result.get());
                else {
                    data.pending.remove(id);
                    data.waitingForTeam.remove(id);
                }
            });
            if (!changes.isEmpty()) data.setDirty();
        }
    }

    Batch stage(Set<UUID> members, UUID owner, Shift shift) {
        var changes = new HashMap<UUID, Optional<Trail>>();
        for (var id : members) {
            var trail = pending.get(id);
            if (trail == null || !trail.owner().equals(owner)) {
                changes.put(id, Optional.of(new Trail(owner, List.of(shift))));
                continue;
            }
            var steps = new ArrayList<>(trail.steps());
            if (steps.isEmpty()) continue; // Overflow marker. Never apply a truncated route.
            if (steps.getLast().equals(shift.inverse())) {
                steps.removeLast();
                if (steps.isEmpty()) {
                    changes.put(id, Optional.empty());
                    continue;
                }
            } else if (steps.size() == LIMIT) {
                steps.clear();
            } else {
                steps.add(shift);
            }
            changes.put(id, Optional.of(new Trail(owner, List.copyOf(steps))));
        }
        return new Batch(this, Map.copyOf(changes));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) of(player.server).resolve(player);
    }

    @SubscribeEvent static void tick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % 20 == 1) {
            var data = of(player.server);
            if (data.waitingForTeam.remove(player.getUUID())) data.resolve(player);
        }
    }

    private void resolve(ServerPlayer player) {
        var id = player.getUUID();
        if (!pending.containsKey(id)) return;
        var api = FTBTeamsAPI.api();
        if (api.isManagerLoaded() && api.getManager().getServer() == player.server) {
            var team = api.getManager().getTeamForPlayerID(id);
            if (team.isPresent()) {
                waitingForTeam.remove(id);
                apply(player, team.get().getId());
                return;
            }
        }
        waitingForTeam.add(id);
    }

    void apply(ServerPlayer player, UUID owner) {
        var id = player.getUUID();
        var trail = pending.get(id);
        if (trail == null) return;
        var spawn = player.getRespawnPosition();
        if (spawn != null && trail.owner().equals(owner)) {
            var dimension = player.getRespawnDimension();
            var target = spawn;
            for (var step : trail.steps()) target = step.apply(dimension, target);
            if (trail.steps().isEmpty()) {
                player.sendSystemMessage(Component.literal("Your home moved too many times to trace your bed. Check your respawn point."));
            } else if (!spawn.equals(target)) {
                player.setRespawnPosition(dimension, target, player.getRespawnAngle(), player.isRespawnForced(), false);
                if (!target.equals(player.getRespawnPosition()) || !dimension.equals(player.getRespawnDimension())) {
                    // A veto may be temporary. Retry only that exact binding next login.
                    var retry = new Shift(dimension, spawn, spawn, target.subtract(spawn));
                    pending.put(id, new Trail(owner, List.of(retry)));
                    setDirty();
                    player.sendSystemMessage(Component.literal("Your respawn change was blocked. Check your bed before travelling."));
                    return;
                }
            }
        }
        pending.remove(id);
        setDirty();
    }

    @Override public CompoundTag save(CompoundTag root, HolderLookup.Provider registries) {
        var players = new ListTag();
        pending.forEach((id, trail) -> {
            var saved = new CompoundTag();
            saved.putUUID("Player", id);
            saved.putUUID("Owner", trail.owner());
            var moves = new ListTag();
            for (var step : trail.steps()) {
                var move = new CompoundTag();
                move.putString("Dimension", step.dimension().location().toString());
                move.putLong("Min", step.min().asLong());
                move.putLong("Max", step.max().asLong());
                move.putLong("Offset", step.offset().asLong());
                moves.add(move);
            }
            saved.put("Moves", moves);
            players.add(saved);
        });
        root.put("Players", players);
        return root;
    }

    static OfflineHomeRespawns load(CompoundTag root, HolderLookup.Provider registries) {
        var data = new OfflineHomeRespawns();
        for (var tag : root.getList("Players", Tag.TAG_COMPOUND)) {
            var saved = (CompoundTag) tag;
            if (!saved.hasUUID("Player") || !saved.hasUUID("Owner")) continue;
            var steps = new ArrayList<Shift>();
            var moves = saved.getList("Moves", Tag.TAG_COMPOUND);
            if (moves.size() > LIMIT) moves = new ListTag();
            for (var entry : moves) {
                var move = (CompoundTag) entry;
                var key = ResourceLocation.tryParse(move.getString("Dimension"));
                if (key == null || !move.contains("Min", Tag.TAG_LONG) || !move.contains("Max", Tag.TAG_LONG)
                        || !move.contains("Offset", Tag.TAG_LONG)) {
                    steps.clear();
                    break;
                }
                steps.add(new Shift(ResourceKey.create(Registries.DIMENSION, key), BlockPos.of(move.getLong("Min")),
                    BlockPos.of(move.getLong("Max")), BlockPos.of(move.getLong("Offset"))));
            }
            data.pending.put(saved.getUUID("Player"), new Trail(saved.getUUID("Owner"), List.copyOf(steps)));
        }
        return data;
    }
}
