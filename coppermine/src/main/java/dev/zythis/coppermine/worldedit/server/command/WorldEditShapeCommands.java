package dev.zythis.coppermine.worldedit.server.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.zythis.coppermine.CopperlineConfig;
import dev.zythis.coppermine.worldedit.common.selection.ConvexSelection;
import dev.zythis.coppermine.worldedit.common.selection.PolySelection;
import dev.zythis.coppermine.worldedit.common.selection.SelectionMode;
import dev.zythis.coppermine.worldedit.common.selection.SelectionState;
import dev.zythis.coppermine.worldedit.server.WorldEditLimits;
import dev.zythis.coppermine.worldedit.server.WorldEditServerState;
import dev.zythis.coppermine.worldedit.server.WorldEditShapeOps;
import dev.zythis.coppermine.worldedit.server.pattern.BlockPattern;
import dev.zythis.coppermine.worldedit.server.undo.EditOperation;

import java.util.List;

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

    @FunctionalInterface
    private interface ShapeRunner {
        int run(CommandContext<CommandSourceStack> context, int shellThickness, BlockPos override)
                throws CommandSyntaxException;
    }

    @FunctionalInterface
    private interface LineRunner {
        int run(CommandContext<CommandSourceStack> context, int thickness, BlockPos override)
                throws CommandSyntaxException;
    }

    /** A shape that stands on a base with two radii and a height: a cylinder or a cone. */
    @FunctionalInterface
    private interface ColumnShape {
        int run(CommandSourceStack source, String pattern, int rx, int rz, int height, int shellThickness, BlockPos override)
                throws CommandSyntaxException;
    }

    private WorldEditShapeCommands() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> register(LiteralArgumentBuilder<CommandSourceStack> root) {
        LiteralArgumentBuilder<CommandSourceStack> shape = Commands.literal("shape")
                .executes(c -> WorldEditHelpCommands.showTopic(c.getSource(), "shapes"));
        shape.then(buildSphere());
        shape.then(buildEllipsoid());
        shape.then(buildColumnShape("cyl", WorldEditShapeCommands::cylinder));
        shape.then(buildColumnShape("cylinder", WorldEditShapeCommands::cylinder));
        shape.then(buildColumnShape("cone", WorldEditShapeCommands::cone));
        shape.then(buildPyramid());
        shape.then(buildFrustum());
        shape.then(buildArch());
        shape.then(buildTorus());
        shape.then(buildDome());
        shape.then(buildHelix());
        shape.then(buildLine());
        shape.then(buildCurve());
        root.then(shape);

        // Top-level short forms for easier discovery (#397)
        root.then(buildSphere());
        root.then(buildEllipsoid());
        root.then(buildColumnShape("cyl", WorldEditShapeCommands::cylinder));
        root.then(buildColumnShape("cylinder", WorldEditShapeCommands::cylinder));
        root.then(buildColumnShape("cone", WorldEditShapeCommands::cone));
        root.then(buildPyramid());
        root.then(buildFrustum());
        root.then(buildArch());
        root.then(buildTorus());
        root.then(buildDome());
        root.then(buildHelix());
        root.then(buildSelectionLine());
        root.then(buildCurve());
        return root;
    }

    /**
     * Attaches solid default plus {@code --hollow [thickness]} and {@code --at <pos>} in either order (#397).
     * {@code thickness} defaults to 1 when {@code --hollow} is given without a number.
     */
    private static <T extends ArgumentBuilder<CommandSourceStack, T>> void attachShellAndAt(T node, ShapeRunner runner) {
        node.executes(context -> runner.run(context, 0, null));
        node.then(Commands.literal("--hollow")
                .executes(context -> runner.run(context, 1, null))
                .then(Commands.literal("--at")
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .executes(context -> runner.run(
                                        context, 1, BlockPosArgument.getLoadedBlockPos(context, "pos")))))
                .then(Commands.argument("thickness", IntegerArgumentType.integer(1))
                        .executes(context -> runner.run(
                                context, IntegerArgumentType.getInteger(context, "thickness"), null))
                        .then(Commands.literal("--at")
                                .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                        .executes(context -> runner.run(
                                                context,
                                                IntegerArgumentType.getInteger(context, "thickness"),
                                                BlockPosArgument.getLoadedBlockPos(context, "pos")))))));
        node.then(Commands.literal("--at")
                .then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .executes(context -> runner.run(
                                context, 0, BlockPosArgument.getLoadedBlockPos(context, "pos")))
                        .then(Commands.literal("--hollow")
                                .executes(context -> runner.run(
                                        context, 1, BlockPosArgument.getLoadedBlockPos(context, "pos")))
                                .then(Commands.argument("thickness", IntegerArgumentType.integer(1))
                                        .executes(context -> runner.run(
                                                context,
                                                IntegerArgumentType.getInteger(context, "thickness"),
                                                BlockPosArgument.getLoadedBlockPos(context, "pos")))))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildSphere() {
        LiteralArgumentBuilder<CommandSourceStack> cmd = Commands.literal("sphere");
        RequiredArgumentBuilder<CommandSourceStack, String> pattern =
                Commands.argument("pattern", TokenStringArgumentType.token());
        RequiredArgumentBuilder<CommandSourceStack, Integer> radius =
                Commands.argument("radius", IntegerArgumentType.integer(1));
        attachShellAndAt(radius, (context, shellThickness, override) -> sphere(
                context.getSource(),
                TokenStringArgumentType.getString(context, "pattern"),
                IntegerArgumentType.getInteger(context, "radius"),
                shellThickness,
                override));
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
        attachShellAndAt(rz, (context, shellThickness, override) -> ellipsoid(
                context.getSource(),
                TokenStringArgumentType.getString(context, "pattern"),
                IntegerArgumentType.getInteger(context, "rx"),
                IntegerArgumentType.getInteger(context, "ry"),
                IntegerArgumentType.getInteger(context, "rz"),
                shellThickness,
                override));
        ry.then(rz);
        rx.then(ry);
        pattern.then(rx);
        cmd.then(pattern);
        return cmd;
    }

    /** {@code <name> <pattern> <rx> <rz> <height>}, then {@code --hollow [thickness]} and {@code --at <pos>} in either order. */
    private static LiteralArgumentBuilder<CommandSourceStack> buildColumnShape(String name, ColumnShape column) {
        LiteralArgumentBuilder<CommandSourceStack> cmd = Commands.literal(name);
        RequiredArgumentBuilder<CommandSourceStack, String> pattern =
                Commands.argument("pattern", TokenStringArgumentType.token());
        RequiredArgumentBuilder<CommandSourceStack, Integer> rx =
                Commands.argument("rx", IntegerArgumentType.integer(1));
        RequiredArgumentBuilder<CommandSourceStack, Integer> rz =
                Commands.argument("rz", IntegerArgumentType.integer(1));
        RequiredArgumentBuilder<CommandSourceStack, Integer> height =
                Commands.argument("height", IntegerArgumentType.integer(1));
        attachShellAndAt(height, (context, shellThickness, override) -> column.run(
                context.getSource(),
                TokenStringArgumentType.getString(context, "pattern"),
                IntegerArgumentType.getInteger(context, "rx"),
                IntegerArgumentType.getInteger(context, "rz"),
                IntegerArgumentType.getInteger(context, "height"),
                shellThickness,
                override));
        rz.then(height);
        rx.then(rz);
        pattern.then(rx);
        cmd.then(pattern);
        return cmd;
    }

    /**
     * {@code pyramid <pattern> <rx>} (45° square shorthand, {@code height = rx + 1}) or
     * {@code pyramid <pattern> <rx> <rz> <height>}, followed by {@code --hollow [thickness]} and {@code --at <pos>} in either order.
     */
    private static LiteralArgumentBuilder<CommandSourceStack> buildPyramid() {
        LiteralArgumentBuilder<CommandSourceStack> cmd = Commands.literal("pyramid");
        RequiredArgumentBuilder<CommandSourceStack, String> pattern =
                Commands.argument("pattern", TokenStringArgumentType.token());
        RequiredArgumentBuilder<CommandSourceStack, Integer> rx =
                Commands.argument("rx", IntegerArgumentType.integer(1));
        attachShellAndAt(rx, (context, shellThickness, override) -> pyramidSquare(
                context.getSource(),
                TokenStringArgumentType.getString(context, "pattern"),
                IntegerArgumentType.getInteger(context, "rx"),
                shellThickness,
                override));

        RequiredArgumentBuilder<CommandSourceStack, Integer> rz =
                Commands.argument("rz", IntegerArgumentType.integer(1));
        RequiredArgumentBuilder<CommandSourceStack, Integer> height =
                Commands.argument("height", IntegerArgumentType.integer(1));
        attachShellAndAt(height, (context, shellThickness, override) -> pyramid(
                context.getSource(),
                TokenStringArgumentType.getString(context, "pattern"),
                IntegerArgumentType.getInteger(context, "rx"),
                IntegerArgumentType.getInteger(context, "rz"),
                IntegerArgumentType.getInteger(context, "height"),
                shellThickness,
                override));
        rz.then(height);
        rx.then(rz);
        pattern.then(rx);
        cmd.then(pattern);
        return cmd;
    }

    /** {@code frustum <pattern> <radius> <topRadius> <height>}, then {@code --hollow [thickness]} and {@code --at <pos>}. */
    private static LiteralArgumentBuilder<CommandSourceStack> buildFrustum() {
        RequiredArgumentBuilder<CommandSourceStack, Integer> height =
                Commands.argument("height", IntegerArgumentType.integer(1));
        attachShellAndAt(height, (context, shellThickness, override) -> frustum(
                context.getSource(),
                TokenStringArgumentType.getString(context, "pattern"),
                IntegerArgumentType.getInteger(context, "radius"),
                IntegerArgumentType.getInteger(context, "topRadius"),
                IntegerArgumentType.getInteger(context, "height"),
                shellThickness,
                override));
        return Commands.literal("frustum")
                .then(Commands.argument("pattern", TokenStringArgumentType.token())
                        .then(Commands.argument("radius", IntegerArgumentType.integer(1))
                                .then(Commands.argument("topRadius", IntegerArgumentType.integer(0)).then(height))));
    }

    /** {@code arch <pattern> <radius> <height> <depth> [dir]}, then {@code --thickness <t>} and {@code --at <pos>}. */
    private static LiteralArgumentBuilder<CommandSourceStack> buildArch() {
        RequiredArgumentBuilder<CommandSourceStack, Integer> depth =
                Commands.argument("depth", IntegerArgumentType.integer(1));
        attachThicknessAndAt(depth, (context, thickness, override) -> arch(context, null, thickness, override));
        RequiredArgumentBuilder<CommandSourceStack, String> dir =
                Commands.argument("dir", StringArgumentType.word())
                        .suggests((context, builder) ->
                                SharedSuggestionProvider.suggest(List.of("north", "south", "east", "west"), builder));
        attachThicknessAndAt(dir, (context, thickness, override) ->
                arch(context, StringArgumentType.getString(context, "dir"), thickness, override));
        depth.then(dir);
        return Commands.literal("arch")
                .then(Commands.argument("pattern", TokenStringArgumentType.token())
                        .then(Commands.argument("radius", IntegerArgumentType.integer(1))
                                .then(Commands.argument("height", IntegerArgumentType.integer(1)).then(depth))));
    }

    /** {@code torus <pattern> <radius> <tubeRadius> [x|y|z]}, then {@code --hollow [thickness]} and {@code --at <pos>}. */
    private static LiteralArgumentBuilder<CommandSourceStack> buildTorus() {
        RequiredArgumentBuilder<CommandSourceStack, Integer> tube =
                Commands.argument("tubeRadius", IntegerArgumentType.integer(1));
        attachShellAndAt(tube, (context, shellThickness, override) ->
                torus(context, Direction.Axis.Y, shellThickness, override));
        for (Direction.Axis axis : Direction.Axis.values()) {
            LiteralArgumentBuilder<CommandSourceStack> along = Commands.literal(axis.getName());
            attachShellAndAt(along, (context, shellThickness, override) -> torus(context, axis, shellThickness, override));
            tube.then(along);
        }
        return Commands.literal("torus")
                .then(Commands.argument("pattern", TokenStringArgumentType.token())
                        .then(Commands.argument("radius", IntegerArgumentType.integer(1)).then(tube)));
    }

    /** {@code dome <pattern> <radius>} (half sphere) or {@code dome <pattern> <rx> <rz> <height>}, with the pyramid's flags. */
    private static LiteralArgumentBuilder<CommandSourceStack> buildDome() {
        RequiredArgumentBuilder<CommandSourceStack, Integer> rx =
                Commands.argument("rx", IntegerArgumentType.integer(1));
        attachShellAndAt(rx, (context, shellThickness, override) -> {
            int radius = IntegerArgumentType.getInteger(context, "rx");
            return dome(context, radius, radius, radius + 1L, shellThickness, override);
        });
        RequiredArgumentBuilder<CommandSourceStack, Integer> height =
                Commands.argument("height", IntegerArgumentType.integer(1));
        attachShellAndAt(height, (context, shellThickness, override) -> dome(
                context,
                IntegerArgumentType.getInteger(context, "rx"),
                IntegerArgumentType.getInteger(context, "rz"),
                IntegerArgumentType.getInteger(context, "height"),
                shellThickness,
                override));
        rx.then(Commands.argument("rz", IntegerArgumentType.integer(1)).then(height));
        return Commands.literal("dome").then(Commands.argument("pattern", TokenStringArgumentType.token()).then(rx));
    }

    /** {@code helix <pattern> <radius> <pitch> <height> [cw|ccw]}, then {@code --hollow [width]} and {@code --at <pos>}. */
    private static LiteralArgumentBuilder<CommandSourceStack> buildHelix() {
        RequiredArgumentBuilder<CommandSourceStack, Integer> height =
                Commands.argument("height", IntegerArgumentType.integer(1));
        attachShellAndAt(height, (context, width, override) -> helix(context, false, width, override));
        for (boolean counterclockwise : new boolean[] {false, true}) {
            LiteralArgumentBuilder<CommandSourceStack> turn = Commands.literal(counterclockwise ? "ccw" : "cw");
            attachShellAndAt(turn, (context, width, override) -> helix(context, counterclockwise, width, override));
            height.then(turn);
        }
        return Commands.literal("helix")
                .then(Commands.argument("pattern", TokenStringArgumentType.token())
                        .then(Commands.argument("radius", IntegerArgumentType.integer(1))
                                .then(Commands.argument("pitch", IntegerArgumentType.integer(1)).then(height))));
    }

    private static <T extends ArgumentBuilder<CommandSourceStack, T>> void attachThicknessAndAt(
            T node, LineRunner runner) {
        node.executes(c -> runner.run(c, 1, null));
        node.then(Commands.literal("--thickness")
                .then(Commands.argument("thickness", IntegerArgumentType.integer(1))
                        .executes(c -> runner.run(c, IntegerArgumentType.getInteger(c, "thickness"), null))
                        .then(Commands.literal("--at")
                                .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                        .executes(c -> runner.run(
                                                c,
                                                IntegerArgumentType.getInteger(c, "thickness"),
                                                BlockPosArgument.getLoadedBlockPos(c, "pos")))))));
        node.then(Commands.literal("--at")
                .then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .executes(c -> runner.run(c, 1, BlockPosArgument.getLoadedBlockPos(c, "pos")))
                        .then(Commands.literal("--thickness")
                                .then(Commands.argument("thickness", IntegerArgumentType.integer(1))
                                        .executes(c -> runner.run(
                                                c,
                                                IntegerArgumentType.getInteger(c, "thickness"),
                                                BlockPosArgument.getLoadedBlockPos(c, "pos")))))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildLine() {
        LiteralArgumentBuilder<CommandSourceStack> cmd = Commands.literal("line");
        RequiredArgumentBuilder<CommandSourceStack, String> pattern =
                Commands.argument("pattern", TokenStringArgumentType.token());
        RequiredArgumentBuilder<CommandSourceStack, Integer> length =
                Commands.argument("length", IntegerArgumentType.integer(1));
        attachThicknessAndAt(length, (context, thickness, override) -> line(
                context.getSource(),
                TokenStringArgumentType.getString(context, "pattern"),
                IntegerArgumentType.getInteger(context, "length"),
                null,
                thickness,
                override));
        RequiredArgumentBuilder<CommandSourceStack, String> dir =
                Commands.argument("dir", StringArgumentType.word())
                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(DIRECTIONS, builder));
        attachThicknessAndAt(dir, (context, thickness, override) -> line(
                context.getSource(),
                TokenStringArgumentType.getString(context, "pattern"),
                IntegerArgumentType.getInteger(context, "length"),
                StringArgumentType.getString(context, "dir"),
                thickness,
                override));
        length.then(dir);
        pattern.then(length);
        cmd.then(pattern);
        return cmd;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildSelectionLine() {
        return Commands.literal("line")
                .then(Commands.argument("pattern", TokenStringArgumentType.token())
                        .executes(c -> selectionLine(c.getSource(), TokenStringArgumentType.getString(c, "pattern"), 1))
                        .then(Commands.literal("--thickness")
                                .then(Commands.argument("thickness", IntegerArgumentType.integer(1))
                                        .executes(c -> selectionLine(
                                                c.getSource(),
                                                TokenStringArgumentType.getString(c, "pattern"),
                                                IntegerArgumentType.getInteger(c, "thickness"))))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildCurve() {
        var pattern = Commands.argument("pattern", TokenStringArgumentType.token())
                .executes(c -> curve(c.getSource(), TokenStringArgumentType.getString(c, "pattern"), 1, false));
        pattern.then(Commands.literal("--thickness")
                .then(Commands.argument("thickness", IntegerArgumentType.integer(1))
                        .executes(c -> curve(
                                c.getSource(),
                                TokenStringArgumentType.getString(c, "pattern"),
                                IntegerArgumentType.getInteger(c, "thickness"),
                                false))
                        .then(Commands.literal("--closed")
                                .executes(c -> curve(
                                        c.getSource(),
                                        TokenStringArgumentType.getString(c, "pattern"),
                                        IntegerArgumentType.getInteger(c, "thickness"),
                                        true)))));
        pattern.then(Commands.literal("--closed")
                .executes(c -> curve(c.getSource(), TokenStringArgumentType.getString(c, "pattern"), 1, true))
                .then(Commands.literal("--thickness")
                        .then(Commands.argument("thickness", IntegerArgumentType.integer(1))
                                .executes(c -> curve(
                                        c.getSource(),
                                        TokenStringArgumentType.getString(c, "pattern"),
                                        IntegerArgumentType.getInteger(c, "thickness"),
                                        true)))));
        return Commands.literal("curve").then(pattern);
    }

    private static boolean requireLoadedBox(
            CommandSourceStack source, long minX, long minY, long minZ, long maxX, long maxY, long maxZ) {
        if (WorldEditShapeOps.areBoxChunksLoaded(source.getLevel(), minX, minY, minZ, maxX, maxY, maxZ)) {
            return true;
        }
        source.sendFailure(Component.literal("Target area spans unloaded chunks. Move closer or reduce the size."));
        return false;
    }

    private static int sphere(
            CommandSourceStack source,
            String patternText,
            int radius,
            int shellThickness,
            BlockPos override)
            throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        BlockPattern pattern = WorldEditCommandUtil.parsePatternOrWarn(source, patternText);
        if (pattern == null) {
            return 0;
        }

        BlockPos center = WorldEditCommandUtil.resolveTargetPos(player, override);
        long side = 2L * radius + 1;
        if (!WorldEditLimits.allow(source, boundingVolume(side, side, side), "The sphere")) {
            return 0;
        }
        if (!requireLoadedBox(source,
                (long) center.getX() - radius, (long) center.getY() - radius, (long) center.getZ() - radius,
                (long) center.getX() + radius, (long) center.getY() + radius, (long) center.getZ() + radius)) {
            return 0;
        }
        EditOperation operation = WorldEditShapeOps.sphere(
                source.getLevel(),
                center,
                radius,
                pattern,
                source.getLevel().getRandom(),
                shellThickness);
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
            int shellThickness,
            BlockPos override) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        BlockPattern pattern = WorldEditCommandUtil.parsePatternOrWarn(source, patternText);
        if (pattern == null) {
            return 0;
        }

        BlockPos center = WorldEditCommandUtil.resolveTargetPos(player, override);
        if (!WorldEditLimits.allow(source, boundingVolume(2L * rx + 1, 2L * ry + 1, 2L * rz + 1), "The ellipsoid")) {
            return 0;
        }
        if (!requireLoadedBox(source,
                (long) center.getX() - rx, (long) center.getY() - ry, (long) center.getZ() - rz,
                (long) center.getX() + rx, (long) center.getY() + ry, (long) center.getZ() + rz)) {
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
                shellThickness);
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
            int shellThickness,
            BlockPos override) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        BlockPattern pattern = WorldEditCommandUtil.parsePatternOrWarn(source, patternText);
        if (pattern == null) {
            return 0;
        }

        BlockPos base = WorldEditCommandUtil.resolveTargetPos(player, override);
        if (!WorldEditLimits.allow(source, boundingVolume(2L * rx + 1, height, 2L * rz + 1), "The cylinder")) {
            return 0;
        }
        if (!requireLoadedBox(source,
                (long) base.getX() - rx, base.getY(), (long) base.getZ() - rz,
                (long) base.getX() + rx, (long) base.getY() + height - 1L, (long) base.getZ() + rz)) {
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
                shellThickness);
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
            int shellThickness,
            BlockPos override) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        BlockPattern pattern = WorldEditCommandUtil.parsePatternOrWarn(source, patternText);
        if (pattern == null) {
            return 0;
        }
        BlockPos base = WorldEditCommandUtil.resolveTargetPos(player, override);
        if (!WorldEditLimits.allow(source, boundingVolume(2L * rx + 1, height, 2L * rz + 1), "The cone")) {
            return 0;
        }
        if (!requireLoadedBox(source,
                (long) base.getX() - rx, base.getY(), (long) base.getZ() - rz,
                (long) base.getX() + rx, (long) base.getY() + height - 1L, (long) base.getZ() + rz)) {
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
                shellThickness);
        long changed = operation.size();
        WorldEditCommandUtil.recordEdit(player, operation);
        source.sendSuccess(() -> Component.literal("Cone set " + changed + " blocks."), false);
        return changed > 0 ? 1 : 0;
    }

    private static int pyramidSquare(
            CommandSourceStack source,
            String patternText,
            int radius,
            int shellThickness,
            BlockPos override) throws CommandSyntaxException {
        source.getPlayerOrException();
        if (WorldEditCommandUtil.parsePatternOrWarn(source, patternText) == null) {
            return 0;
        }
        if (radius == Integer.MAX_VALUE) {
            WorldEditLimits.allow(source, Long.MAX_VALUE, "The pyramid");
            return 0;
        }
        return pyramid(source, patternText, radius, radius, radius + 1, shellThickness, override);
    }

    private static int pyramid(
            CommandSourceStack source,
            String patternText,
            int rx,
            int rz,
            int height,
            int shellThickness,
            BlockPos override) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        BlockPattern pattern = WorldEditCommandUtil.parsePatternOrWarn(source, patternText);
        if (pattern == null) {
            return 0;
        }
        BlockPos base = WorldEditCommandUtil.resolveTargetPos(player, override);
        if (!WorldEditLimits.allow(source, boundingVolume(2L * rx + 1, height, 2L * rz + 1), "The pyramid")) {
            return 0;
        }
        if (!requireLoadedBox(source,
                (long) base.getX() - rx, base.getY(), (long) base.getZ() - rz,
                (long) base.getX() + rx, (long) base.getY() + height - 1L, (long) base.getZ() + rz)) {
            return 0;
        }
        EditOperation operation = WorldEditShapeOps.pyramid(
                source.getLevel(),
                base,
                rx,
                rz,
                height,
                pattern,
                source.getLevel().getRandom(),
                shellThickness);
        long changed = operation.size();
        WorldEditCommandUtil.recordEdit(player, operation);
        source.sendSuccess(() -> Component.literal("Pyramid set " + changed + " blocks."), false);
        return changed > 0 ? 1 : 0;
    }

    private static int frustum(
            CommandSourceStack source,
            String patternText,
            int radius,
            int topRadius,
            int height,
            int shellThickness,
            BlockPos override) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        BlockPattern pattern = WorldEditCommandUtil.parsePatternOrWarn(source, patternText);
        if (pattern == null) {
            return 0;
        }
        BlockPos base = WorldEditCommandUtil.resolveTargetPos(player, override);
        long reach = Math.max(radius, topRadius);
        if (!WorldEditLimits.allow(source, boundingVolume(2 * reach + 1, height, 2 * reach + 1), "The frustum")) {
            return 0;
        }
        if (!requireLoadedBox(source,
                base.getX() - reach, base.getY(), base.getZ() - reach,
                base.getX() + reach, (long) base.getY() + height - 1L, base.getZ() + reach)) {
            return 0;
        }
        return finish(player, source, "Frustum", WorldEditShapeOps.frustum(
                source.getLevel(), base, radius, topRadius, height, pattern, source.getLevel().getRandom(), shellThickness));
    }

    private static int arch(
            CommandContext<CommandSourceStack> context, String dirText, int thickness, BlockPos override)
            throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        BlockPattern pattern = WorldEditCommandUtil.parsePatternOrWarn(
                source, TokenStringArgumentType.getString(context, "pattern"));
        if (pattern == null) {
            return 0;
        }
        int radius = IntegerArgumentType.getInteger(context, "radius");
        int height = IntegerArgumentType.getInteger(context, "height");
        int depth = IntegerArgumentType.getInteger(context, "depth");
        Direction direction = WorldEditCommandUtil.parseDirectionOrWarn(source, dirText, player.getDirection());
        if (direction == null) {
            return 0;
        }
        if (direction.getAxis() == Direction.Axis.Y) {
            source.sendFailure(Component.literal("An arch runs north, south, east or west."));
            return 0;
        }
        BlockPos base = WorldEditCommandUtil.resolveTargetPos(player, override);
        if (!WorldEditLimits.allow(source, boundingVolume(2L * radius + 1, height, depth), "The arch")) {
            return 0;
        }
        long endX = base.getX() + direction.getStepX() * (depth - 1L);
        long endZ = base.getZ() + direction.getStepZ() * (depth - 1L);
        long sideX = direction.getAxis() == Direction.Axis.Z ? radius : 0;
        long sideZ = direction.getAxis() == Direction.Axis.X ? radius : 0;
        if (!requireLoadedBox(source,
                Math.min(base.getX(), endX) - sideX, base.getY(), Math.min(base.getZ(), endZ) - sideZ,
                Math.max(base.getX(), endX) + sideX, (long) base.getY() + height - 1L,
                Math.max(base.getZ(), endZ) + sideZ)) {
            return 0;
        }
        return finish(player, source, "Arch", WorldEditShapeOps.arch(
                source.getLevel(), base, radius, height, depth, thickness, direction, pattern, source.getLevel().getRandom()));
    }

    private static int torus(
            CommandContext<CommandSourceStack> context, Direction.Axis axis, int shellThickness, BlockPos override)
            throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        BlockPattern pattern = WorldEditCommandUtil.parsePatternOrWarn(
                source, TokenStringArgumentType.getString(context, "pattern"));
        if (pattern == null) {
            return 0;
        }
        int radius = IntegerArgumentType.getInteger(context, "radius");
        int tubeRadius = IntegerArgumentType.getInteger(context, "tubeRadius");
        BlockPos center = WorldEditCommandUtil.resolveTargetPos(player, override);
        long reach = (long) radius + tubeRadius;
        long side = 2 * reach + 1;
        long tube = 2L * tubeRadius + 1;
        if (!WorldEditLimits.allow(source, boundingVolume(side, tube, side), "The torus")) {
            return 0;
        }
        long dx = axis == Direction.Axis.X ? tubeRadius : reach;
        long dy = axis == Direction.Axis.Y ? tubeRadius : reach;
        long dz = axis == Direction.Axis.Z ? tubeRadius : reach;
        if (!requireLoadedBox(source,
                center.getX() - dx, center.getY() - dy, center.getZ() - dz,
                center.getX() + dx, center.getY() + dy, center.getZ() + dz)) {
            return 0;
        }
        return finish(player, source, "Torus", WorldEditShapeOps.torus(
                source.getLevel(), center, radius, tubeRadius, axis, pattern, source.getLevel().getRandom(), shellThickness));
    }

    private static int dome(
            CommandContext<CommandSourceStack> context, int rx, int rz, long height, int shellThickness, BlockPos override)
            throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        BlockPattern pattern = WorldEditCommandUtil.parsePatternOrWarn(
                source, TokenStringArgumentType.getString(context, "pattern"));
        if (pattern == null) {
            return 0;
        }
        BlockPos base = WorldEditCommandUtil.resolveTargetPos(player, override);
        if (!WorldEditLimits.allow(source, boundingVolume(2L * rx + 1, height, 2L * rz + 1), "The dome")) {
            return 0;
        }
        if (!requireLoadedBox(source,
                (long) base.getX() - rx, base.getY(), (long) base.getZ() - rz,
                (long) base.getX() + rx, base.getY() + height - 1L, (long) base.getZ() + rz)) {
            return 0;
        }
        return finish(player, source, "Dome", WorldEditShapeOps.dome(
                source.getLevel(), base, rx, rz, (int) height, pattern, source.getLevel().getRandom(), shellThickness));
    }

    private static int helix(
            CommandContext<CommandSourceStack> context, boolean counterclockwise, int width, BlockPos override)
            throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        BlockPattern pattern = WorldEditCommandUtil.parsePatternOrWarn(
                source, TokenStringArgumentType.getString(context, "pattern"));
        if (pattern == null) {
            return 0;
        }
        int radius = IntegerArgumentType.getInteger(context, "radius");
        int pitch = IntegerArgumentType.getInteger(context, "pitch");
        int height = IntegerArgumentType.getInteger(context, "height");
        BlockPos base = WorldEditCommandUtil.resolveTargetPos(player, override);
        if (!WorldEditLimits.allow(source, boundingVolume(2L * radius + 1, height, 2L * radius + 1), "The helix")) {
            return 0;
        }
        if (!requireLoadedBox(source,
                (long) base.getX() - radius, base.getY(), (long) base.getZ() - radius,
                (long) base.getX() + radius, (long) base.getY() + height - 1L, (long) base.getZ() + radius)) {
            return 0;
        }
        return finish(player, source, "Helix", WorldEditShapeOps.helix(source.getLevel(), base, radius, pitch, height,
                counterclockwise, pattern, source.getLevel().getRandom(), width));
    }

    /** Records an edit for undo and tells the player its size. */
    private static int finish(ServerPlayer player, CommandSourceStack source, String shape, EditOperation operation) {
        long changed = operation.size();
        WorldEditCommandUtil.recordEdit(player, operation);
        source.sendSuccess(() -> Component.literal(shape + " set " + changed + " blocks."), false);
        return changed > 0 ? 1 : 0;
    }

    private static long boundingVolume(long dx, long dy, long dz) {
        return WorldEditLimits.boundingVolume(dx, dy, dz);
    }

    private static int line(
            CommandSourceStack source,
            String patternText,
            int length,
            String dirText,
            int thickness,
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
        if (!WorldEditLimits.allow(source, boundingVolume(length, thickness, thickness), "The line")) {
            return 0;
        }
        int halfNeg = (thickness - 1) / 2;
        int halfPos = thickness / 2;
        long ex = (long) start.getX() + (long) direction.getStepX() * (length - 1L);
        long ey = (long) start.getY() + (long) direction.getStepY() * (length - 1L);
        long ez = (long) start.getZ() + (long) direction.getStepZ() * (length - 1L);
        long minX = Math.min(start.getX(), ex) - (direction.getAxis() == Direction.Axis.X ? 0 : halfNeg);
        long maxX = Math.max(start.getX(), ex) + (direction.getAxis() == Direction.Axis.X ? 0 : halfPos);
        long minY = Math.min(start.getY(), ey) - (direction.getAxis() == Direction.Axis.Y ? 0 : halfNeg);
        long maxY = Math.max(start.getY(), ey) + (direction.getAxis() == Direction.Axis.Y ? 0 : halfPos);
        long minZ = Math.min(start.getZ(), ez) - (direction.getAxis() == Direction.Axis.Z ? 0 : halfNeg);
        long maxZ = Math.max(start.getZ(), ez) + (direction.getAxis() == Direction.Axis.Z ? 0 : halfPos);
        if (!requireLoadedBox(source, minX, minY, minZ, maxX, maxY, maxZ)) {
            return 0;
        }
        EditOperation operation = WorldEditShapeOps.line(
                source.getLevel(),
                start,
                direction,
                length,
                thickness,
                pattern,
                source.getLevel().getRandom());
        long changed = operation.size();
        WorldEditCommandUtil.recordEdit(player, operation);
        source.sendSuccess(() -> Component.literal("Line set " + changed + " blocks."), false);
        return changed > 0 ? 1 : 0;
    }

    private static int selectionLine(CommandSourceStack source, String patternText, int thickness)
            throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        BlockPattern pattern = WorldEditCommandUtil.parsePatternOrWarn(source, patternText);
        if (pattern == null) {
            return 0;
        }
        SelectionState selection = WorldEditServerState.getSelections().get(player.getUUID());
        if (selection == null) {
            source.sendFailure(Component.literal("No selection found. Set selection points first."));
            return 0;
        }

        List<BlockPos> points;
        boolean closed = false;
        if (selection.getMode() == SelectionMode.CUBOID) {
            BlockPos pos1 = selection.getCuboid().getPos1();
            BlockPos pos2 = selection.getCuboid().getPos2();
            if (pos1 == null || pos2 == null) {
                source.sendFailure(Component.literal("Selection incomplete. Set pos1 and pos2 first."));
                return 0;
            }
            points = List.of(pos1, pos2);
        } else if (selection.getMode() == SelectionMode.POLY) {
            PolySelection poly = selection.getPoly();
            if (poly.getPointCount() < 2) {
                source.sendFailure(Component.literal("Poly line needs at least 2 points."));
                return 0;
            }
            points = poly.getPoints();
            closed = poly.isClosed();
        } else {
            ConvexSelection convex = selection.getConvex();
            if (convex.getPointCount() < 2) {
                source.sendFailure(Component.literal("Convex line needs at least 2 points."));
                return 0;
            }
            points = convex.getPoints();
            closed = convex.isClosed();
        }

        long estimatedReach = estimatePathReach(points, closed, thickness, false);
        if (!WorldEditLimits.allow(source, estimatedReach, "The line")) {
            return 0;
        }
        if (!requireControlPointsLoaded(source, points, thickness)) {
            return 0;
        }
        int maxBlocks = Math.max(1, CopperlineConfig.worldEditMaxBlocks());
        int cap = maxBlocks == Integer.MAX_VALUE ? Integer.MAX_VALUE : maxBlocks + 1;
        List<BlockPos> cells = WorldEditShapeOps.polylineCells(points, closed, thickness, cap);
        if (!WorldEditLimits.allow(source, cells.size(), "The line")) {
            return 0;
        }
        if (!WorldEditShapeOps.areAbsoluteCellsLoaded(source.getLevel(), cells)) {
            source.sendFailure(Component.literal("Target area spans unloaded chunks. Move closer or reduce the size."));
            return 0;
        }
        EditOperation operation = WorldEditShapeOps.applyAbsoluteCells(
                source.getLevel(), cells, pattern, source.getLevel().getRandom());
        long changed = operation.size();
        WorldEditCommandUtil.recordEdit(player, operation);
        source.sendSuccess(() -> Component.literal("Line set " + changed + " blocks."), false);
        return changed > 0 ? 1 : 0;
    }

    private static int curve(CommandSourceStack source, String patternText, int thickness, boolean forceClosed)
            throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        BlockPattern pattern = WorldEditCommandUtil.parsePatternOrWarn(source, patternText);
        if (pattern == null) {
            return 0;
        }
        SelectionState selection = WorldEditServerState.getSelections().get(player.getUUID());
        if (selection == null || selection.getMode() == SelectionMode.CUBOID) {
            source.sendFailure(Component.literal(
                    "Curve needs a poly or convex selection with at least 3 points (use /we sel mode poly)."));
            return 0;
        }

        List<BlockPos> rawPoints;
        boolean closed;
        if (selection.getMode() == SelectionMode.POLY) {
            rawPoints = selection.getPoly().getPoints();
            closed = forceClosed || selection.getPoly().isClosed();
        } else {
            rawPoints = selection.getConvex().getPoints();
            closed = forceClosed || selection.getConvex().isClosed();
        }
        List<BlockPos> dedup = WorldEditShapeOps.deduplicatePoints(rawPoints, closed);
        if (dedup.size() < 3) {
            source.sendFailure(Component.literal("Curve needs at least 3 distinct points."));
            return 0;
        }

        long estimatedReach = estimatePathReach(dedup, closed, thickness, true);
        if (!WorldEditLimits.allow(source, estimatedReach, "The curve")) {
            return 0;
        }
        if (!requireControlPointsLoaded(source, dedup, thickness)) {
            return 0;
        }
        int maxBlocks = Math.max(1, CopperlineConfig.worldEditMaxBlocks());
        int cap = maxBlocks == Integer.MAX_VALUE ? Integer.MAX_VALUE : maxBlocks + 1;
        List<BlockPos> cells = WorldEditShapeOps.splineCells(dedup, closed, thickness, cap);
        if (!WorldEditLimits.allow(source, cells.size(), "The curve")) {
            return 0;
        }
        if (!WorldEditShapeOps.areAbsoluteCellsLoaded(source.getLevel(), cells)) {
            source.sendFailure(Component.literal("Target area spans unloaded chunks. Move closer or reduce the size."));
            return 0;
        }
        EditOperation operation = WorldEditShapeOps.applyAbsoluteCells(
                source.getLevel(), cells, pattern, source.getLevel().getRandom());
        long changed = operation.size();
        WorldEditCommandUtil.recordEdit(player, operation);
        source.sendSuccess(() -> Component.literal("Curve set " + changed + " blocks."), false);
        return changed > 0 ? 1 : 0;
    }

    private static boolean requireControlPointsLoaded(
            CommandSourceStack source, List<BlockPos> points, int thickness) {
        int halfNeg = (thickness - 1) / 2;
        int halfPos = thickness / 2;
        for (BlockPos pt : points) {
            if (!requireLoadedBox(source,
                    (long) pt.getX() - halfNeg, (long) pt.getY() - halfNeg, (long) pt.getZ() - halfNeg,
                    (long) pt.getX() + halfPos, (long) pt.getY() + halfPos, (long) pt.getZ() + halfPos)) {
                return false;
            }
        }
        return true;
    }

    private static long estimatePathReach(List<BlockPos> points, boolean closed, int thickness, boolean chordLength) {
        long segments = closed ? points.size() : points.size() - 1;
        long totalSteps = 1L;
        for (int i = 0; i < segments; i++) {
            BlockPos a = points.get(i);
            BlockPos b = points.get((i + 1) % points.size());
            long dx = Math.abs((long) b.getX() - a.getX());
            long dy = Math.abs((long) b.getY() - a.getY());
            long dz = Math.abs((long) b.getZ() - a.getZ());
            long span = chordLength
                    ? (long) Math.ceil(Math.sqrt((double) dx * dx + (double) dy * dy + (double) dz * dz))
                    : Math.max(dx, Math.max(dy, dz));
            try {
                totalSteps = Math.addExact(totalSteps, Math.max(1L, span));
            } catch (ArithmeticException overflow) {
                return Long.MAX_VALUE;
            }
        }
        long pad = thickness - 1L;
        long spanWithBrush = totalSteps > Long.MAX_VALUE - pad ? Long.MAX_VALUE : totalSteps + pad;
        return boundingVolume(spanWithBrush, thickness, thickness);
    }
}
