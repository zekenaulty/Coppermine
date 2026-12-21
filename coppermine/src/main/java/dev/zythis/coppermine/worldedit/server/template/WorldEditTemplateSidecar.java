package dev.zythis.coppermine.worldedit.server.template;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.zythis.coppermine.worldedit.common.WorldEditConstants;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

/** Metadata written beside each saved template: size, grid alignment, jigsaw connectors and most used blocks. */
public final class WorldEditTemplateSidecar {
    private static final int SCHEMA_VERSION = 1;
    private static final int DEFAULT_TOP_BLOCKS = 20;
    private static final Gson GSON = new GsonBuilder()
            .disableHtmlEscaping()
            .setPrettyPrinting()
            .create();

    private WorldEditTemplateSidecar() {
    }

    /** {@code <world>/generated/coppermine/metadata/templates/<namespace>/<path>.json}. */
    public static Path generatedSidecarPath(Path generatedDir, ResourceLocation templateId) {
        return generatedDir.resolve(WorldEditConstants.MODID).resolve("metadata").resolve("templates")
                .resolve(templateId.getNamespace()).resolve(templateId.getPath() + ".json");
    }

    public static void write(Path path, ResourceLocation templateId, String category, BlockPos pivot,
                             TemplateBlocks blocks) throws IOException {
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(templateId, "templateId");
        Objects.requireNonNull(category, "category");
        Objects.requireNonNull(pivot, "pivot");
        Objects.requireNonNull(blocks, "blocks");

        int sizeX = blocks.size().getX();
        int sizeY = blocks.size().getY();
        int sizeZ = blocks.size().getZ();
        Anchor anchor = new Anchor("corner", "min", 16,
                new GridAligned(sizeX % 16 == 0, sizeY % 16 == 0, sizeZ % 16 == 0));
        List<Connector> connectors = WorldEditTemplates.connectors(blocks).stream()
                .map(c -> new Connector(c.pos().getX(), c.pos().getY(), c.pos().getZ(), c.name(), c.target(),
                        c.pool(), c.front().getSerializedName(), c.top().getSerializedName(), c.finalState(), c.joint()))
                .toList();

        SidecarData data = new SidecarData(
                SCHEMA_VERSION,
                templateId.toString(),
                category,
                new Size(sizeX, sizeY, sizeZ),
                new Size(sizeX, sizeY, sizeZ),
                anchor,
                List.of(),
                1,
                new Pivot(pivot.getX(), pivot.getY(), pivot.getZ()),
                connectors,
                topBlocks(blockCounts(blocks), DEFAULT_TOP_BLOCKS),
                Map.of(),
                new Protection(List.of(), List.of()));

        Files.createDirectories(path.getParent());
        Files.writeString(path, GSON.toJson(data) + "\n", StandardCharsets.UTF_8);
    }

    public static Map<String, Integer> blockCounts(TemplateBlocks blocks) {
        Map<String, Integer> counts = new HashMap<>();
        for (TemplateBlocks.Entry entry : blocks.blocks()) {
            counts.merge(BuiltInRegistries.BLOCK.getKey(entry.blockState(blocks.palette()).getBlock()).toString(),
                    1, Integer::sum);
        }
        return counts;
    }

    private record SidecarData(
            int schemaVersion,
            String templateId,
            String category,
            Size size,
            Size slice,
            Anchor anchor,
            List<String> tags,
            int weight,
            Pivot pivot,
            List<Connector> connectors,
            List<BlockCount> topBlocks,
            Map<String, Object> constraints,
            Protection protection) {
    }

    private record Size(int x, int y, int z) {
    }

    private record Anchor(String mode, String corner, int gridSize, GridAligned gridAligned) {
    }

    private record GridAligned(boolean x, boolean y, boolean z) {
    }

    private record Pivot(int x, int y, int z) {
    }

    /** A jigsaw: template-local position, its connection names and the facing of its front and top. */
    private record Connector(int x, int y, int z, String name, String target, String pool, String front, String top,
                             String finalState, String joint) {
    }

    private record BlockCount(String id, int count) {
    }

    private record Protection(List<Object> protectedRegions, List<Object> allowRegions) {
    }

    private static List<BlockCount> topBlocks(Map<String, Integer> counts, int limit) {
        List<Map.Entry<String, Integer>> entries = new ArrayList<>(counts.entrySet());
        entries.sort(Map.Entry.<String, Integer>comparingByValue().reversed()
                .thenComparing(Map.Entry.comparingByKey()));
        int count = Math.min(limit, entries.size());
        List<BlockCount> top = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            Map.Entry<String, Integer> entry = entries.get(i);
            top.add(new BlockCount(entry.getKey(), entry.getValue()));
        }
        return top;
    }
}
