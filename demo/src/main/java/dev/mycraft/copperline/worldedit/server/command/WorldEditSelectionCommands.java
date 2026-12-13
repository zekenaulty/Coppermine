package dev.mycraft.copperline.worldedit.server.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.mycraft.copperline.worldedit.common.network.WorldEditNetwork;
import dev.mycraft.copperline.worldedit.common.selection.ConvexSelection;
import dev.mycraft.copperline.worldedit.common.selection.PolySelection;
import dev.mycraft.copperline.worldedit.common.selection.SelectionMode;
import dev.mycraft.copperline.worldedit.common.selection.SelectionState;
import dev.mycraft.copperline.worldedit.server.WorldEditServerState;
import dev.mycraft.copperline.worldedit.server.selection.SelectionStore;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

public final class WorldEditSelectionCommands {
    private static final String[] DIRECTIONS = new String[] { "north", "south", "east", "west", "up", "down" };

    private WorldEditSelectionCommands() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> register(LiteralArgumentBuilder<CommandSourceStack> root) {
        LiteralArgumentBuilder<CommandSourceStack> sel = Commands.literal("sel");

        sel.then(Commands.literal("clear")
                .executes(context -> clearSelection(context.getSource())));

        LiteralArgumentBuilder<CommandSourceStack> mode = Commands.literal("mode");
        mode.then(Commands.argument("mode", StringArgumentType.word())
                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                        new String[] { "cuboid", "poly", "convex" }, builder))
                .executes(context -> setSelectionMode(context.getSource(),
                        StringArgumentType.getString(context, "mode"))));
        sel.then(mode);

        LiteralArgumentBuilder<CommandSourceStack> point = Commands.literal("point");
        point.then(Commands.literal("add")
                .executes(context -> addPolyPoint(context.getSource())));
        point.then(Commands.literal("undo")
                .executes(context -> undoPolyPoint(context.getSource())));
        point.then(Commands.literal("close")
                .executes(context -> closePoly(context.getSource())));
        sel.then(point);

        sel.then(Commands.literal("y")
                .then(Commands.argument("minY", IntegerArgumentType.integer())
                        .then(Commands.argument("maxY", IntegerArgumentType.integer())
                                .executes(context -> setPolyYBounds(context.getSource(),
                                        IntegerArgumentType.getInteger(context, "minY"),
                                        IntegerArgumentType.getInteger(context, "maxY"))))));

        LiteralArgumentBuilder<CommandSourceStack> expand = Commands.literal("expand");
        RequiredArgumentBuilder<CommandSourceStack, Integer> amountArg =
                Commands.argument("amount", IntegerArgumentType.integer(1));
        amountArg.executes(context -> expandSelection(context.getSource(),
                IntegerArgumentType.getInteger(context, "amount"), null));
        RequiredArgumentBuilder<CommandSourceStack, String> dirArg =
                Commands.argument("dir", StringArgumentType.word())
                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(DIRECTIONS, builder));
        dirArg.executes(context -> expandSelection(context.getSource(),
                IntegerArgumentType.getInteger(context, "amount"),
                StringArgumentType.getString(context, "dir")));
        amountArg.then(dirArg);
        expand.then(amountArg);
        sel.then(expand);

        sel.then(Commands.literal("pos1")
                .executes(context -> setCuboidPos(context.getSource(), true, null))
                .then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .executes(context -> setCuboidPos(context.getSource(), true,
                                BlockPosArgument.getLoadedBlockPos(context, "pos")))));
        sel.then(Commands.literal("pos2")
                .executes(context -> setCuboidPos(context.getSource(), false, null))
                .then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .executes(context -> setCuboidPos(context.getSource(), false,
                                BlockPosArgument.getLoadedBlockPos(context, "pos")))));

        LiteralArgumentBuilder<CommandSourceStack> show = Commands.literal("show")
                .executes(context -> toggleSelectionRender(context.getSource()));
        show.then(Commands.literal("on")
                .executes(context -> setSelectionRender(context.getSource(), true)));
        show.then(Commands.literal("off")
                .executes(context -> setSelectionRender(context.getSource(), false)));
        show.then(Commands.literal("toggle")
                .executes(context -> toggleSelectionRender(context.getSource())));
        sel.then(show);

        root.then(sel);

        LiteralArgumentBuilder<CommandSourceStack> looking = Commands.literal("looking")
                .executes(context -> toggleLookRender(context.getSource()));
        looking.then(Commands.literal("on")
                .executes(context -> setLookRender(context.getSource(), true)));
        looking.then(Commands.literal("off")
                .executes(context -> setLookRender(context.getSource(), false)));
        looking.then(Commands.literal("toggle")
                .executes(context -> toggleLookRender(context.getSource())));
        root.then(looking);

        return root;
    }

    private static int setSelectionRender(CommandSourceStack source, boolean enabled) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        WorldEditServerState.setRenderEnabled(player.getUUID(), enabled);
        WorldEditNetwork.sendRenderEnabled(player, enabled);

        String state = enabled ? "enabled" : "disabled";
        source.sendSuccess(() -> Component.literal("WorldEdit selection rendering " + state + "."), false);
        return 1;
    }

    private static int toggleSelectionRender(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        boolean enabled = WorldEditServerState.toggleRenderEnabled(player.getUUID());
        return setSelectionRender(source, enabled);
    }

    private static int setLookRender(CommandSourceStack source, boolean enabled) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        WorldEditServerState.setLookRenderEnabled(player.getUUID(), enabled);
        WorldEditNetwork.sendLookEnabled(player, enabled);

        String state = enabled ? "enabled" : "disabled";
        source.sendSuccess(() -> Component.literal("WorldEdit look outline " + state + "."), false);
        return 1;
    }

    private static int toggleLookRender(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        boolean enabled = WorldEditServerState.toggleLookRenderEnabled(player.getUUID());
        return setLookRender(source, enabled);
    }

    private static int clearSelection(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        SelectionStore store = WorldEditServerState.getSelections();
        store.clear(player.getUUID());
        WorldEditNetwork.sendSelection(player, store.getOrCreate(player.getUUID()));
        source.sendSuccess(() -> Component.literal("Selection cleared."), false);
        return 1;
    }

    private static int setSelectionMode(CommandSourceStack source, String rawMode) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        SelectionMode mode = SelectionMode.fromToken(rawMode);
        if (mode == null) {
            source.sendFailure(Component.literal("Unknown selection mode: " + rawMode));
            return 0;
        }

        SelectionStore store = WorldEditServerState.getSelections();
        SelectionState selection = store.getOrCreate(player.getUUID());
        selection.setMode(mode);
        WorldEditNetwork.sendSelection(player, selection);
        source.sendSuccess(() -> Component.literal("Selection mode set to " + mode.token() + "."), false);
        return 1;
    }

    private static int addPolyPoint(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        SelectionState selection = WorldEditServerState.getSelections().getOrCreate(player.getUUID());
        if (selection.getMode() != SelectionMode.POLY && selection.getMode() != SelectionMode.CONVEX) {
            source.sendFailure(Component.literal("Selection mode is not poly or convex."));
            return 0;
        }

        BlockPos pos = getLookedBlock(player);
        if (pos == null) {
            source.sendFailure(Component.literal("No block in sight."));
            return 0;
        }

        if (selection.getMode() == SelectionMode.POLY) {
            PolySelection poly = selection.getPoly();
            poly.addPoint(pos);
        } else {
            ConvexSelection convex = selection.getConvex();
            convex.addPoint(pos);
        }
        WorldEditNetwork.sendSelection(player, selection);
        int count = selection.getMode() == SelectionMode.POLY
                ? selection.getPoly().getPointCount()
                : selection.getConvex().getPointCount();
        source.sendSuccess(() -> Component.literal("Point added (" + count + ")."), false);
        return 1;
    }

    private static int undoPolyPoint(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        SelectionState selection = WorldEditServerState.getSelections().getOrCreate(player.getUUID());
        if (selection.getMode() != SelectionMode.POLY && selection.getMode() != SelectionMode.CONVEX) {
            source.sendFailure(Component.literal("Selection mode is not poly or convex."));
            return 0;
        }

        BlockPos removed = selection.getMode() == SelectionMode.POLY
                ? selection.getPoly().removeLastPoint()
                : selection.getConvex().removeLastPoint();
        if (removed == null) {
            source.sendFailure(Component.literal("No points to undo."));
            return 0;
        }

        WorldEditNetwork.sendSelection(player, selection);
        source.sendSuccess(() -> Component.literal("Poly point removed."), false);
        return 1;
    }

    private static int closePoly(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        SelectionState selection = WorldEditServerState.getSelections().getOrCreate(player.getUUID());
        if (selection.getMode() != SelectionMode.POLY && selection.getMode() != SelectionMode.CONVEX) {
            source.sendFailure(Component.literal("Selection mode is not poly or convex."));
            return 0;
        }

        boolean closed = selection.getMode() == SelectionMode.POLY
                ? selection.getPoly().close()
                : selection.getConvex().close();
        if (!closed) {
            source.sendFailure(Component.literal("Selection needs at least 3 points to close."));
            return 0;
        }

        WorldEditNetwork.sendSelection(player, selection);
        source.sendSuccess(() -> Component.literal("Selection closed."), false);
        return 1;
    }

    private static int setPolyYBounds(CommandSourceStack source, int minY, int maxY) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        SelectionState selection = WorldEditServerState.getSelections().getOrCreate(player.getUUID());
        if (selection.getMode() != SelectionMode.POLY && selection.getMode() != SelectionMode.CONVEX) {
            source.sendFailure(Component.literal("Selection mode is not poly or convex."));
            return 0;
        }

        if (selection.getMode() == SelectionMode.POLY) {
            selection.getPoly().setYBounds(minY, maxY);
        } else {
            selection.getConvex().setYBounds(minY, maxY);
        }
        WorldEditNetwork.sendSelection(player, selection);
        source.sendSuccess(() -> Component.literal("Y bounds set to " + Math.min(minY, maxY)
                + " .. " + Math.max(minY, maxY) + "."), false);
        return 1;
    }

    private static int setCuboidPos(CommandSourceStack source, boolean first, BlockPos override)
            throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        SelectionState selection = WorldEditServerState.getSelections().getOrCreate(player.getUUID());
        if (selection.getMode() != SelectionMode.CUBOID) {
            selection.setMode(SelectionMode.CUBOID);
        }

        BlockPos pos = override != null ? override : getLookedBlock(player);
        if (pos == null) {
            source.sendFailure(Component.literal("No block in sight."));
            return 0;
        }

        if (first) {
            selection.getCuboid().setPos1(pos);
            source.sendSuccess(() -> Component.literal("Pos1 set to " + formatPos(pos) + "."), false);
        } else {
            selection.getCuboid().setPos2(pos);
            source.sendSuccess(() -> Component.literal("Pos2 set to " + formatPos(pos) + "."), false);
        }

        WorldEditNetwork.sendSelection(player, selection);
        return 1;
    }

    private static int expandSelection(CommandSourceStack source, int amount, String dirText)
            throws CommandSyntaxException {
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

        int minX = selection.getCuboid().getMin().getX();
        int minY = selection.getCuboid().getMin().getY();
        int minZ = selection.getCuboid().getMin().getZ();
        int maxX = selection.getCuboid().getMax().getX();
        int maxY = selection.getCuboid().getMax().getY();
        int maxZ = selection.getCuboid().getMax().getZ();

        if (dirText == null) {
            minX -= amount;
            minY -= amount;
            minZ -= amount;
            maxX += amount;
            maxY += amount;
            maxZ += amount;
        } else {
            Direction direction = WorldEditCommandUtil.parseDirectionOrWarn(source, dirText, null);
            if (direction == null) {
                return 0;
            }
            switch (direction) {
                case NORTH -> minZ -= amount;
                case SOUTH -> maxZ += amount;
                case WEST -> minX -= amount;
                case EAST -> maxX += amount;
                case DOWN -> minY -= amount;
                case UP -> maxY += amount;
            }
        }

        selection.getCuboid().setPos1(new BlockPos(minX, minY, minZ));
        selection.getCuboid().setPos2(new BlockPos(maxX, maxY, maxZ));
        WorldEditNetwork.sendSelection(player, selection);
        source.sendSuccess(() -> Component.literal("Selection expanded."), false);
        return 1;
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
}
