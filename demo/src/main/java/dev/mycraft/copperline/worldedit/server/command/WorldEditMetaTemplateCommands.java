package dev.mycraft.copperline.worldedit.server.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonNull;
import dev.mycraft.copperline.worldedit.server.command.WorldEditMetaTemplateUtil.TemplateInfo;
import dev.mycraft.copperline.worldedit.server.template.TemplateBlocks;
import dev.mycraft.copperline.worldedit.server.template.WorldEditTemplates;
import dev.mycraft.copperline.worldedit.server.command.WorldEditMetaTemplateUtil.TemplateSlice;
import dev.mycraft.copperline.worldedit.server.command.WorldEditCommandOutput.Format;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceKeyArgument;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

public final class WorldEditMetaTemplateCommands {
    private static final int DEFAULT_TOP_BLOCKS = 10;
    private static final Gson GSON = new GsonBuilder()
            .disableHtmlEscaping()
            .create();

    private WorldEditMetaTemplateCommands() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> register(LiteralArgumentBuilder<CommandSourceStack> meta) {
        LiteralArgumentBuilder<CommandSourceStack> template = Commands.literal("template");
        template.then(buildTemplateList());
        template.then(buildTemplateShow());
        template.then(buildTemplateConnectors());
        template.then(buildTemplateBlocks());
        template.then(buildTemplateAscii());
        meta.then(template);
        return meta;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildTemplateList() {
        return Commands.literal("list")
                .executes(context -> listTemplates(context.getSource(), Format.TEXT))
                .then(Commands.literal("--format")
                        .then(Commands.argument("format", StringArgumentType.word())
                                .executes(context -> listTemplates(context.getSource(),
                                        WorldEditCommandOutput.parseFormat(context)))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildTemplateShow() {
        RequiredArgumentBuilder<CommandSourceStack, ResourceKey<Structure>> id =
                Commands.argument("id", ResourceKeyArgument.key(Registries.STRUCTURE))
                        .suggests(WorldEditMetaTemplateCommands::suggestTemplateIds)
                        .executes(context -> showTemplate(context.getSource(), getTemplateId(context), Format.TEXT))
                        .then(Commands.literal("--format")
                                .then(Commands.argument("format", StringArgumentType.word())
                                        .executes(context -> showTemplate(context.getSource(),
                                                getTemplateId(context),
                                                WorldEditCommandOutput.parseFormat(context)))));
        return Commands.literal("show").then(id);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildTemplateBlocks() {
        RequiredArgumentBuilder<CommandSourceStack, ResourceKey<Structure>> id =
                Commands.argument("id", ResourceKeyArgument.key(Registries.STRUCTURE))
                        .suggests(WorldEditMetaTemplateCommands::suggestTemplateIds);

        id.executes(context -> showTemplateBlocks(context.getSource(), getTemplateId(context), DEFAULT_TOP_BLOCKS, Format.TEXT));
        id.then(Commands.literal("--top")
                .then(Commands.argument("count", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 100))
                        .executes(context -> showTemplateBlocks(context.getSource(),
                                getTemplateId(context),
                                com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "count"),
                                Format.TEXT))
                        .then(Commands.literal("--format")
                                .then(Commands.argument("format", StringArgumentType.word())
                                        .executes(context -> showTemplateBlocks(context.getSource(),
                                                getTemplateId(context),
                                                com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "count"),
                                                WorldEditCommandOutput.parseFormat(context)))))));
        id.then(Commands.literal("--format")
                .then(Commands.argument("format", StringArgumentType.word())
                        .executes(context -> showTemplateBlocks(context.getSource(),
                                getTemplateId(context),
                                DEFAULT_TOP_BLOCKS,
                                WorldEditCommandOutput.parseFormat(context)))));
        return Commands.literal("blocks").then(id);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildTemplateConnectors() {
        RequiredArgumentBuilder<CommandSourceStack, ResourceKey<Structure>> id =
                Commands.argument("id", ResourceKeyArgument.key(Registries.STRUCTURE))
                        .suggests(WorldEditMetaTemplateCommands::suggestTemplateIds)
                        .executes(context -> showTemplateConnectors(context.getSource(), getTemplateId(context), Format.TEXT))
                        .then(Commands.literal("--format")
                                .then(Commands.argument("format", StringArgumentType.word())
                                        .executes(context -> showTemplateConnectors(context.getSource(),
                                                getTemplateId(context),
                                                WorldEditCommandOutput.parseFormat(context)))));
        return Commands.literal("connectors").then(id);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildTemplateAscii() {
        RequiredArgumentBuilder<CommandSourceStack, ResourceKey<Structure>> id =
                Commands.argument("id", ResourceKeyArgument.key(Registries.STRUCTURE))
                        .suggests(WorldEditMetaTemplateCommands::suggestTemplateIds);

        id.then(Commands.literal("--axis")
                .then(Commands.argument("axis", com.mojang.brigadier.arguments.StringArgumentType.word())
                        .then(Commands.literal("--level")
                                .then(Commands.argument("level", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0))
                                        .executes(context -> showTemplateAscii(context.getSource(),
                                                getTemplateId(context),
                                                com.mojang.brigadier.arguments.StringArgumentType.getString(context, "axis"),
                                                com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "level"),
                                                Format.TEXT))
                                        .then(Commands.literal("--format")
                                                .then(Commands.argument("format", StringArgumentType.word())
                                                        .executes(context -> showTemplateAscii(context.getSource(),
                                                                getTemplateId(context),
                                                                com.mojang.brigadier.arguments.StringArgumentType.getString(context, "axis"),
                                                                com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "level"),
                                                                WorldEditCommandOutput.parseFormat(context)))))))));
        return Commands.literal("ascii").then(id);
    }

    private static int listTemplates(CommandSourceStack source, Format format) {
        StructureTemplateManager manager = source.getLevel().getStructureManager();
        List<ResourceLocation> templates = manager.listTemplates()
                .sorted(Comparator.comparing(ResourceLocation::toString))
                .toList();

        if (format == Format.JSON) {
            JsonObject root = new JsonObject();
            root.addProperty("schemaVersion", 1);
            root.addProperty("count", templates.size());
            JsonArray list = new JsonArray();
            for (ResourceLocation id : templates) {
                JsonObject entry = new JsonObject();
                entry.addProperty("id", id.toString());
                entry.addProperty("category", WorldEditMetaTemplateUtil.extractCategory(id));
                entry.addProperty("name", WorldEditMetaTemplateUtil.extractName(id));
                list.add(entry);
            }
            root.add("templates", list);
            WorldEditCommandOutput.sendJson(source, root);
            return templates.size();
        }

        source.sendSuccess(() -> Component.literal("count=" + templates.size()), false);
        for (ResourceLocation id : templates) {
            String category = WorldEditMetaTemplateUtil.extractCategory(id);
            String name = WorldEditMetaTemplateUtil.extractName(id);
            source.sendSuccess(() -> Component.literal("template=" + id
                    + " category=" + category
                    + " name=" + name), false);
        }
        return templates.size();
    }

    private static int showTemplate(CommandSourceStack source, ResourceLocation parsedId, Format format) {
        ServerLevel level = source.getLevel();
        StructureTemplateManager manager = level.getStructureManager();
        ResourceLocation id = WorldEditMetaTemplateUtil.resolveTemplateId(manager, parsedId);
        Optional<StructureTemplate> optional = manager.get(id);
        if (optional.isEmpty()) {
            source.sendFailure(Component.literal("Template not found: " + id));
            return 0;
        }

        TemplateInfo info = WorldEditMetaTemplateUtil.readTemplateInfo(level, optional.get());
        if (info == null) {
            source.sendFailure(Component.literal("Failed to read template info: " + id));
            return 0;
        }

        if (format == Format.JSON) {
            JsonObject root = new JsonObject();
            root.addProperty("schemaVersion", 1);
            JsonObject template = new JsonObject();
            template.addProperty("id", id.toString());
            template.add("size", sizeJson(info.sizeX(), info.sizeY(), info.sizeZ()));
            template.addProperty("blocksTotal", info.totalBlocks());
            template.addProperty("paletteSize", info.paletteSize());
            template.addProperty("category", WorldEditMetaTemplateUtil.extractCategory(id));
            template.addProperty("name", WorldEditMetaTemplateUtil.extractName(id));
            Optional<JsonObject> sidecar = WorldEditMetaTemplateUtil.loadSidecarJson(source, id);
            if (sidecar.isPresent()) {
                template.add("sidecar", sidecar.get());
            } else {
                template.add("sidecar", JsonNull.INSTANCE);
            }
            root.add("template", template);
            WorldEditCommandOutput.sendJson(source, root);
            return 1;
        }

        source.sendSuccess(() -> Component.literal("template=" + id), false);
        source.sendSuccess(() -> Component.literal("size=" + info.sizeX() + "," + info.sizeY() + "," + info.sizeZ()), false);
        source.sendSuccess(() -> Component.literal("blocks_total=" + info.totalBlocks()), false);
        source.sendSuccess(() -> Component.literal("palette_size=" + info.paletteSize()), false);
        source.sendSuccess(() -> Component.literal("category=" + WorldEditMetaTemplateUtil.extractCategory(id)), false);
        source.sendSuccess(() -> Component.literal("name=" + WorldEditMetaTemplateUtil.extractName(id)), false);
        Optional<JsonObject> sidecar = WorldEditMetaTemplateUtil.loadSidecarJson(source, id);
        if (sidecar.isPresent()) {
            JsonObject json = sidecar.get();
            source.sendSuccess(() -> Component.literal("sidecar=present"), false);
            JsonArray tags = json.getAsJsonArray("tags");
            if (tags != null) {
                source.sendSuccess(() -> Component.literal("tags=" + WorldEditMetaTemplateUtil.joinArray(tags)), false);
            }
            if (json.has("weight")) {
                source.sendSuccess(() -> Component.literal("weight=" + json.get("weight").getAsInt()), false);
            }
            JsonObject pivot = json.getAsJsonObject("pivot");
            if (pivot != null) {
                source.sendSuccess(() -> Component.literal("pivot="
                        + pivot.get("x").getAsInt() + ","
                        + pivot.get("y").getAsInt() + ","
                        + pivot.get("z").getAsInt()), false);
            }
            JsonArray connectors = json.getAsJsonArray("connectors");
            if (connectors != null) {
                source.sendSuccess(() -> Component.literal("connectors=" + connectors.size()), false);
            }
        } else {
            source.sendSuccess(() -> Component.literal("sidecar=missing"), false);
        }
        return 1;
    }

    /** Read live from the template's jigsaw blocks, so vanilla and unsaved-sidecar templates report too. */
    private static int showTemplateConnectors(CommandSourceStack source, ResourceLocation parsedId, Format format) {
        StructureTemplateManager manager = source.getLevel().getStructureManager();
        ResourceLocation id = WorldEditMetaTemplateUtil.resolveTemplateId(manager, parsedId);
        Optional<StructureTemplate> template = manager.get(id);
        if (template.isEmpty()) {
            source.sendFailure(Component.literal("Template not found: " + id));
            return 0;
        }
        List<WorldEditTemplates.Connector> connectors = WorldEditTemplates.connectors(
                TemplateBlocks.read(source.getLevel(), template.get()));
        boolean villageReady = connectors.stream()
                .anyMatch(c -> c.name().equals("minecraft:building_entrance") && c.horizontal());

        if (format == Format.JSON) {
            JsonObject root = new JsonObject();
            root.addProperty("schemaVersion", 1);
            root.addProperty("templateId", id.toString());
            root.addProperty("count", connectors.size());
            root.addProperty("villageBuildingReady", villageReady);
            JsonArray output = new JsonArray();
            for (WorldEditTemplates.Connector connector : connectors) {
                JsonObject entry = new JsonObject();
                entry.addProperty("x", connector.pos().getX());
                entry.addProperty("y", connector.pos().getY());
                entry.addProperty("z", connector.pos().getZ());
                entry.addProperty("name", connector.name());
                entry.addProperty("target", connector.target());
                entry.addProperty("pool", connector.pool());
                entry.addProperty("front", connector.front().getSerializedName());
                entry.addProperty("top", connector.top().getSerializedName());
                entry.addProperty("finalState", connector.finalState());
                entry.addProperty("joint", connector.joint());
                output.add(entry);
            }
            root.add("connectors", output);
            WorldEditCommandOutput.sendJson(source, root);
            return 1;
        }

        source.sendSuccess(() -> Component.literal("template=" + id), false);
        source.sendSuccess(() -> Component.literal("connectors=" + connectors.size()), false);
        for (int i = 0; i < connectors.size(); i++) {
            WorldEditTemplates.Connector c = connectors.get(i);
            String line = "connector[" + i + "] at " + c.pos().getX() + " " + c.pos().getY() + " " + c.pos().getZ()
                    + " front=" + c.front().getSerializedName() + " name=" + c.name() + " target=" + c.target()
                    + " pool=" + c.pool();
            source.sendSuccess(() -> Component.literal(line), false);
        }
        source.sendSuccess(() -> Component.literal("village_building_ready=" + villageReady
                + (villageReady ? "" : " (needs a horizontal minecraft:building_entrance jigsaw)")), false);
        return 1;
    }

    private static int showTemplateAscii(
            CommandSourceStack source,
            ResourceLocation parsedId,
            String axis,
            int levelIndex,
            Format format) {
        String normalizedAxis = axis == null ? "" : axis.trim().toLowerCase(Locale.ROOT);
        if (!"xz".equals(normalizedAxis)) {
            source.sendFailure(Component.literal("Only axis xz is supported for now."));
            return 0;
        }

        ServerLevel level = source.getLevel();
        StructureTemplateManager manager = level.getStructureManager();
        ResourceLocation id = WorldEditMetaTemplateUtil.resolveTemplateId(manager, parsedId);
        Optional<StructureTemplate> optional = manager.get(id);
        if (optional.isEmpty()) {
            source.sendFailure(Component.literal("Template not found: " + id));
            return 0;
        }

        TemplateSlice slice = WorldEditMetaTemplateUtil.readTemplateSlice(level, optional.get(), levelIndex);
        if (slice == null) {
            source.sendFailure(Component.literal("Invalid slice. Level must be within template bounds."));
            return 0;
        }

        if (format == Format.JSON) {
            JsonObject root = new JsonObject();
            root.addProperty("schemaVersion", 1);
            root.addProperty("templateId", id.toString());
            root.addProperty("axis", "xz");
            root.addProperty("level", levelIndex);
            root.add("size", sizeJson(slice.sizeX(), slice.sizeZ()));
            root.addProperty("tokenWidth", 2);
            root.addProperty("emptyToken", slice.emptyToken());
            root.addProperty("airIndex", slice.airIndex());
            JsonArray rows = new JsonArray();
            for (int z = 0; z < slice.sizeZ(); z++) {
                StringBuilder row = new StringBuilder();
                for (int x = 0; x < slice.sizeX(); x++) {
                    int index = slice.stateIndexAt(x, z);
                    String token = index < 0 ? slice.emptyToken() : WorldEditMetaTemplateUtil.encodeIndex(index);
                    row.append(token);
                    if (x < slice.sizeX() - 1) {
                        row.append(' ');
                    }
                }
                JsonObject rowJson = new JsonObject();
                rowJson.addProperty("z", z);
                rowJson.addProperty("data", row.toString());
                rows.add(rowJson);
            }
            root.add("rows", rows);
            JsonArray legend = new JsonArray();
            for (TemplateSlice.LegendEntry entry : slice.legendEntries()) {
                JsonObject entryJson = new JsonObject();
                entryJson.addProperty("token", entry.token());
                entryJson.addProperty("blockId", entry.blockId());
                legend.add(entryJson);
            }
            root.add("legend", legend);
            WorldEditCommandOutput.sendJson(source, root);
            return 1;
        }

        source.sendSuccess(() -> Component.literal("template=" + id), false);
        source.sendSuccess(() -> Component.literal("axis=xz"), false);
        source.sendSuccess(() -> Component.literal("level=" + levelIndex), false);
        source.sendSuccess(() -> Component.literal("size=" + slice.sizeX() + "," + slice.sizeZ()), false);
        source.sendSuccess(() -> Component.literal("token_width=2"), false);
        source.sendSuccess(() -> Component.literal("empty_token=" + slice.emptyToken()), false);
        source.sendSuccess(() -> Component.literal("air_index=" + slice.airIndex()), false);

        for (int z = 0; z < slice.sizeZ(); z++) {
            StringBuilder row = new StringBuilder();
            for (int x = 0; x < slice.sizeX(); x++) {
                int index = slice.stateIndexAt(x, z);
                String token = index < 0 ? slice.emptyToken() : WorldEditMetaTemplateUtil.encodeIndex(index);
                row.append(token);
                if (x < slice.sizeX() - 1) {
                    row.append(' ');
                }
            }
            int rowIndex = z;
            String line = row.toString();
            source.sendSuccess(() -> Component.literal("row z=" + rowIndex + " data=" + line), false);
        }

        slice.appendLegend(source);
        return 1;
    }

    private static int showTemplateBlocks(CommandSourceStack source, ResourceLocation parsedId, int topCount, Format format) {
        ServerLevel level = source.getLevel();
        StructureTemplateManager manager = level.getStructureManager();
        ResourceLocation id = WorldEditMetaTemplateUtil.resolveTemplateId(manager, parsedId);
        Optional<StructureTemplate> optional = manager.get(id);
        if (optional.isEmpty()) {
            source.sendFailure(Component.literal("Template not found: " + id));
            return 0;
        }

        TemplateInfo info = WorldEditMetaTemplateUtil.readTemplateInfo(level, optional.get());
        if (info == null) {
            source.sendFailure(Component.literal("Failed to read template info: " + id));
            return 0;
        }

        List<Map.Entry<String, Integer>> blocks = new ArrayList<>(info.blockCounts().entrySet());
        blocks.sort(Map.Entry.<String, Integer>comparingByValue().reversed());

        int count = Math.min(topCount, blocks.size());
        if (format == Format.JSON) {
            JsonObject root = new JsonObject();
            root.addProperty("schemaVersion", 1);
            root.addProperty("templateId", id.toString());
            root.addProperty("blocksTotal", info.totalBlocks());
            root.addProperty("topCount", count);
            JsonArray list = new JsonArray();
            for (int i = 0; i < count; i++) {
                Map.Entry<String, Integer> entry = blocks.get(i);
                JsonObject block = new JsonObject();
                block.addProperty("id", entry.getKey());
                block.addProperty("count", entry.getValue());
                list.add(block);
            }
            root.add("blocks", list);
            WorldEditCommandOutput.sendJson(source, root);
            return count;
        }

        source.sendSuccess(() -> Component.literal("template=" + id), false);
        source.sendSuccess(() -> Component.literal("blocks_total=" + info.totalBlocks()), false);
        for (int i = 0; i < count; i++) {
            Map.Entry<String, Integer> entry = blocks.get(i);
            source.sendSuccess(() -> Component.literal("block=" + entry.getKey()
                    + " count=" + entry.getValue()), false);
        }
        return 1;
    }

    private static CompletableFuture<Suggestions> suggestTemplateIds(
            CommandContext<CommandSourceStack> context,
            SuggestionsBuilder builder) {
        StructureTemplateManager manager = context.getSource().getLevel().getStructureManager();
        return SharedSuggestionProvider.suggestResource(manager.listTemplates(), builder);
    }

    private static ResourceLocation getTemplateId(CommandContext<CommandSourceStack> context) {
        ResourceKey<?> key = context.getArgument("id", ResourceKey.class);
        return key.location();
    }

    private static JsonObject sizeJson(int x, int y, int z) {
        JsonObject json = new JsonObject();
        json.addProperty("x", x);
        json.addProperty("y", y);
        json.addProperty("z", z);
        return json;
    }

    private static JsonObject sizeJson(int x, int z) {
        JsonObject json = new JsonObject();
        json.addProperty("x", x);
        json.addProperty("z", z);
        return json;
    }
}
