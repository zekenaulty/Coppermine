package dev.zythis.coppermine.palette;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import org.jetbrains.annotations.Nullable;

/** {@code "processor_type": "coppermine:include", "list": "<processor list>"}: shares one list, such as the biome style, among many. */
public final class IncludeProcessor extends StructureProcessor implements StyleProcessor {
    public static final MapCodec<IncludeProcessor> CODEC = StructureProcessorType.LIST_CODEC.fieldOf("list")
        .xmap(IncludeProcessor::new, IncludeProcessor::list);

    private static final ThreadLocal<Integer> DEPTH = ThreadLocal.withInitial(() -> 0);

    private final Holder<StructureProcessorList> list;

    public IncludeProcessor(Holder<StructureProcessorList> list) {
        this.list = list;
    }

    public Holder<StructureProcessorList> list() {
        return list;
    }

    @Override
    public BlockState style(BlockState state, @Nullable Holder<Biome> biome, int depth) {
        if (depth >= MAX_DEPTH) return state;
        for (var processor : list.value().list()) {
            if (!(processor instanceof StyleProcessor style)) continue;
            var next = style.style(state, biome, depth + 1);
            if (next != state) return next; // The first layer that maps a block wins.
        }
        return state;
    }

    @Override
    public @Nullable StructureBlockInfo processBlock(LevelReader level, BlockPos offset, BlockPos pos,
                                                     StructureBlockInfo original, @Nullable StructureBlockInfo current,
                                                     StructurePlaceSettings settings) {
        int depth = DEPTH.get();
        if (depth >= MAX_DEPTH) return current;
        DEPTH.set(depth + 1);
        try {
            for (var processor : list.value().list()) {
                if (current == null) return null;
                current = processor.processBlock(level, offset, pos, original, current, settings);
            }
            return current;
        } finally {
            DEPTH.set(depth);
        }
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return Palettes.INCLUDE.get();
    }
}
