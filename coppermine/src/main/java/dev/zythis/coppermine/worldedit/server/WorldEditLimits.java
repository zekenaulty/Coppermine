package dev.zythis.coppermine.worldedit.server;

import dev.zythis.coppermine.CopperlineConfig;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/** The configured ceiling on positions one operation may read or write (worldEdit.maxBlocks). */
public final class WorldEditLimits {
    private WorldEditLimits() {
    }

    public static long volume(BlockPos min, BlockPos max) {
        return boundingVolume(
                (long) max.getX() - min.getX() + 1L,
                (long) max.getY() - min.getY() + 1L,
                (long) max.getZ() - min.getZ() + 1L);
    }

    public static long boundingVolume(long dx, long dy, long dz) {
        if (dx <= 0 || dy <= 0 || dz <= 0) {
            return 0;
        }
        return multiplySaturating(multiplySaturating(dx, dy), dz);
    }

    private static long multiplySaturating(long a, long b) {
        if (a > Long.MAX_VALUE / b) {
            return Long.MAX_VALUE;
        }
        return a * b;
    }

    public static boolean allow(CommandSourceStack source, long positions, String what) {
        int max = CopperlineConfig.worldEditMaxBlocks();
        if (positions >= 0 && positions <= max) {
            return true;
        }
        source.sendFailure(Component.literal(what + " covers " + positions + " positions; the limit is " + max
                + " (worldEdit.maxBlocks in the server config)."));
        return false;
    }
}
