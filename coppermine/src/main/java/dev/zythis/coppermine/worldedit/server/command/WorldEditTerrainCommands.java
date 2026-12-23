package dev.zythis.coppermine.worldedit.server.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.zythis.coppermine.worldedit.server.WorldEditLimits;
import dev.zythis.coppermine.worldedit.server.WorldEditTerrainOps;
import dev.zythis.coppermine.worldedit.server.pattern.BlockMask;
import dev.zythis.coppermine.worldedit.server.pattern.BlockPattern;
import dev.zythis.coppermine.worldedit.server.undo.EditOperation;

import javax.annotation.Nullable;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Commands for basin fill, recursive fill, fluid draining, and region-wide terrain smoothing (#397). */
public final class WorldEditTerrainCommands {
    private static final int MAX_SMOOTH_ITERATIONS = 10;

    private WorldEditTerrainCommands() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> register(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(buildFill("fill", false));
        root.then(buildFill("fillr", true));
        root.then(buildDrain());
        root.then(buildSmooth());
        return root;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildFill(String name, boolean recursive) {
        var radiusArg = Commands.argument("radius", IntegerArgumentType.integer(1))
                .executes(c -> fill(
                        c.getSource(),
                        TokenStringArgumentType.getString(c, "pattern"),
                        IntegerArgumentType.getInteger(c, "radius"),
                        recursive ? IntegerArgumentType.getInteger(c, "radius") : 1,
                        null,
                        recursive));

        radiusArg.then(Commands.argument("depth", IntegerArgumentType.integer(1))
                .executes(c -> fill(
                        c.getSource(),
                        TokenStringArgumentType.getString(c, "pattern"),
                        IntegerArgumentType.getInteger(c, "radius"),
                        IntegerArgumentType.getInteger(c, "depth"),
                        null,
                        recursive))
                .then(Commands.literal("--at")
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .executes(c -> fill(
                                        c.getSource(),
                                        TokenStringArgumentType.getString(c, "pattern"),
                                        IntegerArgumentType.getInteger(c, "radius"),
                                        IntegerArgumentType.getInteger(c, "depth"),
                                        BlockPosArgument.getLoadedBlockPos(c, "pos"),
                                        recursive)))));

        radiusArg.then(Commands.literal("--at")
                .then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .executes(c -> fill(
                                c.getSource(),
                                TokenStringArgumentType.getString(c, "pattern"),
                                IntegerArgumentType.getInteger(c, "radius"),
                                recursive ? IntegerArgumentType.getInteger(c, "radius") : 1,
                                BlockPosArgument.getLoadedBlockPos(c, "pos"),
                                recursive))
                        .then(Commands.argument("depth", IntegerArgumentType.integer(1))
                                .executes(c -> fill(
                                        c.getSource(),
                                        TokenStringArgumentType.getString(c, "pattern"),
                                        IntegerArgumentType.getInteger(c, "radius"),
                                        IntegerArgumentType.getInteger(c, "depth"),
                                        BlockPosArgument.getLoadedBlockPos(c, "pos"),
                                        recursive)))));

        return Commands.literal(name)
                .then(Commands.argument("pattern", TokenStringArgumentType.token())
                        .then(radiusArg));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildDrain() {
        var radiusArg = Commands.argument("radius", IntegerArgumentType.integer(1))
                .executes(c -> drain(
                        c.getSource(),
                        IntegerArgumentType.getInteger(c, "radius"),
                        false,
                        null));

        radiusArg.then(Commands.literal("--waterlogged")
                .executes(c -> drain(
                        c.getSource(),
                        IntegerArgumentType.getInteger(c, "radius"),
                        true,
                        null))
                .then(Commands.literal("--at")
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .executes(c -> drain(
                                        c.getSource(),
                                        IntegerArgumentType.getInteger(c, "radius"),
                                        true,
                                        BlockPosArgument.getLoadedBlockPos(c, "pos"))))));

        radiusArg.then(Commands.literal("--at")
                .then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .executes(c -> drain(
                                c.getSource(),
                                IntegerArgumentType.getInteger(c, "radius"),
                                false,
                                BlockPosArgument.getLoadedBlockPos(c, "pos")))
                        .then(Commands.literal("--waterlogged")
                                .executes(c -> drain(
                                        c.getSource(),
                                        IntegerArgumentType.getInteger(c, "radius"),
                                        true,
                                        BlockPosArgument.getLoadedBlockPos(c, "pos"))))));

        return Commands.literal("drain").then(radiusArg);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildSmooth() {
        return Commands.literal("smooth")
                .executes(c -> smooth(c.getSource(), 1, null))
                .then(Commands.argument("iterations", IntegerArgumentType.integer(1, MAX_SMOOTH_ITERATIONS))
                        .executes(c -> smooth(c.getSource(),
                                IntegerArgumentType.getInteger(c, "iterations"), null))
                        .then(Commands.literal("--mask")
                                .then(Commands.argument("mask", TokenStringArgumentType.token())
                                        .executes(c -> smooth(c.getSource(),
                                                IntegerArgumentType.getInteger(c, "iterations"),
                                                TokenStringArgumentType.getString(c, "mask"))))))
                .then(Commands.literal("--mask")
                        .then(Commands.argument("mask", TokenStringArgumentType.token())
                                .executes(c -> smooth(c.getSource(), 1,
                                        TokenStringArgumentType.getString(c, "mask")))
                                .then(Commands.argument("iterations",
                                        IntegerArgumentType.integer(1, MAX_SMOOTH_ITERATIONS))
                                        .executes(c -> smooth(c.getSource(),
                                                IntegerArgumentType.getInteger(c, "iterations"),
                                                TokenStringArgumentType.getString(c, "mask"))))));
    }

    private static int fill(
            CommandSourceStack source,
            String patternText,
            int radius,
            int depth,
            @Nullable BlockPos override,
            boolean recursive) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        BlockPattern pattern = WorldEditCommandUtil.parsePatternOrWarn(source, patternText);
        if (pattern == null) {
            return 0;
        }
        long side = 2L * radius + 1L;
        if (!WorldEditLimits.allow(source, WorldEditLimits.boundingVolume(side, depth, side),
                recursive ? "The recursive fill" : "The fill")) {
            return 0;
        }
        BlockPos origin = WorldEditCommandUtil.resolveTargetPos(player, override);
        WorldEditTerrainOps.OpResult result = WorldEditTerrainOps.fill(
                source.getLevel(), origin, pattern, radius, depth, source.getLevel().getRandom(), recursive);
        if (result.hitUnloadedChunk()) {
            source.sendFailure(Component.literal(
                    "Operation reached an unloaded chunk. Move closer or reduce the radius."));
            return 0;
        }
        EditOperation operation = result.operation();
        long changed = operation == null ? 0 : operation.size();
        WorldEditCommandUtil.recordEdit(player, operation);
        source.sendSuccess(() -> Component.literal("Filled " + changed + " blocks."), false);
        return changed > 0 ? 1 : 0;
    }

    private static int drain(
            CommandSourceStack source,
            int radius,
            boolean waterlogged,
            @Nullable BlockPos override) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        long side = 2L * radius + 1L;
        if (!WorldEditLimits.allow(source, WorldEditLimits.boundingVolume(side, side, side), "The drain")) {
            return 0;
        }
        BlockPos origin = WorldEditCommandUtil.resolveTargetPos(player, override);
        WorldEditTerrainOps.OpResult result = WorldEditTerrainOps.drain(
                source.getLevel(), origin, radius, waterlogged);
        if (result.hitUnloadedChunk()) {
            source.sendFailure(Component.literal(
                    "Operation reached an unloaded chunk. Move closer or reduce the radius."));
            return 0;
        }
        EditOperation operation = result.operation();
        long changed = operation == null ? 0 : operation.size();
        WorldEditCommandUtil.recordEdit(player, operation);
        source.sendSuccess(() -> Component.literal("Drained " + changed + " blocks."), false);
        return changed > 0 ? 1 : 0;
    }

    private static int smooth(
            CommandSourceStack source,
            int iterations,
            @Nullable String maskText) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        var selection = WorldEditCommandUtil.getSelectionOrWarn(source, player);
        if (selection == null) {
            return 0;
        }
        BlockMask mask = null;
        if (maskText != null) {
            mask = WorldEditCommandUtil.parseMaskOrWarn(source, maskText);
            if (mask == null) {
                return 0;
            }
        }
        EditOperation operation = WorldEditTerrainOps.smooth(source.getLevel(), selection, iterations, mask);
        long changed = operation.size();
        WorldEditCommandUtil.recordEdit(player, operation);
        source.sendSuccess(() -> Component.literal("Smoothed " + changed + " block changes."), false);
        return changed > 0 ? 1 : 0;
    }
}
