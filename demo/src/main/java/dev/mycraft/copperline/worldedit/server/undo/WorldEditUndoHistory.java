package dev.mycraft.copperline.worldedit.server.undo;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class WorldEditUndoHistory {
    private final Map<UUID, PlayerHistory> histories = new ConcurrentHashMap<>();
    private final int maxEntries;

    public WorldEditUndoHistory(int maxEntries) {
        this.maxEntries = Math.max(1, maxEntries);
    }

    public void pushNewEdit(UUID playerId, EditOperation operation) {
        if (operation == null || operation.isEmpty()) {
            return;
        }
        PlayerHistory history = history(playerId);
        history.undo.addFirst(operation);
        history.redo.clear();
        trim(history.undo);
    }

    public void pushUndo(UUID playerId, EditOperation operation) {
        if (operation == null || operation.isEmpty()) {
            return;
        }
        PlayerHistory history = history(playerId);
        history.undo.addFirst(operation);
        trim(history.undo);
    }

    public void pushRedo(UUID playerId, EditOperation operation) {
        if (operation == null || operation.isEmpty()) {
            return;
        }
        PlayerHistory history = history(playerId);
        history.redo.addFirst(operation);
        trim(history.redo);
    }

    public EditOperation peekUndo(UUID playerId) {
        PlayerHistory history = histories.get(playerId);
        return history == null ? null : history.undo.peekFirst();
    }

    public EditOperation popUndo(UUID playerId) {
        PlayerHistory history = histories.get(playerId);
        return history == null ? null : history.undo.pollFirst();
    }

    public EditOperation peekRedo(UUID playerId) {
        PlayerHistory history = histories.get(playerId);
        return history == null ? null : history.redo.peekFirst();
    }

    public EditOperation popRedo(UUID playerId) {
        PlayerHistory history = histories.get(playerId);
        return history == null ? null : history.redo.pollFirst();
    }

    public void clearAll() {
        histories.clear();
    }

    private PlayerHistory history(UUID playerId) {
        return histories.computeIfAbsent(playerId, ignored -> new PlayerHistory());
    }

    private void trim(Deque<EditOperation> stack) {
        while (stack.size() > maxEntries) {
            stack.removeLast();
        }
    }

    private static final class PlayerHistory {
        private final Deque<EditOperation> undo = new ArrayDeque<>();
        private final Deque<EditOperation> redo = new ArrayDeque<>();
    }
}
