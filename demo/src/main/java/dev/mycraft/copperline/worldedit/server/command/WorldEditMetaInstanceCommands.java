package dev.mycraft.copperline.worldedit.server.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import dev.mycraft.copperline.worldedit.server.meta.WorldEditStructureInstancesSavedData;
import dev.mycraft.copperline.worldedit.server.meta.WorldEditStructureInstancesSavedData.InstanceData;
import dev.mycraft.copperline.worldedit.server.meta.WorldEditStructureInstancesSavedData.InstanceRecord;
import dev.mycraft.copperline.worldedit.server.command.WorldEditCommandOutput.Format;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public final class WorldEditMetaInstanceCommands {
    private static final int DEFAULT_RADIUS = 64;

    private WorldEditMetaInstanceCommands() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> register(LiteralArgumentBuilder<CommandSourceStack> meta) {
        LiteralArgumentBuilder<CommandSourceStack> instance = Commands.literal("instance");
        instance.then(buildNear());
        instance.then(buildShow());
        instance.then(buildEntities());
        meta.then(instance);
        return meta;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildNear() {
        LiteralArgumentBuilder<CommandSourceStack> near = Commands.literal("near")
                .executes(context -> listNear(context.getSource(), DEFAULT_RADIUS, Format.TEXT));
        near.then(Commands.literal("--radius")
                .then(Commands.argument("blocks", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 512))
                        .executes(context -> listNear(context.getSource(),
                                com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "blocks"),
                                Format.TEXT))
                        .then(Commands.literal("--format")
                                .then(Commands.argument("format", StringArgumentType.word())
                                        .executes(context -> listNear(context.getSource(),
                                                com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "blocks"),
                                                WorldEditCommandOutput.parseFormat(context)))))));
        near.then(Commands.literal("--format")
                .then(Commands.argument("format", StringArgumentType.word())
                        .executes(context -> listNear(context.getSource(), DEFAULT_RADIUS,
                                WorldEditCommandOutput.parseFormat(context)))));
        return near;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildShow() {
        RequiredArgumentBuilder<CommandSourceStack, String> id =
                Commands.argument("id", StringArgumentType.word())
                        .executes(context -> showInstance(context.getSource(),
                                StringArgumentType.getString(context, "id"),
                                Format.TEXT))
                        .then(Commands.literal("--format")
                                .then(Commands.argument("format", StringArgumentType.word())
                                        .executes(context -> showInstance(context.getSource(),
                                                StringArgumentType.getString(context, "id"),
                                                WorldEditCommandOutput.parseFormat(context)))));
        return Commands.literal("show").then(id);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildEntities() {
        RequiredArgumentBuilder<CommandSourceStack, String> id =
                Commands.argument("id", StringArgumentType.word())
                        .executes(context -> listEntities(context.getSource(),
                                StringArgumentType.getString(context, "id"),
                                Format.TEXT))
                        .then(Commands.literal("--format")
                                .then(Commands.argument("format", StringArgumentType.word())
                                        .executes(context -> listEntities(context.getSource(),
                                                StringArgumentType.getString(context, "id"),
                                                WorldEditCommandOutput.parseFormat(context)))));
        return Commands.literal("entities").then(id);
    }

    private static int listNear(CommandSourceStack source, int radius, Format format) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.literal("Player required."));
            return 0;
        }
        List<InstanceRecord> records = WorldEditStructureInstancesSavedData.get(source.getServer())
                .listNear(player.serverLevel(), player.blockPosition(), radius);
        if (format == Format.JSON) {
            JsonObject root = new JsonObject();
            root.addProperty("schemaVersion", 1);
            root.addProperty("count", records.size());
            JsonArray array = new JsonArray();
            for (InstanceRecord record : records) {
                array.add(instanceSummaryJson(record.id(), record.data()));
            }
            root.add("instances", array);
            WorldEditCommandOutput.sendJson(source, root);
            return records.size();
        }

        source.sendSuccess(() -> Component.literal("count=" + records.size()), false);
        for (InstanceRecord record : records) {
            InstanceData data = record.data();
            source.sendSuccess(() -> Component.literal(formatInstanceSummary(record.id(), data)), false);
        }
        return records.size();
    }

    private static int showInstance(CommandSourceStack source, String rawId, Format format) {
        UUID id = parseUuidOrWarn(source, rawId);
        if (id == null) {
            return 0;
        }
        var optional = WorldEditStructureInstancesSavedData.get(source.getServer()).find(id);
        if (optional.isEmpty()) {
            source.sendFailure(Component.literal("Instance not found: " + rawId));
            return 0;
        }
        InstanceRecord record = optional.get();
        InstanceData data = record.data();
        if (format == Format.JSON) {
            JsonObject root = new JsonObject();
            root.addProperty("schemaVersion", 1);
            root.add("instance", instanceDetailJson(record.id(), data));
            WorldEditCommandOutput.sendJson(source, root);
            return 1;
        }
        source.sendSuccess(() -> Component.literal("instance=" + record.id()), false);
        source.sendSuccess(() -> Component.literal("template=" + data.templateId()), false);
        source.sendSuccess(() -> Component.literal("dimension=" + data.dimension()), false);
        source.sendSuccess(() -> Component.literal("origin=" + formatPos(data.originX(), data.originY(), data.originZ())), false);
        source.sendSuccess(() -> Component.literal("size=" + formatPos(data.sizeX(), data.sizeY(), data.sizeZ())), false);
        source.sendSuccess(() -> Component.literal("rotation=" + data.rotation()), false);
        source.sendSuccess(() -> Component.literal("mirror=" + data.mirror()), false);
        source.sendSuccess(() -> Component.literal("entities=" + data.entities().size()), false);
        return 1;
    }

    private static int listEntities(CommandSourceStack source, String rawId, Format format) {
        UUID id = parseUuidOrWarn(source, rawId);
        if (id == null) {
            return 0;
        }
        var optional = WorldEditStructureInstancesSavedData.get(source.getServer()).find(id);
        if (optional.isEmpty()) {
            source.sendFailure(Component.literal("Instance not found: " + rawId));
            return 0;
        }
        InstanceData data = optional.get().data();
        if (format == Format.JSON) {
            JsonObject root = new JsonObject();
            root.addProperty("schemaVersion", 1);
            root.addProperty("instanceId", id.toString());
            JsonArray entities = new JsonArray();
            for (String entityId : data.entities()) {
                entities.add(entityId);
            }
            root.add("entities", entities);
            root.addProperty("count", data.entities().size());
            WorldEditCommandOutput.sendJson(source, root);
            return data.entities().size();
        }
        source.sendSuccess(() -> Component.literal("entities=" + data.entities().size()), false);
        for (String entityId : data.entities()) {
            source.sendSuccess(() -> Component.literal("entity=" + entityId), false);
        }
        return data.entities().size();
    }

    private static UUID parseUuidOrWarn(CommandSourceStack source, String raw) {
        if (raw == null || raw.isBlank()) {
            source.sendFailure(Component.literal("Instance id required."));
            return null;
        }
        try {
            return UUID.fromString(raw.trim().toLowerCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            source.sendFailure(Component.literal("Invalid instance id: " + raw));
            return null;
        }
    }

    private static String formatPos(int x, int y, int z) {
        return x + "," + y + "," + z;
    }

    private static String formatInstanceSummary(UUID id, InstanceData data) {
        BlockPos max = new BlockPos(
                data.originX() + Math.max(0, data.sizeX() - 1),
                data.originY() + Math.max(0, data.sizeY() - 1),
                data.originZ() + Math.max(0, data.sizeZ() - 1));
        return "instance=" + id
                + " template=" + data.templateId()
                + " origin=" + formatPos(data.originX(), data.originY(), data.originZ())
                + " max=" + formatPos(max.getX(), max.getY(), max.getZ())
                + " dimension=" + data.dimension();
    }

    private static JsonObject instanceSummaryJson(UUID id, InstanceData data) {
        JsonObject json = new JsonObject();
        json.addProperty("id", id.toString());
        json.addProperty("templateId", data.templateId());
        json.addProperty("dimension", data.dimension());
        json.add("origin", posJson(data.originX(), data.originY(), data.originZ()));
        json.add("max", posJson(
                data.originX() + Math.max(0, data.sizeX() - 1),
                data.originY() + Math.max(0, data.sizeY() - 1),
                data.originZ() + Math.max(0, data.sizeZ() - 1)));
        return json;
    }

    private static JsonObject instanceDetailJson(UUID id, InstanceData data) {
        JsonObject json = new JsonObject();
        json.addProperty("id", id.toString());
        json.addProperty("templateId", data.templateId());
        json.addProperty("dimension", data.dimension());
        json.add("origin", posJson(data.originX(), data.originY(), data.originZ()));
        json.add("size", posJson(data.sizeX(), data.sizeY(), data.sizeZ()));
        json.addProperty("rotation", data.rotation());
        json.addProperty("mirror", data.mirror());
        json.addProperty("createdAt", data.createdAt());
        JsonArray entities = new JsonArray();
        for (String entityId : data.entities()) {
            entities.add(entityId);
        }
        json.add("entities", entities);
        return json;
    }

    private static JsonObject posJson(int x, int y, int z) {
        JsonObject json = new JsonObject();
        json.addProperty("x", x);
        json.addProperty("y", y);
        json.addProperty("z", z);
        return json;
    }
}
