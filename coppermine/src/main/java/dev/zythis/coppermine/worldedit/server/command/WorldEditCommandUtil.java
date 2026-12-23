package dev.zythis.coppermine.worldedit.server.command;

import dev.zythis.coppermine.worldedit.common.selection.SelectionState;
import dev.zythis.coppermine.worldedit.server.WorldEditLimits;
import dev.zythis.coppermine.worldedit.server.WorldEditRegionOps;
import dev.zythis.coppermine.worldedit.server.WorldEditServerState;
import dev.zythis.coppermine.worldedit.server.pattern.BlockMask;
import dev.zythis.coppermine.worldedit.server.pattern.BlockPattern;
import dev.zythis.coppermine.worldedit.server.pattern.WorldEditMaskParser;
import dev.zythis.coppermine.worldedit.server.pattern.WorldEditPatternParser;
import dev.zythis.coppermine.worldedit.server.selection.SelectionStore;
import dev.zythis.coppermine.worldedit.server.undo.EditOperation;

import java.util.Locale;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public final class WorldEditCommandUtil {
    private WorldEditCommandUtil() {
    }

    public static SelectionState getSelectionOrWarn(CommandSourceStack source, ServerPlayer player) {
        SelectionStore store = WorldEditServerState.getSelections();
        SelectionState selection = store.get(player.getUUID());
        if (selection == null || !selection.isComplete()) {
            source.sendFailure(Component.literal("Selection incomplete. Set selection points first."));
            return null;
        }
        if (!WorldEditLimits.allow(source, WorldEditLimits.volume(selection.getMin(), selection.getMax()), "The selection")) {
            return null;
        }
        if (!WorldEditRegionOps.areSelectionChunksLoaded(source.getLevel(), selection)) {
            source.sendFailure(Component.literal(
                    "Selection spans unloaded chunks. Move closer or shrink the selection."));
            return null;
        }
        return selection;
    }

    public static BlockPattern parsePatternOrWarn(CommandSourceStack source, String patternText) {
        try {
            return WorldEditPatternParser.parsePattern(patternText);
        } catch (IllegalArgumentException ex) {
            source.sendFailure(Component.literal(ex.getMessage()));
            return null;
        }
    }

    public static BlockMask parseMaskOrWarn(CommandSourceStack source, String maskText) {
        try {
            return WorldEditMaskParser.parseMask(maskText);
        } catch (IllegalArgumentException ex) {
            source.sendFailure(Component.literal(ex.getMessage()));
            return null;
        }
    }

    public static void recordEdit(ServerPlayer player, EditOperation operation) {
        if (operation == null || operation.isEmpty()) {
            return;
        }
        WorldEditServerState.getUndoHistory().pushNewEdit(player.getUUID(), operation);
    }

    public static String normalizeAirPatternText(String airText) {
        if (airText == null) {
            return "air";
        }
        String trimmed = airText.trim();
        if (trimmed.isEmpty()) {
            return "air";
        }
        String prefix = "--air=";
        if (trimmed.startsWith(prefix)) {
            String value = trimmed.substring(prefix.length()).trim();
            return value.isEmpty() ? "air" : value;
        }
        return trimmed;
    }

    public static Direction parseDirectionOrWarn(CommandSourceStack source, String dirText, Direction fallback) {
        if (dirText == null || dirText.trim().isEmpty()) {
            return fallback;
        }
        String raw = dirText.trim().toLowerCase(Locale.ROOT);
        return switch (raw) {
            case "north" -> Direction.NORTH;
            case "south" -> Direction.SOUTH;
            case "east" -> Direction.EAST;
            case "west" -> Direction.WEST;
            case "up" -> Direction.UP;
            case "down" -> Direction.DOWN;
            default -> {
                source.sendFailure(Component.literal("Unknown direction: " + dirText));
                yield null;
            }
        };
    }

    public static BlockPos resolveTargetPos(ServerPlayer player, BlockPos override) {
        if (player == null) {
            return override;
        }
        if (override != null) {
            return override;
        }
        BlockPos origin = WorldEditServerState.getBuildOrigin(player.getUUID());
        return origin != null ? origin : player.blockPosition();
    }
}
