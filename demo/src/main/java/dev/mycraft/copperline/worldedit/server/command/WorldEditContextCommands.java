package dev.mycraft.copperline.worldedit.server.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.mycraft.copperline.worldedit.common.selection.SelectionState;
import dev.mycraft.copperline.worldedit.server.command.WorldEditCommandOutput.Format;
import dev.mycraft.copperline.worldedit.server.WorldEditServerState;
import dev.mycraft.copperline.worldedit.server.clipboard.ClipboardData;
import dev.mycraft.copperline.worldedit.server.clipboard.PreviewPaste;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import com.google.gson.JsonObject;
import com.google.gson.JsonNull;

public final class WorldEditContextCommands {
    private WorldEditContextCommands() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> register(LiteralArgumentBuilder<CommandSourceStack> root) {
        LiteralArgumentBuilder<CommandSourceStack> ctx = Commands.literal("ctx");
        ctx.then(Commands.literal("selection")
                .executes(context -> describeSelection(context.getSource(), Format.TEXT))
                .then(Commands.literal("--format")
                        .then(Commands.argument("format", StringArgumentType.word())
                                .executes(context -> describeSelection(context.getSource(),
                                        WorldEditCommandOutput.parseFormat(context))))));
        ctx.then(Commands.literal("playerpos")
                .executes(context -> describePlayerPos(context.getSource(), Format.TEXT))
                .then(Commands.literal("--format")
                        .then(Commands.argument("format", StringArgumentType.word())
                                .executes(context -> describePlayerPos(context.getSource(),
                                        WorldEditCommandOutput.parseFormat(context))))));
        ctx.then(Commands.literal("clipboard")
                .executes(context -> describeClipboard(context.getSource(), Format.TEXT))
                .then(Commands.literal("--format")
                        .then(Commands.argument("format", StringArgumentType.word())
                                .executes(context -> describeClipboard(context.getSource(),
                                        WorldEditCommandOutput.parseFormat(context))))));
        ctx.then(Commands.literal("active-template")
                .executes(context -> describeActiveTemplate(context.getSource(), Format.TEXT))
                .then(Commands.literal("--format")
                        .then(Commands.argument("format", StringArgumentType.word())
                                .executes(context -> describeActiveTemplate(context.getSource(),
                                        WorldEditCommandOutput.parseFormat(context))))));
        ctx.then(buildOrigin());
        root.then(ctx);
        return root;
    }

    private static int describeSelection(CommandSourceStack source, Format format) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.literal("Player required."));
            return 0;
        }
        SelectionState selection = WorldEditServerState.getSelections().get(player.getUUID());
        if (format == Format.JSON) {
            JsonObject root = new JsonObject();
            root.addProperty("schemaVersion", 1);
            if (selection == null || !selection.isComplete()) {
                root.add("selection", JsonNull.INSTANCE);
            } else {
                JsonObject selectionJson = new JsonObject();
                BlockPos min = selection.getMin();
                BlockPos max = selection.getMax();
                int sizeX = max.getX() - min.getX() + 1;
                int sizeY = max.getY() - min.getY() + 1;
                int sizeZ = max.getZ() - min.getZ() + 1;
                selectionJson.addProperty("mode", selection.getMode().name().toLowerCase());
                selectionJson.addProperty("complete", true);
                selectionJson.add("min", posJson(min));
                selectionJson.add("max", posJson(max));
                selectionJson.add("size", sizeJson(sizeX, sizeY, sizeZ));
                root.add("selection", selectionJson);
            }
            WorldEditCommandOutput.sendJson(source, root);
            return 1;
        }

        if (selection == null || !selection.isComplete()) {
            source.sendSuccess(() -> Component.literal("selection=none"), false);
            return 1;
        }

        BlockPos min = selection.getMin();
        BlockPos max = selection.getMax();
        int sizeX = max.getX() - min.getX() + 1;
        int sizeY = max.getY() - min.getY() + 1;
        int sizeZ = max.getZ() - min.getZ() + 1;

        source.sendSuccess(() -> Component.literal("mode=" + selection.getMode().name().toLowerCase()), false);
        source.sendSuccess(() -> Component.literal("min=" + formatPos(min)), false);
        source.sendSuccess(() -> Component.literal("max=" + formatPos(max)), false);
        source.sendSuccess(() -> Component.literal("size=" + sizeX + "," + sizeY + "," + sizeZ), false);
        return 1;
    }

    private static int describePlayerPos(CommandSourceStack source, Format format) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.literal("Player required."));
            return 0;
        }
        BlockPos pos = player.blockPosition();
        ResourceKey<Level> dimKey = player.level().dimension();
        if (format == Format.JSON) {
            JsonObject root = new JsonObject();
            root.addProperty("schemaVersion", 1);
            root.add("pos", posJson(pos));
            root.addProperty("dimension", dimKey.toString());
            WorldEditCommandOutput.sendJson(source, root);
            return 1;
        }
        source.sendSuccess(() -> Component.literal("pos=" + formatPos(pos)), false);
        source.sendSuccess(() -> Component.literal("dimension=" + dimKey.toString()), false);
        return 1;
    }

    private static int describeClipboard(CommandSourceStack source, Format format) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.literal("Player required."));
            return 0;
        }
        ClipboardData clipboard = WorldEditServerState.getClipboard(player.getUUID());
        if (format == Format.JSON) {
            JsonObject root = new JsonObject();
            root.addProperty("schemaVersion", 1);
            if (clipboard == null) {
                JsonObject clip = new JsonObject();
                clip.addProperty("empty", true);
                root.add("clipboard", clip);
            } else {
                BlockPos max = clipboard.getMaxOffset();
                JsonObject clip = new JsonObject();
                clip.addProperty("empty", false);
                clip.add("size", sizeJson(max.getX() + 1, max.getY() + 1, max.getZ() + 1));
                clip.addProperty("blocks", clipboard.getBlockCount());
                clip.add("pivot", posJson(clipboard.getPivotOffset()));
                root.add("clipboard", clip);
            }
            WorldEditCommandOutput.sendJson(source, root);
            return 1;
        }

        if (clipboard == null) {
            source.sendSuccess(() -> Component.literal("clipboard=empty"), false);
            return 1;
        }

        BlockPos max = clipboard.getMaxOffset();
        int sizeX = max.getX() + 1;
        int sizeY = max.getY() + 1;
        int sizeZ = max.getZ() + 1;

        source.sendSuccess(() -> Component.literal("clipboard_size=" + sizeX + "," + sizeY + "," + sizeZ), false);
        source.sendSuccess(() -> Component.literal("clipboard_blocks=" + clipboard.getBlockCount()), false);
        source.sendSuccess(() -> Component.literal("clipboard_pivot=" + formatPos(clipboard.getPivotOffset())), false);
        return 1;
    }

    private static int describeActiveTemplate(CommandSourceStack source, Format format) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.literal("Player required."));
            return 0;
        }
        PreviewPaste preview = WorldEditServerState.getPreview(player.getUUID());
        if (format == Format.JSON) {
            JsonObject root = new JsonObject();
            root.addProperty("schemaVersion", 1);
            if (preview == null || preview.templateId() == null) {
                root.add("activeTemplate", JsonNull.INSTANCE);
            } else {
                BlockPos max = preview.clipboard().getMaxOffset();
                JsonObject active = new JsonObject();
                active.addProperty("id", preview.templateId().toString());
                active.add("previewTarget", posJson(preview.targetPos()));
                active.add("previewSize", sizeJson(max.getX() + 1, max.getY() + 1, max.getZ() + 1));
                root.add("activeTemplate", active);
            }
            WorldEditCommandOutput.sendJson(source, root);
            return 1;
        }

        if (preview == null || preview.templateId() == null) {
            source.sendSuccess(() -> Component.literal("active_template=none"), false);
            return 1;
        }

        BlockPos max = preview.clipboard().getMaxOffset();
        int sizeX = max.getX() + 1;
        int sizeY = max.getY() + 1;
        int sizeZ = max.getZ() + 1;

        source.sendSuccess(() -> Component.literal("active_template=" + preview.templateId()), false);
        source.sendSuccess(() -> Component.literal("preview_target=" + formatPos(preview.targetPos())), false);
        source.sendSuccess(() -> Component.literal("preview_size=" + sizeX + "," + sizeY + "," + sizeZ), false);
        return 1;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildOrigin() {
        LiteralArgumentBuilder<CommandSourceStack> origin = Commands.literal("origin")
                .executes(context -> showOrigin(context.getSource(), Format.TEXT));
        origin.then(Commands.literal("show")
                .executes(context -> showOrigin(context.getSource(), Format.TEXT))
                .then(Commands.literal("--format")
                        .then(Commands.argument("format", StringArgumentType.word())
                                .executes(context -> showOrigin(context.getSource(),
                                        WorldEditCommandOutput.parseFormat(context))))));
        origin.then(Commands.literal("clear")
                .executes(context -> clearOrigin(context.getSource())));
        origin.then(Commands.literal("set")
                .then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .executes(context -> setOrigin(context.getSource(),
                                BlockPosArgument.getLoadedBlockPos(context, "pos")))));
        return origin;
    }

    private static int showOrigin(CommandSourceStack source, Format format) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.literal("Player required."));
            return 0;
        }
        BlockPos origin = WorldEditServerState.getBuildOrigin(player.getUUID());
        if (format == Format.JSON) {
            JsonObject root = new JsonObject();
            root.addProperty("schemaVersion", 1);
            if (origin == null) {
                root.add("origin", JsonNull.INSTANCE);
            } else {
                root.add("origin", posJson(origin));
            }
            WorldEditCommandOutput.sendJson(source, root);
            return 1;
        }

        if (origin == null) {
            source.sendSuccess(() -> Component.literal("origin=none"), false);
            return 1;
        }
        source.sendSuccess(() -> Component.literal("origin=" + formatPos(origin)), false);
        return 1;
    }

    private static int setOrigin(CommandSourceStack source, BlockPos pos) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.literal("Player required."));
            return 0;
        }
        WorldEditServerState.setBuildOrigin(player.getUUID(), pos);
        source.sendSuccess(() -> Component.literal("Origin set to " + formatPos(pos) + "."), false);
        return 1;
    }

    private static int clearOrigin(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.literal("Player required."));
            return 0;
        }
        WorldEditServerState.setBuildOrigin(player.getUUID(), null);
        source.sendSuccess(() -> Component.literal("Origin cleared."), false);
        return 1;
    }

    private static String formatPos(BlockPos pos) {
        return pos.getX() + "," + pos.getY() + "," + pos.getZ();
    }

    private static JsonObject posJson(BlockPos pos) {
        JsonObject json = new JsonObject();
        json.addProperty("x", pos.getX());
        json.addProperty("y", pos.getY());
        json.addProperty("z", pos.getZ());
        return json;
    }

    private static JsonObject sizeJson(int x, int y, int z) {
        JsonObject json = new JsonObject();
        json.addProperty("x", x);
        json.addProperty("y", y);
        json.addProperty("z", z);
        return json;
    }
}
