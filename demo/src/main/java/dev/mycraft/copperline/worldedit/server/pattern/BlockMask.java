package dev.mycraft.copperline.worldedit.server.pattern;

import net.minecraft.world.level.block.state.BlockState;

@FunctionalInterface
public interface BlockMask {
    BlockMask ANY = state -> true;

    boolean test(BlockState state);
}
