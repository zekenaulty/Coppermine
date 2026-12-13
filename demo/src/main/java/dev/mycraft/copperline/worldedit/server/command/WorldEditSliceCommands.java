package dev.mycraft.copperline.worldedit.server.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.mycraft.copperline.worldedit.common.network.WorldEditNetwork;
import dev.mycraft.copperline.worldedit.common.selection.SelectionMode;
import dev.mycraft.copperline.worldedit.common.selection.SelectionState;
import dev.mycraft.copperline.worldedit.server.WorldEditServerState;
import dev.mycraft.copperline.worldedit.server.clipboard.ClipboardData;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.commands.arguments.coordinates.Coordinates;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

public final class WorldEditSliceCommands {
    private static final int GRID = 16;

    private WorldEditSliceCommands() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> register(LiteralArgumentBuilder<CommandSourceStack> root) {
        LiteralArgumentBuilder<CommandSourceStack> slice = Commands.literal("slice16");
        slice.then(buildSelect());
        slice.then(buildSnap());
        slice.then(buildShowGrid());
        root.then(slice);
        return root;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildSelect() {
        LiteralArgumentBuilder<CommandSourceStack> select = Commands.literal("select")
                .executes(context -> selectSlice(context.getSource(), SliceTarget.HERE, null, null));

        LiteralArgumentBuilder<CommandSourceStack> yOnly = Commands.literal("--y");
        yOnly.then(Commands.argument("y", IntegerArgumentType.integer(0, 15))
                .executes(context -> selectSlice(context.getSource(), SliceTarget.HERE, null,
                        IntegerArgumentType.getInteger(context, "y"))));
        select.then(yOnly);

        LiteralArgumentBuilder<CommandSourceStack> at = Commands.literal("--at");
        at.then(buildAtTarget("here", SliceTarget.HERE));
        at.then(buildAtTarget("look", SliceTarget.LOOK));
        // Named apart from the "pos" literal: brigadier merges sibling nodes that share a name.
        at.then(Commands.argument("xyz", BlockPosArgument.blockPos())
                .executes(context -> selectSlice(context.getSource(), SliceTarget.POS,
                        BlockPosArgument.getLoadedBlockPos(context, "xyz"), null)));
        at.then(buildAtPos());
        select.then(at);
        return select;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildAtTarget(String name, SliceTarget target) {
        LiteralArgumentBuilder<CommandSourceStack> node = Commands.literal(name)
                .executes(context -> selectSlice(context.getSource(), target, null, null));
        LiteralArgumentBuilder<CommandSourceStack> y = Commands.literal("--y");
        y.then(Commands.argument("y", IntegerArgumentType.integer(0, 15))
                .executes(context -> selectSlice(context.getSource(), target, null,
                        IntegerArgumentType.getInteger(context, "y"))));
        node.then(y);
        return node;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildAtPos() {
        LiteralArgumentBuilder<CommandSourceStack> pos = Commands.literal("pos");
        RequiredArgumentBuilder<CommandSourceStack,Coordinates> posArg =
                Commands.argument("pos", BlockPosArgument.blockPos())
                        .executes(context -> selectSlice(context.getSource(), SliceTarget.POS,
                                BlockPosArgument.getLoadedBlockPos(context, "pos"), null));
        LiteralArgumentBuilder<CommandSourceStack> y = Commands.literal("--y");
        y.then(Commands.argument("y", IntegerArgumentType.integer(0, 15))
                .executes(context -> selectSlice(context.getSource(), SliceTarget.POS,
                        BlockPosArgument.getLoadedBlockPos(context, "pos"),
                        IntegerArgumentType.getInteger(context, "y"))));
        posArg.then(y);
        pos.then(posArg);
        return pos;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildSnap() {
        LiteralArgumentBuilder<CommandSourceStack> snap = Commands.literal("snap");
        snap.then(Commands.literal("sel")
                .executes(context -> snapSelection(context.getSource())));
        snap.then(Commands.literal("pivot")
                .executes(context -> snapPivot(context.getSource())));
        return snap;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildShowGrid() {
        LiteralArgumentBuilder<CommandSourceStack> show = Commands.literal("showgrid")
                .executes(context -> toggleGrid(context.getSource()));
        show.then(Commands.literal("on")
                .executes(context -> setGrid(context.getSource(), true)));
        show.then(Commands.literal("off")
                .executes(context -> setGrid(context.getSource(), false)));
        show.then(Commands.literal("toggle")
                .executes(context -> toggleGrid(context.getSource())));
        return show;
    }

    private static int selectSlice(
            CommandSourceStack source,
            SliceTarget target,
            BlockPos pos,
            Integer yOverride) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        BlockPos targetPos = resolveTargetPos(source, player, target, pos);
        if (targetPos == null) {
            return 0;
        }

        int minX = floorToGrid(targetPos.getX(), GRID);
        int minZ = floorToGrid(targetPos.getZ(), GRID);
        int minY = yOverride != null
                ? source.getLevel().getMinBuildHeight() + yOverride * GRID
                : floorToGrid(targetPos.getY(), GRID);

        BlockPos min = new BlockPos(minX, minY, minZ);
        BlockPos max = new BlockPos(minX + GRID - 1, minY + GRID - 1, minZ + GRID - 1);

        SelectionState selection = WorldEditServerState.getSelections().getOrCreate(player.getUUID());
        selection.setMode(SelectionMode.CUBOID);
        selection.getCuboid().setPos1(min);
        selection.getCuboid().setPos2(max);
        WorldEditNetwork.sendSelection(player, selection);

        source.sendSuccess(() -> Component.literal("Slice16 selection set to "
                + formatPos(min) + " .. " + formatPos(max) + "."), false);
        return 1;
    }

    private static int snapSelection(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        SelectionState selection = WorldEditServerState.getSelections().getOrCreate(player.getUUID());
        if (selection.getMode() != SelectionMode.CUBOID) {
            source.sendFailure(Component.literal("Selection mode is not cuboid."));
            return 0;
        }
        if (!selection.getCuboid().isComplete()) {
            source.sendFailure(Component.literal("Selection incomplete. Set pos1 and pos2 first."));
            return 0;
        }

        BlockPos min = selection.getCuboid().getMin();
        BlockPos max = selection.getCuboid().getMax();

        int snapMinX = floorToGrid(min.getX(), GRID);
        int snapMinY = floorToGrid(min.getY(), GRID);
        int snapMinZ = floorToGrid(min.getZ(), GRID);

        int snapMaxX = ceilToGrid(max.getX() + 1, GRID) - 1;
        int snapMaxY = ceilToGrid(max.getY() + 1, GRID) - 1;
        int snapMaxZ = ceilToGrid(max.getZ() + 1, GRID) - 1;

        selection.getCuboid().setPos1(new BlockPos(snapMinX, snapMinY, snapMinZ));
        selection.getCuboid().setPos2(new BlockPos(snapMaxX, snapMaxY, snapMaxZ));
        WorldEditNetwork.sendSelection(player, selection);
        source.sendSuccess(() -> Component.literal("Selection snapped to grid16."), false);
        return 1;
    }

    private static int snapPivot(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ClipboardData clipboard = WorldEditServerState.getClipboard(player.getUUID());
        if (clipboard == null) {
            source.sendFailure(Component.literal("Clipboard is empty. Use /worldedit copy first."));
            return 0;
        }

        BlockPos pivot = clipboard.getPivotOffset();
        BlockPos max = clipboard.getMaxOffset();

        int snapX = clamp(floorToGrid(pivot.getX(), GRID), 0, max.getX());
        int snapY = clamp(floorToGrid(pivot.getY(), GRID), 0, max.getY());
        int snapZ = clamp(floorToGrid(pivot.getZ(), GRID), 0, max.getZ());

        BlockPos snapped = new BlockPos(snapX, snapY, snapZ);
        clipboard.setPivotOffset(snapped);
        WorldEditServerState.setClipboard(player.getUUID(), clipboard);

        source.sendSuccess(() -> Component.literal("Clipboard pivot snapped to " + formatPos(snapped) + "."), false);
        return 1;
    }

    private static int setGrid(CommandSourceStack source, boolean enabled) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        WorldEditServerState.setGridRenderEnabled(player.getUUID(), enabled);
        WorldEditNetwork.sendGridEnabled(player, enabled);

        String state = enabled ? "enabled" : "disabled";
        source.sendSuccess(() -> Component.literal("Slice16 grid overlay " + state + "."), false);
        return 1;
    }

    private static int toggleGrid(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        boolean enabled = WorldEditServerState.toggleGridRenderEnabled(player.getUUID());
        return setGrid(source, enabled);
    }

    private static BlockPos resolveTargetPos(
            CommandSourceStack source,
            ServerPlayer player,
            SliceTarget target,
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

    private static BlockPos getLookedBlock(ServerPlayer player) {
        HitResult hit = player.pick(64.0D, 1.0F, false);
        if (hit.getType() != HitResult.Type.BLOCK) {
            return null;
        }
        return ((BlockHitResult) hit).getBlockPos();
    }

    private static int floorToGrid(int value, int grid) {
        return Math.floorDiv(value, grid) * grid;
    }

    private static int ceilToGrid(int value, int grid) {
        int div = Math.floorDiv(value, grid);
        if (value % grid != 0) {
            div += 1;
        }
        return div * grid;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static String formatPos(BlockPos pos) {
        return pos.getX() + " " + pos.getY() + " " + pos.getZ();
    }

    private enum SliceTarget {
        HERE,
        LOOK,
        POS
    }
}
