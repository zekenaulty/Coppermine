package dev.mycraft.copperline.worldedit.server.command;

import dev.mycraft.copperline.worldedit.server.WorldEditLimits;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.mycraft.copperline.worldedit.common.network.WorldEditNetwork;
import dev.mycraft.copperline.worldedit.server.WorldEditRegionOps;
import dev.mycraft.copperline.worldedit.server.pattern.BlockMask;
import dev.mycraft.copperline.worldedit.server.pattern.BlockPattern;
import dev.mycraft.copperline.worldedit.server.undo.EditOperation;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public final class WorldEditRegionCommands {
    private static final String[] DIRECTIONS = new String[] { "north", "south", "east", "west", "up", "down" };

    private WorldEditRegionCommands() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> register(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(buildSet());
        root.then(buildReplace());
        root.then(buildWalls());
        root.then(buildFaces());
        root.then(buildOutline());
        root.then(buildHollow());
        root.then(buildOverlay());
        root.then(buildStack());
        root.then(buildMove());
        return root;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildSet() {
        LiteralArgumentBuilder<CommandSourceStack> cmd = Commands.literal("set");
        cmd.then(Commands.argument("pattern", TokenStringArgumentType.token())
                .executes(context -> setBlocks(context.getSource(),
                        TokenStringArgumentType.getString(context, "pattern"))));
        return cmd;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildReplace() {
        LiteralArgumentBuilder<CommandSourceStack> cmd = Commands.literal("replace");

        RequiredArgumentBuilder<CommandSourceStack, String> maskArg =
                Commands.argument("mask", TokenStringArgumentType.token());
        RequiredArgumentBuilder<CommandSourceStack, String> patternArg =
                Commands.argument("pattern", TokenStringArgumentType.token());
        patternArg.executes(context -> replaceBlocks(context.getSource(),
                TokenStringArgumentType.getString(context, "mask"),
                TokenStringArgumentType.getString(context, "pattern")));
        maskArg.then(patternArg);
        cmd.then(maskArg);

        RequiredArgumentBuilder<CommandSourceStack, String> patternOnly =
                Commands.argument("pattern", TokenStringArgumentType.token());
        patternOnly.executes(context -> replaceBlocks(context.getSource(), null,
                TokenStringArgumentType.getString(context, "pattern")));
        cmd.then(patternOnly);

        return cmd;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildWalls() {
        LiteralArgumentBuilder<CommandSourceStack> cmd = Commands.literal("walls");
        cmd.then(Commands.argument("pattern", TokenStringArgumentType.token())
                .executes(context -> walls(context.getSource(),
                        TokenStringArgumentType.getString(context, "pattern"))));
        return cmd;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildFaces() {
        LiteralArgumentBuilder<CommandSourceStack> cmd = Commands.literal("faces");
        cmd.then(Commands.argument("pattern", TokenStringArgumentType.token())
                .executes(context -> faces(context.getSource(),
                        TokenStringArgumentType.getString(context, "pattern"))));
        return cmd;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildOutline() {
        LiteralArgumentBuilder<CommandSourceStack> cmd = Commands.literal("outline");
        cmd.then(Commands.argument("pattern", TokenStringArgumentType.token())
                .executes(context -> outline(context.getSource(),
                        TokenStringArgumentType.getString(context, "pattern"))));
        return cmd;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildHollow() {
        LiteralArgumentBuilder<CommandSourceStack> cmd = Commands.literal("hollow");

        RequiredArgumentBuilder<CommandSourceStack, String> patternArg =
                Commands.argument("pattern", TokenStringArgumentType.token());
        patternArg.executes(context -> hollow(context.getSource(),
                TokenStringArgumentType.getString(context, "pattern"), null));

        LiteralArgumentBuilder<CommandSourceStack> airFlag = Commands.literal("--air");
        airFlag.then(Commands.argument("air", TokenStringArgumentType.token())
                .executes(context -> hollow(context.getSource(),
                        TokenStringArgumentType.getString(context, "pattern"),
                        TokenStringArgumentType.getString(context, "air"))));
        patternArg.then(airFlag);

        RequiredArgumentBuilder<CommandSourceStack, String> airArg =
                Commands.argument("air", TokenStringArgumentType.token());
        airArg.executes(context -> hollow(context.getSource(),
                TokenStringArgumentType.getString(context, "pattern"),
                TokenStringArgumentType.getString(context, "air")));
        patternArg.then(airArg);

        cmd.then(patternArg);
        return cmd;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildOverlay() {
        LiteralArgumentBuilder<CommandSourceStack> cmd = Commands.literal("overlay");
        cmd.then(Commands.argument("pattern", TokenStringArgumentType.token())
                .executes(context -> overlay(context.getSource(),
                        TokenStringArgumentType.getString(context, "pattern"))));
        return cmd;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildStack() {
        LiteralArgumentBuilder<CommandSourceStack> cmd = Commands.literal("stack");
        RequiredArgumentBuilder<CommandSourceStack, Integer> countArg =
                Commands.argument("count", IntegerArgumentType.integer(1));
        countArg.executes(context -> stack(context.getSource(),
                IntegerArgumentType.getInteger(context, "count"), null));

        RequiredArgumentBuilder<CommandSourceStack, String> dirArg =
                Commands.argument("dir", StringArgumentType.word())
                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(DIRECTIONS, builder));
        dirArg.executes(context -> stack(context.getSource(),
                IntegerArgumentType.getInteger(context, "count"),
                StringArgumentType.getString(context, "dir")));
        countArg.then(dirArg);
        cmd.then(countArg);
        return cmd;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildMove() {
        LiteralArgumentBuilder<CommandSourceStack> cmd = Commands.literal("move");
        RequiredArgumentBuilder<CommandSourceStack, Integer> distanceArg =
                Commands.argument("distance", IntegerArgumentType.integer(1));
        RequiredArgumentBuilder<CommandSourceStack, String> dirArg =
                Commands.argument("dir", StringArgumentType.word())
                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(DIRECTIONS, builder));
        dirArg.executes(context -> move(context.getSource(),
                IntegerArgumentType.getInteger(context, "distance"),
                StringArgumentType.getString(context, "dir"),
                false));
        dirArg.then(Commands.literal("--leaveAir")
                .executes(context -> move(context.getSource(),
                        IntegerArgumentType.getInteger(context, "distance"),
                        StringArgumentType.getString(context, "dir"),
                        true)));
        distanceArg.then(dirArg);
        cmd.then(distanceArg);
        return cmd;
    }

    private static int setBlocks(CommandSourceStack source, String patternText) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        var selection = WorldEditCommandUtil.getSelectionOrWarn(source, player);
        if (selection == null) {
            return 0;
        }

        BlockPattern pattern = WorldEditCommandUtil.parsePatternOrWarn(source, patternText);
        if (pattern == null) {
            return 0;
        }

        EditOperation operation = WorldEditRegionOps.setBlocks(
                source.getLevel(),
                selection,
                pattern,
                source.getLevel().getRandom());
        long changed = operation.size();
        WorldEditCommandUtil.recordEdit(player, operation);
        source.sendSuccess(() -> Component.literal("Set " + changed + " blocks."), false);
        return changed > 0 ? 1 : 0;
    }

    private static int replaceBlocks(CommandSourceStack source, String maskText, String patternText) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        var selection = WorldEditCommandUtil.getSelectionOrWarn(source, player);
        if (selection == null) {
            return 0;
        }

        BlockMask mask = WorldEditCommandUtil.parseMaskOrWarn(source, maskText);
        if (mask == null) {
            return 0;
        }

        BlockPattern pattern = WorldEditCommandUtil.parsePatternOrWarn(source, patternText);
        if (pattern == null) {
            return 0;
        }

        EditOperation operation = WorldEditRegionOps.replaceBlocks(
                source.getLevel(),
                selection,
                mask,
                pattern,
                source.getLevel().getRandom());
        long changed = operation.size();
        WorldEditCommandUtil.recordEdit(player, operation);
        source.sendSuccess(() -> Component.literal("Replaced " + changed + " blocks."), false);
        return changed > 0 ? 1 : 0;
    }

    private static int walls(CommandSourceStack source, String patternText) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        var selection = WorldEditCommandUtil.getSelectionOrWarn(source, player);
        if (selection == null) {
            return 0;
        }

        BlockPattern pattern = WorldEditCommandUtil.parsePatternOrWarn(source, patternText);
        if (pattern == null) {
            return 0;
        }

        EditOperation operation = WorldEditRegionOps.walls(
                source.getLevel(),
                selection,
                pattern,
                source.getLevel().getRandom());
        long changed = operation.size();
        WorldEditCommandUtil.recordEdit(player, operation);
        source.sendSuccess(() -> Component.literal("Walled " + changed + " blocks."), false);
        return changed > 0 ? 1 : 0;
    }

    private static int faces(CommandSourceStack source, String patternText) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        var selection = WorldEditCommandUtil.getSelectionOrWarn(source, player);
        if (selection == null) {
            return 0;
        }

        BlockPattern pattern = WorldEditCommandUtil.parsePatternOrWarn(source, patternText);
        if (pattern == null) {
            return 0;
        }

        EditOperation operation = WorldEditRegionOps.faces(
                source.getLevel(),
                selection,
                pattern,
                source.getLevel().getRandom());
        long changed = operation.size();
        WorldEditCommandUtil.recordEdit(player, operation);
        source.sendSuccess(() -> Component.literal("Faced " + changed + " blocks."), false);
        return changed > 0 ? 1 : 0;
    }

    private static int outline(CommandSourceStack source, String patternText) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        var selection = WorldEditCommandUtil.getSelectionOrWarn(source, player);
        if (selection == null) {
            return 0;
        }

        BlockPattern pattern = WorldEditCommandUtil.parsePatternOrWarn(source, patternText);
        if (pattern == null) {
            return 0;
        }

        EditOperation operation = WorldEditRegionOps.outline(
                source.getLevel(),
                selection,
                pattern,
                source.getLevel().getRandom());
        long changed = operation.size();
        WorldEditCommandUtil.recordEdit(player, operation);
        source.sendSuccess(() -> Component.literal("Outlined " + changed + " blocks."), false);
        return changed > 0 ? 1 : 0;
    }

    private static int hollow(CommandSourceStack source, String patternText, String airText) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        var selection = WorldEditCommandUtil.getSelectionOrWarn(source, player);
        if (selection == null) {
            return 0;
        }

        BlockPattern pattern = WorldEditCommandUtil.parsePatternOrWarn(source, patternText);
        if (pattern == null) {
            return 0;
        }

        String resolvedAir = WorldEditCommandUtil.normalizeAirPatternText(airText);
        BlockPattern airPattern = WorldEditCommandUtil.parsePatternOrWarn(source, resolvedAir);
        if (airPattern == null) {
            return 0;
        }

        EditOperation operation = WorldEditRegionOps.hollow(
                source.getLevel(),
                selection,
                pattern,
                airPattern,
                source.getLevel().getRandom());
        long changed = operation.size();
        WorldEditCommandUtil.recordEdit(player, operation);
        source.sendSuccess(() -> Component.literal("Hollowed " + changed + " blocks."), false);
        return changed > 0 ? 1 : 0;
    }

    private static int overlay(CommandSourceStack source, String patternText) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        var selection = WorldEditCommandUtil.getSelectionOrWarn(source, player);
        if (selection == null) {
            return 0;
        }

        BlockPattern pattern = WorldEditCommandUtil.parsePatternOrWarn(source, patternText);
        if (pattern == null) {
            return 0;
        }

        EditOperation operation = WorldEditRegionOps.overlay(
                source.getLevel(),
                selection,
                pattern,
                source.getLevel().getRandom());
        long changed = operation.size();
        WorldEditCommandUtil.recordEdit(player, operation);
        source.sendSuccess(() -> Component.literal("Overlayed " + changed + " blocks."), false);
        return changed > 0 ? 1 : 0;
    }

    private static int stack(CommandSourceStack source, int count, String dirText) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        var selection = WorldEditCommandUtil.getSelectionOrWarn(source, player);
        if (selection == null) {
            return 0;
        }

        Direction fallback = player.getDirection();
        Direction direction = WorldEditCommandUtil.parseDirectionOrWarn(source, dirText, fallback);
        if (direction == null) {
            return 0;
        }

        if (!WorldEditLimits.allow(source, WorldEditLimits.volume(selection.getMin(), selection.getMax()) * count, "The stack")) {
            return 0;
        }
        EditOperation operation = WorldEditRegionOps.stack(source.getLevel(), selection, direction, count);
        long changed = operation.size();
        WorldEditCommandUtil.recordEdit(player, operation);
        source.sendSuccess(() -> Component.literal("Stacked " + changed + " blocks."), false);
        return changed > 0 ? 1 : 0;
    }

    private static int move(CommandSourceStack source, int distance, String dirText, boolean leaveAir) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        var selection = WorldEditCommandUtil.getSelectionOrWarn(source, player);
        if (selection == null) {
            return 0;
        }

        Direction direction = WorldEditCommandUtil.parseDirectionOrWarn(source, dirText, null);
        if (direction == null) {
            return 0;
        }

        if (!WorldEditLimits.allow(source, WorldEditLimits.volume(selection.getMin(), selection.getMax()) * 2, "The move")) {
            return 0;
        }
        EditOperation operation = WorldEditRegionOps.move(source.getLevel(), selection, direction, distance, leaveAir);
        long changed = operation.size();
        WorldEditCommandUtil.recordEdit(player, operation);
        BlockPos delta = new BlockPos(
                direction.getStepX() * distance,
                direction.getStepY() * distance,
                direction.getStepZ() * distance);
        selection.offsetActive(delta);
        WorldEditNetwork.sendSelection(player, selection);
        source.sendSuccess(() -> Component.literal("Moved " + changed + " blocks."), false);
        return changed > 0 ? 1 : 0;
    }
}
