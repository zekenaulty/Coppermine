package dev.zythis.coppermine.palette;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryCodecs;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * {@code "processor_type": "coppermine:biome_palette"}: ordered cases, each a palette for a set of biomes. The first case
 * whose biomes contain the biome at the piece's origin repaints the whole piece, so a building never splits at a border.
 */
public final class BiomePaletteProcessor extends StructureProcessor implements StyleProcessor {
    public record Case(String name, HolderSet<Biome> biomes, BlockPalette palette) {
        static final Codec<Case> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.optionalFieldOf("name", "").forGetter(Case::name),
            RegistryCodecs.homogeneousList(Registries.BIOME).fieldOf("biomes").forGetter(Case::biomes),
            BlockPalette.MAP_CODEC.forGetter(Case::palette)
        ).apply(i, Case::new));
    }

    public static final MapCodec<BiomePaletteProcessor> CODEC = Case.CODEC.listOf().fieldOf("cases")
        .xmap(BiomePaletteProcessor::new, BiomePaletteProcessor::cases);

    private final List<Case> cases;

    public BiomePaletteProcessor(List<Case> cases) {
        this.cases = List.copyOf(cases);
    }

    public List<Case> cases() {
        return cases;
    }

    public Optional<Case> match(@Nullable Holder<Biome> biome) {
        if (biome == null) return Optional.empty();
        for (var c : cases) if (c.biomes().contains(biome)) return Optional.of(c);
        return Optional.empty();
    }

    @Override
    public BlockState style(BlockState state, @Nullable Holder<Biome> biome, int depth) {
        return match(biome).map(c -> c.palette().apply(state)).orElse(state);
    }

    @Override
    public @Nullable StructureBlockInfo processBlock(LevelReader level, BlockPos offset, BlockPos pos,
                                                     StructureBlockInfo original, @Nullable StructureBlockInfo current,
                                                     StructurePlaceSettings settings) {
        if (current == null || Palettes.repainted(original, current)) return current;
        var state = style(current.state(), Palettes.originBiome(level, offset), 0);
        return state == current.state() ? current : new StructureBlockInfo(current.pos(), state, current.nbt());
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return Palettes.BIOME_PALETTE.get();
    }
}
