package dev.zythis.coppermine.palette;

import com.mojang.datafixers.util.Either;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.pools.LegacySinglePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * A style is an ordinary processor list ({@code data/<ns>/worldgen/processor_list/...}), usually holding one
 * {@code coppermine:palette} processor. World generation, pool files and WorldEdit all read the same lists.
 */
public final class Palettes {
    private static final DeferredRegister<StructureProcessorType<?>> TYPES =
        DeferredRegister.create(Registries.STRUCTURE_PROCESSOR, "coppermine");
    public static final DeferredHolder<StructureProcessorType<?>, StructureProcessorType<PaletteProcessor>> PALETTE =
        TYPES.register("palette", () -> () -> PaletteProcessor.CODEC);
    public static final DeferredHolder<StructureProcessorType<?>, StructureProcessorType<BiomePaletteProcessor>> BIOME_PALETTE =
        TYPES.register("biome_palette", () -> () -> BiomePaletteProcessor.CODEC);
    public static final DeferredHolder<StructureProcessorType<?>, StructureProcessorType<IncludeProcessor>> INCLUDE =
        TYPES.register("include", () -> () -> IncludeProcessor.CODEC);
    public static final DeferredHolder<StructureProcessorType<?>, StructureProcessorType<dev.zythis.coppermine.ConduitTurnProcessor>> CONDUIT_TURN =
        TYPES.register("conduit_turn", () -> () -> dev.zythis.coppermine.ConduitTurnProcessor.CODEC);

    private static final Field TEMPLATE = field("template");
    private static final Field PROCESSORS = field("processors");

    private Palettes() {}

    public static void register(IEventBus bus) {
        TYPES.register(bus);
    }

    public static Optional<Holder.Reference<StructureProcessorList>> style(RegistryAccess registries, ResourceLocation id) {
        return registries.registryOrThrow(Registries.PROCESSOR_LIST).getHolder(ResourceKey.create(Registries.PROCESSOR_LIST, id));
    }

    /** The same template with the style's processors after its own. Elements that are not single templates are unchanged. */
    public static StructurePoolElement styled(StructurePoolElement element, Holder<StructureProcessorList> style) {
        if (!(element instanceof SinglePoolElement single)) return element;
        Optional<ResourceLocation> location = location(single);
        if (location.isEmpty()) return element;
        Holder<StructureProcessorList> processors = style;
        var own = ownProcessors(single);
        if (own != null && !own.value().list().isEmpty()) {
            var merged = new ArrayList<>(own.value().list());
            merged.addAll(style.value().list());
            processors = Holder.direct(new StructureProcessorList(merged));
        }
        var factory = element instanceof LegacySinglePoolElement
            ? StructurePoolElement.legacy(location.get().toString(), processors)
            : StructurePoolElement.single(location.get().toString(), processors);
        return factory.apply(element.getProjection());
    }

    public static Optional<ResourceLocation> location(SinglePoolElement element) {
        try {
            @SuppressWarnings("unchecked")
            var template = (Either<ResourceLocation, StructureTemplate>) TEMPLATE.get(element);
            return template.left();
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    static Holder<Biome> originBiome(LevelReader level, BlockPos origin) {
        // A piece's origin (or a neighbour sampled by biome zoom) can lie outside the decorating
        // chunk's region. Keep the seeded zoom and the same origin for every slice of the piece.
        if (level instanceof WorldGenRegion region) {
            return region.getBiomeManager().withDifferentSource(region::getUncachedNoiseBiome).getBiome(origin);
        }
        return level.getBiome(origin);
    }

    /**
     * Run a style over one block already in the world, as generation would have placed it in a piece at {@code origin}.
     * Biome cases read {@code biome}, or the biome at {@code origin} when it is null.
     * Returns null where the style leaves the block alone or would remove it.
     */
    public static @Nullable StructureBlockInfo repaint(LevelReader level, StructureProcessorList style, BlockPos origin, BlockPos pos,
                                                       BlockState state, @Nullable CompoundTag data, @Nullable Holder<Biome> biome) {
        Holder<Biome> at = biome != null ? biome : originBiome(level, origin);
        var original = new StructureBlockInfo(pos, state, data);
        StructureBlockInfo current = original;
        var settings = new StructurePlaceSettings();
        for (var processor : style.list()) {
            if (processor instanceof StyleProcessor painter) {
                if (repainted(original, current)) continue;
                var next = painter.style(current.state(), at, 0);
                if (next != current.state()) current = new StructureBlockInfo(pos, next, current.nbt());
                continue;
            }
            current = processor.processBlock(level, origin, origin, original, current, settings);
            if (current == null) return null;
        }
        return current.state() == state ? null : current;
    }

    /**
     * Each block is repainted by the first style layer that maps it: a biome case before the world style, so the
     * world never repaints the biome's choice. Jigsaws are exempt, since generation swaps them before styling.
     */
    public static boolean repainted(StructureBlockInfo original, StructureBlockInfo current) {
        return !original.state().is(net.minecraft.world.level.block.Blocks.JIGSAW)
            && current.state().getBlock() != original.state().getBlock();
    }

    /** True when the list repaints blocks, directly or through an include. */
    public static boolean isStyle(StructureProcessorList list) {
        return list.list().stream().anyMatch(p -> p instanceof StyleProcessor);
    }

    /** Every palette processor in a style, for reports. */
    public static List<BlockPalette> palettes(StructureProcessorList style) {
        var out = new ArrayList<BlockPalette>();
        for (var processor : style.list()) if (processor instanceof PaletteProcessor p) out.add(p.palette());
        return out;
    }

    private static @Nullable Holder<StructureProcessorList> ownProcessors(SinglePoolElement element) {
        try {
            @SuppressWarnings("unchecked")
            var holder = (Holder<StructureProcessorList>) PROCESSORS.get(element);
            return holder;
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Field field(String name) {
        try {
            var field = SinglePoolElement.class.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("SinglePoolElement." + name + " is unavailable", e);
        }
    }
}
