package dev.mycraft.copperline.worldedit.server.pattern;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public final class WorldEditPatternParser {
    private WorldEditPatternParser() {
    }

    public static BlockPattern parsePattern(String input) {
        String trimmed = input == null ? "" : input.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("Pattern is empty.");
        }

        String[] parts = trimmed.split(",");
        List<WeightedBlockPattern.Entry> entries = new ArrayList<>();
        double totalWeight = 0.0;

        for (String rawPart : parts) {
            String part = rawPart.trim();
            if (part.isEmpty()) {
                continue;
            }

            double weight = 1.0;
            String idPart = part;
            int percentIndex = part.indexOf('%');
            if (percentIndex > 0) {
                String weightText = part.substring(0, percentIndex).trim();
                idPart = part.substring(percentIndex + 1).trim();
                try {
                    weight = Double.parseDouble(weightText);
                } catch (NumberFormatException ex) {
                    throw new IllegalArgumentException("Invalid weight: " + weightText);
                }
            }

            if (weight <= 0.0) {
                throw new IllegalArgumentException("Weight must be positive.");
            }

            Block block = resolveBlock(idPart);
            BlockState state = block.defaultBlockState();
            entries.add(new WeightedBlockPattern.Entry(state, weight));
            totalWeight += weight;
        }

        if (entries.isEmpty()) {
            throw new IllegalArgumentException("Pattern has no entries.");
        }

        return new WeightedBlockPattern(entries, totalWeight);
    }

    private static Block resolveBlock(String rawId) {
        ResourceLocation id = parseIdentifier(rawId);
        return BuiltInRegistries.BLOCK.getOptional(id)
                .orElseThrow(() -> new IllegalArgumentException("Unknown block: " + id));
    }

    private static ResourceLocation parseIdentifier(String rawId) {
        String id = rawId == null ? "" : rawId.trim();
        if (id.isEmpty()) {
            throw new IllegalArgumentException("Empty block id.");
        }
        if (id.contains(":")) {
            return ResourceLocation.parse(id);
        }
        return ResourceLocation.fromNamespaceAndPath("minecraft", id);
    }
}
