package dev.mycraft.copperline.palette;

import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** A processor that only repaints, so WorldEdit can run it outside generation, for any biome. */
public interface StyleProcessor {
    int MAX_DEPTH = 8;

    /** The repainted state for a building standing in {@code biome}. {@code depth} guards includes that loop. */
    BlockState style(BlockState state, @Nullable Holder<Biome> biome, int depth);
}
