package dev.zythis.coppermine.worldedit.server.command;

import dev.zythis.coppermine.worldedit.server.WorldEditLimits;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.zythis.coppermine.worldedit.server.WorldEditShapeOps;
import dev.zythis.coppermine.worldedit.server.pattern.BlockPattern;
import dev.zythis.coppermine.worldedit.server.undo.EditOperation;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public final class WorldEditShapeCommands {
    private static final String[] DIRECTIONS = new String[] { "north", "south", "east", "west", "up", "down" };

    private WorldEditShapeCommands() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> register(LiteralArgumentBuilder<CommandSourceStack> root) {
        LiteralArgumentBuilder<CommandSourceStack> shape = Commands.literal("shape");
        shape.then(buildSphere());
        shape.then(buildEllipsoid());
        shape.then(buildColumnShape("cyl", WorldEditShapeCommands::cylinder));
        shape.then(buildColumnShape("cylinder", WorldEditShapeCommands::cylinder));
        shape.then(buildColumnShape("cone", WorldEditShapeCommands::cone));
        shape.then(buildLine());
        root.then(shape);
        return root;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildSphere() {
        LiteralArgumentBuilder<CommandSourceStack> cmd = Commands.literal("sphere");
        RequiredArgumentBuilder<CommandSourceStack, String> pattern =
                Commands.argument("pattern", TokenStringArgumentType.token());
        RequiredArgumentBuilder<CommandSourceStack, Integer> radius =
                Commands.argument("radius", IntegerArgumentType.integer(1));
        radius.executes(context -> sphere(context.getSource(),
                TokenStringArgumentType.getString(context, "pattern"),
                IntegerArgumentType.getInteger(context, "radius"),
                false,
                null));
        radius.then(Commands.literal("--hollow")
                .executes(context -> sphere(context.getSource(),
                        TokenStringArgumentType.getString(context, "pattern"),
                        IntegerArgumentType.getInteger(context, "radius"),
                        true,
                        null))
                .then(Commands.literal("--at")
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .executes(context -> sphere(context.getSource(),
                                        TokenStringArgumentType.getString(context, "pattern"),
                                        IntegerArgumentType.getInteger(context, "radius"),
                                        true,
                                        BlockPosArgument.getLoadedBlockPos(context, "pos"))))));
        radius.then(Commands.literal("--at")
                .then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .executes(context -> sphere(context.getSource(),
                                TokenStringArgumentType.getString(context, "pattern"),
                                IntegerArgumentType.getInteger(context, "radius"),
                                false,
                                BlockPosArgument.getLoadedBlockPos(context, "pos")))
                        .then(Commands.literal("--hollow")
                                .executes(context -> sphere(context.getSource(),
                                        TokenStringArgumentType.getString(context, "pattern"),
                                        IntegerArgumentType.getInteger(context, "radius"),
                                        true,
                                        BlockPosArgument.getLoadedBlockPos(context, "pos"))))));
        pattern.then(radius);
        cmd.then(pattern);
        return cmd;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildEllipsoid() {
        LiteralArgumentBuilder<CommandSourceStack> cmd = Commands.literal("ellipsoid");
        RequiredArgumentBuilder<CommandSourceStack, String> pattern =
                Commands.argument("pattern", TokenStringArgumentType.token());
        RequiredArgumentBuilder<CommandSourceStack, Integer> rx =
                Commands.argument("rx", IntegerArgumentType.integer(1));
        RequiredArgumentBuilder<CommandSourceStack, Integer> ry =
                Commands.argument("ry", IntegerArgumentType.integer(1));
        RequiredArgumentBuilder<CommandSourceStack, Integer> rz =
                Commands.argument("rz", IntegerArgumentType.integer(1));
        rz.executes(context -> ellipsoid(context.getSource(),
                TokenStringArgumentType.getString(context, "pattern"),
                IntegerArgumentType.getInteger(context, "rx"),
                IntegerArgumentType.getInteger(context, "ry"),
                IntegerArgumentType.getInteger(context, "rz"),
                false,
                null));
        rz.then(Commands.literal("--hollow")
                .executes(context -> ellipsoid(context.getSource(),
                        TokenStringArgumentType.getString(context, "pattern"),
                        IntegerArgumentType.getInteger(context, "rx"),
                        IntegerArgumentType.getInteger(context, "ry"),
                        IntegerArgumentType.getInteger(context, "rz"),
                        true,
                        null))
                .then(Commands.literal("--at")
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .executes(context -> ellipsoid(context.getSource(),
                                        TokenStringArgumentType.getString(context, "pattern"),
                                        IntegerArgumentType.getInteger(context, "rx"),
                                        IntegerArgumentType.getInteger(context, "ry"),
                                        IntegerArgumentType.getInteger(context, "rz"),
                                        true,
                                        BlockPosArgument.getLoadedBlockPos(context, "pos"))))));
        rz.then(Commands.literal("--at")
                .then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .executes(context -> ellipsoid(context.getSource(),
                                TokenStringArgumentType.getString(context, "pattern"),
                                IntegerArgumentType.getInteger(context, "rx"),
                                IntegerArgumentType.getInteger(context, "ry"),
                                IntegerArgumentType.getInteger(context, "rz"),
                                false,
                                BlockPosArgument.getLoadedBlockPos(context, "pos")))
                        .then(Commands.literal("--hollow")
                                .executes(context -> ellipsoid(context.getSource(),
                                        TokenStringArgumentType.getString(context, "pattern"),
                                        IntegerArgumentType.getInteger(context, "rx"),
                                        IntegerArgumentType.getInteger(context, "ry"),
                                        IntegerArgumentType.getInteger(context, "rz"),
                                        true,
                                        BlockPosArgument.getLoadedBlockPos(context, "pos"))))));
        ry.then(rz);
        rx.then(ry);
        pattern.then(rx);
        cmd.then(pattern);
        return cmd;
    }

    /** A shape that stands on a base with two radii and a height: a cylinder or a cone. */
    @FunctionalInterface
    private interface ColumnShape {
        int run(CommandSourceStack source, String pattern, int rx, int rz, int height, boolean hollow, BlockPos override)
                throws CommandSyntaxException;
    }

    /** {@code <name> <pattern> <rx> <rz> <height>}, then {@code --hollow} and {@code --at <pos>} in either order. */
    private static LiteralArgumentBuilder<CommandSourceStack> buildColumnShape(String name, ColumnShape cylinder) {
        LiteralArgumentBuilder<CommandSourceStack> cmd = Commands.literal(name);
        RequiredArgumentBuilder<CommandSourceStack, String> pattern =
                Commands.argument("pattern", TokenStringArgumentType.token());
        RequiredArgumentBuilder<CommandSourceStack, Integer> rx =
                Commands.argument("rx", IntegerArgumentType.integer(1));
        RequiredArgumentBuilder<CommandSourceStack, Integer> rz =
                Commands.argument("rz", IntegerArgumentType.integer(1));
        RequiredArgumentBuilder<CommandSourceStack, Integer> height =
                Commands.argument("height", IntegerArgumentType.integer(1));
        height.executes(context -> cylinder.run(context.getSource(),
                TokenStringArgumentType.getString(context, "pattern"),
                IntegerArgumentType.getInteger(context, "rx"),
                IntegerArgumentType.getInteger(context, "rz"),
                IntegerArgumentType.getInteger(context, "height"),
                false,
                null));
        height.then(Commands.literal("--hollow")
                .executes(context -> cylinder.run(context.getSource(),
                        TokenStringArgumentType.getString(context, "pattern"),
                        IntegerArgumentType.getInteger(context, "rx"),
                        IntegerArgumentType.getInteger(context, "rz"),
                        IntegerArgumentType.getInteger(context, "height"),
                        true,
                        null))
                .then(Commands.literal("--at")
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .executes(context -> cylinder.run(context.getSource(),
                                        TokenStringArgumentType.getString(context, "pattern"),
                                        IntegerArgumentType.getInteger(context, "rx"),
                                        IntegerArgumentType.getInteger(context, "rz"),
                                        IntegerArgumentType.getInteger(context, "height"),
                                        true,
                                        BlockPosArgument.getLoadedBlockPos(context, "pos"))))));
        height.then(Commands.literal("--at")
                .then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .executes(context -> cylinder.run(context.getSource(),
                                TokenStringArgumentType.getString(context, "pattern"),
                                IntegerArgumentType.getInteger(context, "rx"),
                                IntegerArgumentType.getInteger(context, "rz"),
                                IntegerArgumentType.getInteger(context, "height"),
                                false,
                                BlockPosArgument.getLoadedBlockPos(context, "pos")))
                        .then(Commands.literal("--hollow")
                                .executes(context -> cylinder.run(context.getSource(),
                                        TokenStringArgumentType.getString(context, "pattern"),
                                        IntegerArgumentType.getInteger(context, "rx"),
                                        IntegerArgumentType.getInteger(context, "rz"),
                                        IntegerArgumentType.getInteger(context, "height"),
                                        true,
                                        BlockPosArgument.getLoadedBlockPos(context, "pos"))))));
        rz.then(height);
        rx.then(rz);
        pattern.then(rx);
        cmd.then(pattern);
        return cmd;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildLine() {
        LiteralArgumentBuilder<CommandSourceStack> cmd = Commands.literal("line");
        RequiredArgumentBuilder<CommandSourceStack, String> pattern =
                Commands.argument("pattern", TokenStringArgumentType.token());
        RequiredArgumentBuilder<CommandSourceStack, Integer> length =
                Commands.argument("length", IntegerArgumentType.integer(1));
        length.executes(context -> line(context.getSource(),
                TokenStringArgumentType.getString(context, "pattern"),
                IntegerArgumentType.getInteger(context, "length"),
                null,
                null));
        length.then(Commands.literal("--at")
                .then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .executes(context -> line(context.getSource(),
                                TokenStringArgumentType.getString(context, "pattern"),
                                IntegerArgumentType.getInteger(context, "length"),
                                null,
                                BlockPosArgument.getLoadedBlockPos(context, "pos")))));
        RequiredArgumentBuilder<CommandSourceStack, String> dir =
                Commands.argument("dir", StringArgumentType.word())
                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(DIRECTIONS, builder));
        dir.executes(context -> line(context.getSource(),
                TokenStringArgumentType.getString(context, "pattern"),
                IntegerArgumentType.getInteger(context, "length"),
                StringArgumentType.getString(context, "dir"),
                null));
        dir.then(Commands.literal("--at")
                .then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .executes(context -> line(context.getSource(),
                                TokenStringArgumentType.getString(context, "pattern"),
                                IntegerArgumentType.getInteger(context, "length"),
                                StringArgumentType.getString(context, "dir"),
                                BlockPosArgument.getLoadedBlockPos(context, "pos")))));
        length.then(dir);
        pattern.then(length);
        cmd.then(pattern);
        return cmd;
    }

    private static int sphere(
            CommandSourceStack source,
            String patternText,
            int radius,
            boolean hollow,
            BlockPos override)
            throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        BlockPattern pattern = WorldEditCommandUtil.parsePatternOrWarn(source, patternText);
        if (pattern == null) {
            return 0;
        }

        BlockPos center = WorldEditCommandUtil.resolveTargetPos(player, override);
        if (!WorldEditLimits.allow(source, (2L * radius + 1) * (2L * radius + 1) * (2L * radius + 1), "The sphere")) {
            return 0;
        }
        EditOperation operation = WorldEditShapeOps.sphere(
                source.getLevel(),
                center,
                radius,
                pattern,
                source.getLevel().getRandom(),
                hollow);
        long changed = operation.size();
        WorldEditCommandUtil.recordEdit(player, operation);
        source.sendSuccess(() -> Component.literal("Sphere set " + changed + " blocks."), false);
        return changed > 0 ? 1 : 0;
    }

    private static int ellipsoid(
            CommandSourceStack source,
            String patternText,
            int rx,
            int ry,
            int rz,
            boolean hollow,
            BlockPos override) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        BlockPattern pattern = WorldEditCommandUtil.parsePatternOrWarn(source, patternText);
        if (pattern == null) {
            return 0;
        }

        BlockPos center = WorldEditCommandUtil.resolveTargetPos(player, override);
        if (!WorldEditLimits.allow(source, (2L * rx + 1) * (2L * ry + 1) * (2L * rz + 1), "The ellipsoid")) {
            return 0;
        }
        EditOperation operation = WorldEditShapeOps.ellipsoid(
                source.getLevel(),
                center,
                rx,
                ry,
                rz,
                pattern,
                source.getLevel().getRandom(),
                hollow);
        long changed = operation.size();
        WorldEditCommandUtil.recordEdit(player, operation);
        source.sendSuccess(() -> Component.literal("Ellipsoid set " + changed + " blocks."), false);
        return changed > 0 ? 1 : 0;
    }

    private static int cylinder(
            CommandSourceStack source,
            String patternText,
            int rx,
            int rz,
            int height,
            boolean hollow,
            BlockPos override) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        BlockPattern pattern = WorldEditCommandUtil.parsePatternOrWarn(source, patternText);
        if (pattern == null) {
            return 0;
        }

        BlockPos base = WorldEditCommandUtil.resolveTargetPos(player, override);
        if (!WorldEditLimits.allow(source, (2L * rx + 1) * (2L * rz + 1) * height, "The cylinder")) {
            return 0;
        }
        EditOperation operation = WorldEditShapeOps.cylinder(
                source.getLevel(),
                base,
                rx,
                rz,
                height,
                pattern,
                source.getLevel().getRandom(),
                hollow);
        long changed = operation.size();
        WorldEditCommandUtil.recordEdit(player, operation);
        source.sendSuccess(() -> Component.literal("Cylinder set " + changed + " blocks."), false);
        return changed > 0 ? 1 : 0;
    }

    private static int cone(
            CommandSourceStack source,
            String patternText,
            int rx,
            int rz,
            int height,
            boolean hollow,
            BlockPos override) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        BlockPattern pattern = WorldEditCommandUtil.parsePatternOrWarn(source, patternText);
        if (pattern == null) {
            return 0;
        }
        BlockPos base = WorldEditCommandUtil.resolveTargetPos(player, override);
        if (!WorldEditLimits.allow(source, (2L * rx + 1) * (2L * rz + 1) * height, "The cone")) {
            return 0;
        }
        EditOperation operation = WorldEditShapeOps.cone(
                source.getLevel(),
                base,
                rx,
                rz,
                height,
                pattern,
                source.getLevel().getRandom(),
                hollow);
        long changed = operation.size();
        WorldEditCommandUtil.recordEdit(player, operation);
        source.sendSuccess(() -> Component.literal("Cone set " + changed + " blocks."), false);
        return changed > 0 ? 1 : 0;
    }

    private static int line(
            CommandSourceStack source,
            String patternText,
            int length,
            String dirText,
            BlockPos override) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        BlockPattern pattern = WorldEditCommandUtil.parsePatternOrWarn(source, patternText);
        if (pattern == null) {
            return 0;
        }

        Direction fallback = player.getDirection();
        Direction direction = WorldEditCommandUtil.parseDirectionOrWarn(source, dirText, fallback);
        if (direction == null) {
            return 0;
        }

        BlockPos start = WorldEditCommandUtil.resolveTargetPos(player, override);
        if (!WorldEditLimits.allow(source, (long) length, "The line")) {
            return 0;
        }
        EditOperation operation = WorldEditShapeOps.line(
                source.getLevel(),
                start,
                direction,
                length,
                pattern,
                source.getLevel().getRandom());
        long changed = operation.size();
        WorldEditCommandUtil.recordEdit(player, operation);
        source.sendSuccess(() -> Component.literal("Line set " + changed + " blocks."), false);
        return changed > 0 ? 1 : 0;
    }
}
