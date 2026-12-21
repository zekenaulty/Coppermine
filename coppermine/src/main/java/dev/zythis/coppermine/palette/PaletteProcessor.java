package dev.zythis.coppermine.palette;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import org.jetbrains.annotations.Nullable;

/** {@code "processor_type": "coppermine:palette"}: repaints a structure's blocks through a {@link BlockPalette}. */
public final class PaletteProcessor extends StructureProcessor implements StyleProcessor {
    public static final MapCodec<PaletteProcessor> CODEC = BlockPalette.MAP_CODEC.xmap(PaletteProcessor::new, PaletteProcessor::palette);

    private final BlockPalette palette;

    public PaletteProcessor(BlockPalette palette) {
        this.palette = palette;
    }

    public BlockPalette palette() {
        return palette;
    }

    @Override
    public net.minecraft.world.level.block.state.BlockState style(net.minecraft.world.level.block.state.BlockState state,
            @Nullable net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> biome, int depth) {
        return palette.apply(state);
    }

    @Override
    public @Nullable StructureBlockInfo processBlock(LevelReader level, BlockPos offset, BlockPos pos,
                                                     StructureBlockInfo original, @Nullable StructureBlockInfo current,
                                                     StructurePlaceSettings settings) {
        if (current == null || Palettes.repainted(original, current)) return current;
        var state = palette.apply(current.state());
        return state == current.state() ? current : new StructureBlockInfo(current.pos(), state, current.nbt());
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return Palettes.PALETTE.get();
    }
}
