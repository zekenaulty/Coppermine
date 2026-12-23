package dev.zythis.coppermine.worldedit.server.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.zythis.coppermine.worldedit.common.network.WorldEditNetwork;
import dev.zythis.coppermine.worldedit.server.WorldEditServerState;
import dev.zythis.coppermine.worldedit.server.clipboard.ClipboardData;
import dev.zythis.coppermine.worldedit.server.clipboard.WorldEditClipboardTransforms;
import dev.zythis.coppermine.worldedit.server.clipboard.WorldEditClipboardTransforms.MirrorPlane;
import dev.zythis.coppermine.worldedit.server.clipboard.PreviewPaste;
import dev.zythis.coppermine.worldedit.server.preview.WorldEditPreviewManager;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public final class WorldEditTransformCommands {
    private WorldEditTransformCommands() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> register(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(buildRotate());
        root.then(buildMirror());
        return root;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildRotate() {
        LiteralArgumentBuilder<CommandSourceStack> rotate = Commands.literal("rotate");
        RequiredArgumentBuilder<CommandSourceStack, Integer> yaw = Commands.argument("yaw90", IntegerArgumentType.integer())
                .executes(context -> rotateClipboard(context.getSource(),
                        IntegerArgumentType.getInteger(context, "yaw90"), 0, 0));
        RequiredArgumentBuilder<CommandSourceStack, Integer> pitch = Commands.argument("pitch90", IntegerArgumentType.integer())
                .executes(context -> rotateClipboard(context.getSource(),
                        IntegerArgumentType.getInteger(context, "yaw90"),
                        IntegerArgumentType.getInteger(context, "pitch90"), 0));
        RequiredArgumentBuilder<CommandSourceStack, Integer> roll = Commands.argument("roll90", IntegerArgumentType.integer())
                .executes(context -> rotateClipboard(context.getSource(),
                        IntegerArgumentType.getInteger(context, "yaw90"),
                        IntegerArgumentType.getInteger(context, "pitch90"),
                        IntegerArgumentType.getInteger(context, "roll90")));
        pitch.then(roll);
        yaw.then(pitch);
        rotate.then(yaw);
        return rotate;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildMirror() {
        return Commands.literal("mirror")
                .then(Commands.argument("plane", StringArgumentType.word())
                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                new String[] { "xy", "xz", "yz" }, builder))
                        .executes(context -> mirrorClipboard(context.getSource(),
                                StringArgumentType.getString(context, "plane"))));
    }

    private static int rotateClipboard(CommandSourceStack source, int yaw90, int pitch90, int roll90)
            throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ClipboardData clipboard = WorldEditServerState.getClipboard(player.getUUID());
        if (clipboard == null) {
            source.sendFailure(Component.literal("Clipboard is empty. Use /worldedit copy first."));
            return 0;
        }

        ClipboardData rotated = clipboard;
        if (yaw90 != 0) {
            rotated = WorldEditClipboardTransforms.rotate(rotated, Direction.Axis.Y, yaw90);
        }
        if (pitch90 != 0) {
            rotated = WorldEditClipboardTransforms.rotate(rotated, Direction.Axis.X, pitch90);
        }
        if (roll90 != 0) {
            rotated = WorldEditClipboardTransforms.rotate(rotated, Direction.Axis.Z, roll90);
        }

        WorldEditServerState.setClipboard(player.getUUID(), rotated);
        updatePreview(player, rotated);

        source.sendSuccess(() -> Component.literal("Clipboard rotated."), false);
        return 1;
    }

    private static int mirrorClipboard(CommandSourceStack source, String planeText) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ClipboardData clipboard = WorldEditServerState.getClipboard(player.getUUID());
        if (clipboard == null) {
            source.sendFailure(Component.literal("Clipboard is empty. Use /worldedit copy first."));
            return 0;
        }

        MirrorPlane plane = parsePlane(planeText);
        if (plane == null) {
            source.sendFailure(Component.literal("Unknown mirror plane: " + planeText + ". Use xy, xz, or yz."));
            return 0;
        }

        ClipboardData mirrored = WorldEditClipboardTransforms.mirror(clipboard, plane);
        WorldEditServerState.setClipboard(player.getUUID(), mirrored);
        updatePreview(player, mirrored);

        source.sendSuccess(() -> Component.literal("Clipboard mirrored across " + plane.name().toLowerCase() + "."), false);
        return 1;
    }

    private static MirrorPlane parsePlane(String planeText) {
        if (planeText == null) {
            return null;
        }
        return switch (planeText.trim().toLowerCase()) {
            case "xy" -> MirrorPlane.XY;
            case "xz" -> MirrorPlane.XZ;
            case "yz" -> MirrorPlane.YZ;
            default -> null;
        };
    }

    private static void updatePreview(ServerPlayer player, ClipboardData clipboard) {
        PreviewPaste preview = WorldEditServerState.getPreview(player.getUUID());
        if (preview == null) {
            return;
        }

        // The preview shows the transformed clipboard through the paste's own --skipAir and --mask.
        ClipboardData shown = preview.filter().apply(clipboard);
        PreviewPaste updated = new PreviewPaste(shown, preview.targetPos(), preview.templateId(), preview.filter());
        WorldEditServerState.setPreview(player.getUUID(), updated);
        WorldEditNetwork.sendPastePreview(player, WorldEditPreviewManager.buildPreviewPayload(preview.targetPos(), shown));
    }
}
