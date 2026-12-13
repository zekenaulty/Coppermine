package dev.mycraft.copperline.worldedit.server.pattern;

import java.util.List;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

public final class WeightedBlockPattern implements BlockPattern {
    public record Entry(BlockState state, double weight) {
    }

    private final List<Entry> entries;
    private final double totalWeight;

    public WeightedBlockPattern(List<Entry> entries, double totalWeight) {
        this.entries = entries;
        this.totalWeight = totalWeight;
    }

    @Override
    public BlockState pick(RandomSource random) {
        if (entries.isEmpty()) {
            throw new IllegalStateException("Pattern has no entries.");
        }
        if (entries.size() == 1) {
            return entries.get(0).state();
        }

        double roll = random.nextDouble() * totalWeight;
        double cursor = 0.0;
        for (Entry entry : entries) {
            cursor += entry.weight();
            if (roll <= cursor) {
                return entry.state();
            }
        }
        return entries.get(entries.size() - 1).state();
    }
}
