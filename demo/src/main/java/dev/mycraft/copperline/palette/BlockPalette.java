package dev.mycraft.copperline.palette;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A repaint of block families. A family rule such as {@code "oak": "birch"} maps every block named after the family:
 * planks, stairs, slabs, logs, stripped logs, fences, doors, signs. Plural base blocks are matched both ways:
 * {@code "stone_brick": "deepslate_brick"} maps stone_bricks, and {@code "cobblestone": "mud_brick"} finds mud_bricks. Rules only apply where the counterpart block exists. Explicit {@code blocks} entries win.
 * Every property the two blocks share (facing, half, shape, axis, waterlogged) carries over.
 */
public final class BlockPalette {
    public static final MapCodec<BlockPalette> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
        Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("families", Map.of()).forGetter(BlockPalette::families),
        Codec.unboundedMap(BuiltInRegistries.BLOCK.byNameCodec(), BuiltInRegistries.BLOCK.byNameCodec())
            .optionalFieldOf("blocks", Map.of()).forGetter(BlockPalette::blocks)
    ).apply(i, BlockPalette::new));

    private static final String[] PREFIXES = {"", "stripped_", "potted_"};

    private final Map<String, String> families;
    private final Map<Block, Block> blocks;
    private final List<Map.Entry<String, String>> ordered;
    private final Map<Block, Block> resolved = new ConcurrentHashMap<>();

    public BlockPalette(Map<String, String> families, Map<Block, Block> blocks) {
        this.families = Map.copyOf(families);
        this.blocks = Map.copyOf(blocks);
        var rules = new ArrayList<>(this.families.entrySet());
        // The longest family decides, so "dark_oak" is never read as "oak".
        rules.sort(Comparator.comparingInt((Map.Entry<String, String> e) -> -e.getKey().length()).thenComparing(Map.Entry::getKey));
        this.ordered = List.copyOf(rules);
    }

    public Map<String, String> families() {
        return families;
    }

    public Map<Block, Block> blocks() {
        return blocks;
    }

    public BlockState apply(BlockState state) {
        Block target = resolve(state.getBlock());
        if (target == state.getBlock()) return state;
        BlockState out = target.defaultBlockState();
        for (Property<?> property : state.getProperties()) {
            Property<?> shared = target.getStateDefinition().getProperty(property.getName());
            if (shared != null) out = copy(out, shared, valueName(state, property));
        }
        return out;
    }

    public Block resolve(Block block) {
        return resolved.computeIfAbsent(block, this::lookup);
    }

    private Block lookup(Block block) {
        Block direct = blocks.get(block);
        if (direct != null) return direct;
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
        for (var rule : ordered) {
            List<String> candidates = substitute(id.getPath(), rule.getKey(), rule.getValue());
            if (candidates.isEmpty()) continue;
            for (String path : candidates) {
                var found = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.fromNamespaceAndPath(id.getNamespace(), path));
                if (found.isPresent()) return found.get();
            }
            return block; // The family matched but has no such member: keep the original rather than guess.
        }
        return block;
    }

    static List<String> substitute(String path, String from, String to) {
        for (String prefix : PREFIXES) {
            if (!path.startsWith(prefix)) continue;
            String rest = path.substring(prefix.length());
            if (rest.equals(from)) return List.of(prefix + to, prefix + to + "s");
            if (rest.equals(from + "s")) return List.of(prefix + to + "s", prefix + to);
            if (rest.startsWith(from + "_")) return List.of(prefix + to + rest.substring(from.length()));
        }
        return List.of();
    }

    private static <T extends Comparable<T>> String valueName(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property));
    }

    private static <T extends Comparable<T>> BlockState copy(BlockState state, Property<T> property, String value) {
        return property.getValue(value).map(v -> state.setValue(property, v)).orElse(state);
    }
}
