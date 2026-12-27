package dev.zythis.coppermine;

import dev.ftb.mods.ftbchunks.FTBChunksWorldConfig;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.util.DimensionFilter;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import java.util.UUID;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;

/** Resolve once per structure check. The caller checks bounds and loaded chunks before testing each position. */
final class IndustrialAccess {
    private IndustrialAccess() {}

    static Predicate<BlockPos> work(ServerLevel level, @Nullable UUID owner) {
        ServerPlayer player = owner == null ? null : level.getEntity(owner) instanceof ServerPlayer local
                ? local : level.getServer().getPlayerList().getPlayer(owner);
        return pos -> player == null ? openLand(level, pos, owner)
                : player.serverLevel() == level ? IntegrationContent.mightModify(player, pos, InteractionHand.MAIN_HAND)
                : IntegrationContent.mayWorkAt(player, level, pos);
    }

    // Offline owners cannot exercise operator, claim, team or wilderness exceptions.
    private static boolean openLand(ServerLevel level, BlockPos pos, @Nullable UUID owner) {
        if (HubContent.isHub(level)) return false;
        var api = FTBChunksAPI.api();
        if (!api.isManagerLoaded()) return owner == null;
        return FTBChunksWorldConfig.DISABLE_PROTECTION.get()
                || !FTBChunksWorldConfig.NO_WILDERNESS.get() && !DimensionFilter.isNoWildernessDimension(level.dimension())
                && api.getManager().getChunk(new ChunkDimPos(level, pos)) == null;
    }
}
