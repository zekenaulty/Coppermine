package dev.mycraft.copperline.worldedit.server.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.mycraft.copperline.worldedit.server.WorldEditServerState;
import dev.mycraft.copperline.worldedit.server.clipboard.ClipboardData;
import dev.mycraft.copperline.worldedit.server.clipboard.WorldEditClipboardOps;
import dev.mycraft.copperline.worldedit.server.clipboard.PivotMode;
import dev.mycraft.copperline.worldedit.server.preview.WorldEditPreviewManager;
import dev.mycraft.copperline.worldedit.server.undo.EditOperation;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

public final class WorldEditClipboardCommands {
    private WorldEditClipboardCommands() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> register(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(buildCopy());
        root.then(buildPivot());
        root.then(buildPaste());
        return root;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildCopy() {
        return Commands.literal("copy")
                .executes(context -> copySelection(context.getSource()));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildPivot() {
        LiteralArgumentBuilder<CommandSourceStack> pivot = Commands.literal("pivot");
        LiteralArgumentBuilder<CommandSourceStack> set = Commands.literal("set");
        RequiredArgumentBuilder<CommandSourceStack, String> mode =
                Commands.argument("mode", StringArgumentType.word())
                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                new String[] { "selection_min", "selection_center", "player", "look", "target_block" },
                                builder))
                        .executes(context -> setPivotMode(context.getSource(),
                                StringArgumentType.getString(context, "mode")));
        set.then(mode);
        pivot.then(set);
        return pivot;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildPaste() {
        LiteralArgumentBuilder<CommandSourceStack> paste = Commands.literal("paste");

        paste.then(Commands.literal("confirm")
                .executes(context -> confirmPreview(context.getSource())));
        paste.then(Commands.literal("cancel")
                .executes(context -> cancelPreview(context.getSource())));

        LiteralArgumentBuilder<CommandSourceStack> preview = Commands.literal("--preview")
                .executes(context -> previewClipboard(context.getSource(), PasteTarget.HERE, null));
        preview.then(buildAtPreview());
        paste.then(preview);

        paste.executes(context -> pasteClipboard(context.getSource(), PasteTarget.HERE, null));
        paste.then(buildAtPaste());

        return paste;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildAtPreview() {
        LiteralArgumentBuilder<CommandSourceStack> at = Commands.literal("--at");
        at.then(Commands.literal("here")
                .executes(context -> previewClipboard(context.getSource(), PasteTarget.HERE, null)));
        at.then(Commands.literal("look")
                .executes(context -> previewClipboard(context.getSource(), PasteTarget.LOOK, null)));
        // Named apart from the "pos" literal below: brigadier merges sibling nodes that share a name.
        at.then(Commands.argument("xyz", BlockPosArgument.blockPos())
                .executes(context -> previewClipboard(context.getSource(), PasteTarget.POS,
                        BlockPosArgument.getLoadedBlockPos(context, "xyz"))));
        at.then(Commands.literal("pos")
                .then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .executes(context -> previewClipboard(context.getSource(), PasteTarget.POS,
                                BlockPosArgument.getLoadedBlockPos(context, "pos")))));
        return at;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildAtPaste() {
        LiteralArgumentBuilder<CommandSourceStack> at = Commands.literal("--at");
        at.then(Commands.literal("here")
                .executes(context -> pasteClipboard(context.getSource(), PasteTarget.HERE, null)));
        at.then(Commands.literal("look")
                .executes(context -> pasteClipboard(context.getSource(), PasteTarget.LOOK, null)));
        // Named apart from the "pos" literal below: brigadier merges sibling nodes that share a name.
        at.then(Commands.argument("xyz", BlockPosArgument.blockPos())
                .executes(context -> pasteClipboard(context.getSource(), PasteTarget.POS,
                        BlockPosArgument.getLoadedBlockPos(context, "xyz"))));
        at.then(Commands.literal("pos")
                .then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .executes(context -> pasteClipboard(context.getSource(), PasteTarget.POS,
                                BlockPosArgument.getLoadedBlockPos(context, "pos")))));
        return at;
    }

    private static int copySelection(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        var selection = WorldEditCommandUtil.getSelectionOrWarn(source, player);
        if (selection == null) {
            return 0;
        }

        PivotMode mode = WorldEditServerState.getPivotMode(player.getUUID());
        BlockPos pivotOffset = resolvePivotOffset(source, player, selection.getMin(), selection.getMax(), mode);
        if (pivotOffset == null) {
            return 0;
        }

        ClipboardData clipboard = WorldEditClipboardOps.copy(source.getLevel(), selection, pivotOffset);
        WorldEditServerState.setClipboard(player.getUUID(), clipboard);

        BlockPos offset = clipboard.getPivotOffset();
        source.sendSuccess(() -> Component.literal("Copied " + clipboard.getBlockCount()
                + " blocks. Pivot offset: " + formatPos(offset) + "."), false);
        return 1;
    }

    private static int setPivotMode(CommandSourceStack source, String rawMode) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        PivotMode mode = PivotMode.fromToken(rawMode);
        if (mode == null) {
            source.sendFailure(Component.literal("Unknown pivot mode: " + rawMode));
            return 0;
        }

        WorldEditServerState.setPivotMode(player.getUUID(), mode);

        ClipboardData clipboard = WorldEditServerState.getClipboard(player.getUUID());
        if (clipboard != null) {
            BlockPos selectionMin = clipboard.getOrigin();
            BlockPos selectionMax = selectionMin.offset(clipboard.getMaxOffset());
            BlockPos pivotOffset = resolvePivotOffset(source, player, selectionMin, selectionMax, mode);
            if (pivotOffset == null) {
                return 0;
            }
            clipboard.setPivotOffset(pivotOffset);
            source.sendSuccess(() -> Component.literal("Clipboard pivot set to " + mode.primaryToken()
                    + " (" + formatPos(pivotOffset) + ")."), false);
            return 1;
        }

        source.sendSuccess(() -> Component.literal("Pivot mode set to " + mode.primaryToken() + " for next copy."), false);
        return 1;
    }

    private static int pasteClipboard(CommandSourceStack source, PasteTarget target, BlockPos pos) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ClipboardData clipboard = WorldEditServerState.getClipboard(player.getUUID());
        if (clipboard == null) {
            source.sendFailure(Component.literal("Clipboard is empty. Use /worldedit copy first."));
            return 0;
        }

        BlockPos targetPos = resolvePasteTarget(source, player, target, pos);
        if (targetPos == null) {
            return 0;
        }
        targetPos = applyAnchorOffset(target, clipboard, targetPos);

        EditOperation operation = WorldEditClipboardOps.paste(source.getLevel(), clipboard, targetPos);
        long changed = operation.size();
        WorldEditCommandUtil.recordEdit(player, operation);
        source.sendSuccess(() -> Component.literal("Pasted " + changed + " blocks."), false);
        return changed > 0 ? 1 : 0;
    }

    private static int previewClipboard(CommandSourceStack source, PasteTarget target, BlockPos pos) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ClipboardData clipboard = WorldEditServerState.getClipboard(player.getUUID());
        if (clipboard == null) {
            source.sendFailure(Component.literal("Clipboard is empty. Use /worldedit copy first."));
            return 0;
        }

        BlockPos targetPos = resolvePasteTarget(source, player, target, pos);
        if (targetPos == null) {
            return 0;
        }
        targetPos = applyAnchorOffset(target, clipboard, targetPos);

        if (!WorldEditPreviewManager.startPreview(player, clipboard, targetPos)) {
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Preview ready. Use /worldedit paste confirm or /worldedit paste cancel."), false);
        return 1;
    }

    private static int confirmPreview(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        EditOperation operation = WorldEditPreviewManager.confirmPreview(player, player.serverLevel());
        if (operation == null) {
            source.sendFailure(Component.literal("No active preview. Use /worldedit paste --preview first."));
            return 0;
        }
        long changed = operation.size();
        source.sendSuccess(() -> Component.literal("Preview confirmed. Pasted " + changed + " blocks."), false);
        return changed > 0 ? 1 : 0;
    }

    private static int cancelPreview(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if (!WorldEditPreviewManager.cancelPreview(player)) {
            source.sendFailure(Component.literal("No active preview to cancel."));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Preview canceled."), false);
        return 1;
    }

    private static BlockPos resolvePasteTarget(
            CommandSourceStack source,
            ServerPlayer player,
            PasteTarget target,
            BlockPos pos) {
        return switch (target) {
            case HERE -> WorldEditCommandUtil.resolveTargetPos(player, null);
            case LOOK -> {
                BlockPos looked = getLookedBlock(player);
                if (looked == null) {
                    source.sendFailure(Component.literal("No block in sight."));
                    yield null;
                }
                yield looked;
            }
            case POS -> pos;
        };
    }

    private static BlockPos applyAnchorOffset(PasteTarget target, ClipboardData clipboard, BlockPos targetPos) {
        if (target == PasteTarget.POS || clipboard == null || targetPos == null) {
            return targetPos;
        }

        BlockPos maxOffset = clipboard.getMaxOffset();
        BlockPos pivotOffset = clipboard.getPivotOffset();
        int xSign = pivotOffset.getX() * 2 <= maxOffset.getX() ? 1 : -1;
        int zSign = pivotOffset.getZ() * 2 <= maxOffset.getZ() ? 1 : -1;
        return targetPos.offset(xSign, 0, zSign);
    }

    private static BlockPos resolvePivotOffset(
            CommandSourceStack source,
            ServerPlayer player,
            BlockPos selectionMin,
            BlockPos selectionMax,
            PivotMode mode) {
        BlockPos pivotWorld;
        switch (mode) {
            case SELECTION_MIN -> pivotWorld = selectionMin;
            case SELECTION_CENTER -> pivotWorld = selectionCenter(selectionMin, selectionMax);
            case PLAYER -> pivotWorld = player.blockPosition();
            case LOOK, TARGET_BLOCK -> {
                pivotWorld = getLookedBlock(player);
                if (pivotWorld == null) {
                    source.sendFailure(Component.literal("No block in sight for pivot."));
                    return null;
                }
            }
            default -> {
                source.sendFailure(Component.literal("Unsupported pivot mode: " + mode.primaryToken()));
                return null;
            }
        }

        BlockPos offset = pivotWorld.subtract(selectionMin);
        if (!isWithinBounds(offset, selectionMax.subtract(selectionMin))) {
            source.sendSuccess(() -> Component.literal("Pivot is outside selection bounds."), false);
        }
        return offset;
    }

    private static BlockPos selectionCenter(BlockPos min, BlockPos max) {
        int centerX = (int) Math.floorDiv((long) min.getX() + (long) max.getX(), 2L);
        int centerY = (int) Math.floorDiv((long) min.getY() + (long) max.getY(), 2L);
        int centerZ = (int) Math.floorDiv((long) min.getZ() + (long) max.getZ(), 2L);
        return new BlockPos(centerX, centerY, centerZ);
    }

    private static boolean isWithinBounds(BlockPos offset, BlockPos maxOffset) {
        return offset.getX() >= 0 && offset.getY() >= 0 && offset.getZ() >= 0
                && offset.getX() <= maxOffset.getX()
                && offset.getY() <= maxOffset.getY()
                && offset.getZ() <= maxOffset.getZ();
    }

    private static BlockPos getLookedBlock(ServerPlayer player) {
        HitResult hit = player.pick(64.0D, 1.0F, false);
        if (hit.getType() != HitResult.Type.BLOCK) {
            return null;
        }
        return ((BlockHitResult) hit).getBlockPos();
    }

    private static String formatPos(BlockPos pos) {
        return pos.getX() + " " + pos.getY() + " " + pos.getZ();
    }

    private enum PasteTarget {
        HERE,
        LOOK,
        POS
    }
}
