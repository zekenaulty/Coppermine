package dev.mycraft.copperline.worldedit.server.selection;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import dev.mycraft.copperline.worldedit.common.selection.SelectionState;

public final class SelectionStore {
    private final Map<UUID, SelectionState> selections = new ConcurrentHashMap<>();

    public SelectionState getOrCreate(UUID playerId) {
        return selections.computeIfAbsent(playerId, id -> new SelectionState());
    }

    public SelectionState get(UUID playerId) {
        return selections.get(playerId);
    }

    public void clear(UUID playerId) {
        SelectionState selection = selections.get(playerId);
        if (selection != null) {
            selection.clear();
        }
    }

    public void clearAll() {
        selections.clear();
    }

    public void remove(UUID playerId) {
        selections.remove(playerId);
    }
}
