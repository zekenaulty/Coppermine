package dev.mycraft.copperline.palette;

import com.mojang.datafixers.util.Either;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.LevelReader;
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
 * {@code mycraft:palette} processor. World generation, pool files and WorldEdit all read the same lists.
 */
public final class Palettes {
    private static final DeferredRegister<StructureProcessorType<?>> TYPES =
        DeferredRegister.create(Registries.STRUCTURE_PROCESSOR, "mycraft");
    public static final DeferredHolder<StructureProcessorType<?>, StructureProcessorType<PaletteProcessor>> PALETTE =
        TYPES.register("palette", () -> () -> PaletteProcessor.CODEC);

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

    /**
     * Run a style's processors over one block already in the world, as generation would have placed it.
     * Returns null where the style leaves the block alone or would remove it.
     */
    public static @Nullable StructureBlockInfo repaint(LevelReader level, StructureProcessorList style, BlockPos pos,
                                                       BlockState state, @Nullable CompoundTag data) {
        var original = new StructureBlockInfo(pos, state, data);
        StructureBlockInfo current = original;
        var settings = new StructurePlaceSettings();
        for (var processor : style.list()) {
            current = processor.processBlock(level, pos, pos, original, current, settings);
            if (current == null) return null;
        }
        return current.state() == state ? null : current;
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
