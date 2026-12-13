package dev.mycraft.copperline.worldedit.server.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.mycraft.copperline.worldedit.server.WorldEditServerState;
import dev.mycraft.copperline.worldedit.server.undo.EditOperation;
import dev.mycraft.copperline.worldedit.server.undo.WorldEditUndoHistory;
import dev.mycraft.copperline.worldedit.server.undo.WorldEditUndoOps;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

public final class WorldEditUndoCommands {
    private WorldEditUndoCommands() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> register(LiteralArgumentBuilder<CommandSourceStack> root) {
        LiteralArgumentBuilder<CommandSourceStack> undo = Commands.literal("undo")
                .executes(context -> undoEdits(context.getSource(), 1));
        undo.then(Commands.argument("count", IntegerArgumentType.integer(1))
                .executes(context -> undoEdits(context.getSource(),
                        IntegerArgumentType.getInteger(context, "count"))));
        root.then(undo);

        LiteralArgumentBuilder<CommandSourceStack> redo = Commands.literal("redo")
                .executes(context -> redoEdits(context.getSource(), 1));
        redo.then(Commands.argument("count", IntegerArgumentType.integer(1))
                .executes(context -> redoEdits(context.getSource(),
                        IntegerArgumentType.getInteger(context, "count"))));
        root.then(redo);

        return root;
    }

    private static int undoEdits(CommandSourceStack source, int count) throws CommandSyntaxException {
        return applyHistoryEdits(source, count, true);
    }

    private static int redoEdits(CommandSourceStack source, int count) throws CommandSyntaxException {
        return applyHistoryEdits(source, count, false);
    }

    private static int applyHistoryEdits(CommandSourceStack source, int count, boolean undo) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        WorldEditUndoHistory history = WorldEditServerState.getUndoHistory();
        var playerId = player.getUUID();
        int applied = 0;
        long blocksChanged = 0;

        for (int i = 0; i < count; i++) {
            EditOperation next = undo ? history.peekUndo(playerId) : history.peekRedo(playerId);
            if (next == null) {
                break;
            }
            ServerLevel level = source.getServer().getLevel(next.dimension());
            if (level == null) {
                source.sendFailure(Component.literal("Target dimension is not loaded."));
                return 0;
            }
            EditOperation operation = undo ? history.popUndo(playerId) : history.popRedo(playerId);
            if (operation == null) {
                break;
            }
            long changed = undo ? WorldEditUndoOps.applyUndo(level, operation)
                    : WorldEditUndoOps.applyRedo(level, operation);
            if (undo) {
                history.pushRedo(playerId, operation);
            } else {
                history.pushUndo(playerId, operation);
            }
            applied++;
            blocksChanged += changed;
        }

        if (applied == 0) {
            source.sendFailure(Component.literal(undo ? "Nothing to undo." : "Nothing to redo."));
            return 0;
        }

        int totalEdits = applied;
        long totalBlocks = blocksChanged;
        String verb = undo ? "Undid" : "Redid";
        source.sendSuccess(() -> Component.literal(verb + " " + totalEdits + " edits (" + totalBlocks + " blocks)."), false);
        return 1;
    }
}
