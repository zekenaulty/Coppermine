package dev.mycraft.copperline;

import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** Places the shared start in an existing dry Wilds clearing, with the ordinary terrain on every side. */
final class WildsHomestead {
    private static final int RADIUS = 9;
    private static final int MARGIN = 12;
    private static final int STEP = 48;

    private WildsHomestead() {}

    static BlockPos find(ServerLevel level, int plotIndex) {
        if (plotIndex < 0 || plotIndex >= HubContent.ROW * 3600) return null;
        // Natural clearings can shift away from their seed point. Double the plot interval to keep teams apart.
        var plot = HubContent.plot(plotIndex);
        int x0 = plot.getX() * 2 + 8, z0 = plot.getZ() * 2 + 8;
        for (int ring = 0; ring <= 4; ring++) {
            for (int x = -ring; x <= ring; x++) for (int z = -ring; z <= ring; z++) {
                if (Math.max(Math.abs(x), Math.abs(z)) != ring) continue;
                int bx = x0 + x * STEP, bz = z0 + z * STEP;
                var center = new BlockPos(bx, WorldStarts.START_Y, bz);
                if (!level.getWorldBorder().isWithinBounds(center.offset(-MARGIN,0,-MARGIN))
                        || !level.getWorldBorder().isWithinBounds(center.offset(MARGIN,0,MARGIN)) || claimed(level, center)) continue;
                var chunks = level.getChunkSource();
                if (chunks.getChunkNow(bx >> 4, bz >> 4) == null && chunks.getGenerator().getBaseHeight(bx, bz,
                        Heightmap.Types.OCEAN_FLOOR_WG, level, chunks.randomState()) < level.getSeaLevel()) continue;
                int surface = height(level, bx, bz);
                if (surface <= level.getSeaLevel() || surface + 9 >= level.getMaxBuildHeight()) continue;
                var site = center.atY(surface);
                if (suitable(level, site)) return site;
            }
        }
        return null;
    }

    private static boolean claimed(ServerLevel level, BlockPos center) {
        var api = FTBChunksAPI.api();
        if (!api.isManagerLoaded()) return false;
        var manager = api.getManager();
        var min = new ChunkPos(center.offset(-MARGIN, 0, -MARGIN));
        var max = new ChunkPos(center.offset(MARGIN, 0, MARGIN));
        for (int x = min.x; x <= max.x; x++) for (int z = min.z; z <= max.z; z++) {
            if (manager.getChunk(new ChunkDimPos(level.dimension(), new ChunkPos(x,z))) != null) return true;
        }
        return false;
    }

    private static int height(ServerLevel level, int x, int z) {
        level.getChunk(x >> 4, z >> 4);
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
    }

    private static boolean ground(BlockState state) {
        return state.getFluidState().isEmpty() && (state.is(BlockTags.DIRT) || state.is(BlockTags.SAND)
                || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(Blocks.GRAVEL) || state.is(Blocks.SANDSTONE));
    }

    static boolean suitable(ServerLevel level, BlockPos origin) {
        for (int x = -RADIUS; x <= RADIUS; x++) for (int z = -RADIUS; z <= RADIUS; z++) {
            var at = origin.offset(x,0,z);
            int surface = height(level, at.getX(), at.getZ());
            if (Math.abs(surface - origin.getY()) > 3 || !ground(level.getBlockState(at.atY(surface-1)))) return false;
            for (int y = Math.min(surface-1, origin.getY()-2); y < origin.getY()+8; y++) {
                var state = level.getBlockState(at.atY(y));
                if (state.hasBlockEntity() || !state.getFluidState().isEmpty()) return false;
                if (y < surface) {
                    if (!state.isAir() && !ground(state)) return false;
                } else if (!state.isAir() && !state.canBeReplaced() && !state.is(BlockTags.LEAVES)) return false;
            }
        }
        return true;
    }

    static void grade(ServerLevel level, BlockPos origin) {
        for (int x = -RADIUS; x <= RADIUS; x++) for (int z = -RADIUS; z <= RADIUS; z++) {
            var at = origin.offset(x,0,z);
            int surface = height(level,at.getX(),at.getZ());
            for (int y = Math.max(surface,origin.getY()-4); y < origin.getY()-1; y++) set(level,at.atY(y),Blocks.DIRT);
            set(level,at.below(),Blocks.GRASS_BLOCK);
            for (int y = origin.getY(); y < origin.getY()+8; y++) {
                var pos = at.atY(y);
                if (!level.isEmptyBlock(pos)) set(level,pos,Blocks.AIR);
            }
        }
    }

    static void paths(ServerLevel level, BlockPos origin) {
        for (int z = -5; z <= 5; z++) set(level,origin.offset(0,-1,z),Blocks.DIRT_PATH);
        for (int x = -4; x <= 2; x++) set(level,origin.offset(x,-1,-3),Blocks.DIRT_PATH);
    }

    private static void set(ServerLevel level, BlockPos pos, Block block) {
        level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_CLIENTS);
    }
}
