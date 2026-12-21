package dev.zythis.coppermine;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.logging.LogUtils;
import dev.ftb.mods.ftbchunks.FTBChunksWorldConfig;
import dev.ftb.mods.ftbchunks.api.ClaimedChunk;
import dev.ftb.mods.ftbchunks.api.ClaimedChunkManager;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.FTBChunksProperties;
import dev.ftb.mods.ftbchunks.data.ChunkSyncInfo;
import dev.ftb.mods.ftbchunks.data.ChunkTeamDataImpl;
import dev.ftb.mods.ftbchunks.net.SendChunkPacket;
import dev.ftb.mods.ftblibrary.icon.Color4I;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.api.Team;
import dev.ftb.mods.ftbteams.api.property.PrivacyMode;
import dev.ftb.mods.ftbteams.api.property.TeamProperties;
import dev.ftb.mods.ftbteams.api.property.TeamProperty;
import dev.ftb.mods.ftbteams.api.property.TeamPropertyCollection;
import dev.ftb.mods.ftbteams.data.AbstractTeam;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.Util;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/** Persistent FTB server ownership for public Copperline sites; visitors keep their own teams and quotas. */
@EventBusSubscriber(modid = "coppermine")
public final class ServerClaims {
    static final UUID TEAM_ID = UUID.nameUUIDFromBytes("coppermine:protected_sites".getBytes(StandardCharsets.UTF_8));
    static final String MARKER = "coppermine:protected_sites";
    private static final int MAX_SITE_CHUNKS = 256;

    private ServerClaims() { }

    private static boolean ready() {
        return ModList.get().isLoaded("ftbteams") && ModList.get().isLoaded("ftbchunks")
            && FTBTeamsAPI.api().isManagerLoaded() && FTBChunksAPI.api().isManagerLoaded();
    }
    /** Lookup only. A matching UUID without our marker is never adopted or given broader permissions. */
    static Optional<Team> team(MinecraftServer server) {
        if (!ready() || FTBTeamsAPI.api().getManager().getServer() != server) return Optional.empty();
        return FTBTeamsAPI.api().getManager().getTeamByID(TEAM_ID).filter(ServerClaims::managed);
    }
    private static boolean managed(Team team) {
        return team.isServerTeam() && TEAM_ID.equals(team.getId()) && team.getExtraData().getBoolean(MARKER);
    }
    static boolean owns(ServerLevel level, BlockPos pos) {
        if (!ready()) return false;
        var claim = FTBChunksAPI.api().getManager().getChunk(new ChunkDimPos(level, pos));
        return claim != null && managed(claim.getTeamData().getTeam());
    }

    /** Claims existing block geometry only; this does not load chunks, force-load them, or change terrain. */
    static boolean protect(ServerLevel level, AABB area) {
        if (!ready() || FTBChunksWorldConfig.DISABLE_PROTECTION.get()) return failed(level, "FTB protection is unavailable or disabled");
        var chunks = footprint(level, area);
        if (chunks.isEmpty()) return failed(level, "invalid site footprint");
        var manager = FTBChunksAPI.api().getManager();
        // Preflight the entire site before any claims or construction. Existing claims are never replaced.
        for (var at : chunks) {
            var existing = manager.getChunk(at);
            if (existing != null && !managed(existing.getTeamData().getTeam()))
                return failed(level, "another team already owns " + at.chunkPos());
        }
        var source = level.getServer().createCommandSourceStack().withLevel(level).withSuppressedOutput();
        var teams = FTBTeamsAPI.api().getManager();
        var owner = teams.getTeamByID(TEAM_ID).orElse(null);
        if (owner == null) {
            try {
                owner = teams.createServerTeam(source, "Coppermine Server", "Protected public hub and personal monster arenas",
                    Color4I.rgb(0xB87333), TEAM_ID);
                owner.getExtraData().putBoolean(MARKER, true); owner.markDirty();
            } catch (CommandSyntaxException exception) {
                return failed(level, "could not create the dedicated server team: " + exception.getMessage());
            }
        }
        if (!managed(owner) || !(owner instanceof AbstractTeam nativeTeam)) return failed(level, "the reserved team identity is occupied");
        configure(nativeTeam);
        var data = manager.getOrCreateData(owner);
        var missing = chunks.stream().filter(at -> manager.getChunk(at) == null).toList();
        var attempted = new ArrayList<ChunkDimPos>();
        try {
            for (var at : missing) if (!data.claim(source, at, true).isSuccess())
                return failed(level, "the server's claim rules rejected " + at.chunkPos());
            for (var at : missing) {
                // AFTER_CLAIM callbacks can throw after native registration, so record the attempt first.
                attempted.add(at);
                var result = data.claim(source, at, false);
                var claim = manager.getChunk(at);
                if (!result.isSuccess() || claim == null || !managed(claim.getTeamData().getTeam())) {
                    rollback(manager, source, attempted);
                    return failed(level, "the site could not be claimed completely");
                }
            }
        } catch (RuntimeException exception) {
            rollback(manager, source, attempted);
            LogUtils.getLogger().warn("Coppermine site claim callback failed in {}", level.dimension().location(), exception);
            return failed(level, "a claim callback failed while protecting the site");
        }
        return true;
    }

    private static void rollback(ClaimedChunkManager manager, CommandSourceStack source, List<ChunkDimPos> attempted) {
        // Never touch claims which existed before this operation or were taken by a different team.
        for (var at : attempted) {
            var claim = manager.getChunk(at);
            if (claim == null || !managed(claim.getTeamData().getTeam())) continue;
            undoNewClaim(source, claim);
        }
    }

    static void undoNewClaim(CommandSourceStack source, ClaimedChunk claim) {
        var manager = claim.getTeamData().getManager();
        var at = claim.getPos();
        try {
            claim.unclaim(source, true);
        } catch (RuntimeException exception) {
            // Native removal precedes AFTER_UNCLAIM, but its cache/save/map updates follow that callback.
            if (manager.getChunk(at) == null && claim.getTeamData() instanceof ChunkTeamDataImpl nativeData) {
                nativeData.clearClaimCaches(); nativeData.markDirty();
                try {
                    new SendChunkPacket(at.dimension(), Util.NIL_UUID,
                        ChunkSyncInfo.create(System.currentTimeMillis(), at.x(), at.z(), null))
                        .sendToAll(source.getServer(), nativeData);
                } catch (RuntimeException syncFailure) {
                    LogUtils.getLogger().warn("Coppermine site rollback map update failed at {}", at, syncFailure);
                }
            }
            // Continue so one failing callback cannot strand the remaining newly claimed chunks.
            LogUtils.getLogger().warn("Coppermine site rollback callback failed at {}", at, exception);
        }
    }

    static List<ChunkDimPos> footprint(ServerLevel level, AABB area) {
        if (!Double.isFinite(area.minX) || !Double.isFinite(area.maxX) || !Double.isFinite(area.minZ) || !Double.isFinite(area.maxZ)
            || area.minX >= area.maxX || area.minZ >= area.maxZ || Math.abs(area.minX) > 30_000_000
            || Math.abs(area.maxX) > 30_000_000 || Math.abs(area.minZ) > 30_000_000 || Math.abs(area.maxZ) > 30_000_000) return List.of();
        int minX = Mth.floor(area.minX) >> 4, maxX = Mth.floor(Math.nextDown(area.maxX)) >> 4;
        int minZ = Mth.floor(area.minZ) >> 4, maxZ = Mth.floor(Math.nextDown(area.maxZ)) >> 4;
        if ((long) (maxX - minX + 1) * (maxZ - minZ + 1) > MAX_SITE_CHUNKS) return List.of();
        var chunks = new ArrayList<ChunkDimPos>();
        for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++) chunks.add(new ChunkDimPos(level.dimension(), x, z));
        return List.copyOf(chunks);
    }

    private static void configure(AbstractTeam team) {
        var settings = team.getProperties().copy(); boolean changed = false;
        changed |= set(settings, TeamProperties.FREE_TO_JOIN, false);
        changed |= set(settings, FTBChunksProperties.BLOCK_EDIT_MODE, PrivacyMode.PRIVATE);
        changed |= set(settings, FTBChunksProperties.BLOCK_INTERACT_MODE, PrivacyMode.PRIVATE);
        changed |= set(settings, FTBChunksProperties.BLOCK_EDIT_AND_INTERACT_MODE, PrivacyMode.PRIVATE);
        changed |= set(settings, FTBChunksProperties.ENTITY_INTERACT_MODE, PrivacyMode.PRIVATE);
        changed |= set(settings, FTBChunksProperties.NONLIVING_ENTITY_ATTACK_MODE, PrivacyMode.PRIVATE);
        changed |= set(settings, FTBChunksProperties.ALLOW_EXPLOSIONS, false);
        changed |= set(settings, FTBChunksProperties.ALLOW_MOB_GRIEFING, false);
        changed |= set(settings, FTBChunksProperties.ALLOW_PVP, false);
        changed |= set(settings, FTBChunksProperties.ALLOW_ALL_FAKE_PLAYERS, false);
        changed |= set(settings, FTBChunksProperties.ALLOW_FAKE_PLAYERS_BY_ID, false);
        changed |= set(settings, FTBChunksProperties.ALLOW_NAMED_FAKE_PLAYERS, List.of());
        changed |= set(settings, FTBChunksProperties.CLAIM_VISIBILITY, PrivacyMode.PUBLIC);
        // The pinned native method emits PROPERTIES_CHANGED, invalidates FTB's permission caches and marks dirty.
        if (changed) team.updatePropertiesFrom(settings);
    }
    private static <T> boolean set(TeamPropertyCollection settings, TeamProperty<T> property, T value) {
        if (Objects.equals(settings.get(property), value)) return false;
        settings.set(property, value); return true;
    }
    static AABB hubBounds() {
        int radius = HubBuilder.RADIUS + 1;
        return new AABB(-radius, WorldStarts.START_Y - 16, -radius, radius + 1, WorldStarts.START_Y + 42, radius + 1);
    }
    static boolean protectHub(ServerLevel level) { return HubContent.isHub(level) && protect(level, hubBounds()); }
    @SubscribeEvent(priority = EventPriority.LOWEST) static void started(ServerStartedEvent event) {
        var level = event.getServer().overworld();
        if (HubContent.isHub(level)) protectHub(level);
    }
    private static boolean failed(ServerLevel level, String reason) {
        LogUtils.getLogger().warn("Coppermine server claim protection in {}: {}", level.dimension().location(), reason);
        return false;
    }
}
