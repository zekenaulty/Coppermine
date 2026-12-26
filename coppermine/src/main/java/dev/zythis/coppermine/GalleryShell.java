package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Identical reusable cells. These blocks establish collision and orientation only. */
final class GalleryShell {
    static final int LIMIT = 4;
    private GalleryShell() {}

    // Each chamber spans just two chunks. Even the largest vanilla view distance leaves a generous gap.
    static BlockPos center(int index) { return new BlockPos(8 + 2048 * index, 80, 16); }
    static boolean contains(BlockPos center, Vec3 feet) {
        var delta = feet.subtract(Vec3.atBottomCenterOf(center));
        return Math.abs(delta.x) <= 5.25 && Math.abs(delta.z) <= 12.25 && delta.y >= -.25 && delta.y < 5;
    }

    static boolean prepare(ServerLevel level, BlockPos center) {
        var box = AABB.encapsulatingFullBlocks(center.offset(-6, -1, -13), center.offset(6, 6, 13));
        if (!level.getWorldBorder().isWithinBounds(center.offset(-6, 0, -13))
                || !level.getWorldBorder().isWithinBounds(center.offset(6, 0, 13))
                || !ServerClaims.protect(level, box)) return false;
        level.getChunk(center.offset(0, 0, -13));
        level.getChunk(center.offset(0, 0, 13));
        for (int z = -13; z <= 13; z++) for (int x = -6; x <= 6; x++) for (int y = -1; y <= 6; y++) {
            BlockPos pos = center.offset(x, y, z);
            Block tile = shell(x, y, z);
            var state = level.getBlockState(pos);
            if (state.is(tile)) continue;
            // Never dig out a foreign build, or replace someone else's block entity.
            if (!state.isAir() || tile == Blocks.AIR ||
                    !level.setBlock(pos, tile.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE)) return false;
        }
        return true;
    }

    private static Block shell(int x, int y, int z) {
        boolean seam = (x == -1 && z == -10) || (x == 1 && z == 10);
        if (y == -1) {
            if (seam || Math.abs(z) == 11) return Blocks.OCHRE_FROGLIGHT;
            if (Math.abs(x) == 2 || Math.abs(z) == 10) return Blocks.WAXED_CUT_COPPER;
            if (Math.abs(x) <= 1) return Blocks.POLISHED_DEEPSLATE;
            return Blocks.GRAY_STAINED_GLASS;
        }
        if (Math.abs(z) == 13 || Math.abs(x) == 6 || y == 6) {
            if (Math.abs(z) == 13 && Math.abs(x) <= 1 && y < 4)
                return y == 3 || x == 0 ? Blocks.OCHRE_FROGLIGHT : Blocks.WAXED_CUT_COPPER;
            if (y == 6 || Math.abs(z) % 5 == 0) return Blocks.DEEPSLATE_TILES;
            return Blocks.TINTED_GLASS;
        }
        return Blocks.AIR;
    }
}
