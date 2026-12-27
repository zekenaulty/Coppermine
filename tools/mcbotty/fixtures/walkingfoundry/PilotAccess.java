package qa.walkingfoundry;

import dev.ftb.mods.ftbchunks.FTBChunksWorldConfig;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;

/** Read-only preflight for each source and destination immediately before a pilot move. */
final class PilotAccess {
    private PilotAccess() {}

    static boolean permits(ServerPlayer player, BlockPos pos) {
        if (player == null || pos == null || !player.isAlive() || player.hasDisconnected()) return false;
        var level = player.serverLevel();
        if (level.dimension() != Level.OVERWORLD
                || level.getServer().getPlayerList().getPlayer(player.getUUID()) != player) return false;

        var mode = player.gameMode.getGameModeForPlayer();
        if ((mode != GameType.SURVIVAL && mode != GameType.CREATIVE) || !player.mayBuild()) return false;
        // ServerLevel.mayInteract checks spawn protection and the world border.
        if (!level.isInWorldBounds(pos) || !level.mayInteract(player, pos)
                || !level.hasChunkAt(pos)
                || level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null
                || player.blockActionRestricted(level, pos, mode)) return false;

        // This fixture excludes every claim, including the pilot's own and bypass-enabled teams.
        var claims = FTBChunksAPI.api();
        return claims.isManagerLoaded()
                && claims.getManager().getChunk(new ChunkDimPos(level, pos)) == null
                && !FTBChunksWorldConfig.noWilderness(player);
    }
}
