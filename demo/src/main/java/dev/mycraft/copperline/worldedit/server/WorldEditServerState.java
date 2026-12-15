package dev.mycraft.copperline.worldedit.server;

import dev.mycraft.copperline.worldedit.common.WorldEditConstants;
import dev.mycraft.copperline.worldedit.server.clipboard.ClipboardData;
import dev.mycraft.copperline.worldedit.server.clipboard.PivotMode;
import dev.mycraft.copperline.worldedit.server.clipboard.PreviewPaste;
import dev.mycraft.copperline.worldedit.server.selection.SelectionStore;
import dev.mycraft.copperline.worldedit.server.undo.WorldEditUndoHistory;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.BlockPos;

public final class WorldEditServerState {
    private static final SelectionStore SELECTIONS = new SelectionStore();
    private static final WorldEditUndoHistory UNDO_HISTORY = new WorldEditUndoHistory(WorldEditConstants.UNDO_STACK_LIMIT);
    private static final Map<UUID, Boolean> RENDER_ENABLED = new ConcurrentHashMap<>();
    private static final Map<UUID, Boolean> LOOK_RENDER_ENABLED = new ConcurrentHashMap<>();
    private static final Map<UUID, Boolean> GRID_RENDER_ENABLED = new ConcurrentHashMap<>();
    private static final Map<UUID, ClipboardData> CLIPBOARDS = new ConcurrentHashMap<>();
    private static final Map<UUID, PivotMode> PIVOT_MODES = new ConcurrentHashMap<>();
    private static final Map<UUID, PreviewPaste> PREVIEW_PASTES = new ConcurrentHashMap<>();
    private static final Map<UUID, BlockPos> BUILD_ORIGINS = new ConcurrentHashMap<>();

    private WorldEditServerState() {
    }

    /** Sessions belong to one running server; a singleplayer world switch must not carry undo or clipboards across. */
    public static void clearAll() {
        SELECTIONS.clearAll();
        UNDO_HISTORY.clearAll();
        RENDER_ENABLED.clear();
        LOOK_RENDER_ENABLED.clear();
        GRID_RENDER_ENABLED.clear();
        CLIPBOARDS.clear();
        PIVOT_MODES.clear();
        PREVIEW_PASTES.clear();
        BUILD_ORIGINS.clear();
        dev.mycraft.copperline.worldedit.server.brush.WorldEditBrushes.clearAll();
    }

    /** A preview is a live UI session; selections, clipboards and history stay for the player's return. */
    public static void forget(UUID playerId) {
        PREVIEW_PASTES.remove(playerId);
    }

    public static SelectionStore getSelections() {
        return SELECTIONS;
    }

    public static WorldEditUndoHistory getUndoHistory() {
        return UNDO_HISTORY;
    }

    public static ClipboardData getClipboard(UUID playerId) {
        return CLIPBOARDS.get(playerId);
    }

    public static void setClipboard(UUID playerId, ClipboardData clipboard) {
        if (clipboard == null) {
            CLIPBOARDS.remove(playerId);
        } else {
            CLIPBOARDS.put(playerId, clipboard);
        }
    }

    public static PivotMode getPivotMode(UUID playerId) {
        return PIVOT_MODES.getOrDefault(playerId, PivotMode.SELECTION_MIN);
    }

    public static void setPivotMode(UUID playerId, PivotMode mode) {
        if (mode == null) {
            PIVOT_MODES.remove(playerId);
        } else {
            PIVOT_MODES.put(playerId, mode);
        }
    }

    public static PreviewPaste getPreview(UUID playerId) {
        return PREVIEW_PASTES.get(playerId);
    }

    public static void setPreview(UUID playerId, PreviewPaste preview) {
        if (preview == null) {
            PREVIEW_PASTES.remove(playerId);
        } else {
            PREVIEW_PASTES.put(playerId, preview);
        }
    }

    public static BlockPos getBuildOrigin(UUID playerId) {
        return BUILD_ORIGINS.get(playerId);
    }

    public static void setBuildOrigin(UUID playerId, BlockPos origin) {
        if (origin == null) {
            BUILD_ORIGINS.remove(playerId);
        } else {
            BUILD_ORIGINS.put(playerId, origin);
        }
    }

    public static boolean isRenderEnabled(UUID playerId) {
        return RENDER_ENABLED.getOrDefault(playerId, true);
    }

    public static boolean setRenderEnabled(UUID playerId, boolean enabled) {
        RENDER_ENABLED.put(playerId, enabled);
        return enabled;
    }

    public static boolean toggleRenderEnabled(UUID playerId) {
        return setRenderEnabled(playerId, !isRenderEnabled(playerId));
    }

    public static boolean isLookRenderEnabled(UUID playerId) {
        return LOOK_RENDER_ENABLED.getOrDefault(playerId, false);
    }

    public static boolean setLookRenderEnabled(UUID playerId, boolean enabled) {
        LOOK_RENDER_ENABLED.put(playerId, enabled);
        return enabled;
    }

    public static boolean toggleLookRenderEnabled(UUID playerId) {
        return setLookRenderEnabled(playerId, !isLookRenderEnabled(playerId));
    }

    public static boolean isGridRenderEnabled(UUID playerId) {
        return GRID_RENDER_ENABLED.getOrDefault(playerId, false);
    }

    public static boolean setGridRenderEnabled(UUID playerId, boolean enabled) {
        GRID_RENDER_ENABLED.put(playerId, enabled);
        return enabled;
    }

    public static boolean toggleGridRenderEnabled(UUID playerId) {
        return setGridRenderEnabled(playerId, !isGridRenderEnabled(playerId));
    }
}
