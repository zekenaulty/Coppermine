package dev.mycraft.copperline.worldedit.server;

import dev.mycraft.copperline.CopperlineConfig;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/** The configured ceiling on positions one operation may read or write (worldEdit.maxBlocks). */
public final class WorldEditLimits {
    private WorldEditLimits() {
    }

    public static long volume(BlockPos min, BlockPos max) {
        return (long) (max.getX() - min.getX() + 1) * (max.getY() - min.getY() + 1) * (max.getZ() - min.getZ() + 1);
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
