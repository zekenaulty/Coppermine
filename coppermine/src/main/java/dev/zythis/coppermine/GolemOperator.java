package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import dev.ftb.mods.ftbchunks.FTBChunksWorldConfig;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.FTBChunksProperties;
import dev.ftb.mods.ftbchunks.api.FTBChunksTags;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.api.property.PrivacyMode;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.common.util.FakePlayer;

/**
 * A worksite actor for an existing order. Never logged in, spawned, given operator permissions,
 * or supplied with the owner's inventory. A player in this level still acts as themselves.
 */
final class GolemOperator extends FakePlayer {
    final boolean builder;

    GolemOperator(ServerLevel level, UUID owner, CompoundTag data, boolean builder) {
        super(level, new GameProfile(owner, "CopperlineWorker"));
        this.builder = builder;
        Copperline.child(getPersistentData(), Player.PERSISTED_NBT_TAG).put("CoppermineCopperline", data);
    }

    @Override protected int getPermissionLevel() { return 0; }

    // ServerPlayer's default spawn search would load unrelated terrain.
    @Override public BlockPos adjustSpawnLocation(ServerLevel level, BlockPos spawn) { return spawn; }

    static ServerPlayer at(ServerLevel level, UUID id) {
        if (id == null) return null;
        if (level.getPlayerByUUID(id) instanceof ServerPlayer local) return local;
        var live = level.getServer().getPlayerList().getPlayer(id);
        if (live != null && live.level() == level) return live;
        return GolemOrders.of(level.getServer()).operator(level, id, live);
    }

    static boolean ticking(ServerLevel level, BlockPos pos) {
        return level.hasChunkAt(pos) && level.shouldTickBlocksAt(ChunkPos.asLong(pos));
    }

    static boolean canBuild(ServerPlayer player) {
        return player instanceof GolemOperator proxy
                ? proxy.builder && !HubContent.isHub(player.level())
                : VillageCommissions.mayBuild(player);
    }

    // A server can allow anonymous machinery. That must never grant this order access that
    // the actual owner has lost. The normal FTB check (including the fake-player rule) still
    // follows this additional UUID check. No cached claim, team, bypass or wilderness decision.
    static boolean ownerAccess(ServerPlayer worker, ServerLevel level, BlockPos at) {
        if (!(worker instanceof FakePlayer)) return true;
        var api = FTBChunksAPI.api();
        if (!api.isManagerLoaded() || HubContent.isHub(level) || !ticking(level, at)) return false;
        if (FTBChunksWorldConfig.DISABLE_PROTECTION.get()) return true;
        var manager = api.getManager();
        var claim = manager.getChunk(new ChunkDimPos(level, at));
        if (level.getBlockState(at).is(FTBChunksTags.Blocks.INTERACT_WHITELIST_TAG)) return true;
        if (claim == null) return !FTBChunksWorldConfig.noWilderness(worker);
        var data = claim.getTeamData();
        var team = data.getTeam();
        var mode = team.getProperty(FTBChunksProperties.BLOCK_EDIT_AND_INTERACT_MODE);
        if (mode == PrivacyMode.PUBLIC) return true;
        var teams = FTBTeamsAPI.api();
        if (!teams.isManagerLoaded() || teams.getManager().getServer() != level.getServer()) return false;
        var id = worker.getUUID();
        // A personal team can retain its owner rank after the player joins another team.
        if (team.getRankForPlayer(id).isMemberOrBetter())
            return teams.getManager().getTeamForPlayerID(id).filter(t -> t.getId().equals(team.getId())).isPresent();
        return mode == PrivacyMode.ALLIES && data.isAlly(id);
    }
}
