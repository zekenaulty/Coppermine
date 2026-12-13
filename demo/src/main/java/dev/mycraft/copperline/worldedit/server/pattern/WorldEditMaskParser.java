package dev.mycraft.copperline.worldedit.server.pattern;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public final class WorldEditMaskParser {
    private WorldEditMaskParser() {
    }

    public static BlockMask parseMask(String input) {
        String trimmed = input == null ? "" : input.trim();
        if (trimmed.isEmpty()) {
            return BlockMask.ANY;
        }

        String[] parts = trimmed.split(",");
        List<Block> blocks = new ArrayList<>();
        List<TagKey<Block>> tags = new ArrayList<>();

        for (String rawPart : parts) {
            String part = rawPart.trim();
            if (part.isEmpty()) {
                continue;
            }

            if (part.startsWith("#")) {
                ResourceLocation tagId = parseIdentifier(part.substring(1));
                tags.add(TagKey.create(Registries.BLOCK, tagId));
                continue;
            }

            ResourceLocation blockId = parseIdentifier(part);
            Block block = BuiltInRegistries.BLOCK.getOptional(blockId)
                    .orElseThrow(() -> new IllegalArgumentException("Unknown block: " + blockId));
            blocks.add(block);
        }

        if (blocks.isEmpty() && tags.isEmpty()) {
            return BlockMask.ANY;
        }

        return state -> matches(state, blocks, tags);
    }

    private static boolean matches(BlockState state, List<Block> blocks, List<TagKey<Block>> tags) {
        for (Block block : blocks) {
            if (state.is(block)) {
                return true;
            }
        }
        for (TagKey<Block> tag : tags) {
            if (state.is(tag)) {
                return true;
            }
        }
        return false;
    }

    private static ResourceLocation parseIdentifier(String rawId) {
        String id = rawId == null ? "" : rawId.trim();
        if (id.isEmpty()) {
            throw new IllegalArgumentException("Empty mask entry.");
        }
        if (id.contains(":")) {
            return ResourceLocation.parse(id);
        }
        return ResourceLocation.fromNamespaceAndPath("minecraft", id);
    }
}
