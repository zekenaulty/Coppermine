package dev.zythis.coppermine.worldedit.server.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.zythis.coppermine.worldedit.server.WorldEditServerState;
import dev.zythis.coppermine.worldedit.server.clipboard.ClipboardData;
import dev.zythis.coppermine.worldedit.server.clipboard.WorldEditClipboardOps;
import dev.zythis.coppermine.worldedit.server.clipboard.PivotMode;
import dev.zythis.coppermine.worldedit.server.pattern.BlockMask;
import dev.zythis.coppermine.worldedit.server.pattern.BlockPattern;
import dev.zythis.coppermine.worldedit.server.preview.WorldEditPreviewManager;
import dev.zythis.coppermine.worldedit.server.undo.EditOperation;

import java.util.EnumSet;

import javax.annotation.Nullable;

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
        root.then(buildCut());
        root.then(buildPivot());
        root.then(buildPaste());
        return root;
    }

    /** {@code copy [--mask <mask>]}. */
    private static LiteralArgumentBuilder<CommandSourceStack> buildCopy() {
        return Commands.literal("copy")
                .executes(context -> copySelection(context.getSource(), null))
                .then(Commands.literal("--mask")
                        .then(Commands.argument("mask", TokenStringArgumentType.token())
                                .executes(context -> copySelection(context.getSource(),
                                        TokenStringArgumentType.getString(context, "mask")))));
    }

    /** {@code cut [--mask <mask>] [leave pattern]}: a copy, then the copied blocks are replaced with the pattern. */
    private static LiteralArgumentBuilder<CommandSourceStack> buildCut() {
        return Commands.literal("cut")
                .executes(context -> cutSelection(context.getSource(), null, null))
                .then(Commands.literal("--mask")
                        .then(Commands.argument("mask", TokenStringArgumentType.token())
                                .executes(context -> cutSelection(context.getSource(),
                                        TokenStringArgumentType.getString(context, "mask"), null))
                                .then(Commands.argument("leave", TokenStringArgumentType.token())
                                        .executes(context -> cutSelection(context.getSource(),
                                                TokenStringArgumentType.getString(context, "mask"),
                                                TokenStringArgumentType.getString(context, "leave"))))))
                .then(Commands.argument("leave", TokenStringArgumentType.token())
                        .executes(context -> cutSelection(context.getSource(), null,
                                TokenStringArgumentType.getString(context, "leave"))));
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

        pasteOptions(paste, EnumSet.allOf(PasteFlag.class), PasteOptions.DEFAULT);
        return paste;
    }

    private enum PasteFlag {
        PREVIEW,
        SKIP_AIR,
        MASK,
        AT
    }

    /** The flags on one path through the paste tree, and which argument holds the exact position. */
    private record PasteOptions(boolean preview, boolean skipAir, boolean masked, PasteTarget target, @Nullable String pos) {
        static final PasteOptions DEFAULT = new PasteOptions(false, false, false, PasteTarget.HERE, null);

        PasteOptions with(PasteFlag flag) {
            return switch (flag) {
                case PREVIEW -> new PasteOptions(true, skipAir, masked, target, pos);
                case SKIP_AIR -> new PasteOptions(preview, true, masked, target, pos);
                case MASK -> new PasteOptions(preview, skipAir, true, target, pos);
                case AT -> this;
            };
        }

        PasteOptions at(PasteTarget where, @Nullable String argument) {
            return new PasteOptions(preview, skipAir, masked, where, argument);
        }
    }

    /**
     * Each remaining flag can follow once, in any order: {@code --preview}, {@code --skipAir}, {@code --mask <mask>}
     * and {@code --at here|look|<x y z>|pos <x y z>}. Every node runs with the flags on its own path.
     */
    private static void pasteOptions(ArgumentBuilder<CommandSourceStack, ?> node, EnumSet<PasteFlag> remaining,
            PasteOptions options) {
        node.executes(context -> paste(context, options));
        for (PasteFlag flag : remaining) {
            EnumSet<PasteFlag> rest = EnumSet.copyOf(remaining);
            rest.remove(flag);
            // A builder is built when it is added, so each child is finished before then().
            switch (flag) {
                case PREVIEW -> {
                    LiteralArgumentBuilder<CommandSourceStack> preview = Commands.literal("--preview");
                    pasteOptions(preview, rest, options.with(flag));
                    node.then(preview);
                }
                case SKIP_AIR -> {
                    LiteralArgumentBuilder<CommandSourceStack> skipAir = Commands.literal("--skipAir");
                    pasteOptions(skipAir, rest, options.with(flag));
                    node.then(skipAir);
                }
                case MASK -> {
                    RequiredArgumentBuilder<CommandSourceStack, String> mask =
                            Commands.argument("mask", TokenStringArgumentType.token());
                    pasteOptions(mask, rest, options.with(flag));
                    node.then(Commands.literal("--mask").then(mask));
                }
                case AT -> {
                    LiteralArgumentBuilder<CommandSourceStack> at = Commands.literal("--at");
                    LiteralArgumentBuilder<CommandSourceStack> here = Commands.literal("here");
                    pasteOptions(here, rest, options.at(PasteTarget.HERE, null));
                    at.then(here);
                    LiteralArgumentBuilder<CommandSourceStack> look = Commands.literal("look");
                    pasteOptions(look, rest, options.at(PasteTarget.LOOK, null));
                    at.then(look);
                    // Named apart from the "pos" literal below: brigadier merges sibling nodes that share a name.
                    RequiredArgumentBuilder<CommandSourceStack, net.minecraft.commands.arguments.coordinates.Coordinates> xyz =
                            Commands.argument("xyz", BlockPosArgument.blockPos());
                    pasteOptions(xyz, rest, options.at(PasteTarget.POS, "xyz"));
                    at.then(xyz);
                    RequiredArgumentBuilder<CommandSourceStack, net.minecraft.commands.arguments.coordinates.Coordinates> pos =
                            Commands.argument("pos", BlockPosArgument.blockPos());
                    pasteOptions(pos, rest, options.at(PasteTarget.POS, "pos"));
                    at.then(Commands.literal("pos").then(pos));
                    node.then(at);
                }
            }
        }
    }

    private static int paste(CommandContext<CommandSourceStack> context, PasteOptions options) throws CommandSyntaxException {
        BlockPos pos = options.target() == PasteTarget.POS ? BlockPosArgument.getLoadedBlockPos(context, options.pos()) : null;
        String mask = options.masked() ? TokenStringArgumentType.getString(context, "mask") : null;
        return options.preview()
                ? previewClipboard(context.getSource(), options.target(), pos, options.skipAir(), mask)
                : pasteClipboard(context.getSource(), options.target(), pos, options.skipAir(), mask);
    }

    private static int copySelection(CommandSourceStack source, @Nullable String maskText) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        var selection = WorldEditCommandUtil.getSelectionOrWarn(source, player);
        if (selection == null) {
            return 0;
        }
        BlockMask mask = maskText == null ? BlockMask.ANY : WorldEditCommandUtil.parseMaskOrWarn(source, maskText);
        if (mask == null) {
            return 0;
        }

        PivotMode mode = WorldEditServerState.getPivotMode(player.getUUID());
        BlockPos pivotOffset = resolvePivotOffset(source, player, selection.getMin(), selection.getMax(), mode);
        if (pivotOffset == null) {
            return 0;
        }

        ClipboardData clipboard = WorldEditClipboardOps.copy(source.getLevel(), selection, pivotOffset, mask);
        WorldEditServerState.setClipboard(player.getUUID(), clipboard);

        BlockPos offset = clipboard.getPivotOffset();
        source.sendSuccess(() -> Component.literal("Copied " + clipboard.getBlockCount()
                + " blocks" + matched(clipboard, maskText) + ". Pivot offset: " + formatPos(offset) + "."), false);
        return 1;
    }

    /**
     * Copies the selection, then replaces what was copied with the leave pattern, air by default. With a mask only
     * matching blocks are copied and replaced. One undo puts the blocks and their contents back.
     */
    private static int cutSelection(CommandSourceStack source, @Nullable String maskText, @Nullable String leaveText)
            throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        var selection = WorldEditCommandUtil.getSelectionOrWarn(source, player);
        if (selection == null) {
            return 0;
        }
        BlockMask mask = maskText == null ? BlockMask.ANY : WorldEditCommandUtil.parseMaskOrWarn(source, maskText);
        if (mask == null) {
            return 0;
        }
        BlockPattern leave = WorldEditCommandUtil.parsePatternOrWarn(source, leaveText == null ? "air" : leaveText);
        if (leave == null) {
            return 0;
        }
        BlockPos pivotOffset = resolvePivotOffset(source, player, selection.getMin(), selection.getMax(),
                WorldEditServerState.getPivotMode(player.getUUID()));
        if (pivotOffset == null) {
            return 0;
        }

        ClipboardData clipboard = WorldEditClipboardOps.copy(source.getLevel(), selection, pivotOffset, mask);
        EditOperation operation = WorldEditClipboardOps.cut(source.getLevel(), selection, mask, leave,
                source.getLevel().getRandom());
        WorldEditServerState.setClipboard(player.getUUID(), clipboard);
        WorldEditCommandUtil.recordEdit(player, operation);

        // A position cleared and then refilled is one replaced block.
        long changed = operation.changes().stream().map(change -> change.pos()).distinct().count();
        BlockPos offset = clipboard.getPivotOffset();
        source.sendSuccess(() -> Component.literal("Cut " + clipboard.getBlockCount() + " blocks"
                + matched(clipboard, maskText) + " to the clipboard and replaced " + changed
                + ". Pivot offset: " + formatPos(offset) + "."), false);
        return 1;
    }

    private static String matched(ClipboardData clipboard, @Nullable String maskText) {
        if (maskText == null) {
            return "";
        }
        long solid = clipboard.getBlocks().stream().filter(block -> !block.state().isAir()).count();
        return " (" + solid + " matched " + maskText + ")";
    }

    /** The clipboard as a paste writes it, or null after a warning when the mask is bad or nothing is left. */
    private static ClipboardData filtered(CommandSourceStack source, ClipboardData clipboard, boolean skipAir,
            @Nullable String maskText) {
        BlockMask mask = null;
        if (maskText != null) {
            mask = WorldEditCommandUtil.parseMaskOrWarn(source, maskText);
            if (mask == null) {
                return null;
            }
        }
        ClipboardData pasted = WorldEditClipboardOps.filter(clipboard, skipAir, mask);
        if (pasted.getBlockCount() == 0) {
            source.sendFailure(Component.literal("Nothing in the clipboard is left to paste"
                    + (skipAir ? " once air is skipped" : "") + (maskText != null ? " that matches " + maskText : "") + "."));
            return null;
        }
        return pasted;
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

    private static int pasteClipboard(CommandSourceStack source, PasteTarget target, BlockPos pos, boolean skipAir,
            @Nullable String maskText) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ClipboardData stored = WorldEditServerState.getClipboard(player.getUUID());
        if (stored == null) {
            source.sendFailure(Component.literal("Clipboard is empty. Use /worldedit copy first."));
            return 0;
        }
        ClipboardData clipboard = filtered(source, stored, skipAir, maskText);
        if (clipboard == null) {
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

    private static int previewClipboard(CommandSourceStack source, PasteTarget target, BlockPos pos, boolean skipAir,
            @Nullable String maskText) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ClipboardData stored = WorldEditServerState.getClipboard(player.getUUID());
        if (stored == null) {
            source.sendFailure(Component.literal("Clipboard is empty. Use /worldedit copy first."));
            return 0;
        }
        ClipboardData clipboard = filtered(source, stored, skipAir, maskText);
        if (clipboard == null) {
            return 0;
        }

        BlockPos targetPos = resolvePasteTarget(source, player, target, pos);
        if (targetPos == null) {
            return 0;
        }
        targetPos = applyAnchorOffset(target, clipboard, targetPos);

        BlockMask mask = maskText == null ? null : WorldEditCommandUtil.parseMaskOrWarn(source, maskText);
        if (!WorldEditPreviewManager.startPreview(player, clipboard, targetPos, null,
                turned -> WorldEditClipboardOps.filter(turned, skipAir, mask))) {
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
