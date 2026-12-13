package dev.mycraft.copperline.worldedit.server.command;

import dev.mycraft.copperline.worldedit.server.template.TemplateBlocks;
import dev.mycraft.copperline.worldedit.server.template.WorldEditTemplateSidecar;
import dev.mycraft.copperline.worldedit.server.template.WorldEditTemplates;
import net.minecraft.core.BlockPos;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.HashMap;
import java.util.Optional;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.level.storage.LevelResource;

public final class WorldEditMetaTemplateUtil {
    private WorldEditMetaTemplateUtil() {
    }

    public static TemplateInfo readTemplateInfo(ServerLevel level, StructureTemplate template) {
        TemplateBlocks blocks = TemplateBlocks.read(level, template);
        if (!blocks.valid()) {
            return null;
        }
        return new TemplateInfo(blocks.size().getX(), blocks.size().getY(), blocks.size().getZ(),
                blocks.blocks().size(), blocks.palette().size(), WorldEditTemplateSidecar.blockCounts(blocks));
    }

    public static TemplateSlice readTemplateSlice(ServerLevel level, StructureTemplate template, int levelIndex) {
        TemplateBlocks blocks = TemplateBlocks.read(level, template);
        int sizeX = blocks.size().getX();
        int sizeY = blocks.size().getY();
        int sizeZ = blocks.size().getZ();
        if (!blocks.valid() || levelIndex < 0 || levelIndex >= sizeY) {
            return null;
        }

        List<BlockState> palette = blocks.palette();
        int airIndex = -1;
        for (int i = 0; i < palette.size(); i++) {
            if (palette.get(i).isAir()) {
                airIndex = i;
                break;
            }
        }

        int[][] stateIndices = new int[sizeZ][sizeX];
        for (int z = 0; z < sizeZ; z++) {
            java.util.Arrays.fill(stateIndices[z], -1);
        }
        for (TemplateBlocks.Entry entry : blocks.blocks()) {
            BlockPos pos = entry.pos();
            if (pos.getY() == levelIndex && pos.getX() >= 0 && pos.getX() < sizeX && pos.getZ() >= 0 && pos.getZ() < sizeZ) {
                stateIndices[pos.getZ()][pos.getX()] = entry.state();
            }
        }
        return new TemplateSlice(sizeX, sizeZ, stateIndices, palette, airIndex);
    }

    public static Optional<JsonObject> loadSidecarJson(CommandSourceStack source, ResourceLocation templateId) {
        Path sidecarPath = WorldEditTemplateSidecar.generatedSidecarPath(
                source.getServer().getWorldPath(LevelResource.GENERATED_DIR), templateId);
        if (!Files.exists(sidecarPath)) {
            return Optional.empty();
        }
        try {
            String raw = Files.readString(sidecarPath, StandardCharsets.UTF_8);
            return Optional.of(JsonParser.parseString(raw).getAsJsonObject());
        } catch (IOException | IllegalStateException ex) {
            source.sendFailure(Component.literal("Failed to read sidecar: " + ex.getMessage()));
            return Optional.empty();
        }
    }

    public static ResourceLocation resolveTemplateId(StructureTemplateManager manager, ResourceLocation parsedId) {
        return WorldEditTemplates.resolve(manager, parsedId);
    }

    /** The folders above the template name, for example {@code village/homes} for mycraft:village/homes/cottage. */
    public static String extractCategory(ResourceLocation id) {
        String path = id.getPath();
        int last = path.lastIndexOf('/');
        return last > 0 ? path.substring(0, last) : "unknown";
    }

    public static String extractName(ResourceLocation id) {
        String path = id.getPath();
        int last = path.lastIndexOf('/');
        return (last >= 0 ? path.substring(last + 1) : path).toLowerCase(Locale.ROOT);
    }

    public static String encodeIndex(int index) {
        if (index < 0) {
            return "..";
        }
        int max = 36 * 36;
        if (index >= max) {
            return "??";
        }
        int high = index / 36;
        int low = index % 36;
        return "" + base36Digit(high) + base36Digit(low);
    }

    private static char base36Digit(int value) {
        if (value < 10) {
            return (char) ('0' + value);
        }
        return (char) ('A' + (value - 10));
    }

    public static String joinArray(JsonArray array) {
        List<String> values = new ArrayList<>();
        for (var element : array) {
            if (element != null && element.isJsonPrimitive()) {
                values.add(element.getAsString());
            }
        }
        return String.join(",", values);
    }

    public record TemplateInfo(
            int sizeX,
            int sizeY,
            int sizeZ,
            int totalBlocks,
            int paletteSize,
            Map<String, Integer> blockCounts) {
    }

    public static final class TemplateSlice {
        private final int sizeX;
        private final int sizeZ;
        private final int[][] stateIndices;
        private final List<BlockState> palette;
        private final int airIndex;
        private final String emptyToken;

        public record LegendEntry(String token, String blockId) {
        }

        public TemplateSlice(int sizeX, int sizeZ, int[][] stateIndices, List<BlockState> palette, int airIndex) {
            this.sizeX = sizeX;
            this.sizeZ = sizeZ;
            this.stateIndices = stateIndices;
            this.palette = palette;
            this.airIndex = airIndex;
            this.emptyToken = "..";
        }

        public int sizeX() {
            return sizeX;
        }

        public int sizeZ() {
            return sizeZ;
        }

        public int airIndex() {
            return airIndex;
        }

        public String emptyToken() {
            return emptyToken;
        }

        public int stateIndexAt(int x, int z) {
            int index = stateIndices[z][x];
            if (index < 0 && airIndex >= 0) {
                return airIndex;
            }
            return index;
        }

        public List<LegendEntry> legendEntries() {
            List<Integer> used = new ArrayList<>();
            for (int z = 0; z < sizeZ; z++) {
                for (int x = 0; x < sizeX; x++) {
                    int index = stateIndexAt(x, z);
                    if (index >= 0 && !used.contains(index)) {
                        used.add(index);
                    }
                }
            }
            used.sort(Integer::compareTo);
            List<LegendEntry> entries = new ArrayList<>();
            for (int index : used) {
                if (index < 0 || index >= palette.size()) {
                    continue;
                }
                BlockState state = palette.get(index);
                ResourceLocation blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock());
                String id = blockId == null ? "unknown" : blockId.toString();
                entries.add(new LegendEntry(WorldEditMetaTemplateUtil.encodeIndex(index), id));
            }
            return entries;
        }

        public void appendLegend(CommandSourceStack source) {
            for (LegendEntry entry : legendEntries()) {
                source.sendSuccess(() -> Component.literal("legend " + entry.token() + "=" + entry.blockId()), false);
            }
        }
    }
}
