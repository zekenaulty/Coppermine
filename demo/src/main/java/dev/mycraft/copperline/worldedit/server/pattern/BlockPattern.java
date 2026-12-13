package dev.mycraft.copperline.worldedit.server.pattern;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

@FunctionalInterface
public interface BlockPattern {
    BlockState pick(RandomSource random);
}
